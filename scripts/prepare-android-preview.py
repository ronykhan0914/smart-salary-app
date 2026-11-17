#!/usr/bin/env python3
"""Apply separate Android launch/TWA splash artwork without changing launcher icons."""
from pathlib import Path
import re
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
(res / "values-v31").mkdir(parents=True, exist_ok=True)
(res / "drawable").mkdir(parents=True, exist_ok=True)

# Remove only generated TWA splash image variants. The launcher mipmap files
# are deliberately not touched.
for p in res.glob("drawable*/splash.*"):
    p.unlink()

(res / "drawable" / "splash.xml").write_text("""<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="512dp" android:height="512dp"
    android:viewportWidth="512" android:viewportHeight="512">
    <path android:fillColor="#F6C85F"
        android:pathData="M256,42 C218,105 130,188 151,285 C164,347 207,389 256,405 C305,389 348,347 361,285 C382,188 294,105 256,42 Z"/>
    <path android:fillColor="#FF8A3D"
        android:pathData="M256,174 C231,218 197,254 207,304 C214,338 236,358 256,368 C276,358 298,338 305,304 C315,254 281,218 256,174 Z"/>
    <path android:fillColor="#07070B"
        android:pathData="M256,258 C238,285 236,310 256,334 C276,310 274,285 256,258 Z"/>
</vector>
""", encoding="utf-8")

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
print("TWA hand-off splash uses a separate flame vector, not the portrait launcher image.")
