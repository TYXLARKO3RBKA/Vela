#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
j=app/src/main/java/io/vela/client
out=build/test/routes
mkdir -p "$out"
javac --release 11 -cp build/test/json.jar:third-party/snakeyaml-2.5.jar -d build/test/classes "$j"/{Profile,Formats,Ovpn,Side,Awg,Crypt,Amnezia,Options,Bridge,Routes,Geo,Benchmark}.java desktop/Session.java desktop/Firewall.java desktop/CoreUpdate.java tests/RoutesTest.java
java -cp build/test/classes:build/test/json.jar:third-party/snakeyaml-2.5.jar io.vela.client.RoutesTest "$out"
for c in mobile open access Shadowsocks HTTPS SOCKS5 Trojan;do "$XRAY" run -test -config "$out/$c.json";done
for c in guard guardAccess tuic box;do "$BOX" check -c "$out/$c.json";done
