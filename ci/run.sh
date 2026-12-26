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
burst() { for i in 1 2 3 4; do adb shell input keyevent 24; done; sleep 10.3; shot $1-a; sleep 1.7; shot $1-b; sleep 5; shot $1-c; }
prefs '<int name="look" value="1" /><int name="style" value="2" />'; shot 1-solid; burst 2-solid-shatter
prefs '<int name="look" value="1" /><int name="style" value="5" /><int name="font" value="3" /><int name="color" value="-14238" />'; burst 3-solid-glitch
prefs '<int name="look" value="2" /><int name="style" value="1" /><int name="color" value="-11689985" /><int name="size" value="170" /><boolean name="future" value="true" />'; burst 4-glow-future
prefs ''; hold; adb shell input swipe 500 500 640 640 900; sleep 1; shot 5-dragged; tap Done; shot 6-dragged-lock
# the real file picker
prefs ''
python3 -c "
import zlib,struct
w,h=600,1300
raw=b''.join(b'\0'+bytes((200,y//6,x//3))*1 if False else b'\0'+b''.join(bytes((200,y//6,x//3)) for x in range(w)) for y in range(h))
c=lambda t,d:struct.pack('>I',len(d))+t+d+struct.pack('>I',zlib.crc32(t+d))
open('/tmp/mywall.png','wb').write(b'\x89PNG\r\n\x1a\n'+c(b'IHDR',struct.pack('>2I5B',w,h,8,2,0,0,0))+c(b'IDAT',zlib.compress(raw))+c(b'IEND',b''))
"
adb push /tmp/mywall.png /sdcard/Download/mywall.png >/dev/null
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/mywall.png >/dev/null
hold; tap Screen; tap "Choose image"; sleep 3; shot 7-picker
tap mywall.png; sleep 3; shot 8-picked
adb logcat -d | grep -A30 "FATAL EXCEPTION" > shots/crash.log || true
