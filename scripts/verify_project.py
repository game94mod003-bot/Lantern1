#!/usr/bin/env python3
"""Lightweight source checks for LixNet."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
required = [
    "settings.gradle", "build.gradle", "gradle.properties",
    "app/build.gradle", "app/src/main/AndroidManifest.xml",
    "app/src/main/java/com/abulix/lixnet/MainActivity.java",
    "app/src/main/java/com/abulix/lixnet/LixVpnService.kt",
    "app/src/main/java/com/abulix/lixnet/TrafficFormatter.java",
    "app/src/main/res/font/vazirmatn.xml",
    "app/src/main/res/font/vazirmatn_regular.ttf",
    "app/src/main/res/font/vazirmatn_bold.ttf",
    ".github/workflows/build.yml", "README_FA.md", "LICENSE",
    "third_party/vazirmatn/OFL.txt",
]
missing = [f for f in required if not (ROOT / f).is_file()]
if missing:
    print("Missing files:", ", ".join(missing), file=sys.stderr)
    sys.exit(1)

manifest = ET.parse(ROOT / "app/src/main/AndroidManifest.xml").getroot()
ns = {"a": "http://schemas.android.com/apk/res/android"}
app = manifest.find("application")
assert app is not None
assert app.attrib.get("{" + ns["a"] + "}label") == "LixNet"
activity = app.find("activity")
assert activity is not None
assert activity.attrib.get("{" + ns["a"] + "}exported") == "true"
service = app.find("service")
assert service is not None
fst = service.attrib.get("{" + ns["a"] + "}foregroundServiceType", "")
assert "specialUse" in fst and "systemExempted" in fst

build = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
assert "applicationId 'com.abulix.lixnet'" in build
assert "minSdk 29" in build
assert "compileSdk 36" in build
assert "arm64-v8a" in build and "armeabi-v7a" in build
assert "useLegacyPackaging = true" in build
assert "2.1.0" in build

main = (ROOT / "app/src/main/java/com/abulix/lixnet/MainActivity.java").read_text(encoding="utf-8")
assert "TrafficStats.getTotalRxBytes()" in main
assert "https://t.me/Abulixpanel" in main
assert "vazirmatn_regular" in main
assert "VpnService.prepare" in main

vpn = (ROOT / "app/src/main/java/com/abulix/lixnet/LixVpnService.kt").read_text(encoding="utf-8")
assert "Mobile.startVPN()" in vpn
assert "generate_204" not in vpn
assert "setupRadiance" in vpn

for font in ("vazirmatn_regular.ttf", "vazirmatn_medium.ttf", "vazirmatn_bold.ttf"):
    blob = (ROOT / "app/src/main/res/font" / font).read_bytes()[:4]
    assert blob == b"\x00\x01\x00\x00", font

print("LixNet source checks: PASS")
print("Manifest XML: PASS")
print("Fonts: Vazirmatn")
print("APK split: arm64 + armv7, compressed native libs")
