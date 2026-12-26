P=com.rewind.lock
adb shell wm size 1080x2340
adb shell wm density 450
adb shell settings put secure immersive_mode_confirmations confirmed
adb install app/build/outputs/apk/debug/app-debug.apk
adb shell cmd notification allow_dnd $P
start() { adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity; sleep 4; }
shot() { sleep 1; adb exec-out screencap -p > shots/$1.png; }
tap() {   # tap the on-screen text given
  adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null
  xy=$(python3 -c "
import re,sys,html
for t,a,b,c,d in re.findall(r'text=\"([^\"]*)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',open('/tmp/u.xml').read()):
    if html.unescape(t)==sys.argv[1]: print((int(a)+int(c))//2,(int(b)+int(d))//2); break
" "$1"); echo "tap $1 $xy"; adb shell input tap $xy; sleep 1; }
hold() { adb shell input swipe 100 2250 100 2250 3600; sleep 2; }
prefs() {   # write settings directly
  adb shell am force-stop $P
  printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>%s</map>\n' "$1" > /tmp/trick.xml
  adb push /tmp/trick.xml /data/local/tmp/trick.xml >/dev/null
  adb shell run-as $P mkdir -p shared_prefs
  adb shell run-as $P cp /data/local/tmp/trick.xml shared_prefs/trick.xml
  start
}
dbl() { adb shell "input tap $1 $2 & sleep 0.15; input tap $1 $2; wait"; sleep 1; }
press() { for i in 1 2 3; do adb shell input keyevent 24; done; }
tapremote() { curl -s -m 5 -X POST -o /dev/null -w "tap %{http_code}\n" http://127.0.0.1:8080/tap >> shots/remote.txt; }
prefs ''; shot 1-start
dbl 940 2200; shot 2-black
press; sleep 13; shot 3-still-black
dbl 500 1000; shot 4-woken
sleep 15; shot 5-rewound
prefs '<boolean name="cue" value="true" />'; adb forward tcp:8080 tcp:8080; sleep 1
curl -s -m 5 -i http://127.0.0.1:8080/ > shots/remote.txt
tapremote; press; sleep 13; shot 6-cue-waiting
tapremote; sleep 6; shot 7-cue-done
dbl 940 2200; press; tapremote; sleep 3; dbl 500 1000; sleep 12; shot 8-woken-waits
tapremote; sleep 6; shot 9-after-tap
hold; adb shell input tap 900 1010; sleep 1; shot 10-trick-tab
tapremote; sleep 1; shot 11-test-toast
adb shell input swipe 540 1900 540 1300 500; sleep 1; shot 12-trick-scrolled
adb logcat -d | grep -A30 "FATAL EXCEPTION" > shots/crash.log || true
