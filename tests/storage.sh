#!/usr/bin/env bash
# No real profiles or credentials. All fixtures stay in a private temporary directory.
set -euo pipefail
cd "$(dirname "$0")/.."
temp="$(mktemp -d)"
trap 'rm -rf "$temp"' EXIT
jar() {
  local name=$1 uri=$2 hash=$3
  if [[ -s libs/$name ]]; then cp "libs/$name" "$temp/$name"; else curl --proto '=https' -fsSL --retry 2 -o "$temp/$name" "$uri"; fi
  echo "$hash  $temp/$name" | sha256sum -c
}
jar json.jar https://repo.maven.apache.org/maven2/org/json/json/20260719/json-20260719.jar c243f45f9590c12694a4142ed3f07fc70dfb71e4daebd05ae234bf92a2da92a6
jar zxing.jar https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar 8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82
cp="$temp:$temp/*:third-party/*"
j=app/src/main/java/io/vela/client
javac --release 11 -encoding UTF-8 -cp "$cp" -d "$temp" "$j"/{Profile,Formats,Ovpn,Side,Awg,Crypt,Amnezia,Options,Bridge,Routes,Benchmark,Lang,Rate,Daylight,Geo}.java desktop/*.java tests/{ProtectedCopyTest,SubscriptionTest,ProfilesTest,FormatsTest,SmartTest}.java
for test in ProtectedCopyTest SubscriptionTest ProfilesTest FormatsTest;do
  java -Djava.awt.headless=true -cp "$cp" "io.vela.client.$test" "$temp"
done
java -cp "$cp" io.vela.client.SmartTest "$temp/xmux.json"
# Subscription requests through the VPN: local SOCKS and TLS servers, throwaway certificate.
javac --release 11 -encoding UTF-8 -cp "$cp" -d "$temp" "$j/TunnelRequest.java" tests/TunnelRequestTest.java
keytool -genkeypair -storetype PKCS12 -keystore "$temp/tls.p12" -alias web -keyalg RSA -keysize 2048 -storepass changeit \
  -dname CN=sub.example.org -ext san=dns:sub.example.org
keytool -exportcert -keystore "$temp/tls.p12" -alias web -storepass changeit -file "$temp/tls.crt"
keytool -importcert -keystore "$temp/tls.p12" -alias ca -storepass changeit -file "$temp/tls.crt" -noprompt
java -cp "$cp" io.vela.client.TunnelRequestTest "$temp/tls.p12"
if [[ ${VELA_TEST_OTA:-0} == 1 ]]; then
  JSON_JAR="$temp/json.jar" bash tests/ota.sh
fi
