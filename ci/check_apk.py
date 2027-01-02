#!/usr/bin/env python3
"""Checks the finished app file, not the source: what it may do on the phone and what other apps can open.

Usage: check_apk.py AAPT2 APK
"""
import re
import subprocess
import sys

PACKAGE = "com.goreecloud.gallery"
P = "android.permission."
ALLOWED = {
    P + "READ_EXTERNAL_STORAGE", P + "READ_MEDIA_IMAGES", P + "READ_MEDIA_VIDEO", P + "READ_MEDIA_VISUAL_USER_SELECTED",
    PACKAGE + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
}
OPEN_TO_OTHERS = {
    PACKAGE + ".MainActivity": None, PACKAGE + ".OpenActivity": None, PACKAGE + ".PickActivity": None,
    "androidx.profileinstaller.ProfileInstallReceiver": P + "DUMP",
}


def problems(tree: str) -> list[str]:
    """Reads the text form of a manifest and lists everything that breaks a rule."""
    found, parts = [], []
    for line in tree.splitlines():
        element = re.match(r"\s*E: ([\w-]+)", line)
        if element:
            parts.append((element[1], {}))
            continue
        value = re.match(r'\s*A: (?:http://schemas\.android\.com/apk/res/android:)?([\w.]+)(?:\(0x[0-9a-f]+\))?=(?:"([^"]*)"|(\S+))', line)
        if value and parts:
            parts[-1][1][value[1]] = value[2] if value[2] is not None else value[3]
    if not parts or parts[0][1].get("package") != PACKAGE:
        found.append("This is not Gallery")
    asked = {a.get("name", "") for kind, a in parts if kind.startswith("uses-permission")}
    found += [f"Permission that Gallery must not have: {name}" for name in sorted(asked - ALLOWED)]
    if P + "READ_MEDIA_IMAGES" not in asked:
        found.append("The permission to show photos is missing")
    widgets = 0
    for kind, a in parts:
        name = a.get("name", "")
        if kind in ("activity", "activity-alias", "service", "receiver", "provider") and a.get("exported") == "true":
            if name not in OPEN_TO_OTHERS:
                found.append(f"Other apps can open {name}")
            elif a.get("permission") != OPEN_TO_OTHERS[name]:
                found.append(f"The protection of {name} changed")
        if kind == "meta-data" and name == "android.appwidget.provider":
            widgets += 1
        if kind == "queries":
            found.append("Gallery must not look for other apps")
        if kind == "application" and a.get("usesCleartextTraffic") != "false":
            found.append("Plain web traffic is not switched off")
    if not 1 <= widgets <= 8:
        found.append(f"An app has one to eight widgets, not {widgets}")
    return found


def main() -> int:
    aapt2, apk = sys.argv[1:3]
    tree = subprocess.run([aapt2, "dump", "xmltree", "--file", "AndroidManifest.xml", apk], check=True, capture_output=True, text=True).stdout
    found = problems(tree)
    print("\n".join(found) if found else "The app file keeps its promises: no internet permission, and nothing unexpected is open.")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
