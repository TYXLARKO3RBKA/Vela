#!/usr/bin/env bash
# AmneziaWG relay against a simulated server. No external network.
set -euo pipefail
cd "$(dirname "$0")/.."
export WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
export CP="$WORK:${JSON_JAR:-libs/json.jar}:third-party/snakeyaml-2.5.jar"
javac --release 11 -encoding UTF-8 -cp "$CP" -d "$WORK" app/src/main/java/io/vela/client/{Profile,Formats,Ovpn,Side,Awg,Crypt,Amnezia,Bridge,Relay}.java tests/awg/RelayMain.java
python3 tests/awg/server.py
