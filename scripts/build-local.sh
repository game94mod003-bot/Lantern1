#!/usr/bin/env bash
set -euo pipefail

if ! command -v java >/dev/null 2>&1; then
  echo "JDK 17+ is required." >&2
  exit 1
fi
if ! command -v gradle >/dev/null 2>&1; then
  echo "Gradle 8.7 is required. Install Gradle or use GitHub Actions." >&2
  exit 1
fi

java -version
gradle --version
gradle --no-daemon clean testDebugUnitTest assembleDebug assembleRelease
