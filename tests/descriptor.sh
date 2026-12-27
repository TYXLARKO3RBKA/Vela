#!/usr/bin/env bash
# Linux only. Exercise the Android constructor on real descriptors without a VPN.
set -euo pipefail
cd "$(dirname "$0")/.."
temp=$(mktemp -d)
trap 'rm -rf -- "$temp"' EXIT
cp third-party/android-core/{go.mod,go.sum} "$temp/"
# Linux has the same fcntl API. Use the actual Android file without the build tag.
sed '/^\/\/go:build android$/d' third-party/xray-android/tun_android.go > "$temp/route.go"
cp tests/descriptor_linux_test.go "$temp"
cd "$temp"
go test -mod=readonly -v .
