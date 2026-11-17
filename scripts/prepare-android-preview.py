#!/usr/bin/env python3
"""Apply separate Android launch/TWA splash artwork without changing launcher icons."""
from pathlib import Path
import re
import struct
import zlib
import xml.etree.ElementTree as ET

root = Path("android/app/src/main")
manifest = root / "AndroidManifest.xml"
if not manifest.exists():
    raise SystemExit("Bubblewrap AndroidManifest.xml was not generated")

# Keep the existing launcher icon (mipmap/ic_launcher) untouched. Only the
# Android 12+ OS launch splash uses a transparent drawable, so the portrait
# photo is not repeated before the web Play screen.
android_ns = "http://schemas.android.com/apk/res/android"
ET.register_namespace("android", android_ns)
tree = ET.parse(manifest)
app = tree.getroot().find("application")
if app is None:
    raise SystemExit("Android manifest has no application element")
launcher = None
for activity in app.findall("activity"):
    if activity.get(f"{{{android_ns}}}name") == "LauncherActivity":
        launcher = activity
        break
if launcher is None:
    raise SystemExit("Bubblewrap LauncherActivity was not found")
launcher.set(f"{{{android_ns}}}theme", "@style/LaunchTheme")
tree.write(manifest, encoding="utf-8", xml_declaration=True)

res = root / "res"
(res / "values").mkdir(parents=True, exist_ok=True)
(res / "values-v31").mkdir(parents=True, exist_ok=True)
(res / "drawable").mkdir(parents=True, exist_ok=True)

# Base style keeps the app launchable on pre-Android-12 devices; the API 31
# overlay below adds the Android 12+ splash attributes.
(res / "values" / "styles.xml").write_text("""<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="LaunchTheme" parent="@android:style/Theme.Translucent.NoTitleBar"/>
</resources>
""", encoding="utf-8")

# Remove only generated TWA splash image variants. The launcher mipmap files
# are deliberately not touched.
for p in res.glob("drawable*/splash.*"):
    p.unlink()

# Raster PNG is used because Android Browser Helper transfers the TWA
# splash as a bitmap. Keep it separate from the launcher mipmap icon.
def inside(x, y, poly):
    hit = False
    j = len(poly) - 1
    for i, (xi, yi) in enumerate(poly):
        xj, yj = poly[j]
        if ((yi > y) != (yj > y)) and (x < (xj - xi) * (y - yi) / ((yj - yi) or 1e-9) + xi):
            hit = not hit
        j = i
    return hit

W = H = 512
polys = [
    ([(256,42),(211,116),(169,174),(145,231),(150,295),(177,352),(215,389),(256,408),(297,389),(335,352),(362,295),(367,231),(343,174),(301,116)], (246,200,95,255)),
    ([(256,158),(222,214),(197,255),(198,303),(220,342),(256,365),(292,342),(314,303),(315,255),(290,214)], (255,138,61,255)),
    ([(256,253),(237,288),(237,315),(256,341),(275,315),(275,288)], (7,7,11,255)),
]
rows = []
for y in range(H):
    row = bytearray([0])
    for x in range(W):
        rgba = (0,0,0,0)
        for poly, color in polys:
            if inside(x + 0.5, y + 0.5, poly):
                rgba = color
        row.extend(rgba)
    rows.append(bytes(row))
raw = b"".join(rows)
def png_chunk(kind, data):
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xffffffff)
png = (bytes([137, 80, 78, 71, 13, 10, 26, 10]) +
       png_chunk(b"IHDR", struct.pack(">2I5B", W, H, 8, 6, 0, 0, 0)) +
       png_chunk(b"IDAT", zlib.compress(raw, 9)) +
       png_chunk(b"IEND", b""))
(res / "drawable" / "splash.png").write_bytes(png)

(res / "drawable" / "transparent_splash.xml").write_text("""<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <size android:width="1dp" android:height="1dp"/>
    <solid android:color="@android:color/transparent"/>
</shape>
""", encoding="utf-8")

(res / "values-v31" / "styles.xml").write_text("""<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="LaunchTheme" parent="@android:style/Theme.Translucent.NoTitleBar">
        <item name="android:windowSplashScreenBackground">#07070B</item>
        <item name="android:windowSplashScreenAnimatedIcon">@drawable/transparent_splash</item>
    </style>
</resources>
""", encoding="utf-8")

print("Android 12+ splash uses a neutral dark background; launcher photo remains unchanged.")
print("TWA hand-off splash uses a separate flame PNG, not the portrait launcher image.")
