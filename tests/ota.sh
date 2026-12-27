#!/usr/bin/env bash
# Update download against a simulated release site, directly and through the tunnel. No external network.
set -euo pipefail
cd "$(dirname "$0")/.."
export WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
mkdir "$WORK/out"
export CP="$WORK/out:${JSON_JAR:-libs/json.jar}:third-party/snakeyaml-2.5.jar"
javac --release 11 -encoding UTF-8 -cp "$CP" -d "$WORK/out" app/src/main/java/io/vela/client/{Profile,Formats,Ovpn,Side,Awg,Crypt,Amnezia,Bridge,Benchmark,TunnelRequest,UpdateCheck,Ota}.java tests/ota/OtaMain.java
python3 tests/ota/site.py
