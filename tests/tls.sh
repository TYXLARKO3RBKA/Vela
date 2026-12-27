#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
test -r build/test/json.jar || { echo "Run bash tests/check.sh first";exit 1; }
umask 077
export TLS_TEST_PASS=$(openssl rand -hex 21)
checkDir=$(mktemp -d)
trap 'rm -rf -- "$checkDir"' EXIT
cp tests/LocalTlsCheck.java "$checkDir/"
CP="$PWD/build/test/classes:$PWD/build/test/json.jar:$PWD/third-party/snakeyaml-2.5.jar"
cd "$checkDir"
for k in good other; do keytool -genkeypair -dname "CN=$k" -alias localtest -keyalg EC -groupname secp256r1 -storetype PKCS12 -keystore "$k.p12" -storepass:env TLS_TEST_PASS -validity 1 -ext SAN=IP:127.0.0.1 -noprompt 2>/dev/null;done
keytool -exportcert -alias localtest -keystore good.p12 -storepass:env TLS_TEST_PASS -file local.cer 2>/dev/null
keytool -importcert -alias localtest -keystore trusted.p12 -storepass:env TLS_TEST_PASS -file local.cer -noprompt 2>/dev/null
javac --release 11 -cp "$CP" -d . LocalTlsCheck.java
java -Djava.net.preferIPv4Stack=true -Djavax.net.ssl.trustStore=trusted.p12 -Djavax.net.ssl.trustStorePassword="$TLS_TEST_PASS" -cp ".:$CP" io.vela.client.LocalTlsCheck
