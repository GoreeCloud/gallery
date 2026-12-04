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
    # Actual permission controller and picker: never use shell grants to simulate selected access.
    controllers = {"com.android.permissioncontroller", "com.google.android.permissioncontroller"}
    pickers = controllers | {"com.android.providers.media.module", "com.google.android.providers.media.module",
                              "com.android.providers.media", "com.google.android.providers.media"}
    def platform_tap(packages, labels, seconds=35):
        def attempt():
            nodes = [n for n in ui() if n.get("package") in packages and n.get("clickable") == "true"
                     and (n.get("text") or "").strip().lower() in labels]
            if len(nodes) != 1:
                return False
            x,y = point(nodes[0])
            adb("shell","input","tap",str(x),str(y))
            return True
        try:
            wait_for(attempt, "platform control " + str(sorted(labels)), seconds)
        except RuntimeError:
            print("Platform diagnostic", [(n.get("package"),n.get("text"),n.get("content-desc"),n.get("resource-id")) for n in ui() if n.get("text") or n.get("content-desc")], flush=True)
            raise
    # Observed API36 permission-controller label and resource id in run 47424925738.
    def limited_consent():
        nodes = [n for n in ui() if n.get("package") in controllers and
                 n.get("resource-id","").endswith(":id/permission_allow_selected_button") and
                 n.get("clickable") == "true" and (n.get("text") or "").strip().lower() in
                 {"allow limited access","select photos and videos","select photos","select photos and videos to share","select photos and videos to allow"}]
        if len(nodes) != 1:
            return False
        x,y = point(nodes[0])
        adb("shell","input","tap",str(x),str(y))
        return True
    try:
        wait_for(limited_consent, "explicit limited-access permission button", 35)
    except RuntimeError:
        print("Limited permission diagnostic", [(n.get("package"),n.get("text"),n.get("resource-id"),n.get("clickable")) for n in ui() if n.get("text")], flush=True)
        raise
    guard()
    require(inventory("images") == sorted(NAMES) and inventory("video") == [], "Unexpected picker inventory")
    def select_one_fixture():
        nodes = ui()
        # The picker may use date-based accessibility labels rather than filenames.
        # Match only provider-owned, clickable photo cells, never generic buttons.
        candidates = []
        for n in nodes:
            if n.get("package") not in pickers or n.get("clickable") != "true":
                continue
            desc = (n.get("content-desc") or "").lower()
            rid = (n.get("resource-id") or "").split("/")[-1]
            if any(name.lower() in desc for name in NAMES) or desc.startswith(("photo taken on", "photo taken at", "photo, ")) or rid in {"photo_grid_item","photo_picker_item","media_item"}:
                candidates.append(n)
        positions = sorted(set(point(n) for n in candidates))
        if len(positions) != len(NAMES):
            return False
        # Both inventory entries are synthetic; select exactly one, and identify which via Gallery afterwards.
        x,y = positions[0]
        adb("shell","input","tap",str(x),str(y))
        return True
    try:
        wait_for(select_one_fixture, "exact two synthetic picker cells", 40)
    except RuntimeError:
        print("Picker diagnostic", [(n.get("package"),n.get("text"),n.get("content-desc"),n.get("resource-id"),n.get("clickable")) for n in ui() if n.get("text") or n.get("content-desc") or n.get("resource-id")], flush=True)
        raise
    platform_tap(pickers, {"allow (1)","allow 1 photo","allow 1 photo and video","add (1)","done (1)","allow","done"})
    def grant(name):
        lines = [line.strip() for line in adb("shell","dumpsys","package",PACKAGE).splitlines()
                 if line.strip().startswith("android.permission."+name+": granted=")]
        require(len(lines)==1, "Unexpected permission receipt "+name)
        return "granted=true" in lines[0]
    wait_for(lambda: grant("READ_MEDIA_VISUAL_USER_SELECTED"), "selected-media grant", 35)
    require(not grant("READ_MEDIA_IMAGES") and not grant("READ_MEDIA_VIDEO"), "Refusing broad media access")
    adb("shell","am","force-stop",PACKAGE)
    adb("shell","am","start","-W","-n",PACKAGE+"/.MainActivity",timeout=45)
    chosen = []
    def one_visible():
        nodes=ui()
        chosen[:] = [name for name in NAMES if find(nodes,name)]
        require(len(chosen) <= 1, "Unselected fixture leaked")
        return len(chosen)==1
    wait_for(one_visible, "one authorized fixture after restart", 60)
    allowed=chosen[0]
    denied=next(name for name in NAMES if name != allowed)
    absent(denied,allowed)
    tap("Search")
    tap("Search media")
    adb("shell","input","text",denied)
    adb("shell","input","keyevent","4")
    locate("No matching media")
    # The denied filename is intentionally present in the search input, not a result.
    tap("Close search")
    locate(allowed)
    absent(denied,allowed)
    tap("Select")
    tap("Select all")
    locate("1 selected")
    absent(denied,"1 selected")
    back()
    print("PASS actual selected-only consent, persisted scope, search and select-all isolation",flush=True)
    # Revocation only on this guarded disposable emulator, not a simulated grant.
    guard()
    adb("shell","pm","revoke",PACKAGE,"android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
    require(not grant("READ_MEDIA_VISUAL_USER_SELECTED") and not grant("READ_MEDIA_IMAGES") and not grant("READ_MEDIA_VIDEO"), "Revocation incomplete")
    adb("shell","am","force-stop",PACKAGE)
    adb("shell","am","start","-W","-n",PACKAGE+"/.MainActivity",timeout=45)
    locate("Choose media access")
    for name, expected in hashes.items():
        absent(name,"Choose media access")
        require(adb("shell","sha256sum",FOLDER+"/"+name).split()[0]==expected,"Fixture changed")
    require(inventory("images")==sorted(NAMES) and inventory("video")==[],"Unexpected final inventory")
    print("PASS selected permission revocation, no visible media, original hashes unchanged",flush=True)

if __name__ == "__main__":
    require(len(sys.argv) == 2 and Path(sys.argv[1]).is_file(), "Usage: synthetic-runtime.py APK")
    main(Path(sys.argv[1]).resolve())
