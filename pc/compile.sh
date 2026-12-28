#!/usr/bin/env bash
# Compiles the desktop client: compatibility layer, shared Android sources, desktop classes.
set -euo pipefail
cd "$(dirname "$0")/.."
out=${1:-build/pc/classes}
rm -rf "$out"; mkdir -p "$out"
cp=$(ls libs/pc/*.jar libs/json.jar libs/zxing.jar third-party/snakeyaml-2.5.jar third-party/jcodec*.jar | paste -sd:)
shared=()
for f in app/src/main/java/io/vela/client/*.java; do
  # A desktop class with the same name replaces the phone one.
  [[ -e pc/src/io/vela/client/$(basename "$f") ]] && continue
  [[ $(basename "$f") == Renewed.java ]] && continue
  shared+=("$f")
done
"${JAVA_HOME:?}"/bin/javac --release 21 -nowarn -Xlint:none -Xmaxerrs "${MAXERRS:-100}" -encoding UTF-8 -proc:none -cp "$cp" -d "$out" \
  $(find pc/shim pc/src -name '*.java') "${shared[@]}" desktop/{Session,Firewall,CoreUpdate}.java
mkdir -p "$out"/{fonts,assets,res}
cp desktop/assets/*.ttf "$out/fonts/"
cp -r app/src/main/assets/. "$out/assets/"
"$JAVA_HOME"/bin/java -cp "$cp" pc/tools/Icons.java app/src/main/res "$out/res"
