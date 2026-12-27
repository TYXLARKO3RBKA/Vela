#!/usr/bin/env bash
# Build the standalone Android ARM64 subprocess. Linux x64, Go 1.26.12, NDK r29.
set -euo pipefail
umask 077
cd "$(dirname "$0")"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the NDK r29 directory}"
export GOENV=off GOWORK=off GOFLAGS='' GOTOOLCHAIN=local
[[ $(go env GOVERSION) == go1.26.12 ]] || { echo "Use Go 1.26.12"; exit 1; }
export CC="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android28-clang"
export CGO_ENABLED=1 GOOS=android GOARCH=arm64
sourceDir=$PWD/third-party/singbox-android
mkdir -p build/native
out=$PWD/build/native/sing-box-android
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
echo "b485d4a87097a352893b8976543117cffdd2d91510f0bea8d2339ace43250971  $sourceDir/source.zip" | sha256sum -c
unzip -qo "$sourceDir/source.zip" -d "$tmp"
cd "$tmp/github.com/sagernet/sing-box@v1.14.11"
cp "$sourceDir"/go.{mod,sum} .
go build -mod=readonly -buildvcs=false -trimpath \
  -ldflags="-X github.com/sagernet/sing-box/constant.Version=1.14.11-vela.1 -X runtime.godebugDefault=multipathtcp=0 -checklinkname=0 -s -w -buildid=" \
  -tags=with_gvisor,with_quic,with_utls,with_openvpn,http2legacy,badlinkname,tfogo_checklinkname0 \
  -o "$out" ./cmd/sing-box
sha256sum "$out"
