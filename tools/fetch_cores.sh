set -euo pipefail
mkdir -p app/src/main/jniLibs/arm64-v8a app/src/main/assets; T=$(mktemp -d)
curl -fsSL --retry 3 https://github.com/XTLS/Xray-core/releases/latest/download/Xray-android-arm64-v8a.zip -o $T/x.zip
unzip -q $T/x.zip -d $T/x; cp $T/x/xray app/src/main/jniLibs/arm64-v8a/libxray.so
for f in geoip.dat geosite.dat; do curl -fsSL --retry 3 https://github.com/chocolate4u/Iran-v2ray-rules/releases/latest/download/$f -o app/src/main/assets/$f; done
