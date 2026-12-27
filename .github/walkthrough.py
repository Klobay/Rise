import glob, os, re, subprocess, sys, time

PKG = "com.merqace.rise"
failures = []
count = 0
os.makedirs("shots", exist_ok=True)


def sh(*args, **kw):
    return subprocess.run(args, capture_output=True, text=True, **kw)


def adb(command):
    return sh("adb", "shell", command).stdout


def shot(name):
    global count
    count += 1
    data = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout
    open(f"shots/{count:02d}-{name}.png", "wb").write(data)


def find(text):
    for _ in range(4):
        adb("uiautomator dump /sdcard/ui.xml")
        tree = adb("cat /sdcard/ui.xml")
        for node in re.findall(r"<node [^>]*>", tree):
            if f'text="{text}' in node or f'content-desc="{text}' in node:
                a, b, c, d = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
                return (a + c) // 2, (b + d) // 2
        time.sleep(1)
    return None


def tap(text, wait=1.2):
    at = find(text)
    if at is None:
        failures.append(f"missing: {text}")
        print("missing", text)
        shot("missing")
        return False
    adb(f"input tap {at[0]} {at[1]}")
    time.sleep(wait)
    return True


def film(name, action, seconds=4):
    p = subprocess.Popen(["adb", "shell", f"screenrecord --time-limit {seconds} --bit-rate 12000000 /sdcard/{name}.mp4"])
    time.sleep(1)
    action()
    p.wait()
    time.sleep(.5)
    sh("adb", "pull", f"/sdcard/{name}.mp4", f"shots/{name}.mp4")


def check(name, ok):
    print("ok  " if ok else "FAIL", name)
    if not ok:
        failures.append(name)


def ringing():
    return "USAGE_ALARM" in "".join(l for l in adb("dumpsys audio").splitlines(True) if "state:started" in l)


