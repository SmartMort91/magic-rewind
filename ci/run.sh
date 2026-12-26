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
dbl() { adb shell "input tap $1 $2 & sleep 0.15; input tap $1 $2; wait"; }
prefs ''; dbl 940 2200; sleep 2
adb shell screenrecord --time-limit 6 /sdcard/w.mp4 & sleep 2; dbl 500 1000; wait; sleep 1
adb pull /sdcard/w.mp4 shots/wake.mp4
shot after
adb logcat -d | grep -A30 "FATAL EXCEPTION" > shots/crash.log || true
