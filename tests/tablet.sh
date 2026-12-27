#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build/ui
out="$PWD/build/ui"
prefs=$(mktemp -d)
trap 'rm -rf "$prefs"' EXIT
cd build/desktop/Vela-linux
cp="Vela.jar:json.jar:yaml.jar:zxing.jar"
javac --release 11 -encoding UTF-8 -cp "$cp" -d "$prefs" ../../../tests/TabletTest.java
runtime/bin/java -Djava.util.prefs.userRoot="$prefs" -cp "$prefs:$cp" io.vela.client.TabletTest "$out" "$@"
