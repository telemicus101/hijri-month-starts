# Ahilla for the web

The Hijri calendar Ahilla as a web app, with the calculations, words and look of the Android app (2.8). Plain HTML, CSS and JavaScript, with no libraries, build step, adverts, trackers or server.

- **Run it:** `python3 -m http.server` in this folder, then open http://localhost:8000. It has to be served; opening `index.html` as a file does not work.
- **Online:** https://telemicus101.github.io/hijri-month-starts/ is this folder, served by GitHub Pages from the `main` branch. It has to stay named `docs`.
- **Host it elsewhere:** copy the folder to any static web host with https. Paths are relative, so a subfolder works. `tests/` and `tools/` are not needed there.
- **After any change:** raise `VERSION` in `service-worker.js`, and add new files to its list. Otherwise people keep the old copy.

## Where things are

- `js/moon-series.js, sky.js, evenings.js, hijri.js, zones.js, visibility-map.js`: the calculations, ported from the Kotlin code.
- `js/store.js`: settings, places, the log and month starts, all kept in the browser (localStorage).
- `js/pages/`: one file for each group of screens. `js/app.js` shows them.
- `js/strings.js, js/icons.js, data/, fonts/`: made from the Android project by `python3 tools/from-android.py ../app-source`. Wording that differs on the web is in `js/web-strings.js`.
- `node tools/make-icons.mjs` draws the app icons (needs Playwright).

Month starts come from github.com/telemicus101/hijri-month-starts, at most every six hours. Weather is off until someone turns it on, and comes from Open-Meteo.

## Checking the calculations

`tests/Dump.kt` prints results of the Android code. Save its output as `golden.tsv`, then run `node tests/compare-with-android.mjs golden.tsv`.

## What the Android app has and this does not

Reminders, and the stored reports of past sightings (there is a link to ICOP's own pages).

Data credits are on the About page. The font Amiri has its licence in `fonts/`.
