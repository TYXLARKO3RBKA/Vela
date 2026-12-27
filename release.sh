#!/usr/bin/env bash
# Owner-controlled signing for public ARM64 releases. Never create a key implicitly.
set -euo pipefail
set +x
umask 077
cd "$(dirname "$0")"
die() { printf '%s\n' "$*" >&2; exit 1; }
[[ $# == 0 || ( $# == 1 && $1 == init ) ]] || die 'Usage: bash release.sh [init]'
repo=$(pwd -P)
dir=$(realpath -m "${HOME:?}/.local/share/vela-signing")
case "$dir/" in "$repo/"*) die 'Keep the signing directory outside the project.';; esac
key=$dir/vela-release.p12
[[ ! -L "$key" ]] || die 'Refusing a symbolic link for the release keystore.'
if [[ ${1:-} == init ]]; then
  [[ ! -e "$key" ]] || die 'A signing key already exists. Nothing was changed.'
  mkdir -p "$dir"
  [[ -O "$dir" ]] || die 'Check ownership of the signing directory.'
  chmod 700 "$dir"
else
  [[ -s "$key" ]] || die 'No release key. Restore the original key, or use bash release.sh init for the first release.'
  [[ -O "$key" && $(stat -c '%a' "$key") == 600 ]] || die 'Check key ownership and use chmod 600 on the private keystore.'
fi
if [[ -z "${VELA_RELEASE_PASSWORD:-}" ]]; then
  read -rs -p 'Пароль ключа релизов: ' VELA_RELEASE_PASSWORD
  printf '\n'
  if [[ ${1:-} == init ]]; then
    read -rs -p 'Повтори пароль: ' confirm
    printf '\n'
    [[ $confirm == "$VELA_RELEASE_PASSWORD" ]] || die 'Пароли не совпадают.'
    unset confirm
  fi
fi
export -n VELA_RELEASE_PASSWORD
if [[ ${1:-} == init ]]; then
  [[ ${#VELA_RELEASE_PASSWORD} -ge 16 ]] || die 'Используй пароль длиной от 16 символов.'
  stage=$(mktemp -d "$dir/.new.XXXXXXXX")
  trap 'rm -rf -- "$stage"' EXIT
  VELA_RELEASE_PASSWORD="$VELA_RELEASE_PASSWORD" keytool -genkeypair -storetype PKCS12 -keystore "$stage/new.p12" -alias vela-release \
      -keyalg RSA -keysize 3072 -validity 12000 -storepass:env VELA_RELEASE_PASSWORD \
      -dname "CN=Vela Release" -noprompt
  chmod 600 "$stage/new.p12"
  ln -T "$stage/new.p12" "$key"
  printf 'Сохрани резервную копию ключа %s и отдельно пароль. Для сборки запусти bash release.sh\n' "$key"
  exit 0
fi
cert=$(VELA_RELEASE_PASSWORD="$VELA_RELEASE_PASSWORD" keytool -exportcert -alias vela-release -keystore "$key" -storepass:env VELA_RELEASE_PASSWORD | sha256sum | cut -d' ' -f1) ||
  die 'Ключ не открылся. Скорее всего, неверный пароль. Запусти bash release.sh ещё раз.'
[[ $cert != eb3021c394e57601d0aad6b92b69f56158f1f9632cc0a649f09954d7f771addf && $cert != b3e8c84dbdbf968e248345a3cb66180583cde0ef414535621427a6be10d4f1ee ]] || die 'The development certificate cannot be used for a release.'
tools=${BUILD_TOOLS:-${ANDROID_HOME:?}/build-tools/35.0.0}
unset KEYSTORE KEYPASS CUSTOM_AAR VELA_BETA
ABI=arm64-v8a VELA_UNSIGNED_ONLY=1 bash build.sh
apk=build/arm64-v8a/Vela.apk
VELA_RELEASE_PASSWORD="$VELA_RELEASE_PASSWORD" "$tools/apksigner" sign --ks "$key" \
  --ks-key-alias vela-release --ks-pass env:VELA_RELEASE_PASSWORD \
  --out "$apk" build/arm64-v8a/aligned.apk
unset VELA_RELEASE_PASSWORD
bash verify-android.sh "$apk" "$cert" ${VELA_PREVIOUS_APK:+"$VELA_PREVIOUS_APK"}
version=$("$tools/aapt2" dump badging "$apk" | sed -n "s/^package: .*versionName='\\([^']*\\)'.*/\\1/p")
[[ $version =~ ^[0-9.]+$ ]] || die 'Invalid version name.'
mkdir -p build/release
cp "$apk" "build/release/Vela-$version.apk"
(cd build/release && sha256sum "Vela-$version.apk" | tee "Vela-$version.apk.sha256")
BUILD_TOOLS="$tools" python3 make-update.py "build/release/Vela-$version.apk"
printf 'Проверенная сборка находится в build/release/Vela-%s.apk\n' "$version"
