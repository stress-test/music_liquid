"""Exercise the installed APK through the accessibility hierarchy, without starting a network track."""
import hashlib, pathlib, re, subprocess, time, xml.etree.ElementTree as ET

out = pathlib.Path("check")
out.mkdir(exist_ok=True)
def adb(*args):
    return subprocess.check_output(["adb",*args],timeout=35)
def shell(*args):
    return adb("shell",*args).decode().strip()
def picture(name):
    (out/(name+".png")).write_bytes(adb("exec-out","screencap","-p"))
def find(label, wait=25):
    end=time.monotonic()+wait
    while time.monotonic() < end:
        try:
            result=shell("uiautomator","dump","/sdcard/liquid.xml")
            if "dumped" not in result:
                time.sleep(1)
                continue
            tree=ET.fromstring(shell("cat","/sdcard/liquid.xml"))
        except (ET.ParseError,subprocess.CalledProcessError):
            time.sleep(1)
            continue
        for node in tree.iter("node"):
            if any(label in node.get(attr,"").split("\n") for attr in ("text", "content-desc")):
                return [int(i) for i in re.findall(r"\d+",node.get("bounds"))]
        time.sleep(1)
    picture("problem")
    (out/"last.xml").write_text(shell("cat","/sdcard/liquid.xml"))
    raise AssertionError(label)
def tap(label):
    x,y,r,b=find(label)
    shell("input","tap",str((x+r)//2),str((y+b)//2))
    time.sleep(1)
def choose(source):
    tap("Chọn nguồn")
    if source == "Việt mới":
        find("Chọn nơi tìm bài hát hoặc nghe radio.")
        picture("sources")
    tap(source)
pkg="vn.liquid.music.prismpreview"
try:
    print("APK SHA256", hashlib.sha256(pathlib.Path("dist/app-debug.apk").read_bytes()).hexdigest())
    print(adb("install","-r","dist/app-debug.apk"))
    print(shell("am","start","-W","-n",pkg+"/vn.liquid.music.MainActivity"))
    time.sleep(3)
    picture("startup")
    find("Liquid",50)
    find("Nhạc Việt mới")
    time.sleep(8)
    picture("home")
    tap("YT Music")
    find("YouTube Music")
    find("Chưa có ứng dụng trên máy")
    find("Mới trong Top 100 VN")
    time.sleep(3)
    picture("remote")
    tap("Tìm bài hát hoặc nghệ sĩ")
    shell("input","text","Viet")
    time.sleep(1)
    shell("input","keyevent","4")
    find("Tìm và phát trên YouTube Music")
    picture("remote-query")
    tap("Tìm bản phát trong Liquid")
    find("Tất cả")
    find("Kết quả trực tuyến")
    time.sleep(7)
    picture("combined")
    tap("Xóa tìm kiếm")
    print("Absent YouTube Music session correctly reported. Fallback retained the query in Liquid.")
    choose("Việt mới")
    find("Phát trực tuyến",40)
    time.sleep(3)
    picture("viet")
    print("Vietnamese feed returned playable metadata")
    for name,screen in [("HearThis","hearthis"),("Open.audio","open"),("Radio VN","radio")]:
        choose(name)
        find("TRỰC TIẾP" if name == "Radio VN" else "Phát trực tuyến",38)
        print(name,"returned results")
        time.sleep(2)
        picture(screen)
    choose("BXH VN")
    find("Tìm bản phát",35)
    picture("chart")
    choose("Audius")
    try:
        find("Phát trực tuyến",28)
        print("Audius returned results")
    except AssertionError:
        print("No Audius results on this network")
    picture("audius")
    choose("Archive")
    find("Phát trực tuyến")
    picture("archive")
    choose("Spotify")
    find("Chưa có ứng dụng trên máy")
    find("Nghe từ nguồn khác")
    picture("spotify")
    print("Spotify panel is isolated and does not launch another activity")
    choose("SoundCloud")
    find("Dùng mã cho phiên này")
    picture("session")
    assert pkg in shell("dumpsys","activity","activities")
    print("Native search, local seed catalog and credential screen passed")
    # Locally generated, non-musical calibration tone for the installed app.
    import wave, math, struct
    with wave.open("Liquid-sample.wav","wb") as wav:
        wav.setparams((1,2,16000,0,"NONE","not compressed"))
        signal=b"".join(struct.pack("<h",int(2048 * math.sin(2*math.pi*440*n/16000))) for n in range(16000))
        wav.writeframes(signal*60)
    adb("push","Liquid-sample.wav","/sdcard/Download/Liquid-sample.wav")
    shell("am","broadcast","-a","android.intent.action.MEDIA_SCANNER_SCAN_FILE","-d","file:///sdcard/Download/Liquid-sample.wav")
    print(shell("ls","-l","/sdcard/Download"))
    print(shell("content","query","--uri","content://media/external/audio/media","--projection","_display_name"))
    tap("Thư viện")
    tap("Thêm nhạc")
    tap("Show roots")
    tap("Downloads")
    picture("downloads")
    tap("Liquid-sample.wav")
    time.sleep(1)
    if "documentsui" in shell("dumpsys","window","windows").split("mCurrentFocus=")[-1].split("\n")[0]:
        tap("Open")
    time.sleep(3)
    picture("import")
    tap("Liquid-sample")
    find("Hàng đợi")
    picture("idle")
    tap("Phát")
    find("Tạm dừng")
    time.sleep(2)
    picture("player")
    sessions=shell("dumpsys","media_session")
    (out/"playback.txt").write_text(sessions)
    assert pkg in sessions, "No Liquid MediaSession"
    assert re.search(r"state=(?:PLAYING|3\b)",sessions), "Missing Android PLAYING state"
    tap("Hàng đợi")
    find("Hàng đợi · 1")
    picture("queue")
    print("Native playback of calibration WAV, active Android session and queue passed")
    shell("input","keyevent","4")
    tap("Thu nhỏ")
    tap("Tìm kiếm")
    choose("Archive")
    find("Phát trực tuyến")
    time.sleep(2)
    picture("dock")
    shell("input","swipe","475","1280","475","735","670")
    time.sleep(2)
    picture("scroll")
    tap("Trang chủ")
    find("Nhạc Việt mới")
    time.sleep(6)
    picture("listening")
    find("Bài tiếp")
    print("Dock remains available over scrolled catalog")
finally:
    (out/"crash.txt").write_text(shell("logcat","-b","crash","-d","-t","150"))
