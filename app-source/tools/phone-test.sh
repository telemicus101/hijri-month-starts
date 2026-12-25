#!/bin/bash
# Tests a release on a virtual phone with one command: the update from the last version, every screen, and speed.
#
#   tools/phone-test.sh NEW.apk [OLD.apk] [update|screens|speed ...]
#
# Needs adb (on the path or in ANDROID_HOME) and phonetest-debug.apk, next to NEW.apk or built here.
# Set AVD to start a virtual phone if none is running, and SERIAL if there is more than one.
# It wipes the app's data, so it refuses to run on a real phone. Results and pictures go to phone-test-results/.
set -u
APP=app.hijricalendar.dusk
TESTS=app.hijricalendar.phonetest
MAIN=$APP/app.hijricalendar.MainActivity
PATH="$PATH:${ANDROID_HOME:-}/platform-tools:${ANDROID_HOME:-}/emulator"

NEW=${1:?"Usage: $0 NEW.apk [OLD.apk] [update|screens|speed ...]"}; shift
OLD=
case "${1:-}" in *.apk) OLD=$1; shift ;; esac
PARTS=" ${*:-update screens speed} "
HERE=$(cd "$(dirname "$0")" && pwd)
for TEST_APK in "$(dirname "$NEW")/phonetest-debug.apk" "$HERE/phonetest-debug.apk" \
    "$HERE/../phonetest/build/outputs/apk/debug/phonetest-debug.apk"; do [ -f "$TEST_APK" ] && break; done
[ -f "$TEST_APK" ] || { echo "phonetest-debug.apk is missing"; exit 2; }
OUT=${OUT:-phone-test-results}; mkdir -p "$OUT"

if ! adb devices | grep -q 'emulator-.*device$' && [ -n "${AVD:-}" ]; then
    # Starting from a snapshot takes seconds instead of a minute.
    nohup emulator -avd "$AVD" -no-audio -no-boot-anim >"$OUT/emulator.txt" 2>&1 &
fi
SERIAL=${SERIAL:-$(for _ in $(seq 60); do adb devices | awk '/^emulator-.*device$/ {print $1; exit}' | grep . && break; sleep 2; done)}
[ -n "$SERIAL" ] || { echo "No virtual phone is running"; exit 2; }
a() { adb -s "$SERIAL" "$@"; }
[ "$(a shell getprop ro.boot.qemu | tr -d '\r')" = 1 ] || { echo "$SERIAL is not a virtual phone"; exit 2; }
until [ "$(a shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do sleep 1; done
until a shell pm path android 2>/dev/null | grep -q package:; do sleep 1; done

FAILED=0
START=$(date +%s)
say() { echo "[$(($(date +%s) - START)) s] $*"; }
install() { a install -r "$1" 2>&1 | grep -q Success || { say "FAILED to install $1"; exit 1; }; }
run() { # What to run, and what to call it.
    a shell am instrument -w -r -e patience "${PATIENCE:-20}" -e class "$TESTS.$1" \
        "$TESTS/androidx.test.runner.AndroidJUnitRunner" | tr -d '\r' >"$OUT/$2.txt"
    grep 'INSTRUMENTATION_STATUS: say=' "$OUT/$2.txt" | sed 's/.*say=/    /'
    if grep -q '^OK (' "$OUT/$2.txt"; then
        say "passed: $2 $(grep -o '^OK (.*' "$OUT/$2.txt")"
    else
        say "FAILED: $2"; FAILED=1
        grep -A12 -E '^[0-9]+\) |INSTRUMENTATION_(FAILED|RESULT: shortMsg|RESULT: longMsg)|Process crashed' "$OUT/$2.txt" | cut -c1-600
    fi
}
middle() { sort -n | awk '{v[NR]=$1} END {print NR ? v[int((NR+1)/2)] " ms (" v[1] " to " v[NR] ", " NR " times)" : "nothing"}'; }
starts() { # How long opening the app takes, from nothing or from the background.
    for _ in $(seq "${TIMES:-10}"); do
        if [ "$1" = cold ]; then a shell am force-stop $APP; else a shell input keyevent HOME; fi
        sleep "${REST:-1}"
        a shell am start -W -n $MAIN | tr -d '\r' | awk '/^TotalTime/ {print $2}'
    done | middle
}
memory() { a shell dumpsys meminfo $APP | tr -d '\r' | awk '/TOTAL PSS/ {printf "%.0f MB\n", $3/1024}'; }
ticks() { a shell "cat /proc/\$(pidof $APP)/stat" | awk '{print $14+$15}'; }

a shell settings put global window_animation_scale 0
a shell settings put global transition_animation_scale 0
a shell settings put global animator_duration_scale 0
# Other apps that hang on a slow phone must not cover this one.
a shell settings put global hide_error_dialogs 1
a shell svc power stayon true; a shell input keyevent WAKEUP; a shell wm dismiss-keyguard
# A helper from another computer has another key, and Android would refuse this one over it. It holds only old pictures.
a install -r "$TEST_APK" 2>&1 | grep -q Success || a uninstall $TESTS >/dev/null 2>&1
install "$TEST_APK"
say "Android $(a shell getprop ro.build.version.release | tr -d '\r') on $SERIAL"

case "$PARTS" in *" update "*)
    if [ -n "$OLD" ]; then
        # An older version can't be installed over a newer one.
        a uninstall $APP >/dev/null 2>&1
        install "$OLD"
        run UpdateCheck#remember before-update
        install "$NEW"
        if grep -q '^OK (' "$OUT/before-update.txt"; then run UpdateCheck#compare update; fi
    else say "not checked: the update, because no old version was given"; fi ;;
