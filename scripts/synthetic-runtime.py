#!/usr/bin/env python3
"""Synthetic-only runtime smoke test. Refuses physical or non-CI devices."""
import hashlib
import os
from pathlib import Path
import re
import struct
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
import zlib

SERIAL = "emulator-5554"
AVD = "gallery_ci_synthetic"
PACKAGE = "com.goreecloud.gallery"
FOLDER = "/sdcard/Pictures/GC-SMOKE"
NAMES = ("GC-SMOKE-A.png", "GC-SMOKE-B.png")

def run(*args, timeout=30):
    return subprocess.run(args, check=True, capture_output=True, text=True, timeout=timeout).stdout

def adb(*args, timeout=30):
    return run("adb", "-s", SERIAL, *args, timeout=timeout)

def require(condition, message):
    if not condition:
        raise RuntimeError(message)

def guard():
    require(os.environ.get("GITHUB_ACTIONS") == "true" and
            os.environ.get("RUNNER_ENVIRONMENT") == "github-hosted",
            "Synthetic smoke requires an ephemeral GitHub-hosted runner")
    attached = [line.split()[0] for line in run("adb", "devices").splitlines()[1:] if line.strip()]
    require(attached == [SERIAL], "Refusing unexpected attached devices")
    require(adb("emu", "avd", "name").splitlines()[0].strip() == AVD, "Unexpected AVD")
    require(adb("shell", "getprop", "ro.kernel.qemu").strip() == "1", "Not an emulator")

def wait_for(predicate, label, seconds=60):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        if predicate():
            return
        time.sleep(1)
    raise RuntimeError("Timed out: " + label)

def inventory(kind):
    raw = adb("shell", "content", "query", "--uri", f"content://media/external/{kind}/media",
              "--projection", "_display_name")
    if "Error" in raw or "Exception" in raw:
        raise RuntimeError("Media provider unavailable")
    if "No result found" in raw:
        return []
    rows = re.findall(r"_display_name=([^\r\n]+)", raw)
    require(len(rows) == len(re.findall(r"^Row:", raw, re.M)), "Unparseable media inventory")
    return sorted(rows)

def png(path, size, rgb):
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xffffffff)
    scan = (b"\0" + bytes(rgb) * size) * size
    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", size,size,8,2,0,0,0))
    data += chunk(b"tEXt", b"Comment\0GC-SYNTHETIC-PRIVATE-METADATA")
    data += chunk(b"IDAT", zlib.compress(scan)) + chunk(b"IEND", b"")
    path.write_bytes(data)
    return hashlib.sha256(data).hexdigest()

def ui():
    adb("shell", "uiautomator", "dump", "/sdcard/gc-smoke-window.xml", timeout=25)
    raw = adb("shell", "cat", "/sdcard/gc-smoke-window.xml")
    return list(ET.fromstring(raw).iter("node"))

def find(nodes, label):
    return [n for n in nodes if n.get("package") == PACKAGE and
            (n.get("text") == label or label in (n.get("content-desc") or "").split(", "))]

