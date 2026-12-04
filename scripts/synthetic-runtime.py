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
    # Recovery test is intentionally separate from the annotation candidate.
    # All files are known synthetic fixtures; never issue permanent delete or shell mutations.
    guard()
    require(inventory("images") == sorted(NAMES) and inventory("video") == [], "Unexpected recovery inventory")
    for name, expected in hashes.items():
        require(adb("shell","sha256sum",FOLDER+"/"+name).split()[0] == expected, "Unexpected fixture bytes")
    locate(NAMES[0]); locate(NAMES[1])
    providers = {"com.android.providers.media.module", "com.google.android.providers.media.module",
                 "com.android.providers.media", "com.google.android.providers.media"}
    def system_choice(action, decision):
        nodes = ui()
        relevant = [n for n in nodes if n.get("package") in providers]
        labels = [(n.get("text") or "").strip().lower() for n in relevant]
        # Require a provider-owned confirmation, the actual app label, and the intended verb.
        if not any("goreecloud gallery" in label for label in labels):
            return False
        # Match the actual direction, not the generic word "trash" shared by both dialogs.
        phrases = {"trash": ("move this photo to trash",), "restore": ("move this photo out of trash", "restore this photo")}[action]
        if not any(phrase in label for phrase in phrases for label in labels):
            return False
        # Match only the known synthetic fixture named by the provider dialog.
        if not any(NAMES[0] in (n.get("content-desc") or "") or NAMES[0] == n.get("text") for n in relevant):
            return False
        permitted = {"deny", "cancel"} if decision == "deny" else {"allow", "restore", "move to trash"}
        buttons = [n for n in relevant if n.get("clickable") == "true" and (n.get("text") or "").strip().lower() in permitted]
        if len(buttons) != 1:
            return False
        x,y = point(buttons[0])
        adb("shell","input","tap",str(x),str(y))
        return True
    def consent(action, decision):
        try:
            wait_for(lambda: system_choice(action, decision), "Android " + action + " confirmation", 35)
        except RuntimeError:
            print("Synthetic confirmation diagnostic", [(n.get("package"),n.get("text"),n.get("content-desc"),n.get("resource-id")) for n in ui() if n.get("text") or n.get("content-desc")], flush=True)
            raise
    long_press(NAMES[0])
    tap("Move to trash")
    consent("trash", "deny")
    locate(NAMES[0]); locate(NAMES[1])
    require(inventory("images") == sorted(NAMES), "Cancellation changed inventory")
    require(adb("shell","sha256sum",FOLDER+"/"+NAMES[0]).split()[0] == hashes[NAMES[0]], "Cancellation changed original")
    print("PASS cancelled system trash request", flush=True)
    guard()
    long_press(NAMES[0])
    tap("Move to trash")
    consent("trash", "allow")
    locate(NAMES[1])
    absent(NAMES[0], NAMES[1])
    tap("Library actions")
    tap("Recently deleted")
    locate(NAMES[0])
    absent(NAMES[1], NAMES[0])
    require(len(find(ui(),"Restore")) == 1, "Unexpected recovery rows")
    guard()
    tap("Restore")
    consent("restore", "allow")
    locate("No accessible trashed media.")
    back()
    tap("Photos")
    locate(NAMES[0]); locate(NAMES[1])
    wait_for(lambda: inventory("images") == sorted(NAMES), "restored original inventory", 60)
    require(inventory("video") == [], "Unexpected video inventory")
    for name, expected in hashes.items():
        require(adb("shell","sha256sum",FOLDER+"/"+name).split()[0] == expected, "Restored fixture differs")
    print("PASS actual Android trash/restore and all original hashes; no permanent deletion", flush=True)

if __name__ == "__main__":
    require(len(sys.argv) == 2 and Path(sys.argv[1]).is_file(), "Usage: synthetic-runtime.py APK")
    main(Path(sys.argv[1]).resolve())
