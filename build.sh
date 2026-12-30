#!/usr/bin/env bash
# Standalone Android build. Use a Java 17+ JDK, Android platform 35 and build-tools 35.0.0.
set -euo pipefail
set +x
umask 077
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK directory}"
TOOLS="${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}"
SDK="${ANDROID_JAR:-$ANDROID_HOME/platforms/android-35/android.jar}"
ABI="${ABI:-arm64-v8a}"
OUT="$PWD/build/$ABI"
SRC="$PWD/app/src/main"
LIBS="${LIBS:-$PWD/libs}"
mkdir -p "$LIBS"
grab() {
  local file=$LIBS/$1
  if [[ ! -s $file ]]; then curl --proto '=https' --proto-redir '=https' -LfsS --retry 2 -o "$file.part" "$2"; mv "$file.part" "$file"; fi
  echo "$3  $file"|sha256sum -c
}
if [[ -z "${CUSTOM_AAR:-}" ]]; then
  case "$ABI" in
    arm64-v8a)
      CUSTOM_AAR="$PWD/third-party/libv2ray-arm64.aar"
      echo "19507107832a22489eb530d5b213f7ac19631e4fbbc3f1c2c02138f959268061  $CUSTOM_AAR" |sha256sum -c ;;
    armeabi-v7a)
      CUSTOM_AAR="$PWD/third-party/libv2ray-arm.aar"
      echo "9ca0c6d280158c5295f724b02b4ffd8f78422ed6eb94331b59ef569f0bf6ffb8  $CUSTOM_AAR" |sha256sum -c ;;
    x86_64|x86)
      case "$ABI" in
        x86_64) arch=amd64 ;;
        x86) arch=386 ;;
      esac
      ABI="$ABI" bash rebuild-core.sh
      CUSTOM_AAR="$PWD/build/native/libv2ray-$arch.aar" ;;
    *) exit 1 ;;
  esac
fi
yaml="$PWD/third-party/snakeyaml-2.5.jar"
echo "e6682acf1ace77508ef13649cbf4f8d09d2cf5457bdb61d25ffb6ac0233d78dd  $yaml"|sha256sum -c
grab zxing.jar https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar 8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82
[[ "$ABI" =~ ^(x86_64|arm64-v8a|armeabi-v7a|x86)$ ]] || exit 1
rm -rf "$OUT";mkdir -p "$OUT"/{classes,gen,pack/lib/"$ABI"}
unzip -p "$CUSTOM_AAR" classes.jar > "$OUT/core.jar"
unzip -p "$CUSTOM_AAR" "jni/$ABI/libgojni.so" > "$OUT/pack/lib/$ABI/libgojni.so"
case "$ABI" in
  arm64-v8a) box=sing-box.gz packed=5aadc79e401595cc45f048458f19dfa4ca29a68928103eeabd7eee961488e952 plain=61d873f959cae35e844cd8a6582d9e37163363abb0765caa9f6f4a82063d3e8e ;;
  armeabi-v7a) box=sing-box-arm.gz packed=96f4192b04ad0d4305b8bed13b82e14b4c161a910ece2e53b0a3f5067ca29ae5 plain=17f3add992354d032b84f1b7628cc3907fd2c54d5239fbc22dbac837c4e709cd ;;
  *) box= ;;
esac
if [[ -n $box ]];then
  # Android uses the minimal standalone build in third-party/singbox-android.
  # Recreate with rebuild-box-android.sh. Desktop releases keep their own pin.
  box="$PWD/third-party/singbox-android/$box"
  echo "$packed  $box" | sha256sum -c
  target="$OUT/pack/lib/$ABI/libvelabox.so"
  gzip -dc "$box" > "$target"
  echo "$plain  $target" | sha256sum -c
  chmod 700 "$target"
fi
"$TOOLS/aapt2" compile --dir "$SRC/res" -o "$OUT/res.zip"
manifest="$SRC/AndroidManifest.xml"
assets="$SRC/assets"
extra=()
if [[ ${VELA_BETA:-0} == 1 ]];then
  sed 's/android:label="Vela"/android:label="Vela Beta"/' "$manifest" > "$OUT/AndroidManifest.xml"
  manifest="$OUT/AndroidManifest.xml"
  extra+=(--rename-manifest-package io.vela.client.beta)
else
  assets="$OUT/assets"
  cp -R "$SRC/assets" "$assets"
  sed -i '1s/Android Beta/Android/' "$assets/notices/NOTICE.txt"
fi
"$TOOLS/aapt2" link -I "$SDK" --manifest "$manifest" "${extra[@]}" --java "$OUT/gen" -A "$assets" -o "$OUT/raw.apk" "$OUT/res.zip"
javac --release 11 -encoding UTF-8 -classpath "$SDK:$OUT/core.jar:$LIBS/zxing.jar:$yaml" -d "$OUT/classes" $(find "$SRC/java" "$OUT/gen" -name '*.java')
jar cf "$OUT/app.jar" -C "$OUT/classes" .
"$TOOLS/d8" --min-api 28 --release --lib "$SDK" --output "$OUT/pack" "$OUT/app.jar" "$OUT/core.jar" "$LIBS/zxing.jar" "$yaml"
(cd "$OUT/pack" && zip -q -r ../raw.apk classes*.dex lib)
python3 normalize.py "$OUT/raw.apk"
"$TOOLS/zipalign" -f -P 16 4 "$OUT/raw.apk" "$OUT/aligned.apk"
if [[ ${VELA_UNSIGNED_ONLY:-0} == 1 ]]; then exit 0; fi
KEY="${KEYSTORE:-$PWD/build/dev-key.p12}"
# There is no default password. Anyone holding the key file could sign an update.
if [[ -z "${KEYPASS:-}" ]]; then echo "Set KEYPASS for the signing key" >&2; exit 1;fi
if [[ ! -f $KEY && -z "${KEYSTORE:-}" ]]; then
  if (( ${#KEYPASS} < 16 )); then echo "Use KEYPASS of at least 16 characters for a new key" >&2; exit 1;fi
  keytool -genkeypair -keystore "$KEY" -alias vela -keyalg RSA -keysize 3072 -validity 8250 -storepass:env KEYPASS -dname "CN=Vela Local Build" -noprompt
fi
export KEYPASS
"$TOOLS/apksigner" sign --ks "$KEY" --ks-pass env:KEYPASS --out "$OUT/Vela.apk" "$OUT/aligned.apk"
"$TOOLS/apksigner" verify --verbose --print-certs "$OUT/Vela.apk"
ls -lh "$OUT/Vela.apk"
