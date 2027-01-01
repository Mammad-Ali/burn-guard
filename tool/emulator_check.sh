#!/bin/bash
# installs the apk on an emulator, walks through the app and measures the bars
set -u
ID=com.mammadali.burnguard
mkdir -p shots

"$ANDROID_HOME/emulator/emulator" -avd check -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect > shots/emulator.log 2>&1 &
ADB="$ANDROID_HOME/platform-tools/adb"
"$ADB" wait-for-device
until [ "$("$ADB" shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 2; done
"$ADB" root; sleep 3; "$ADB" wait-for-device
sh() { "$ADB" shell "$@"; }
shot() { sleep "${2:-2}"; "$ADB" exec-out screencap -p > "shots/$1.png"; echo "shot $1"; }
strips() { sh dumpsys window windows | grep -c 'Window{.*Burn Guard .* strip}:'; }

sh settings put global hidden_api_policy 1
sh settings put system screen_off_timeout 1800000
sh cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.threebutton
sh locksettings set-disabled true
sh input keyevent 82
"$ADB" install -r BurnGuard.apk

sh am start -W -n $ID/.MainActivity
shot 01-setup 6
sh am start -a android.settings.SETTINGS
shot 02-settings-plain 5

sh settings put secure enabled_accessibility_services $ID/$ID.GuardService
sh settings put secure accessibility_enabled 1
shot 03-settings-dimmed 4
echo "three buttons: $(strips) strips"

sh input tap 540 2350
shot 04-nav-awake 0.8
sh am start -n $ID/.MainActivity
shot 05-home-on 5
sh input swipe 540 1900 540 500 400
shot 06-home-scrolled 2

sh cmd statusbar expand-notifications
shot 07-shade-open 2
echo "shade open: $(strips) strips"
sh cmd statusbar collapse
shot 08-shade-closed 3
echo "shade closed: $(strips) strips"

sh am start -n $ID/.TestActivity
shot 09-test-grey 2
echo "colour test: $(strips) strips"
for c in red green blue white; do sh input tap 540 1200; shot "10-test-$c" 1.5; done
sh input tap 540 1200
sleep 2
sh dumpsys activity activities | grep -m1 topResumedActivity

sh cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural
sh am start -a android.settings.SETTINGS
shot 11-gestures 6
echo "gestures: $(strips) strips"

sh cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.threebutton
sh settings put system accelerometer_rotation 0
sh settings put system user_rotation 1
shot 12-landscape 6
echo "landscape: $(strips) strips"
sh dumpsys window windows | grep -A14 'Burn Guard .* strip}:' | grep -E 'Window #|mAttrs|Frames|frame=' > shots/strips.txt

"$ADB" logcat -d -b crash > shots/crash.txt
"$ADB" logcat -d | grep -iE "burnguard|AndroidRuntime" > shots/log.txt
"$ADB" emu kill
if grep -q "$ID" shots/crash.txt; then cat shots/crash.txt; exit 1; fi
echo "no crashes"
