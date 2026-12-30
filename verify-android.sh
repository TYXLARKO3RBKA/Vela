#!/usr/bin/env bash
# Compare a locally downloaded package against a trusted fingerprint from a separate channel.
set -euo pipefail
export LC_ALL=C
die(){ printf '%s\n' "$*" >&2; exit 1; }
[[ $# == 2 || $# == 3 ]] || die 'Usage: bash verify-android.sh FILE.apk beta|RELEASE_CERT_SHA256 [PREVIOUS.apk]'
tools=${BUILD_TOOLS:-${ANDROID_HOME:?}/build-tools/35.0.0}
beta=eb3021c394e57601d0aad6b92b69f56158f1f9632cc0a649f09954d7f771addf
legacy=b3e8c84dbdbf968e248345a3cb66180583cde0ef414535621427a6be10d4f1ee
pkg=io.vela.client
if [[ $2 == beta ]];then
    pkg+=.beta; pin=$beta
else
    pin=$(printf '%s' "$2"|tr -d ':'|tr A-F a-f)
    [[ $pin =~ ^[0-9a-f]{64}$ ]] || die 'Invalid SHA-256 certificate fingerprint'
    [[ $pin != "$beta" && $pin != "$legacy" ]] || die 'Development certificate rejected for public releases'
fi
verify_package(){
    local apk signed badging observed
    apk=$(realpath -e -- "$1")
    [[ -s $apk && -f $apk ]] || die 'APK missing or empty'
    signed=$("$tools/apksigner" verify --verbose --print-certs "$apk") || die 'Android signature rejected'
    grep -Fxq 'Number of signers: 1' <<<"$signed" || die 'Expected exactly one signer'
    grep -Eq '^Verified using v[23] scheme .*: true$' <<<"$signed" || die 'APK must have v2 or v3 signature'
    observed=$(awk '/^Signer #1 certificate SHA-256 digest:/ {print $NF}' <<<"$signed")
    [[ $observed == "$pin" ]] || die 'Unexpected certificate'
    badging=$("$tools/aapt2" dump badging "$apk")
    [[ $badging == "package: name='$pkg' "* ]] || die 'Unexpected Android package'
    if grep -q '^application-debuggable' <<<"$badging";then die 'Debuggable APK rejected';fi
    grep -Exq "native-code: '(arm64-v8a|armeabi-v7a)'" <<<"$badging" || die 'Expected one kind of Android ARM only'
    code=$(sed -n "s/^package: .*versionCode='\([0-9]*\)'.*/\1/p" <<<"$badging")
    version=$(sed -n "s/^package: .*versionName='\([0-9.]*\)'.*/\1/p" <<<"$badging")
    [[ $code =~ ^[1-9][0-9]{0,9}$ && $version =~ ^[0-9]+(\.[0-9]+){1,2}$ ]] || die 'Unexpected version'
    printf 'OK  %s  %s  versionCode=%s  signer=%s\n' "$pkg" "$version" "$code" "$pin"
}
if [[ $# == 3 ]];then
    verify_package "$3"
    previous=$code
fi
verify_package "$1"
if [[ $# == 3 ]];then
    (( code > previous )) || die 'Not an upgrade: versionCode must increase'
    printf 'Upgrade check passed (%s -> %s)\n' "$previous" "$code"
fi
sha256sum -- "$1"
