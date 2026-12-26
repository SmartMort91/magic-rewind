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
for f in 0 1 2 3 4 5 6 7 8 9 10; do prefs "<int name=\"face\" value=\"$f\" />"; shot face-$f; done
prefs ''; hold; shot set-1
adb shell input swipe 540 2000 540 1400 500; sleep 1; shot set-2
burst() { for i in 1 2 3 4; do adb shell input keyevent 24; done; sleep 10.3; shot $1-a; sleep 1.7; shot $1-b; sleep 5; shot $1-c; }
prefs '<int name="face" value="3" /><int name="style" value="1" />'; burst anim-sliced-morph
prefs '<int name="face" value="5" /><int name="style" value="2" />'; burst anim-glass-shatter
prefs '<int name="face" value="8" />'; burst anim-roman
prefs '<int name="face" value="2" /><int name="style" value="6" /><int name="font" value="5" />'; burst anim-duo-vortex
adb logcat -d | grep -A30 "FATAL EXCEPTION" > shots/crash.log || true
