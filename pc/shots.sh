#!/usr/bin/env bash
# Pictures of the real interface, drawn without a window: pc/shots.sh <class> <folder>
set -euo pipefail
cd "$(dirname "$0")/.."
cp=$(ls libs/pc/*.jar libs/json.jar libs/zxing.jar third-party/snakeyaml-2.5.jar third-party/jcodec*.jar | paste -sd:)
mkdir -p build/pc/test
"${JAVA_HOME:?}"/bin/javac --release 21 -encoding UTF-8 -proc:none -cp "build/pc/classes:$cp" -d build/pc/test pc/test/io/vela/client/*.java
home=$(mktemp -d); trap 'rm -rf "$home"' EXIT
"$JAVA_HOME"/bin/java -Xmx512m -cp "build/pc/test:build/pc/classes:$cp" "io.vela.client.$1" "$2" "$home/vela"
