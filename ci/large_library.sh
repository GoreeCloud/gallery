#!/bin/bash
# Fills an empty emulator with made-up photos, so a large library can be measured. Usage: large_library.sh COUNT
# It needs an emulator that allows "adb root", and it refuses a real phone.
set -eu
adb=(adb); [ -n "${SERIAL:-}" ] && adb=(adb -s "$SERIAL")
case "$("${adb[@]}" shell getprop ro.hardware | tr -d '\r')" in
  ranchu*) ;;
  *) echo "This is not an emulator. Stopped before touching it."; exit 1 ;;
esac
here=$(cd "$(dirname "$0")/.." && pwd)
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
python3 - "$here" "$work/photos.tar" "${1:-50000}" <<'E'
import datetime, io, pathlib, random, sys, tarfile
from PIL import Image
here, out, count = pathlib.Path(sys.argv[1]), sys.argv[2], int(sys.argv[3])
random.seed(7)
sources = sorted((here / "app/src/main/res/drawable-nodpi").glob("*.webp")) + sorted((here / "app/src/androidTest/assets").glob("*.webp"))
now = datetime.datetime.now().replace(microsecond=0)
albums = ["DCIM/Camera"] * 12 + ["Pictures/Lakeshore", "Pictures/Birthdays", "Pictures/Biscuit", "Pictures/Screenshots", "Pictures/Hikes", "Pictures/City trips"]
pictures = [Image.open(p).convert("RGB").resize((320, 240)) for p in sources]
def jpeg(image, taken=None):
    exif = Image.Exif()
    if taken: exif[0x8769] = {0x9003: taken.strftime("%Y:%m:%d %H:%M:%S")}
    data = io.BytesIO(); image.save(data, "JPEG", quality=70, exif=exif); return data.getvalue()
plain = [jpeg(p) for p in pictures]
with tarfile.open(out, "w") as tar:
    for i in range(count):
        taken = now - datetime.timedelta(minutes=random.randint(5, 10 * 365 * 24 * 60))
        # Most phones write the date into the name. Every fifth photo says it only inside.
        if i % 5: name, data = taken.strftime("IMG_%Y%m%d_%H%M%S") + f"_{i}.jpg", plain[i % len(plain)]
        else: name, data = f"photo-{i}.jpg", jpeg(pictures[i % len(pictures)], taken)
        entry = tarfile.TarInfo(f"{random.choice(albums)}/{name}"); entry.size = len(data); entry.mtime = int(now.timestamp()); entry.mode = 0o664
        tar.addfile(entry, io.BytesIO(data))
E
"${adb[@]}" root >/dev/null; sleep 2; "${adb[@]}" wait-for-device
"${adb[@]}" push "$work/photos.tar" /data/local/tmp/photos.tar >/dev/null
"${adb[@]}" shell "cd /data/media/0 && tar xf /data/local/tmp/photos.tar && chown -R media_rw:media_rw DCIM Pictures && rm /data/local/tmp/photos.tar"
"${adb[@]}" shell "content call --uri content://media --method scan_volume --arg external_primary" >/dev/null
echo "Photos in the list of Android: $("${adb[@]}" shell "content query --uri content://media/external/images/media --projection _id" | wc -l)"
