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

# settings of the app, written before it starts for the first time
rules() {
    dir=/data/data/$ID/shared_prefs
    on mkdir -p $dir
    { echo "<map><boolean name=\"ready\" value=\"true\" />"; cat; echo "</map>"; } > guard.xml
    "$ADB" push guard.xml $dir/guard.xml > /dev/null
    on "chown -R \$(stat -c %u:%g /data/data/$ID) $dir && restorecon -R $dir"
}
veils() { on dumpsys window windows | grep -c 'Window{.*Burn Guard veil}:'; }
veil() {
    for _ in $(seq 20); do
        n=$(veils)
        [ "$n" = "$2" ] && { echo "ok: $1, $n veil"; return; }
        sleep 0.5
    done
    echo "FAIL: $1, wanted $2 veil, got $n"
    failed=1
}
tab() { on input tap "$1" 2160; sleep 2; }

case $PART in
bars)
    on am start -W -a android.settings.SETTINGS; sleep 3; shot 01-plain
    guard_on
    expect "three buttons" 2; veil "pixel mask" 1; sleep 1; shot 02-light
    on input tap 540 2350
    for i in 1 2 3; do sleep 0.4; shot "03-nav-awake-$i"; done
    sleep 5; shot 03-nav-asleep
    on cmd statusbar expand-notifications
    expect "shade open" 0; shot 04-shade-open
    on cmd statusbar collapse
    expect "shade closed" 2
    ;;
layouts)
    echo '<string name="others">Strong,true,true,true,true</string>' | rules
    guard_on
    navbar gestural
    on am start -W -a android.settings.SETTINGS
    expect "gestures" 2; sleep 1; shot 01-gestures-strong
    navbar threebutton
    on settings put system accelerometer_rotation 0
    on settings put system user_rotation 1
    sleep 3
    expect "landscape" 2; sleep 1; shot 02-landscape-strong
    ;;
test)
    on am start -W -n $ID/.MainActivity; sleep 4; shot 01-setup
    guard_on
    expect "home screen" 2; sleep 2; shot 02-guard
    on input swipe 300 800 760 800 1600 & sleep 1.2; shot 03-turning; wait $!
    on input swipe 300 800 1000 800 250; sleep 0.3; shot 04-spinning
    sleep 2; on input swipe 540 1800 540 500 300; sleep 1.5; shot 05-guard-scrolled
    tab 870; shot 06-test
    on am start -W -n $ID/.TestActivity
    expect "colour test" 0; veil "colour test" 0; shot 07-grey
    for c in red green blue white; do on input tap 540 1200; sleep 1; shot "08-$c"; done
    on input tap 540 1200; sleep 1
    expect "back in the app" 2
    sleep 25; tab 200; sleep 1; shot 09-light-saved
    ;;
apps)
    { echo '<string name="app:com.android.settings">Off,true,true,true,true</string>'
      echo '<string name="app:com.android.messaging">Strong,true,false,true,false</string>'; } | rules
    guard_on
    on am start -W -a android.settings.SETTINGS
    expect "app set to off" 0; veil "app set to off" 0; shot 01-off
    on input keyevent HOME
    expect "other app" 2; veil "other app" 1
    on am start -W -n $ID/.MainActivity; sleep 4
    tab 540; sleep 2; shot 02-apps
    on input tap 540 1000; sleep 2; shot 03-app
    on input tap 880 520; sleep 1.5; shot 04-app-strong
    on input swipe 540 1800 540 500 300; sleep 1.5; shot 05-app-scrolled
    on input keyevent BACK; sleep 2; shot 06-apps-after
    on cat /data/data/$ID/shared_prefs/guard.xml
    ;;
still)
    { echo '<string name="others">Strong,true,false,true,true</string>'
      echo '<long name="still_after" value="12000" />'; } | rules
    guard_on
    on am start -W -a android.settings.SETTINGS
    expect "bars" 2; shot 01-before; veil "nothing still yet" 0
    sleep 22; veil "bright page found" 1; shot 02-dimmed
    sleep 7; shot 03-dimmed-later
    on input swipe 540 1700 540 900 250; sleep 0.9; shot 04-scrolled
    sleep 1.5; shot 05-scrolled-later
    # the same with the pixel mask on
    sleep 20; shot 06-dimmed-again
    ;;
esac

on dumpsys window windows | grep -A25 'Burn Guard .* strip}:' | grep -E 'Window #|mAttrs|rame' > shots/strips.txt
"$ADB" logcat -d -b crash > shots/crash.txt
"$ADB" logcat -d | grep -iE "burnguard|AndroidRuntime" > shots/log.txt
"$ADB" emu kill
if grep -q "$ID" shots/crash.txt; then cat shots/crash.txt; failed=1; fi
echo "finished after ${SECONDS}s"
exit $failed
