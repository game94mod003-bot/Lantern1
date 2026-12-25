#!/usr/bin/env python3
"""Lightweight source checks for the LixNet network dashboard."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
required = [
    "settings.gradle", "build.gradle", "gradle.properties",
    "app/build.gradle", "app/src/main/AndroidManifest.xml",
    "app/src/main/java/com/abulix/lixnet/MainActivity.java",
    "app/src/main/java/com/abulix/lixnet/TrafficFormatter.java",
    ".github/workflows/build.yml", "README_FA.md", "LICENSE",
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

build = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
assert "applicationId 'com.abulix.lixnet'" in build
assert "minSdk 29" in build
assert "compileSdk 35" in build
assert "8.6.1" in (ROOT / "build.gradle").read_text(encoding="utf-8")

main = (ROOT / "app/src/main/java/com/abulix/lixnet/MainActivity.java").read_text(encoding="utf-8")
assert "TrafficStats.getTotalRxBytes()" in main
assert "TrafficStats.getTotalTxBytes()" in main
assert "https://t.me/Abulixpanel" in main
assert "channel_intro_shown" in main
assert "getChatMember" not in main
assert "VpnService" not in main

print("LixNet source checks: PASS")
print("Manifest XML: PASS")
print("Android API baseline: minSdk 29 / compileSdk 35")
print("Traffic counters: device-wide TrafficStats (not VPN-only)")