def point(n):
    xy = list(map(int, re.findall(r"\d+", n.get("bounds", ""))))
    require(len(xy) == 4 and xy[2] > xy[0] and xy[3] > xy[1], "Invalid UI bounds")
    return ((xy[0]+xy[2])//2, (xy[1]+xy[3])//2)

def locate(label, seconds=40):
    match = []
    def check():
        match[:] = find(ui(), label)
        return bool(match)
    try:
        wait_for(check, label, seconds)
    except RuntimeError:
        # Only after the fresh hosted-only inventory guard has passed. No host/device secrets.
        print("UI diagnostic for", label, flush=True)
        for n in ui():
            if n.get("text") or n.get("content-desc"):
                print("UI", n.get("package"), n.get("text"), n.get("content-desc"), n.get("bounds"), flush=True)
        print("Focus", [line.strip() for line in adb("shell","dumpsys","window").splitlines() if "mCurrentFocus=" in line], flush=True)
        print("Media permissions", [line.strip() for line in adb("shell","dumpsys","package",PACKAGE).splitlines() if "READ_MEDIA_" in line and "granted=" in line], flush=True)
        print("Image inventory", inventory("images"), flush=True)
        raise
    return max(match, key=lambda n: point(n)[1])

def tap(label, seconds=40):
    x,y = point(locate(label, seconds))
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(.7)

def long_press(label):
    x,y = point(locate(label))
    adb("shell", "input", "swipe", str(x), str(y), str(x), str(y), "850")
    time.sleep(.8)

def back():
    adb("shell", "input", "keyevent", "4")
    time.sleep(.7)

def absent(label, anchor):
    locate(anchor)
    require(not find(ui(), label), "Unexpected visible synthetic item: " + label)

def main(apk):
    guard()
    wait_for(lambda: adb("shell", "getprop", "sys.boot_completed").strip() == "1", "boot", 150)
    guard()
    adb("shell", "svc", "wifi", "disable")
    adb("shell", "svc", "data", "disable")
    adb("shell", "wm", "dismiss-keyguard")
    for key in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        adb("shell", "settings", "put", "global", key, "0")
    # A fresh boot may report completion before external_primary is mounted.
    def empty_inventory():
        try:
            images, videos = inventory("images"), inventory("video")
        except (RuntimeError, subprocess.SubprocessError):
            return False
        require(images == [] and videos == [], "Fresh emulator contains unexpected media")
        return True
    wait_for(empty_inventory, "empty mounted media volume", 90)
    require(not adb("shell", "pm", "list", "packages", PACKAGE).strip(), "Gallery already installed")
    adb("shell", "mkdir", "-p", FOLDER)
    hashes = {}
    with tempfile.TemporaryDirectory() as tmp:
        for name, size, color in zip(NAMES, (96,128), ((62,83,158),(91,151,121))):
            path = Path(tmp) / name
            hashes[name] = png(path,size,color)
            adb("push", str(path), FOLDER + "/" + name)
            adb("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
                "-d", "file://" + FOLDER + "/" + name)
    wait_for(lambda: inventory("images") == sorted(NAMES), "two synthetic media rows", 90)
    require(inventory("video") == [], "Unexpected video rows")
    adb("install", "--no-streaming", str(apk), timeout=120)
    # Exercise actual Android consent in the disposable emulator, not shell-grant approximations.
    print("PASS exact synthetic inventory and install", flush=True)
    print("Fixture rows", adb("shell", "content", "query", "--uri", "content://media/external/images/media",
          "--projection", "_display_name:mime_type:is_pending:is_trashed:volume_name"), flush=True)
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    print(adb("shell", "am", "start", "-W", "-n", PACKAGE + "/.MainActivity", timeout=45), flush=True)
    def gallery_focused():
        return any(PACKAGE in line for line in adb("shell","dumpsys","window").splitlines() if "mCurrentFocus=" in line)
    try:
        wait_for(gallery_focused, "Gallery focused", 60)
    except RuntimeError:
        print("Launch focus", [line.strip() for line in adb("shell","dumpsys","window").splitlines() if "mCurrentFocus=" in line], flush=True)
        print("Launch events", adb("shell","logcat","-b","events","-d","-s","am_anr","am_crash").splitlines()[-10:], flush=True)
        # One bounded retry on this disposable emulator only. Never dismiss a crash or permission dialog automatically.
        adb("shell","input","keyevent","KEYCODE_WAKEUP")
        adb("shell","wm","dismiss-keyguard")
        print(adb("shell","am","start","-W","-n",PACKAGE+"/.MainActivity",timeout=45), flush=True)
        wait_for(gallery_focused, "Gallery focused after retry", 60)
    tap("Choose media access")
    def full_access_dialog():
        nodes = ui()
        choices = [n for n in nodes if n.get("package") in ("com.android.permissioncontroller", "com.google.android.permissioncontroller")
                   and (n.get("text") or "").strip().lower() in ("allow all photos and videos", "allow all photos", "allow all", "allow")]
        if not choices:
            return False
        x,y = point(choices[0])
        adb("shell","input","tap",str(x),str(y))
        return True
    try:
        wait_for(full_access_dialog, "Android full synthetic media consent", 35)
    except RuntimeError:
        print("Permission-dialog labels", [(n.get("package"), n.get("text")) for n in ui() if n.get("text")], flush=True)
        raise
    print("Media appops", adb("shell","cmd","appops","get",PACKAGE,"READ_MEDIA_IMAGES"), flush=True)
    print("Video appops", adb("shell","cmd","appops","get",PACKAGE,"READ_MEDIA_VIDEO"), flush=True)
    # Relaunch once after permission UI so the candidate must requery the authorized provider.
    adb("shell","am","force-stop",PACKAGE)
    print(adb("shell","am","start","-W","-n",PACKAGE+"/.MainActivity",timeout=45), flush=True)
    locate(NAMES[0], 60)
    locate(NAMES[1])
    print("PASS synthetic library and app launch", flush=True)
    # Inspect only generated synthetic app-cache output. No recipient is chosen.
    guard()
    long_press(NAMES[0])
    tap("Share original")
    locate("Share media")
    tap("Share private copy")
    wait_for(lambda: any(("ChooserActivity" in line or "ResolverActivity" in line)
                        for line in adb("shell","dumpsys","window").splitlines() if "mCurrentFocus=" in line),
             "Android private-copy chooser", 60)
    names = adb("shell","run-as",PACKAGE,"ls","cache/private-photo-shares").splitlines()
    require(len(names) == 1 and re.fullmatch(r"Photo-[a-f0-9-]{36}\.png",names[0]), "Unexpected private cache filename")
    data = subprocess.run(["adb","-s",SERIAL,"exec-out","run-as",PACKAGE,"cat","cache/private-photo-shares/"+names[0]],
                          check=True,capture_output=True,timeout=30).stdout
    require(8 < len(data) <= 32*1024*1024 and data[:8] == b"\x89PNG\r\n\x1a\n", "Expected bounded PNG")
    offset = 8
    kinds = []
    dimensions = None
    while offset < len(data):
        require(offset+12 <= len(data), "Truncated PNG chunk")
        length = struct.unpack_from(">I",data,offset)[0]
        kind = data[offset+4:offset+8]
        end = offset+12+length
        require(end <= len(data), "Truncated PNG data")
        require(zlib.crc32(data[offset+4:end-4]) & 0xffffffff == struct.unpack_from(">I",data,end-4)[0], "Invalid PNG CRC")
        require(kind in (b"IHDR",b"IDAT",b"IEND",b"sRGB",b"gAMA",b"cHRM",b"sBIT",b"pHYs"), "Unexpected metadata chunk")
        if kind == b"IHDR":
            dimensions = struct.unpack_from(">II",data,offset+8)
        kinds.append(kind)
        offset = end
    require(kinds[0] == b"IHDR" and b"IDAT" in kinds and kinds[-1] == b"IEND", "Incomplete PNG")
    require(dimensions == (96,96), "Unexpected output dimensions")
    require(b"GC-SYNTHETIC-PRIVATE-METADATA" not in data, "Source metadata copied")
    require(adb("shell","sha256sum",FOLDER+"/"+NAMES[0]).split()[0] == hashes[NAMES[0]], "Original changed")
    print("PASS private-copy chooser, generic PNG, independent chunk/CRC inspection and original hash", flush=True)
    back()
    locate(NAMES[0]); locate(NAMES[1])
    tap("Library actions")
    tap("Media type")
    tap("Videos")
    locate("No matching media")
    tap("Library actions")
    tap("Media type")
    tap("All")
    locate(NAMES[0]); locate(NAMES[1])
    tap("Library actions")
    tap("Grid size")
    tap("Large")
    locate(NAMES[0]); locate(NAMES[1])
    tap("Library actions")
    tap("Grid size")
    tap("Standard")
    locate(NAMES[0]); locate(NAMES[1])
    print("PASS compact menu and media/grid choice dialogs", flush=True)
    tap("Select")
    tap("Select all")
    locate("2 selected")
    tap("Compare photos")
    locate("Photo A"); locate("Photo B")
    locate(NAMES[0]); locate(NAMES[1])
    tap("Side by side")
    locate("Stacked")
    tap("Swap photos")
    locate("Photo A"); locate("Photo B")
    locate(NAMES[0]); locate(NAMES[1])
    tap("Stacked")
    locate("Side by side")
    tap("Close comparison")
    locate("2 selected")
    back()
    locate(NAMES[0]); locate(NAMES[1])
    print("PASS two-photo comparison, layout switching, swap and return to selection", flush=True)
    long_press(NAMES[0])
    tap("Add to favorites")
    tap("Favorites")
    locate(NAMES[0])
    absent(NAMES[1], NAMES[0])
    tap("Photos")
    long_press(NAMES[0])
    locate("Remove from favorites")
    tap("Hide in Gallery")
    absent(NAMES[0], NAMES[1])
    print("PASS context menu, favorite, hide", flush=True)
    tap("Settings")
    locate("Extra rounded (default)")
    require(not find(ui(), "Library actions"), "Redundant Settings overflow")
    locate("Grid size")
    locate("Comfortable (default)")
    tap("Hidden media")
    locate(NAMES[0])
    absent(NAMES[1], NAMES[0])
    long_press(NAMES[0])
    tap("Unhide in Gallery")
    locate("No accessible hidden media")
    back()
    locate("Photo corners")
    # Scroll the settings content, not the navigation bar.
    for _ in range(5):
        if find(ui(), "Library storage"):
            break
        size = re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1]
        w,h = map(int,size)
        adb("shell", "input", "swipe", str(w//2), str(h*3//4), str(w//2), str(h//3), "350")
        time.sleep(.5)
    tap("Library storage")
    locate("Known media size")
    locate("2 accessible items · 0 unknown sizes")
    locate(NAMES[0]); locate(NAMES[1])
    print("PASS unhide, preferences, scoped storage count and review", flush=True)
    back()
    tap("Photos")
    tap("Select")
    locate("0 selected")
    tap("Select all")
    locate("2 selected")
    tap("Archive")
    locate("No media available")
    tap("Settings")
    tap("Archive")
    locate(NAMES[0]); locate(NAMES[1])
    tap("Select")
    tap("Select all")
    locate("2 selected")
    tap("Unarchive")
    locate("No archived media")
    back()
    tap("Photos")
    nodes = ui()
    first = min((n for name in NAMES for n in find(nodes, name)), key=lambda n: (point(n)[1],point(n)[0]))
    x,y = point(first)
    adb("shell", "input", "tap", str(x), str(y))
    locate("1 / 2")
    size = re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1]
    w,h = map(int,size)
    adb("shell","input","swipe",str(w*4//5),str(h//2),str(w//5),str(h//2),"450")
    locate("2 / 2")
    adb("shell","input","swipe",str(w//5),str(h//2),str(w*4//5),str(h//2),"450")
    locate("1 / 2")
    tap("Zoom in")
    adb("shell","input","swipe",str(w*4//5),str(h//2),str(w//5),str(h//2),"450")
    time.sleep(.8)
    locate("1 / 2")
    tap("Reset zoom")
    print("PASS explicit batch selection, archive/unarchive, photo swipes and zoom protection", flush=True)
    back()
    tap("Select")
    tap("Select all")
    locate("2 selected")
    tap("Selection actions")
    tap("Add to collection")
    tap("New collection")
    tap("Collection name")
    adb("shell", "input", "text", "GC-SMOKE")
    tap("Create")
    tap("Albums")
    tap("Collections")
    tap("GC-SMOKE")
    locate(NAMES[0]); locate(NAMES[1])
    # Choose a custom cover from one currently accessible member.
    tap("Select")
    tap(NAMES[0])
    locate("1 selected")
    tap("Selection actions")
    tap("Set collection cover")
    back()
    tap("Library actions")
    tap("Delete collection…")
    tap("Delete collection")
    locate("No collections yet")
    back()
    tap("Smart collections")
    tap("Recent")
    locate(NAMES[0]); locate(NAMES[1])
    print("PASS reference-only collection lifecycle and automatic Recent collection", flush=True)
    for name in NAMES:
        actual = adb("shell", "sha256sum", FOLDER + "/" + name).split()[0]
        require(actual == hashes[name], "Synthetic original changed")
    require(inventory("images") == sorted(NAMES) and inventory("video") == [], "Media inventory changed")
    print("PASS original hashes and final inventory; no trash/delete performed", flush=True)
    back()
    back()
    tap("Photos")
    long_press(NAMES[0])
    tap("Manage tags")
    tap("Tag name")
    adb("shell", "input", "text", "GC-SMOKE")
    tap("Add tag")
    adb("shell","am","force-stop",PACKAGE)
    adb("shell","am","start","-W","-n",PACKAGE+"/.MainActivity",timeout=45)
    locate(NAMES[0]); locate(NAMES[1])
    tap("Settings")
    tap("Tags")
    tap("GC-SMOKE")
    locate(NAMES[0])
    absent(NAMES[1], NAMES[0])
    back()
    back()
    tap("Photos")
    print("PASS visible tag browser after restart", flush=True)
    tap("Search")
    tap("Search media")
    adb("shell","input","text","tag:GC-SMOKE")
    adb("shell","input","keyevent","4")
    locate(NAMES[0])
    absent(NAMES[1], NAMES[0])
    tap("Select search results")
    locate("0 selected")
    tap("Select all")
    locate("1 selected")
    tap("Selection actions")
    tap("Manage tags")
    tap("GC-SMOKE")
    tap("Remove tag")
    locate("No matching media")
    tap("Close search")
    locate(NAMES[0]); locate(NAMES[1])
    print("PASS persistent tags, exact tag search, filtered selection and tag removal", flush=True)
    # Controlled media notification test: fresh synthetic file, no explicit refresh or app relaunch.
    guard()
    require(inventory("images") == sorted(NAMES) and inventory("video") == [], "Unexpected inventory before refresh")
    extra = "GC-SMOKE-C.png"
    with tempfile.TemporaryDirectory() as tmp:
        path = Path(tmp) / extra
        hashes[extra] = png(path, 112, (150,95,105))
        adb("push", str(path), FOLDER + "/" + extra)
        adb("shell","am","broadcast","-a","android.intent.action.MEDIA_SCANNER_SCAN_FILE","-d","file://" + FOLDER + "/" + extra)
    wait_for(lambda: inventory("images") == sorted((*NAMES,extra)), "third synthetic media row", 90)
    locate(extra, 90)
    print("PASS foreground media-change refresh without manual refresh", flush=True)
    for name, expected in hashes.items():
        require(adb("shell","sha256sum",FOLDER+"/"+name).split()[0] == expected, "Synthetic file changed")
    require(inventory("images") == sorted((*NAMES,extra)) and inventory("video") == [], "Unexpected final inventory")
    tap("Albums")
    tap("Smart collections")
    tap("New rule")
    tap("Name")
    adb("shell","input","text","GC-SAVED")
    tap("Search rule")
    adb("shell","input","text","GC-SMOKE-A")
    tap("Save rule")
    tap("GC-SAVED")
    locate(NAMES[0])
    absent(NAMES[1], NAMES[0])
    absent(extra, NAMES[0])
    back()
    tap("Rule actions for GC-SAVED")
    tap("Edit rule")
    # Change the rule name while retaining its validated query.
    tap("Name")
    adb("shell","input","keyevent","KEYCODE_MOVE_END")
    adb("shell","input","text","-EDIT")
    tap("Save rule")
    locate("GC-SAVED-EDIT")
    adb("shell","am","force-stop",PACKAGE)
    adb("shell","am","start","-W","-n",PACKAGE+"/.MainActivity",timeout=45)
    locate(NAMES[0])
    tap("Albums")
    tap("Smart collections")
    tap("GC-SAVED-EDIT")
    locate(NAMES[0])
    absent(NAMES[1], NAMES[0])
    back()
    tap("Rule actions for GC-SAVED-EDIT")
    tap("Delete rule")
    tap("Delete rule")
    locate("New rule")
    absent("GC-SAVED-EDIT", "New rule")
    for name, expected in hashes.items():
        require(adb("shell","sha256sum",FOLDER+"/"+name).split()[0] == expected, "Synthetic file changed")
    require(inventory("images") == sorted((*NAMES,extra)) and inventory("video") == [], "Unexpected final inventory")
    print("PASS saved rule create/edit/restart/delete and original integrity", flush=True)
    # Recovery test is intentionally separate from the annotation candidate.
    # All files are known synthetic fixtures; never issue permanent delete or shell mutations.
    guard()
    require(inventory("images") == sorted((*NAMES,extra)) and inventory("video") == [], "Unexpected recovery inventory")
    for name, expected in hashes.items():
        require(adb("shell","sha256sum",FOLDER+"/"+name).split()[0] == expected, "Unexpected fixture bytes")
    back()
    tap("Photos")
    locate(NAMES[0]); locate(NAMES[1]); locate(extra)
    providers = {"com.android.providers.media.module", "com.google.android.providers.media.module",
                 "com.android.providers.media", "com.google.android.providers.media"}
    def system_choice(action, click=False):
        nodes = ui()
        relevant = [n for n in nodes if n.get("package") in providers]
        labels = [(n.get("text") or "").strip().lower() for n in relevant]
        # Require a provider-owned confirmation, the actual app label, and the intended verb.
        if not any("goreecloud gallery" in label for label in labels):
            return False
        if not any(action in label for label in labels):
            return False
        permitted = {"trash": {"move to trash", "allow"}, "restore": {"restore", "allow"}}[action]
        buttons = [n for n in relevant if n.get("clickable") == "true" and (n.get("text") or "").strip().lower() in permitted]
        if len(buttons) != 1:
            return False
        if click:
            x,y = point(buttons[0])
            adb("shell","input","tap",str(x),str(y))
        return True
    def consent(action, click=False):
        try:
            wait_for(lambda: system_choice(action, click), "Android " + action + " confirmation", 35)
        except RuntimeError:
            print("Synthetic confirmation diagnostic", [(n.get("package"),n.get("text")) for n in ui() if n.get("text")], flush=True)
            raise
    long_press(NAMES[0])
    tap("Move to trash")
    consent("trash")
    back()
    locate(NAMES[0]); locate(NAMES[1]); locate(extra)
    require(inventory("images") == sorted((*NAMES,extra)), "Cancellation changed inventory")
    require(adb("shell","sha256sum",FOLDER+"/"+NAMES[0]).split()[0] == hashes[NAMES[0]], "Cancellation changed original")
    print("PASS cancelled system trash request", flush=True)
    guard()
    long_press(NAMES[0])
    tap("Move to trash")
    consent("trash", click=True)
    locate(NAMES[1]); locate(extra)
    absent(NAMES[0], NAMES[1])
    tap("Library actions")
    tap("Recently deleted")
    locate(NAMES[0])
    absent(NAMES[1], NAMES[0])
    absent(extra, NAMES[0])
    require(len(find(ui(),"Restore")) == 1, "Unexpected recovery rows")
    guard()
    tap("Restore")
    consent("restore", click=True)
    locate("No accessible trashed media.")
    back()
    tap("Photos")
    locate(NAMES[0]); locate(NAMES[1]); locate(extra)
    wait_for(lambda: inventory("images") == sorted((*NAMES,extra)), "restored original inventory", 60)
    require(inventory("video") == [], "Unexpected video inventory")
    for name, expected in hashes.items():
        require(adb("shell","sha256sum",FOLDER+"/"+name).split()[0] == expected, "Restored fixture differs")
    print("PASS actual Android trash/restore and all original hashes; no permanent deletion", flush=True)

if __name__ == "__main__":
    require(len(sys.argv) == 2 and Path(sys.argv[1]).is_file(), "Usage: synthetic-runtime.py APK")
    main(Path(sys.argv[1]).resolve())
