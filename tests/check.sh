#!/usr/bin/env bash
# Requires the matching Xray executable, a JDK, Python 3, OpenSSL and curl.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build/test/classes build/test/configs
JAR="$PWD/build/test/json.jar"
if [[ -s libs/json.jar ]];then cp libs/json.jar "$JAR";else
 curl --proto '=https' --proto-redir '=https' -sfSL -o "$JAR" https://repo.maven.apache.org/maven2/org/json/json/20260719/json-20260719.jar
fi
echo "c243f45f9590c12694a4142ed3f07fc70dfb71e4daebd05ae234bf92a2da92a6  $JAR" |sha256sum -c
JAR="$JAR:third-party/snakeyaml-2.5.jar"
javac --release 11 -encoding UTF-8 -cp "$JAR" -d build/test/classes app/src/main/java/io/vela/client/{Profile,Formats,Ovpn,Side,Awg,Crypt,Amnezia,Bridge,Routes,Geo,Benchmark,Options}.java tests/ProfilesTest.java tests/SubscriptionTest.java tests/FormatsTest.java
java -cp "build/test/classes:$JAR" io.vela.client.ProfilesTest build/test/configs
java -cp "build/test/classes:$JAR" io.vela.client.SubscriptionTest
java -cp "build/test/classes:$JAR" io.vela.client.FormatsTest build/test/configs
if [[ -n "${XRAY:-}" ]];then
 for profile in build/test/configs/*.json;do "$XRAY" run -test -config "$profile";done
 python3 tests/loopback.py "$XRAY" build/test/configs
fi
