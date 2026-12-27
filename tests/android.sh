#!/usr/bin/env bash
# Requires JDK 21, Maven 3.9, a completed arm64-v8a APK build.
set -euo pipefail
cd "$(dirname "$0")/.."
lib="$PWD/build/robo-deps"
mvn -B -f tests/android/pom.xml org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies -DoutputDirectory="$lib"
for f in "$lib"/*.aar;do unzip -p "$f" classes.jar > "$f.jar";done
cp="build/arm64-v8a/classes:third-party/snakeyaml-2.5.jar:libs/zxing.jar:build/arm64-v8a/core.jar:$lib/*"
mkdir -p build/robo
javac --release 11 -cp "$cp" -d build/robo tests/android/*Test.java
tests=()
for f in tests/android/*Test.java;do
  [[ $f == *EngineTest* ]] || tests+=("io.vela.client.$(basename "$f" .java)")
done
if [[ "${VELA_BENCHMARK:-0}" == 1 ]]; then
    javac --release 11 -cp "build/robo:$cp" -d build/robo tests/android/ScreenBenchmark.java tests/android/QrBenchmark.java
    tests+=(io.vela.client.ScreenBenchmark io.vela.client.QrBenchmark)
fi
expected=io.vela.client
if [[ ${VELA_BETA:-1} == 1 ]]; then expected+=.beta; fi
java --add-opens java.base/java.io=ALL-UNNAMED -Dvela.package="$expected" -Dvela.apk="${VELA_APK:-build/arm64-v8a/Vela.apk}" \
  -Drobolectric.dependency.repo.url=https://repo.maven.apache.org/maven2 \
  -cp "build/robo:$cp" org.junit.runner.JUnitCore "${tests[@]}"
