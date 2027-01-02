#!/bin/bash
# boots an emulator, installs the apk and checks one part of the app
# usage: emulator_check.sh bars|layouts|test|apps|still|guide|more|extras|mask|icons|settings|gallery|editor|savers|always|update
set -u
PART=$1
ID=com.mammadali.burnguard
mkdir -p shots
# the same galleries with the drawing done inside the emulated phone
GPU=swiftshader_indirect
[ "$PART" = gallery-guest ] && { GPU=guest; PART=gallery; }

"$ANDROID_HOME/emulator/emulator" -avd check -no-window -no-audio -no-boot-anim -no-snapshot -gpu $GPU > shots/emulator.log 2>&1 &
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
# without /dev/null adb would eat the input of the script
on() { "$ADB" shell "$@" < /dev/null; }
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
[ -f stage-debug.apk ] && "$ADB" install -r stage-debug.apk
stage() { on am start -W -S -n com.mammadali.stage/.StageActivity --es show "$1" > /dev/null; }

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

# writes the app's settings. a tap on the widget makes the app create the files first,
# then only their text is replaced
rules() {
    "$ADB" push guard.xml /data/local/tmp/$1.xml > /dev/null
    # a new file needs the same owner and label as the one the app made
    on "cd /data/data/$ID/shared_prefs && { [ -e $1.xml ] || { cp guard.xml $1.xml; chown \$(stat -c %u:%g guard.xml) $1.xml; chmod 660 $1.xml; chcon \$(ls -Z guard.xml | cut -d' ' -f1) $1.xml; }; } && cat /data/local/tmp/$1.xml > $1.xml"
}
settle() {
    on am broadcast -n $ID/.GuardWidget -a $ID.TOGGLE > /dev/null; sleep 2
    on "kill \$(pidof $ID)"; sleep 1
    { echo "<map><boolean name=\"ready\" value=\"true\" /><boolean name=\"seen_guide\" value=\"true\" />"; cat; echo "</map>"; } > guard.xml
    rules guard
    on cat /data/data/$ID/shared_prefs/guard.xml | tr -d '\n'; echo
}
# finds a button by its text and taps it
tap_text() {
    for _ in $(seq 15); do
        on uiautomator dump /data/local/tmp/ui.xml > /dev/null 2>&1
        "$ADB" pull /data/local/tmp/ui.xml ui.xml > /dev/null 2>&1
        at=$(python3 -c '
import re, sys
for node in re.findall(r"<node [^>]*>", open("ui.xml", encoding="utf8").read()):
    if re.search("text=\"" + sys.argv[1] + "\"", node, re.I):
        l, t, r, b = map(int, re.findall(r"\d+", re.search("bounds=\"([^\"]*)", node)[1]))
        print((l + r) // 2, (t + b) // 2)
        break
' "$1" 2>/dev/null)
        [ -n "$at" ] && { on input tap $at; echo "tapped $1 at $at"; return; }
        sleep 1
    done
    echo "FAIL: no $1 on the screen"; failed=1
}
version() { on dumpsys package $ID | grep -m1 versionName | tr -d ' \r'; }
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
    settle < /dev/null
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
    echo '<string name="others">Strong,true,true,true,true</string>' | settle
    guard_on
    navbar gestural
    on am start -W -a android.settings.SETTINGS
    expect "gestures" 2; sleep 4; shot 01-gestures-strong
    navbar threebutton
    on settings put system accelerometer_rotation 0
    on settings put system user_rotation 1
    sleep 3
    expect "landscape" 2; sleep 1; shot 02-landscape-strong
    ;;
test)
    settle < /dev/null
    on am start -W -n $ID/.MainActivity; sleep 5; shot 01-setup
    guard_on
    expect "home screen" 2; sleep 2; shot 02-guard
    on input swipe 300 800 760 800 1600 & sleep 1.2; shot 03-turning; wait $!
    on input swipe 300 800 1000 800 250; sleep 0.3; shot 04-spinning
    sleep 2; on input swipe 540 1800 540 500 300; sleep 1.5; shot 05-guard-scrolled
    tab 660; shot 06-test
    on am start -W -n $ID/.TestActivity
    expect "colour test" 0; veil "colour test" 0; shot 07-grey
    for c in red green blue white; do on input tap 540 1200; sleep 1; shot "08-$c"; done
    on input tap 540 1200; sleep 1
    expect "back in the app" 2
    sleep 25; tab 170; sleep 1; shot 09-light-saved
    ;;
apps)
    { echo '<string name="app:com.android.settings">Off,true,true,true,true</string>'
      echo '<string name="app:com.android.messaging">Strong,true,false,true,false</string>'; } | settle
    guard_on
    on am start -W -a android.settings.SETTINGS
    expect "app set to off" 0; veil "app set to off" 0; shot 01-off
    on input keyevent HOME
    expect "other app" 2; veil "other app" 1
    on am start -W -n $ID/.MainActivity; sleep 4
    tab 420; sleep 2; shot 02-apps
    on input tap 540 1000; sleep 2; shot 03-app
    on input tap 880 520; sleep 1.5; shot 04-app-strong
    on input swipe 540 1800 540 500 300; sleep 1.5; shot 05-app-scrolled
    on input keyevent BACK; sleep 2; shot 06-apps-after
    on cat /data/data/$ID/shared_prefs/guard.xml
    ;;
