#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
j=app/src/main/java/io/vela/client
out=build/test/routes
mkdir -p "$out"
openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj /CN=localhost -keyout /dev/null -out "$out/demo.pem" 2>/dev/null
javac --release 11 -cp libs/json.jar:third-party/snakeyaml-2.5.jar -d build/test/classes "$j"/{Profile,Formats,Ovpn,Side,Awg,Crypt,Amnezia,Options,Bridge,Routes,Geo,Benchmark}.java desktop/Session.java desktop/Firewall.java desktop/CoreUpdate.java tests/V3Test.java tests/SpeedTest.java
java -cp build/test/classes:libs/json.jar:third-party/snakeyaml-2.5.jar io.vela.client.V3Test "$out"
for c in any openvpn openvpn0 openvpn1 openvpn2 ddns0 ddns1 ddns2;do "$BOX" check -c "$out/$c.json";echo "PASS $c";done
for c in speed dns0 dns1 dns2 guarded-dot;do "$XRAY" run -test -config "$out/$c.json";done
