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
cert=64a056bf24e8094b31c23e687bc5df64d7c5c2d5eb45e0d51123beaa56c8ebfc
version=5.3.6
# SHA-256 of the unsigned APK. Fill in after building this version.
arm64=d357d845596ae1921deb10d68316da707584052d4f2c4077d85f15f8cb9d3d48
arm32=3fcbbe486afe845d3d284bc64ae225df4d7a147045534e6de19deeb59b11645d
for hash in "$arm64" "$arm32"; do [[ $hash =~ ^[0-9a-f]{64}$ ]] || die 'Set the SHA-256 of the freshly built unsigned APK.'; done
for kind in arm64 arm32; do
  out=Vela-$version-Android-$kind.apk src=Vela-$version-$kind-unsigned.apk
  [[ ! -e "$out" && ! -L "$out" ]] || die "$out already exists. Move it first."
  [[ -f "$src" && ! -L "$src" ]] || die "$src is missing."
done
command -v apksigner >/dev/null || die 'Install Android SDK apksigner and add it to PATH.'
command -v sha256sum >/dev/null || die 'sha256sum is required.'
tmp=$(mktemp -d ./.sign-XXXXXXXX)
trap 'rm -rf -- "$tmp"' EXIT
# apksigner prompts for the password itself, once for each file. Never put a password into the shell command.
for kind in arm64 arm32; do
  src=Vela-$version-$kind-unsigned.apk
  cp "$src" "$tmp/$kind-input.apk"
  printf '%s  %s\n' "${!kind}" "$tmp/$kind-input.apk" | sha256sum -c -
  apksigner sign --ks "$key" --out "$tmp/$kind.apk" "$tmp/$kind-input.apk"
  result=$(apksigner verify --verbose --print-certs "$tmp/$kind.apk")
  observed=$(sed -n 's/^Signer #1 certificate SHA-256 digest: //p' <<<"$result" | tr 'A-F' 'a-f')
  [[ "$observed" == "$cert" ]] || die 'Wrong certificate. Use the release key that signed Vela 4.7.0.'
  grep -qx 'Number of signers: 1' <<<"$result" || die 'Unexpected signer count.'
done
# Both or none: a wrong password for the second file leaves nothing half done.
for kind in arm64 arm32; do
  out=Vela-$version-Android-$kind.apk
  mv -n "$tmp/$kind.apk" "$out"
  [[ ! -e "$tmp/$kind.apk" ]] || die 'Output already exists.'
  sha256sum "$out"
  # The manifest for updates inside the app. It needs aapt2 next to apksigner.
  python3 make-update.py "$out" || printf '%s\n' "No manifest for $out. Run python3 make-update.py later." >&2
done
printf 'Verified Vela release certificate %s\n' "$cert"
