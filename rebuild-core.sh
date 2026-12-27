#!/usr/bin/env bash
# Linux, Go 1.27.5, JDK 21, Android SDK 35 and NDK r29.
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Android SDK is required}"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the NDK directory}"
OUT=$PWD/build/native
case "${ABI:-arm64-v8a}" in
  arm64-v8a) ARCH=arm64 ;;
  x86_64) ARCH=amd64 ;;
  armeabi-v7a) ARCH=arm ;;
  x86) ARCH=386 ;;
  *) exit 2 ;;
esac
export GOTOOLCHAIN=local
[[ $(go env GOVERSION) == go1.27.5 ]] || { echo "Use the pinned Go 1.27.5 toolchain or review the updated dependencies." >&2; exit 1; }
mkdir -p "$OUT"
TEMP=$(mktemp -d /tmp/vela-core.XXXXXXXX)
trap 'rm -rf -- "$TEMP"' EXIT
cp third-party/android-core/{*.go,go.mod,go.sum} "$TEMP/"
SOURCE="$PWD/third-party/Xray-core-cb0b20ee851d.zip"
echo "309c55f70dec85dde690e0201eb14eb782a3ed210210f480ec5c18271bf82c82  $SOURCE" | sha256sum -c
unzip -q "$SOURCE" -d "$TEMP"
XRAY="$TEMP/Xray-core-cb0b20ee851d"
cp third-party/xray-android/tun_android.go "$XRAY/proxy/tun/tun_android.go"
export GOBIN="$TEMP/bin" PATH="$TEMP/bin:$PATH"
mkdir -p "$GOBIN" "$(go env GOPATH)/pkg/gomobile"
cd "$TEMP"
MOBILE=v0.0.0-20261117202452-47699113848a
go install golang.org/x/mobile/cmd/gomobile@$MOBILE golang.org/x/mobile/cmd/gobind@$MOBILE
go mod edit -replace=github.com/xtls/xray-core="$XRAY"
go mod download
go mod verify
gomobile bind -target=android/$ARCH -androidapi 24 -trimpath -ldflags='-s -w -buildid= -checklinkname=0' -o "$OUT/libv2ray-$ARCH.aar" ./
unzip -p "$OUT/libv2ray-$ARCH.aar" "jni/${ABI:-arm64-v8a}/libgojni.so" > "$TEMP/core.so"
LC_ALL=C grep -aqF 'invalid Android VPN descriptor' "$TEMP/core.so"
echo "CUSTOM_AAR=$OUT/libv2ray-$ARCH.aar"
sha256sum "$OUT/libv2ray-$ARCH.aar"
