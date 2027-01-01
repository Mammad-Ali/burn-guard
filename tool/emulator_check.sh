#!/bin/bash
# boots an emulator, installs the apk and checks one part of the app
# usage: emulator_check.sh bars|test|layouts
set -u
PART=$1
ID=com.mammadali.burnguard
mkdir -p shots

"$ANDROID_HOME/emulator/emulator" -avd check -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect > shots/emulator.log 2>&1 &
EMULATOR=$!
ADB="$ANDROID_HOME/platform-tools/adb"

# stop right away if the emulator quits or never boots
for i in $(seq 180); do
    [ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break
    if ! kill -0 $EMULATOR 2>/dev/null || [ "$i" = 180 ]; then
        echo "emulator did not start"; tail -20 shots/emulator.log; exit 1
    fi
    sleep 1
done
echo "booted after ${SECONDS}s"
"$ADB" root; sleep 2; "$ADB" wait-for-device

failed=0
on() { "$ADB" shell "$@"; }
shot() { "$ADB" exec-out screencap -p > "shots/$1.png"; echo "shot $1"; }
strips() { on dumpsys window windows | grep -c 'Window{.*Burn Guard .* strip}:'; }
navbar() { on cmd overlay enable-exclusive --category "com.android.internal.systemui.navbar.$1"; }

# waits up to 10 s for the number of strips we want
expect() {
    for _ in $(seq 20); do
        n=$(strips)
        [ "$n" = "$2" ] && { echo "ok: $1, $n strips"; return; }
        sleep 0.5
    done
    echo "FAIL: $1, wanted $2 strips, got $n"
    failed=1
}

on settings put system screen_off_timeout 1800000
on settings put global hide_error_dialogs 1
on settings put secure immersive_mode_confirmations confirmed
on locksettings set-disabled true
on input keyevent 82
navbar threebutton
"$ADB" install -r BurnGuard.apk

# android refuses the service for a few seconds after an install, so try again
guard_on() {
    # the same as "Allow restricted settings" on a real phone
    on cmd appops set $ID ACCESS_RESTRICTED_SETTINGS allow
    for try in 1 2 3 4 5 6; do
        on settings delete secure enabled_accessibility_services > /dev/null
        on settings put secure enabled_accessibility_services $ID/$ID.GuardService
        on settings put secure accessibility_enabled 1
        sleep 3
        if on dumpsys accessibility | grep -q 'Service\[label=Burn Guard'; then
            echo "ok: service on, try $try"
            return
        fi
    done
    echo "FAIL: service did not start"
    failed=1
}

case $PART in
bars)
    on am start -W -n $ID/.MainActivity; sleep 3; shot 01-setup
    on am start -W -a android.settings.SETTINGS; sleep 3; shot 02-plain
    guard_on
    expect "three buttons" 2; sleep 1; shot 03-dimmed
    on input tap 540 2350
    for i in 1 2 3 4; do sleep 0.4; shot "04-nav-awake-$i"; done
    sleep 5; shot 04-nav-asleep
    on cmd statusbar expand-notifications
    expect "shade open" 0; shot 05-shade-open
    on cmd statusbar collapse
    expect "shade closed" 2
    ;;
test)
    guard_on
    on am start -W -n $ID/.MainActivity
    expect "home screen" 2; sleep 2; shot 01-home
    on input swipe 540 1900 540 500 300; sleep 1; shot 02-home-scrolled
    on am start -W -n $ID/.TestActivity
    expect "colour test" 0; shot 03-grey
    for c in red green blue white; do on input tap 540 1200; sleep 1; shot "04-$c"; done
    on input tap 540 1200; sleep 1
    on dumpsys activity activities | grep -m1 topResumedActivity
    expect "back on the home screen" 2
    ;;
layouts)
    guard_on
    navbar gestural
    on am start -W -a android.settings.SETTINGS
    expect "gestures" 2; sleep 1; shot 01-gestures
    navbar threebutton
    on settings put system accelerometer_rotation 0
    on settings put system user_rotation 1
    sleep 3
    expect "landscape" 2; sleep 1; shot 02-landscape
    ;;
esac

on dumpsys window windows | grep -A25 'Burn Guard .* strip}:' | grep -E 'Window #|mAttrs|rame' > shots/strips.txt
"$ADB" logcat -d -b crash > shots/crash.txt
"$ADB" logcat -d | grep -iE "burnguard|AndroidRuntime" > shots/log.txt
"$ADB" emu kill
if grep -q "$ID" shots/crash.txt; then cat shots/crash.txt; failed=1; fi
echo "finished after ${SECONDS}s"
exit $failed