still)
    echo '<string name="others">2|Strong|true|false|true|true|Smart||Auto||12||true</string>' | settle
    on setprop log.tag.BurnGuard DEBUG
    shot 00-home; on dumpsys window | grep -iE 'statusBars.*frame=' | head -2
    guard_on
    on am start -W -a android.settings.SETTINGS
    expect "bars" 2; shot 01-before; veil "nothing still yet" 0
    sleep 26; veil "bright page found" 1; shot 02-dimmed
    sleep 7; shot 03-dimmed-later
    on input swipe 540 1700 540 900 250; sleep 0.9; shot 04-scrolled
    sleep 2; shot 05-scrolled-later
    # somebody keeps using it
    for i in 1 2 3; do on input swipe 540 1500 540 1130 200; sleep 2.5; on input swipe 540 1500 540 1210 200; sleep 2.5; on input swipe 540 900 540 1390 200; sleep 2.5; done
    shot 06-in-use
    sleep 24; shot 07-dimmed-again
    "$ADB" logcat -d -s BurnGuard:D | tail -60 > shots/events.txt
    ;;
mask)
    # nothing but the mask, so only its points are in the picture
    echo '<string name="others">2|Strong|false|true|false|true|Smart||Auto||120||true</string>' | settle
    guard_on
    stage video; shot 01-start
    sleep 16; shot 02-smart; sleep 11; shot 03-smart-later
    stage shorts; sleep 17; shot 04-shorts
    echo '<string name="others">2|Strong|false|true|false|true|Area|0.1,0.5,0.6,0.7,0;0.3,0.2,0.9,0.3,0|Auto||120||true</string>' | settle
    guard_on
    stage video; sleep 6; shot 05-areas
    ;;
icons)
    echo '<string name="others">2|Strong|false|false|true|true|Smart||Auto||12||true</string>' | settle
    guard_on
    stage shorts; shot 01-start
    sleep 40; shot 02-icons; sleep 7; shot 03-icons-later
    # the next visits know the places already
    for i in 1 2; do on input keyevent HOME; sleep 2; stage shorts; sleep 36; done
    on input keyevent HOME; sleep 2
    on cat /data/data/$ID/shared_prefs/places.xml | tr -d '\n' | cut -c1-400; echo
    stage video; sleep 30; shot 04-page-under-video
    echo '<string name="others">2|Light|false|false|true|true|Smart||Zones|0.2,0.45,0.8,0.65,0|120|0.6|true</string>' | settle
    guard_on
    stage video; sleep 6; shot 05-areas
    ;;
settings)
    settle < /dev/null
    guard_on
    on am start -W -n $ID/.MainActivity; sleep 4
    on input swipe 540 1800 540 300 400; sleep 2; shot 01-guard
    tab 420; on input tap 540 620; sleep 2; shot 02-others
    on input swipe 540 1700 540 700 500; sleep 2; shot 03-others-down
    on input swipe 540 1700 540 700 500; sleep 2; shot 04-others-end
    ;;
