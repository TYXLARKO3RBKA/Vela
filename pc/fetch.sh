#!/usr/bin/env bash
# Everything the desktop packages are made of. Each file is accepted only with a known SHA-256.
set -euo pipefail
cd "$(dirname "$0")/.."
source ./box.sh
mkdir -p libs/pc
get(){
  if [[ ! -s libs/$1 ]]; then curl --proto '=https' --proto-redir '=https' --retry 2 -fsSL "$2" -o "libs/$1.part"; mv "libs/$1.part" "libs/$1"; fi
  echo "$3  libs/$1" | sha256sum -c
}
maven=https://repo.maven.apache.org/maven2
get pc/types-0.2.0.jar $maven/io/github/humbleui/types/0.2.0/types-0.2.0.jar 38d94d00770c4f261ffb50ee68d5da853c416c8fe7c57842f0e28049fc26cca8
get pc/jwm-0.4.25.jar $maven/io/github/humbleui/jwm/0.4.25/jwm-0.4.25.jar cd0bbec53d0b332b0fc3c60b1c65af5febb47cadfc47f73ddd99bbd9cd35cb4c
get pc/skija-shared-0.145.0.jar $maven/io/github/humbleui/skija-shared/0.145.0/skija-shared-0.145.0.jar c820d8165601f3957354997d3fc540362305199f2594c9bfd7ed22cfc689fe1d
get pc/skija-linux-x64-0.145.0.jar $maven/io/github/humbleui/skija-linux-x64/0.145.0/skija-linux-x64-0.145.0.jar 8035a4e7fd643e6ff2eb3c3af0e24981671e8ab4e6ea9f3ff14ee76b869bb157
get pc/skija-windows-x64-0.145.0.jar $maven/io/github/humbleui/skija-windows-x64/0.145.0/skija-windows-x64-0.145.0.jar 7d1af0ebb9fbeba1d8d979a9a3f94947006a17a45761ffa7b6cbddc47c860df3
get zxing.jar $maven/com/google/zxing/core/3.5.3/core-3.5.3.jar 8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82
get json.jar $maven/org/json/json/20260719/json-20260719.jar c243f45f9590c12694a4142ed3f07fc70dfb71e4daebd05ae234bf92a2da92a6
[[ "${1:-}" == libs ]] && exit 0
fetch_box linux-amd64 linux-amd64.tar.gz 735c69efe07748af75f29ab5cb6c75b233980cc8591cb8439b037e2d1d1d00ef
fetch_box windows-amd64 windows-amd64.zip d7511909646e200c4e37ca518755d9c111d890eb41db7314e88c92c5f8005a77
base=https://github.com/XTLS/Xray-core/releases/download/v26.11.9
get linux-x.zip "$base/Xray-linux-64.zip" b651f7e1d9966ee2c1b1ee1bf8b52c72771824d3065dce96bbc8bcc19ed95f82
get windows-x.zip "$base/Xray-windows-64.zip" 1262522266337b824f07beb8e1375786b437683b3890105469088f8e17e0a69d
base=https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2
get linux-jre "$base/OpenJDK21U-jre_x64_linux_hotspot_21.0.13.1_2.tar.gz" 18f44fab9065217f3ba61d0eef8a7b5f3c3713aa7293001b0d4ac10ede3850f0
get windows-jre "$base/OpenJDK21U-jre_x64_windows_hotspot_21.0.13.1_2.zip" e15ee1e54a5a3b38027a09cedfa87bc3348d7dd3ce50866dd3d9671d7fffc6c1
