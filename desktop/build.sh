#!/usr/bin/env bash
# Build portable x64 distributions from Linux with JDK 21.
set -euo pipefail
cd "$(dirname "$0")/.."
source ./box.sh
LINUX_ONLY=${LINUX_ONLY:-0}
mkdir -p libs
rm -rf build/desktop/classes
mkdir -p build/desktop/classes
echo "e6682acf1ace77508ef13649cbf4f8d09d2cf5457bdb61d25ffb6ac0233d78dd  third-party/snakeyaml-2.5.jar" |sha256sum -c
get(){
  if [[ ! -s libs/$1 ]];then curl --retry 2 -fsSL "$2" -o "libs/$1";fi
  echo "$3  libs/$1"|sha256sum -c
}
fetch_box linux-amd64 linux-amd64.tar.gz 735c69efe07748af75f29ab5cb6c75b233980cc8591cb8439b037e2d1d1d00ef
if [[ "$LINUX_ONLY" != 1 ]]; then fetch_box windows-amd64 windows-amd64.zip d7511909646e200c4e37ca518755d9c111d890eb41db7314e88c92c5f8005a77; fi
get zxing.jar https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar 8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82
get json.jar https://repo.maven.apache.org/maven2/org/json/json/20260719/json-20260719.jar c243f45f9590c12694a4142ed3f07fc70dfb71e4daebd05ae234bf92a2da92a6
base=https://github.com/XTLS/Xray-core/releases/download/v26.11.9
get linux-x.zip "$base/Xray-linux-64.zip" b651f7e1d9966ee2c1b1ee1bf8b52c72771824d3065dce96bbc8bcc19ed95f82
if [[ "$LINUX_ONLY" != 1 ]]; then get windows-x.zip "$base/Xray-windows-64.zip" 1262522266337b824f07beb8e1375786b437683b3890105469088f8e17e0a69d; fi
base=https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2
get linux-jre "$base/OpenJDK21U-jre_x64_linux_hotspot_21.0.13.1_2.tar.gz" 18f44fab9065217f3ba61d0eef8a7b5f3c3713aa7293001b0d4ac10ede3850f0
if [[ "$LINUX_ONLY" != 1 ]]; then get windows-jre "$base/OpenJDK21U-jre_x64_windows_hotspot_21.0.13.1_2.zip" e15ee1e54a5a3b38027a09cedfa87bc3348d7dd3ce50866dd3d9671d7fffc6c1; fi
j=app/src/main/java/io/vela/client
javac --release 11 -encoding UTF-8 -cp third-party/jcodec.jar:third-party/jcodec-javase.jar:libs/json.jar:libs/zxing.jar:third-party/snakeyaml-2.5.jar -d build/desktop/classes "$j"/{Profile,Formats,Ovpn,Side,Awg,Crypt,Amnezia,Options,Bridge,Routes,Benchmark,Lang,Rate,Daylight}.java desktop/*.java
jar --create --date=2026-01-01T00:00:00Z --file build/desktop/Vela.jar -C build/desktop/classes . -C desktop assets -C app/src/main/assets world.bin
for os in linux windows; do
  if [[ $os == windows && "$LINUX_ONLY" == 1 ]]; then continue; fi
  dir=build/desktop/Vela-$os
  rm -rf "$dir"
  mkdir -p "$dir"
  cp "desktop/signatures/$os/"cores.* "$dir/"
  cp third-party/snakeyaml-2.5.jar "$dir/yaml.jar"
  cp third-party/{jcodec.jar,jcodec-javase.jar,JCodec-LICENSE} "$dir/"
  cp build/desktop/Vela.jar libs/json.jar desktop/README.txt "$dir/"
  cp libs/sing-box-1.14.10-$os-amd64/* "$dir/"
  mv "$dir/LICENSE" "$dir/LICENSE-sing-box"
  cp app/src/main/assets/notices/{Apache-2.0,GPL-3,NOTICE.txt} "$dir/"
  if [[ $os == linux ]]; then
    mkdir -p "$dir/runtime"
    tar -xf libs/linux-jre --strip-components=1 -C "$dir/runtime"
    unzip -qo libs/linux-x.zip xray LICENSE -d "$dir"
    cp libs/zxing.jar desktop/Vela desktop/unlock-linux "$dir/"
    chmod 755 "$dir"/{Vela,xray,sing-box,runtime/bin/java,runtime/lib/jspawnhelper}
  else
    unzip -qo libs/windows-jre -d build/desktop
    if [[ ! -d $dir/runtime ]];then mv build/desktop/jdk-21.0.13.1+2-jre "$dir/runtime";fi
    unzip -qo libs/windows-x.zip xray.exe LICENSE wintun.dll LICENSE-Wintun -d "$dir"
    cp libs/zxing.jar desktop/Vela.cmd "$dir/"
  fi
  mv "$dir/LICENSE" "$dir/LICENSE-Xray"
done
