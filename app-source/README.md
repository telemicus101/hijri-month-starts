# Ahilla (أهلة)

An ad-free Hijri and Gregorian calendar for Android 11 and newer, written in Kotlin with Android's
own views. The name is Arabic for "crescents". The app has no third-party code besides the Kotlin standard library.

The top of the calendar shows the whole month's Moons as an arc. Month names are set in a subset of the
typeface Amiri, under the SIL Open Font License (`src/main/assets/amiri-font-licence.txt`). The list of
cities is made from GeoNames (geonames.org), under CC BY 4.0, by `tools/cities.py`. The coasts and borders are
Natural Earth's (public domain), packed by `tools/world.py`. `tools/heights.py` adds the cities' heights from the Terrain Tiles on AWS. `tools/place_names.py` makes
the lists of their Arabic and Urdu names from Natural Earth, GeoNames and the corrections in `tools/place_names_by_hand.tsv`. `tools/spots.py` makes the list of places that stand for each region.

## What it does

- Shows a month with both dates on every day, and a list of the Sunni festivals and fasting days.
- Follows Morocco, Saudi Arabia, Egypt, Indonesia, the UK (Wifaqul Ulama), or the whole Eastern Hemisphere
  (a sighting anywhere in Europe, Africa, Asia or Oceania). Each month is marked **Confirmed** (announced,
  or for the region a recorded sighting, with a link to the source), **Predicted** (from the Moon's position) or **Provisional**
  (from a printed calendar or a calculation, or set by you). A tapped day says which of these it is.
- Marks the four Sacred Months with a thin gold ring around the Hijri date, and Ramadan, which is not one of them, with a green one.
  Burgundy is only today and the selected day, and violet is an occasion. A tap on the label of the month tells about it.
- Says of every occasion where the Qur'an or the hadith speaks of it, as a summary and with the number to look it up by.
- Shows how much of the Moon is lit, the day of its cycle and its next main phase, for today or the selected day.
- Can put Hijri first: whole Hijri months, with the Gregorian dates in the small circles.
- Lets you set when a month begins, for example after hearing it at the mosque. On the 29th evening it can
  ask you, with two buttons. What you set is marked **Provisional** and can be undone.
- Shows any month from 1884 to 2076. Around today it follows the chosen country or method, and further away the printed Umm al-Qura calendar, marked as such.
- Converts dates between the calendars as they are typed, copies or shares the answer, and shows when a birthday or anniversary next falls.
- Shows **the year ahead**: the next Ramadan, Eids and Hajj, and when each of the next 12 months begins. It can be shared as text or PDF.
- Adds the dates that you choose to a calendar of the phone, marked as predicted until they are confirmed, and corrects them there.
- Can remind you the evening before Ramadan, the Eids, the white days, Ashura and Arafah, and tell you
  when a new month is confirmed. This is off until you turn it on.
- Shows the Moon as it is now, and why each month begins when it does.
- Predicts whether the new crescent can be seen on any evening from 1800 to 2199, from any place, by the
  models of Yallop (1997) and Odeh (2004), with every measurement behind the result. Predictions only decide the calendar if you choose a method that uses them.
- Tells about each evening simply, with a picture of the sky and in plain words, or in detail, with an explanation behind every measurement.
- Shares a report or a comparison as text or as a PDF, or saves the PDF. Both are made on the phone.
- Shows a map of the world for any evening, coloured by either model's zones, that can be zoomed, tapped, and shown on the whole screen,
  with a line of the evenings of that new moon. On evenings when the crescent can't be seen anywhere, it says why it is dark and leads to the next one.
- Compares the two models side by side, with the calculation, the other evenings of the same new moon, and up to eight cities.
- Lists the new moons of any year from 1800 to 2199 with the first evening on which the crescent is expected to be seen by eye.
- Compares ways to begin a month side by side: a country's authority, local, regional or global sighting, a published
  calendar (Umm al-Qura, or the Global Hijri Calendar), or your own limits. The calendar can follow any of them, and
  either waits for confirmation or marks its dates **Provisional**.
- Shows **past sightings**: for every month since Muharram 1419 what the models work out, for months since Dhu al-Qa'da 1430
  also what was reported to the Islamic Crescents' Observation Project (ICOP), and where the month officially began on which day.
  A button fetches the reports of newer months.
- Shows the weather around sunset next to a report and under the map, separate from the prediction. This is off until you turn it on.
- Keeps a log of sightings, searches in vain, clouds and announcements that you write down, with a history of every change.
- Finds your place by city or country name, on a map, by coordinates, or by the phone's approximate location if you tap "My location".
  Places can be saved, named and made the default, which Ahilla goes back to when it is opened anew from the launcher.
  One place counts everywhere: `Settings.observingPlace`, only changed through `PlaceBook.use`.
- Speaks **English, Arabic and Urdu**: the phone's language, or the one chosen in the settings. The last two are laid out from right to left,
  with the digits 0 to 9 everywhere. Cities have their Arabic or Urdu names, and can be searched by them.
- Explains itself under More, "How to use Ahilla", with buttons to the screens it is about.
- Shows the height of cities above the sea, for information. The engine never uses it: it counts the height above the horizon,
  which is 0 unless it is typed with coordinates.

## Left out of this public copy

Three files hold other people's data, and there is no permission to publish them here:

| File | What it holds |
|---|---|
| `app/src/main/assets/icop.txt` | The reports to ICOP. A nearly empty one stands in for it, so an app built from this copy shows no reports until "Update reports" is tapped, and then only for the newest months |
| `app/src/test/resources/yallop-1997-table-4.csv` | Yallop's Table 4, whose rights HM Nautical Almanac Office reserves |
| `app/src/test/resources/odeh-2004-table-6.csv` | Odeh's Table VI |

The tests that need them are skipped. With the three files in place, all of them run. The finished app, `Ahilla-2.12.apk`, has the reports.
The key that signs the releases is not here either.

## Build it

Open the folder in Android Studio, or with JDK 21 and the Android SDK (platform 36) installed:

    ./gradlew testDebugUnitTest     # the tests
    ./gradlew assembleRelease       # app/build/outputs/apk/release/app-release.apk

To sign a release with your own key, put `keystore.properties` in this folder with `storeFile`,
`storePassword`, `keyAlias` and `keyPassword`. Without it, the build uses the computer's debug key,
and phones will refuse it as an update to an app signed with the real one. Raise `versionCode` in
`app/build.gradle.kts` for every update. Keep the `applicationId`, `app.hijricalendar.dusk`: phones use it
to recognise updates. Up to version 1.6 there were two apps, and this was the ID of the one that was kept.

## Test a release on a virtual phone

    ./gradlew :phonetest:assembleDebug
    tools/phone-test.sh NEW.apk [OLD.apk] [update|screens|speed]

One command installs the old version, updates it, checks that nothing was lost, goes through the screens and measures speed.
The taps run inside the phone (`phonetest/`), so nothing waits on the computer. It wipes the app's data and refuses real phones.

## Where things are

Everything is under `app/src/main/java/app/hijricalendar/`.

| To change | Look in |
|---|---|
| Festivals and fasting days | `hijri/HijriEvent.kt`, then their names and looks in `calendar/EventStyle.kt` |
| A country's rule, or a new country | `hijri/Country.kt`, then its names in `Labels.kt` |
| How announcements and predictions are combined | `hijri/MonthCalendar.kt` |
| The other ways to begin a month | `hijri/MonthRule.kt`, `hijri/SightingRules.kt`, `data/MonthMethod.kt`, then `sighting/MethodActivity.kt` and `sighting/MethodText.kt` |
| The places that stand for a region | `assets/spots.tsv`, `data/Spots.kt` |
| The sightings log | `data/SightingLog.kt`, `sighting/LogActivity.kt`, `sighting/RecordActivity.kt` |
| Past sightings and their update button | `data/IcopPage.kt`, `data/PastReportsStore.kt`, `sighting/PastActivity.kt` |
| The weather | `data/Weather.kt`, `sighting/WeatherText.kt` |
| Fetching anything | `data/Web.kt` |
| The printed Umm al-Qura dates, 1300 to 1500 AH | `hijri/UmmAlQuraTable.kt` |
| The positions of the Sun and Moon | `moon/Sky.kt`, `moon/DeltaT.kt` |
| Sunset, moonset, lag, age and best time of an evening | `moon/Crescent.kt`, `moon/Evenings.kt` |
| Yallop's and Odeh's formulas and zones | `moon/VisibilityModel.kt` |
| The visibility report, comparison, new moons and place search | `sighting/`: a `…Page` is the contents, and its `…Activity` shows it on top for another place |
| What the simple report says | `sighting/Assessment.kt`, and the picture in `sighting/SkyView.kt` |
| The measurements and their explanations, on the screen and in shared reports | `sighting/CrescentFacts.kt` |
| Sharing, and the look of the PDF | `share/`. `SharedFiles` hands a PDF to the app that the person chose, and deletes it a day later |
| The compared cities | `data/PlaceBook.kt`, `sighting/OtherPlaces.kt` |
| The zones of the world map | `moon/VisibilityMap.kt` |
| Drawing and moving the map | `sighting/MapView.kt`, `sighting/MapPage.kt`, and the line of evenings in `sighting/DateStrip.kt` |
| Finding the phone | `data/PhoneLocation.kt` |
| Coasts and borders | `assets/world.bin`, `data/WorldOutlines.kt` |
| The list of cities | `assets/cities.tsv`, `data/Cities.kt` |
| The five sections, the bar at the bottom and the back button | `MainActivity.kt`, `sections/` |
| The calendar screen, the panel of a day and the choice of a month | `home/`, `calendar/` |
| Months decades from now, from the Umm al-Qura table | `hijri/LongCalendar.kt` |
| Saved, recent and default places, and country names | `data/PlaceBook.kt`, `data/Countries.kt` |
| Choosing a place, and choosing it on a map | `sighting/PlaceActivity.kt`, `sighting/PlaceRows.kt`, `sighting/PickPlaceActivity.kt` |
| The place and evening that the sections share | `sighting/Viewing.kt`, `sighting/EveningPage.kt` |
| The guide in the app, "How to use Ahilla" | `more/GuideActivity.kt`, and its words at the end of `res/values/strings.xml` |
| "More", the settings, the sources and the privacy screen | `more/` |
| Light and dark, whatever the phone has | `Screen.kt`. Android 12 and newer do the work, and Android 11 gets it from the app |
| Units, and whose clocks times are by | `Settings.units` and `Settings.timesByPhone`, both only used in `calendar/DateText.kt` |
| Reminders: what, when, and looking for announcements | `reminders/ReminderPlan.kt` |
| Month starts that the person set | `data/OwnMonthStarts.kt`, `hijri/MonthChoice.kt`, `months/MonthStartActivity.kt` |
| Showing reminders and waking the phone for them | `reminders/Reminders.kt` |
| The year ahead | `hijri/YearAhead.kt`, `year/YearActivity.kt` |
| Dates in the phone's calendar: which, and what they say | `export/CalendarEntries.kt`, `export/CalendarCopy.kt` |
| Reading and writing the phone's calendars | `export/PhoneCalendars.kt` |
| The date converter | `converter/DateConverter.kt`, and what counts as a date in `converter/TypedDate.kt` |
| Which months are marked | `hijri/SpecialMonth.kt`, `months/SpecialMonths.kt` |
| What is said about each of the twelve months | `res/values/months.xml`, `months/MonthInfo.kt`, `months/MonthDrawer.kt`. Look a source up in the book itself before adding it |
| The greeting under the Moon | `months/Greeting.kt` |
| Confirmed, Predicted and Provisional, and the reasons behind them | `Status` and `Certainty.reason` in `Labels.kt` |
| The source of an occasion | `HijriEvent.reference` in `calendar/EventStyle.kt`. Check a source in the book itself before adding it |
| The colours and rings of the days, and the line that explains them | `calendar/DayColors.kt`, `calendar/DayCellView.kt`, `calendar/LegendView.kt` |
| The numbers under the arc of the Moon | `home/MoonNumbers.kt` |
| Colours, for light and dark | `res/values/colors.xml`, `res/values-night/colors.xml` |
| The address the announced dates come from | `res/values/config.xml` |

## Privacy

The app tells the same under More, "Data and privacy" (`more/PrivacyActivity.kt`). Change both together.

The app has seven permissions. Only the approximate location and the calendar are personal, and both are optional:

| Permission | Used for |
|---|---|
| Internet | Fetching the public list of announced month starts, in `data/MonthStartsStore.kt`. Past sightings when you tap "Update reports", and the weather once you turn it on |
| Approximate location | "Use my location", in `data/PhoneLocation.kt`. Android asks you first. It is looked up once per tap, rounded to about a kilometre, kept on the phone and never sent anywhere |
| Read and write the calendar | "Add dates to your calendar", in `export/`. Android asks you first. The app reads the names of the calendars and the entries with its own mark, nothing else |
| Notifications | Reminders. Android asks you first |
| Run at startup | Planning the next reminder again after a restart, only if reminders are on |
| See network state | Waiting for a connection before looking for announcements in the background |

The list is fetched at most every six hours while the app is in use. If reminders are on, it is also
fetched in the background a few times around the start of each month. Nothing about the person or the
phone is sent, though the host sees the phone's IP address, as with any download. If the address in
`config.xml` is empty, the app never goes online by itself. With reminders off, nothing runs in the background.

Two more things go online, and only if you ask for them:

- "Update reports" under Past sightings reads the public pages of the newest months from astronomycenter.net.
- The weather, once turned on, sends Open-Meteo (open-meteo.com) the coordinates of the place, rounded to a hundredth of a
  degree, and the date. The last answers are kept on the phone, and turning the weather off deletes them.

The sightings log is the file `sighting_log.jsonl` in the app's own storage. The app sends it nowhere. Android's own
backup, if the person has it on, includes it with the settings.

## Dates in the phone's calendar

`CalendarCopy` does nothing until the person picks a calendar. After that it compares the dates with what it wrote last, each time
the app opens or a date changes, and only opens the phone's calendar if they differ. Nothing extra runs in the background.

- Each entry ends with a line such as `Ahilla · 1448-09-01`. That mark finds it again, also on another phone, so never change or translate it.
- An entry is never written again unless its date, certainty or country changes, so the person's own edits stay. One that they delete stays deleted.
- Entries that have passed stay. "Remove the dates" takes out all of them, and nothing without the mark.
- "Ahilla's own calendar" is a local one that no account knows about. It is deleted with its dates.
- The calendar app on the Android 16 emulator crashes on these entries, because their repeat fields are empty (NULL), which is normal for
  an entry that does not repeat. To look at them there, set `rrule` and `rdate` to empty text with adb. Don't change the app for it.

## Past sightings

`assets/icop.txt` holds the reports to ICOP, of the International Astronomical Center (astronomycenter.net), from Dhu al-Qa'da
1430 to Rajab 1448: 5,820 reports that say what happened on an evening, as numbers by country, without names. The owner of
this app has permission to use them inside the app with credit. That permission does not cover publishing the file elsewhere.

- `IcopPage` refuses a page whose layout has changed, and passes over dates that are mistyped on the site.
- Older months are free text on the site. The app says so and links there instead of guessing.
- Reports are the observers' own and are not checked. The app shows them next to the models and never corrects either.

## The weather

It comes from Open-Meteo's forecast and, for dust and haze, its air quality service with data from the Copernicus Atmosphere
Monitoring Service (CAMS). Both need no key. They are free for non-commercial use within a daily limit, under CC BY 4.0 with the credit that the
app shows. An app with adverts or a price would need their paid service. Forecasts reach 15 days, and past days 92. Whenever there
is no answer, the app says that the weather assessment is unavailable, and why.

## How accurate the predictions are

The limits in `Country.kt` were chosen on past announcements, so expect them to do slightly worse on
new months. Month lengths they get right:

| Country | Right | Months |
|---|---|---|
| Morocco | 170 of 174 | 2012 to 2026 |
| Egypt | 27 of 30 | 2024 to 2026 |

Saudi Arabia follows its printed calendar, which matched 6 of 7 announcements checked. Indonesia uses
its ministry's published limits, and only 3 announcements were available to check.

## Ways to begin a month

`calendarBasis()` in `data/MonthMethod.kt` gives the rule and the known month starts that every screen and reminder uses.
A `MonthRule` says whether a month begins 29 or 30 days after the one before. `MonthCalendar` then lets known starts win.

| Method | A month begins after the 29th if |
|---|---|
| Country or authority | that country's rule expects it. This is the default, unchanged since 1.7 |
| Local, regional, global | the chosen model predicts a sighting at your place, somewhere in the region, or somewhere on Earth |
| Umm al-Qura | the printed table says so |
| Global Hijri Calendar | the Moon is 5° high and 8° from the Sun, from the Earth's centre, before midnight UTC anywhere, or later in mainland America if the new moon came before dawn in New Zealand |
| My own limits | all of the person's limits are met, and the chosen model agrees if asked to |

- The new moon must have passed and the Moon must set after the Sun, always. A conjunction alone never begins a month.
- With "Wait for confirmation", announcements by the chosen authority win and other dates are **Predicted**. Without it,
  announcements are ignored and dates are **Calculated**. Dates that the person set win in both.
- For a region the engine looks at the westernmost city in every 2.5° of latitude, because the crescent is easier to see
  further west. A test compares this with one city in twelve of the whole list, on the 26 evenings around the new moons of 2027.
- Beyond 60° north or south the sky at 60° is used.
- A quick look at midnight in the far west skips evenings on which the Moon is still too near the Sun everywhere.
- Global sighting means that a sighting on the evening of a date anywhere begins the month on the next date everywhere,
  although it may already be day in the east by then.
- The Global Hijri Calendar gives all 14 month starts of 1447 and 1448 that were found published by or about Muhammadiyah.
  Its Ramadan 1447 depended on Alaska by a few thousandths of a degree at some places, so a borderline month can differ.

The log only ever adds lines. A correction or withdrawal is a new line that names the old one. Setting a month start and
changing the method, or the place if the method uses it, are added by the app. A record never changes the calendar by itself.

## How crescent visibility is worked out

The engine in `moon/` knows nothing about the calendar or Android's screens, and needs no connection.
All times inside it are UTC.

- **Positions:** the Moon from the main terms of ELP-2000/82 and the Sun from Meeus, *Astronomical Algorithms*.
- **Sunset and moonset** are when the upper edge touches the horizon, with 34′ of refraction. A height
  above sea level lowers the horizon.
- **Moon altitude at sunset** is the centre, seen from the place, with refraction. **Sun altitude** has no refraction.
- **Yallop** (NAO Technical Note 69) uses the arc of vision from the Earth's centre and the crescent's width from the place.
  **Odeh** (*Experimental Astronomy* 18, 2004) uses both from the place, without refraction.
- **Best time** is sunset plus four ninths of the lag, as in both papers.
- Azimuth differences (DAZ) are the Sun's less the Moon's.

What the tests check:

| Against | Checked | Allowed |
|---|---|---|
| JPL's DE421 ephemeris, new and full moons 1901 to 2049 | 3,686 | 60 seconds |
| DE421, evenings 1901 to 2049 in ten places from the Arctic to New Zealand | 90 | 0.02° in altitude and elongation, 8 seconds in sunset and moonset (30 in the Arctic) |
| DE421, moonrises in 10 places | 150 days | 8 seconds (30 in the Arctic) |
| Yallop's Table 4, all its evening rows | 271 | 0.0025 in q |
| Odeh's Table VI, evening rows, up to 3,800 metres high | 46 | 0.05 in V |
| Month starts that version 1.7 predicted, 1441 to 1470 AH | all six choices | none may move |

Five American rows of Yallop's table (165, 193, 244, 245 and 285) print the date a day late, and the test corrects them.
`tools/reference.py` makes the DE421 files. Yallop's table belongs to HM Nautical Almanac Office. It is
only for the test, so never put it in the app or in a public copy of the source.

The map works out thousands of places with the same engine. Zones are worked out square by square along
their edges (half a degree for the world, finer when zoomed in). Only the inside of a zone is filled in,
where the corners and the middle of a block agree. The tests compare 74,160 squares on five evenings with
the engine's answer for that place, and all must match.

Known limits:

- A prediction does not know about cloud, haze, hills or eyesight. The weather, if turned on, is a separate estimate and never changes a prediction.
- Few sightings from far north or south went into either model. The report says so above 60°.
- Before 1900 and after 2050 the Earth's uneven rotation makes times less certain.
- Morning crescents are not worked out.
- Refraction is for average air. Real sunsets can differ by a minute or more.