gallery)
    settle < /dev/null
    on settings put global hide_error_dialogs 0
    on am start -W -n $ID/.MainActivity; sleep 4
    tab 910; shot 01-more
    on input tap 540 465; sleep 3; shot 02-wallpapers
    on input swipe 540 1700 540 500 500; sleep 2; shot 03-wallpapers-down
    on input keyevent BACK; sleep 1.5; on input tap 540 706; sleep 3; shot 04-savers
    on input swipe 540 1700 540 500 500; sleep 2; shot 05-savers-down
    on input keyevent BACK; sleep 1.5; on input tap 540 947; sleep 3; shot 06-always
    on input swipe 540 1700 540 500 500; sleep 2; shot 07-always-down
    ;;
editor)
    settle < /dev/null
    guard_on
    on am start -W -n $ID/.MainActivity; sleep 4
    on input swipe 540 1800 540 300 400; sleep 2
    tab 420; on input tap 540 620; sleep 2
    on input tap 537 1077; sleep 1.5; shot 01-my-areas
    on input tap 540 1330; sleep 3; shot 02-start
    on input tap 430 1200; sleep 2; shot 03-editor
    on input swipe 810 1056 950 1300 600; sleep 1; shot 04-bigger
    on input tap 330 2140; sleep 1.5; shot 05-second
    on input swipe 540 1100 540 1900 700; sleep 1; shot 06-moved-down
    # the buttons are at the bottom or at the top, away from the chosen area
    saved() { on cat /data/data/$ID/shared_prefs/guard.xml | grep -qE 'Area\|[0-9]'; }
    on input tap 721 2140; sleep 3; saved || { on input tap 721 262; sleep 3; }
    sleep 4; shot 07-done
    on cat /data/data/$ID/shared_prefs/guard.xml | grep -oE 'Area\|[0-9.,;]+' && echo "ok: areas saved" || { echo "FAIL: areas not saved"; failed=1; }
    ;;
savers)
    for s in Wander Hands Digits Planets Dots; do
        echo "<string name=\"saver\">$s</string>" | settle > /dev/null
        on am start -W -n $ID/.NightClockActivity > /dev/null; sleep 3; shot "saver-$s"
    done
    for s in Thin Hands Tower Ring Moon; do
        echo "<string name=\"always\">$s</string>" | settle > /dev/null
        on am start -W -n $ID/.AlwaysActivity > /dev/null; sleep 2; shot "always-$s"
    done
    ;;
always)
    echo '<boolean name="always_on" value="true" /><string name="always_when">Always</string><string name="always">Ring</string>' | settle
    guard_on
    awake() { on dumpsys power | grep -m1 -oE 'mWakefulness=[A-Za-z]+'; }
    top() { on dumpsys activity activities | grep -m1 topResumedActivity | grep -oE '[a-z.]+/[A-Za-z.]+'; }
    on input keyevent HOME; sleep 2
    on input keyevent SLEEP; sleep 5
    echo "after sleep: $(awake) $(top)"; shot 01-always
    [[ "$(top)" == *AlwaysActivity* ]] && echo "ok: the clock is on" || { echo "FAIL: no always-on clock"; failed=1; }
    sleep 62; shot 02-next-minute
    on input keyevent POWER; sleep 5
    echo "after the power button: $(awake)"
    [ "$(awake)" = mWakefulness=Asleep ] && echo "ok: stays dark" || { echo "FAIL: should be dark"; failed=1; }
    on input keyevent POWER; sleep 2; echo "power again: $(awake) $(top)"; shot 03-awake
    [[ "$(top)" == *AlwaysActivity* ]] && { echo "FAIL: clock in the way"; failed=1; }
    sleep 3; on input keyevent SLEEP; sleep 5; echo "sleep again: $(awake) $(top)"
    opens() {
        [[ "$(top)" == *AlwaysActivity* ]] || { echo "FAIL: $1, the clock was not on before"; failed=1; return; }
        on "$2"; sleep 2; echo "$1: $(awake) $(top)"
        [[ "$(top)" == *AlwaysActivity* ]] && { echo "FAIL: $1 does not open"; failed=1; } || echo "ok: $1 opens"
    }
    opens "double tap" "input tap 540 1200 & sleep 0.15; input tap 540 1200; wait"; shot 04-after-tap
    # with the clock still there, this press turns the screen off, the next one on
    [[ "$(top)" == *AlwaysActivity* ]] && { on input keyevent POWER; sleep 4; on input keyevent POWER; }
    sleep 4; on input keyevent SLEEP; sleep 5
    opens "swipe up" "input swipe 540 1800 540 700 120"; shot 05-after-swipe
    ;;
