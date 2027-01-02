# Burn Guard

I created this app to solve a global problem: screen burn-in on OLED phones.

Millions of Android phones have OLED screens, and the parts that never move, like the status and navigation bars, slowly leave permanent marks on them. Burn Guard slows that down.

![Burn Guard screens](docs/screens.png)

![Wallpapers, clocks and areas](docs/new-in-1.1.png)

## What it does

- **Bars**: a soft shadow over the status and navigation bars. It gets out of the way in full-screen video, when you pull down the notification shade and when you press a navigation button
- **Pixel mask**: a few pixels rest at a time, and the pattern moves every minute so they all take turns. It can work only where nothing moves, only in areas you choose, or everywhere
- **Still areas**: finds icons, bars and resting pages that don't move and dims only those, in their own shape. You can choose areas yourself, how dark they get and how long to wait
- **Rules for every app**: off, light or strong, and each kind of protection on its own
- **Light saved**: an estimate of how much less light your screen gave off, per day and per app
- **Burn-in test**: five full-screen colours to find marks
- **Five live wallpapers, five screen savers and a widget**, all on black
- **An always-on clock** in five styles, in another place every minute. It needs more battery than the one built into your phone
- Updates inside the app and an optional weekly summary

It can't repair marks you already have. Nothing can, those pixels are worn out. It only slows them down.

## Install

Android 12 or newer. Get `BurnGuard.apk` from the releases page and open it.

- Google Play Protect may block it, because it does that with apps from outside the store that use the Accessibility permission
- If the switch in Accessibility settings is blocked, open App info, tap ⋮ and choose "Allow restricted settings"

## Privacy

Burn Guard needs the Accessibility permission to draw over the bars, to see which app is open and to look for things that don't move. To do that it looks at the screen every 10 seconds or so. Each look stays on the phone and is deleted right away. It remembers only where the fixed icons of each app are, and you can make it forget.

The internet is used only to ask GitHub for a newer version, and you can turn the daily check off. No account, no ads, no tracking.

## Good to know

Your own screenshots show the covers too, because Android has no way to leave them out. Turn Burn Guard off for a moment if you need a clean one.

## Build

    ./gradlew assembleRelease

Needs JDK 21 and the Android SDK. `tool/make_icon.py` draws the icon, `tool/emulator_check.sh` is the emulator run from CI.

Made by Ali Mammadli.