subprocess.run("keytool -genkeypair -keystore t.p12 -storetype PKCS12 -storepass android -alias t -keyalg RSA -validity 30 -dname CN=t", shell=True, check=True)
signer = sorted(glob.glob(os.environ["ANDROID_HOME"] + "/build-tools/*/apksigner"))[-1]
subprocess.run([signer, "sign", "--ks", "t.p12", "--ks-pass", "pass:android", "--out", "rise.apk", "app-release-unsigned.apk"], check=True)
sh("adb", "root")
time.sleep(4)
print(sh("adb", "install", "-g", "rise.apk"))
adb("settings put global auto_time 0")
adb("settings put global hide_error_dialogs 1")
adb("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
time.sleep(20)
subprocess.run("ffmpeg -loglevel error -y -f lavfi -i sine=frequency=520:duration=4 -q:a 5 'My song.mp3' || (sudo apt-get install -y ffmpeg >/dev/null && ffmpeg -loglevel error -y -f lavfi -i sine=frequency=520:duration=4 'My song.mp3')", shell=True)
sh("adb", "push", "My song.mp3", "/sdcard/Download/My song.mp3")
adb("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d 'file:///sdcard/Download/My%20song.mp3'")
adb("logcat -c")

adb(f"am start -W -n {PKG}/.MainActivity")
time.sleep(3)
shot("empty")
film("add", lambda: tap("Add alarm"))
shot("new")
adb("input swipe 300 640 300 500 260")
time.sleep(1.5)
shot("dragged")
adb("input swipe 300 500 300 640 260")
time.sleep(1.5)
tap("Sunday"); tap("Monday"); tap("Tuesday"); tap("Wednesday"); tap("Thursday")
tap("Sound")
shot("sounds")
tap("Harp", 1)
check("preview plays", ringing())
shot("playing")
adb("input tap 900 240")
time.sleep(1.5)
check("preview stops", not ringing())
shot("chosen")
at = find("Save")
film("save", lambda: tap("Save"))
shot("home")
tap("Add alarm"); adb("input swipe 300 640 300 300 260"); time.sleep(1.5); tap("Save", 2)
shot("two")
tap("Alarm alarm", 2)
shot("toggled")
tap("Alarm alarm", 2)
film("open", lambda: tap("Alarm, "), 5)
shot("editing")
film("preview", lambda: (tap("Preview", 2), adb("input swipe 540 2070 540 1450 300"), time.sleep(5)), 9)
time.sleep(1)
shot("after-preview")
tap("Cancel", 1.5)
shot("cancelled")

film("settings", lambda: tap("Settings"))
shot("settings")
tap("18:30")
tap("Check for updates", 5)
shot("updates")
tap("Sound for new alarms", 1.5)
adb("input swipe 540 1900 540 900 300"); time.sleep(1)
tap("Add your own sound", 3)
shot("picker")
if not find("My song"):
    tap("Show roots", 2)
    tap("Downloads", 3)
    shot("downloads")
if find("My song"):
    tap("My song", 3)
    shot("custom")
    check("custom sound plays", ringing())
    check("custom sound listed", "My song" in adb("run-as x; cat /data/user_de/0/com.merqace.rise/shared_prefs/rise.xml"))
else:
    failures.append("file picker did not list the song")
adb("input keyevent 4"); time.sleep(1.5)
adb("input keyevent 4"); time.sleep(1.5)
shot("home24")
prefs = adb("cat /data/user_de/0/com.merqace.rise/shared_prefs/rise.xml")
print(prefs)
open("shots/state.txt", "w").write(prefs + "\n" + adb(f"dumpsys alarm | grep -A8 '{PKG}' | head -60"))


def clock_to(h, m, s, day=28):
    print(adb(f"date 12{day:02d}{h:02d}{m:02d}2026.{s:02d}"))


import html, json
state = json.loads(html.unescape(re.search(r'name="state">(.*?)</string>', prefs, re.S).group(1)))
H = state["alarms"][0]["hour"]
clock_to(H - 1, 59, 48)
adb("input keyevent 26")
time.sleep(22)
check("rings while locked", ringing())
shot("ringing")
print(adb("dumpsys activity activities | grep -i resumed"))
adb("input tap 540 1746")
time.sleep(1.5)
shot("snoozing")
time.sleep(3)
check("snooze silences", not ringing())
clock_to(H, 9, 50)
time.sleep(22)
check("rings again after snooze", ringing())
shot("ringing-again")
film("stop", lambda: (adb("input swipe 540 2070 540 1450 300"), time.sleep(4)), 6)
check("stop silences", not ringing())
shot("stopped")

adb("input keyevent 224"); adb("wm dismiss-keyguard"); time.sleep(1)
adb(f"am start -W -n {PKG}/.MainActivity"); time.sleep(2)
shot("next-day")
sh("adb", "reboot"); sh("adb", "wait-for-device")
for _ in range(60):
    if adb("getprop sys.boot_completed").strip() == "1":
        break
    time.sleep(2)
found = False
for _ in range(18):
    time.sleep(6)
    found = PKG in adb(f"dumpsys alarm | grep {PKG}.RING")
    if found:
        break
check("alarms survive reboot", found)
open("shots/reboot.txt", "w").write(adb("date; pidof " + PKG + "; dumpsys alarm | grep -B2 -A6 " + PKG + " | head -40; dumpsys package " + PKG + " | grep -iE 'stopped|receiver|BOOT' | head; logcat -d | grep -i -E 'merqace|boot_completed' | tail -40"))

sh("adb", "root"); time.sleep(4)
sh("adb", "uninstall", PKG)
subprocess.run([signer, "sign", "--ks", "t.p12", "--ks-pass", "pass:android", "--out", "old.apk", "app-old.apk"], check=True)
sh("adb", "install", "-g", "old.apk")
adb("input keyevent 224"); adb("wm dismiss-keyguard")
adb(f"am start -W -n {PKG}/.MainActivity"); time.sleep(3)
tap("Settings", 2)
tap("Check for updates", 6)
shot("update-check")
if find("Version 1"):
    tap("Update", 8)
    shot("update-loaded")
    tap("Install", 4)
    shot("update-install")
    resumed = adb("dumpsys activity activities | grep -i resumed")
    print(resumed)
    check("installer opens", "installer" in resumed.lower() or "Settings" in resumed)
else:
    failures.append("no update found")
sh("adb", "uninstall", PKG)
subprocess.run(["curl", "-sfL", "-o", "released.apk", "https://github.com/Klobay/Rise/releases/latest/download/Rise.apk"], check=True)
print(sh("adb", "install", "-g", "released.apk"))
adb(f"am start -W -n {PKG}/.MainActivity"); time.sleep(3)
shot("released")
check("released apk runs", bool(adb(f"pidof {PKG}").strip()))

log = sh("adb", "logcat", "-d", "-s", "AndroidRuntime:E").stdout
open("shots/log.txt", "w").write(log)
check("no crash", "FATAL" not in log)
open("shots/result.txt", "w").write("\n".join(failures) or "all good")
print("failures:", failures)
subprocess.run("which mogrify >/dev/null || sudo apt-get install -y imagemagick >/dev/null; mogrify -format jpg -resize 540x -quality 88 shots/*.png && rm shots/*.png", shell=True)
sys.exit(1 if failures else 0)