update)
    settle < /dev/null
    # uiautomator needs a screen that stands still
    on settings put global animator_duration_scale 0
    on cmd appops set $ID REQUEST_INSTALL_PACKAGES allow
    before=$(version); echo "before: $before"
    on am start -W -n $ID/.MainActivity; sleep 8; shot 01-card
    tap_text Update; sleep 1; shot 02-loading
    sleep 8; shot 03-android-asks
    tap_text Update
    for _ in $(seq 30); do [ "$(version)" != "$before" ] && break; sleep 1; done
    echo "after: $(version)"
    [ "$(version)" = "$before" ] && { echo "FAIL: still the old version"; failed=1; } || echo "ok: updated"
    sleep 3; on am start -W -n $ID/.MainActivity; sleep 5; shot 04-after
    ;;
guide)
    on am start -W -n $ID/.MainActivity; sleep 5; shot 01-first
    on input swipe 900 900 200 900 250; sleep 2; shot 02-page
    for i in 3 4; do on input tap 540 2025; sleep 2; shot "0$i-page"; done
    guard_on; sleep 3; shot 05-ready
    on input tap 540 2025; sleep 3; shot 06-after
    ;;
more)
    settle < /dev/null
    guard_on
    on am start -W -n $ID/.MainActivity; sleep 5
    tab 910; shot 01-more
    on input swipe 540 1800 540 300 400; sleep 2; shot 02-more-down
    on input swipe 540 1800 540 300 400; sleep 2; shot 03-more-end
    on input tap 540 1830; sleep 2; shot 04-about
    on input swipe 540 1800 540 300 400; sleep 2; shot 05-about-down
    ;;
extras)
    echo '<boolean name="weekly_summary" value="true" />' | settle
    on pm grant $ID android.permission.POST_NOTIFICATIONS
    # a sunday evening with a week of numbers
    on settings put global auto_time 0
    on "date 010318102027.00" > /dev/null
    echo '<map><string name="2027-01-03">com.android.settings=3000.0:600.0;com.android.messaging=500.0:200.0</string></map>' > guard.xml
    rules light
    guard_on
    for _ in $(seq 40); do
        on dumpsys notification --noredact | grep -q "pkg=$ID" && break; sleep 1
    done
    on dumpsys notification --noredact | grep -E "android.(title|text)=.*(less light|hardest)" | head -2
    on cmd statusbar expand-notifications; sleep 2; shot 01-summary
    on cmd statusbar collapse
    on am start -W -n $ID/.NightClockActivity; sleep 2; shot 02-clock
    expect "night clock" 0
    sleep 15; shot 03-clock-later
    on input tap 540 1200; sleep 1
    on settings put secure screensaver_enabled 1
    on settings put secure screensaver_components $ID/.NightClockDream
    on cmd dreams start-dreaming; sleep 8; shot 04-screen-saver
    on dumpsys dreams | grep -iE "mCurrentDream|name=" | head -2
    on input keyevent HOME; sleep 1
    on am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER \
        --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $ID/.StarWallpaper; sleep 9; shot 05-wallpaper
    on dumpsys activity activities | grep -m1 topResumedActivity
    on dumpsys wallpaper | grep -m3 -iE 'StarWallpaper|mWallpaperComponent'
    on input keyevent HOME
    on am start -W -n $ID/.MainActivity; sleep 5; tab 910
    on input swipe 540 1800 540 900 400; sleep 2; shot 06-widget-card
    ;;
esac

on dumpsys window windows | grep -A25 'Burn Guard .* strip}:' | grep -E 'Window #|mAttrs|rame' > shots/strips.txt
"$ADB" logcat -d -b crash > shots/crash.txt
"$ADB" logcat -d | grep -iE "burnguard|AndroidRuntime" > shots/log.txt
"$ADB" emu kill
if grep -q "$ID" shots/crash.txt; then cat shots/crash.txt; failed=1; fi
echo "finished after ${SECONDS}s"
exit $failed
