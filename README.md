# Burn Guard

I created this app to solve a global problem: screen burn-in on OLED phones.

Millions of Android phones have OLED screens, and the parts that never move, like the status and navigation bars, slowly leave permanent marks on them. Burn Guard slows that down.

What it does now:

- dims the status and navigation bars while they are on screen, and gets out of the way in full-screen video, when you pull down the notification shade, or when you press a navigation button
- a burn-in test with five full-screen colours

It can't repair marks you already have. Nothing can, those pixels are worn out. It only keeps them from getting worse.

Planned: a moving pixel mask, dimming of bright things that stay still, and a profile per app.

## Install

Android 12 or newer. Install the APK, open the app and turn on Burn Guard in Accessibility settings. If the switch is blocked, open App info, tap ⋮, choose "Allow restricted settings" and try again.

The app needs that permission to draw over the bars and to know when they are visible. It has no internet permission.

## Build

    ./gradlew assembleRelease

Needs JDK 21 and the Android SDK. `tool/make_icon.py` draws the icon, `tool/emulator_check.sh` is the emulator run from CI.
