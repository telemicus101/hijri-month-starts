# Ahilla (أهلة)

Ahilla is a free Hijri calendar for Android, Windows and Mac, without adverts or trackers. It shows both dates on every day, the
Sunni festivals and fasting days, and where in the world the new crescent Moon can be seen. It works in English, Arabic and Urdu.

On an iPhone or iPad, use the web app at **[ahilla.netlify.app](https://ahilla.netlify.app)**. It works on every other device too.

| | |
|---|---|
| **[Open the web app](https://ahilla.netlify.app)** | For iPhone, iPad, Android, Windows, Linux and Mac |
| **[Download for Android](https://github.com/telemicus101/hijri-month-starts/raw/main/Ahilla-2.12.apk)** | `Ahilla-2.12.apk`, version 2.12, for Android 11 and newer |
| **[Download for Windows](https://github.com/telemicus101/hijri-month-starts/raw/main/Ahilla-1.5-Windows.exe)** | `Ahilla-1.5-Windows.exe`, 98 MB, for Windows 10 and 11 |
| **[Download for Mac](https://github.com/telemicus101/hijri-month-starts/raw/main/Ahilla-1.5-Mac.dmg)** | `Ahilla-1.5-Mac.dmg`, 92 MB, for Macs with an Apple chip (M1 or later) |
| **[Download for older Macs](https://github.com/telemicus101/hijri-month-starts/raw/main/Ahilla-1.5-Mac-Intel.dmg)** | `Ahilla-1.5-Mac-Intel.dmg`, 102 MB, for Macs with an Intel processor |
| **[Watch how to install it](https://x.com/ahillacrescents/status/2137210493290901976)** | A video for Android, iPhone, other phones, MacBook and Windows, 2:19, in English |
| **[Read how to use it](How-to-use-Ahilla.pdf)** | `How-to-use-Ahilla.pdf`, 14 pages with pictures |
| **[كيف تستعمل أهلة](How-to-use-Ahilla-Arabic.pdf)** | The same guide in Arabic, 15 pages |
| **[أهلة کیسے استعمال کریں](How-to-use-Ahilla-Urdu.pdf)** | The same guide in Urdu, 16 pages |
| **[See the source code](app-source)** | `app-source/`, with its own README |

## Watch how to install it

[<img src="Install-Ahilla.jpg" width="240" alt="Play the video: how to install Ahilla on Android, iPhone, MacBook and Windows">](https://x.com/ahillacrescents/status/2137210493290901976)

The picture opens the video on X. You can also
[download the video](https://github.com/telemicus101/hijri-month-starts/raw/main/Install-Ahilla.mp4) (19 MB).

## Install the Android app

[Watch the video](#watch-how-to-install-it), or follow these steps.

Download the app on your phone and tap the file. If Android asks, allow your browser or files app to install apps.
To update, install the new file over the old one. Uninstalling first would delete your settings and sightings log.

A phone in Arabic or Urdu shows Ahilla in that language. To change it, open More, then Settings, then Language.

## Install on Windows

[Watch the video](#watch-how-to-install-it), or follow these steps.

1. Download the Windows file.
2. If Edge warns you, click the three dots beside the file, then Keep, then Keep anyway. You may need to click the small arrow, or
   Show more, first.
3. Open the file. If Windows shows a blue message, choose More info, then Run anyway.
4. Ahilla installs and opens by itself. Later you find it on the desktop and in the Start menu.

To remove it, open Settings, Apps, Installed apps.

## Install on a Mac

[Watch the video](#watch-how-to-install-it), or follow these steps.

You need macOS 13 or newer. To see which Mac you have, open the Apple menu and choose About This Mac.

1. Download the file for your Mac and open it.
2. Drag Ahilla onto Applications.
3. Open Ahilla from Applications. The first time, your Mac blocks it. Choose Done, not Move to Bin.
4. Open System Settings, then Privacy & Security. Scroll down to the message about Ahilla, choose Open Anyway, and confirm with an
   administrator's password. The button stays for about an hour after you try to open Ahilla.

### If Ahilla only bounces in the Dock

macOS can keep holding back a copy that it blocked once. A restart and a new copy can help:

1. Drag Ahilla from Applications to the Bin, then restart your Mac.
2. Open Terminal, paste the line for your Mac and press Return. It downloads Ahilla from this page and opens the file.

   Apple chip (M1 or later):

   ```
   curl -fL -o ~/Downloads/Ahilla-Mac.dmg https://github.com/telemicus101/hijri-month-starts/raw/main/Ahilla-1.5-Mac.dmg && open ~/Downloads/Ahilla-Mac.dmg
   ```

   Intel processor:

   ```
   curl -fL -o ~/Downloads/Ahilla-Mac.dmg https://github.com/telemicus101/hijri-month-starts/raw/main/Ahilla-1.5-Mac-Intel.dmg && open ~/Downloads/Ahilla-Mac.dmg
   ```

3. Drag Ahilla onto Applications and open it from there.

macOS doesn't block a file downloaded this way, because it lacks the mark that browsers add. So use such a line only for an app you trust.

To remove it, drag Ahilla from Applications to the Bin.

## About the Windows and Mac apps

- Both systems warn at the first start because the apps are not signed with a paid Microsoft or Apple certificate. Download them only
  from this page.
- They work without internet. When you are online, they look for newly confirmed dates by themselves. To look at once, open More, then
  When months begin, and choose Get the latest dates.
- Version 1.5 can remind you the evening before Ramadan, the Eids, fasting days and more. Reminders are off until you turn them on:
  open More, then Reminders. Allow notifications if your computer asks, then choose Show an example now. If nothing pops up, check that
  Focus (Mac) or Do not disturb (Windows) is off.
- While reminders are on, Ahilla opens by itself when you log in, without a window, and keeps running when you close its window. If you
  quit it, reminders stop until you open it or log in again.
- To update, quit Ahilla first (on a Mac, press Command and Q in its window), then install the newer version over the old one. Your
  settings and sightings log stay, also if you remove the app.
- They can't look up your location. Choose your city by name or on the map instead.

## Put the web app on your screen

First open [ahilla.netlify.app](https://ahilla.netlify.app). Menu names can differ a little on your device.

- **iPhone and iPad, in Safari:** tap the menu button beside the address, then Share. If the Share button is already on the bar, tap
  that. Choose Add to Home Screen, keep Open as Web App on, and tap Add.
- **Android, in Chrome:** tap the three dots, then Install and create shortcut, then Install. Older versions say Add to Home screen.
- **Windows and Linux, in Chrome or Edge:** click the install button in the address bar, then Install. For a desktop shortcut on
  Windows, find Ahilla in the Start menu and drag it onto the desktop.
- **Mac, in Safari:** in the File menu, choose Add to Dock, then click Add.

After you have opened it once, it works without internet. It has no reminders and no stored reports of past sightings; the Android
app has both. The guides above have these steps in English, Arabic and Urdu.

## The dates file

`month-starts.json` lists the confirmed first days of Hijri months, with a source for each. Installed copies of Ahilla download it
from this address, so don't move or rename it:

    https://raw.githubusercontent.com/telemicus101/hijri-month-starts/main/month-starts.json