esac
install "$NEW"
say "version $(a shell dumpsys package $APP | tr -d '\r' | awk -F= '/versionName/ {print $2; exit}')"
case "$PARTS" in *" screens "*) run ScreensCheck screens ;; esac
case "$PARTS" in *" speed "*)
    run Prepare#countryMethod prepare-country
    a shell am force-stop $TESTS
    {
        echo "opening from nothing: $(starts cold)"
        echo "opening from the background: $(starts warm)"
        echo "memory on the calendar: $(memory)"
        a shell dumpsys gfxinfo $APP reset >/dev/null
        SIZE=$(a shell wm size | tr -d '\r' | awk '{print $NF; exit}'); W=${SIZE%x*}; H=${SIZE#*x}
        for _ in $(seq 6); do a shell input swipe $((W * 8 / 10)) $((H * 3 / 10)) $((W * 2 / 10)) $((H * 3 / 10)) 200; done
        for _ in $(seq 6); do a shell input swipe $((W / 2)) $((H * 9 / 10)) $((W / 2)) $((H * 65 / 100)) 200; done
        echo "smoothness while swiping: $(a shell dumpsys gfxinfo $APP | tr -d '\r' |
            awk '/^(Total frames|Janky frames:|50th|90th|95th|99th)/ && !/gpu/ {sub(/^ */, ""); printf "%s; ", $0}')"
        a shell input keyevent HOME; sleep 5; T=$(ticks); sleep 30
        echo "processor time in 30 s in the background: $(( ($(ticks) - T) * 10 )) ms"
    } | tee "$OUT/speed.txt" | sed 's/^/    /'
    run Prepare#globalHijriCalendar prepare-global
    a shell am force-stop $TESTS
    echo "    opening from nothing with the Global Hijri Calendar: $(starts cold)" | tee -a "$OUT/speed.txt"
    run SpeedCheck screens-speed
    grep 'say=' "$OUT/screens-speed.txt" | sed 's/.*say=//' >>"$OUT/speed.txt"
    say "measured" ;;
esac
a pull "/sdcard/Android/data/$TESTS/files/." "$OUT/pictures" >/dev/null 2>&1
for S in window_animation_scale transition_animation_scale animator_duration_scale; do a shell settings put global $S 1; done
a shell settings delete global hide_error_dialogs >/dev/null
[ $FAILED = 0 ] && say "ALL PASSED" || say "SOMETHING FAILED: see $OUT"
exit $FAILED
