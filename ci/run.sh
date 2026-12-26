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
start; shot 1-lock
hold; shot 2-clock-tab
tap Serif; tap Solid; shot 3-serif-solid
tap Screen; shot 4-screen-tab
tap Trick; shot 5-trick-tab
tap Shatter; tap Done; shot 6-after-done
for i in 1 2 3; do adb shell input keyevent 24; done; shot 7-ahead
sleep 9.3; shot 8-rewinding
sleep 4; shot 9-back
# custom wallpaper and icon, placed the way the picker would save them
python3 - <<'PY'
import zlib,struct
def png(n,w,h,f):
    raw=b''.join(b'\0'+b''.join(bytes(f(x,y)) for x in range(w)) for y in range(h))
    c=lambda t,d:struct.pack('>I',len(d))+t+d+struct.pack('>I',zlib.crc32(t+d))
    open(n,'wb').write(b'\x89PNG\r\n\x1a\n'+c(b'IHDR',struct.pack('>2I5B',w,h,8,2,0,0,0))+c(b'IDAT',zlib.compress(raw))+c(b'IEND',b''))
png('/tmp/wallpaper.png',600,900,lambda x,y:(x//3,y//6,120))
png('/tmp/icon_left.png',300,200,lambda x,y:(230,120,40) if (x//50+y//50)%2 else (30,30,30))
PY
for f in wallpaper.png icon_left.png; do
  adb push /tmp/$f /data/local/tmp/$f >/dev/null; adb shell run-as $P cp /data/local/tmp/$f files/$f
done
start; shot 10-custom
for s in 0 1 2 3 4; do
  hold; tap Clock; tap Original; tap Outline; tap Trick
  names=(Morph Shatter Glitch Vortex Roll); tap ${names[$s]}; tap "▶  Play a 5-minute rewind"; sleep 1.2; adb exec-out screencap -p > shots/11-anim-${names[$s]}.png; sleep 8
  tap Done
done
hold; tap Clock; tap Script; tap Glow; shot 12-script-glow
tap Done; shot 13-glow-lock
adb logcat -d | grep -A30 "FATAL EXCEPTION" > shots/crash.log || true
