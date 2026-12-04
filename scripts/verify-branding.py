"""Offline source identity and native geometry verification (no installation)."""
from pathlib import Path
import hashlib
import math
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
res = root / "app/src/main/res"
raw = (root / "branding/app-icon.svg").read_bytes()
assert hashlib.sha1(b"blob " + str(len(raw)).encode() + b"\x00" + raw).hexdigest() == "67e993571fffbe0044c3ff1339a5e0c6c1e0afe4"
svg = ET.fromstring(raw)
ns = "{http://www.w3.org/2000/svg}"
android = "{http://schemas.android.com/apk/res/android}"
rects = svg.findall(ns + "rect")
assert len(rects) == 7 and svg.attrib["viewBox"] == "0 0 128 128"

def number(n):
    return str(int(n)) if n == int(n) else str(n)

def rounded_path(rect):
    x, y, w, h, r = [float(rect.get(k, "0")) for k in ("x", "y", "width", "height", "rx")]
    r = min(r, w / 2, h / 2)
    n = number
    return f"M{n(x+r)},{n(y)} H{n(x+w-r)} A{n(r)},{n(r)} 0 0,1 {n(x+w)},{n(y+r)} V{n(y+h-r)} A{n(r)},{n(r)} 0 0,1 {n(x+w-r)},{n(y+h)} H{n(x+r)} A{n(r)},{n(r)} 0 0,1 {n(x)},{n(y+h-r)} V{n(y+r)} A{n(r)},{n(r)} 0 0,1 {n(x+r)},{n(y)} Z"

def check_paths(paths, expected):
    assert len(paths) == len(expected)
    for p, r in zip(paths, expected):
        assert p.attrib[android + "fillColor"] == r.attrib["fill"]
        assert p.attrib[android + "pathData"] == rounded_path(r)

legacy = ET.parse(res / "mipmap/gallery_launcher.xml").getroot()
assert legacy.attrib[android + "viewportWidth"] == legacy.attrib[android + "viewportHeight"] == "128"
check_paths(legacy.findall("path"), rects)
fg = ET.parse(res / "drawable/gallery_icon_foreground.xml").getroot()
assert fg.attrib[android + "viewportWidth"] == fg.attrib[android + "viewportHeight"] == "108"
group = fg.find("group")
assert group is not None
assert all(group.attrib[android + k] == v for k, v in (("scaleX", "0.56"), ("scaleY", "0.56"), ("translateX", "18.16"), ("translateY", "18.16")))
check_paths(group.findall("path"), rects[1:])
for r in rects[1:]:
    x, y, w, h = [float(r.attrib[k]) for k in ("x", "y", "width", "height")]
    for px in (x, x+w):
        for py in (y, y+h):
            assert math.hypot(px*0.56+18.16-54, py*0.56+18.16-54) <= 33
adaptive = ET.parse(res / "mipmap-anydpi-v26/gallery_launcher.xml").getroot()
assert adaptive.find("background").attrib[android+"drawable"] == "@color/gallery_icon_background"
assert adaptive.find("foreground").attrib[android+"drawable"] == "@drawable/gallery_icon_foreground"
assert ET.parse(res / "values/gallery_brand_colors.xml").getroot().find("color").text == rects[0].attrib["fill"]
app = ET.parse(root / "app/src/main/AndroidManifest.xml").getroot().find("application")
assert app.attrib[android+"icon"] == app.attrib[android+"roundIcon"] == "@mipmap/gallery_launcher"
print("PASS source blob, seven rectangles, native path/color equality, conservative adaptive safe circle, manifest linkage")
