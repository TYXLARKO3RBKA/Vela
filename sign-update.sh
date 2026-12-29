#!/usr/bin/env bash
# Run locally with a trusted Android SDK apksigner. No network access needed.
set -euo pipefail
set +x
umask 077
export LC_ALL=C
die(){ printf '%s\n' "$*" >&2;exit 1; }
[[ $# -eq 1 ]] || die 'Usage: bash sign-update.sh /path/to/your/vela-release.p12'
key=$(realpath -e -- "$1")
[[ -s $key && -f $key ]] || die 'Keystore is missing.'
cd "$(dirname "$0")"
src=Vela-5.2.0-unsigned.apk
out=Vela-5.2.0-Android-arm64.apk
cert=64a056bf24e8094b31c23e687bc5df64d7c5c2d5eb45e0d51123beaa56c8ebfc
# SHA-256 of the unsigned APK. Fill in after building this version.
expected=64639cd6569a525ef7b30373d6bbe5d81760239991a20908731d03c5ae32781b
[[ $expected =~ ^[0-9a-f]{64}$ ]] || die 'Set expected to the SHA-256 of the freshly built unsigned APK.'
[[ ! -e "$out" && ! -L "$out" ]] || die 'Output already exists. Move it first.'
[[ -f "$src" && ! -L "$src" ]] || die 'Unsigned file missing.'
command -v apksigner >/dev/null || die 'Install Android SDK apksigner and add it to PATH.'
command -v sha256sum >/dev/null || die 'sha256sum is required.'
tmp=$(mktemp -d ./.sign-XXXXXXXX)
trap 'rm -rf -- "$tmp"' EXIT
cp "$src" "$tmp/input.apk"
printf '%s  %s\n' "$expected" "$tmp/input.apk" | sha256sum -c -
# apksigner prompts for passwords itself. Never put a password into the shell command.
apksigner sign --ks "$key" --out "$tmp/signed.apk" "$tmp/input.apk"
result=$(apksigner verify --verbose --print-certs "$tmp/signed.apk")
observed=$(sed -n 's/^Signer #1 certificate SHA-256 digest: //p' <<<"$result" | tr 'A-F' 'a-f')
[[ "$observed" == "$cert" ]] || die 'Wrong certificate. Use the release key that signed Vela 4.7.0.'
grep -qx 'Number of signers: 1' <<<"$result" || die 'Unexpected signer count.'
mv -n "$tmp/signed.apk" "$out"
[[ ! -e "$tmp/signed.apk" ]] || die 'Output already exists.'
printf 'Verified Vela release certificate %s\n' "$cert"
sha256sum "$out"
# The manifest for updates inside the app. It needs aapt2 next to apksigner.
python3 make-update.py "$out" || printf '%s\n' 'update.json was not created. Run python3 make-update.py later.' >&2
