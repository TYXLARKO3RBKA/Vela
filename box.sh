#!/usr/bin/env bash
set -euo pipefail
mkdir -p libs
fetch_box(){
  local target=$1 archive=$2 expected=$3
  local exe=sing-box
  [[ $archive != *.zip ]] || exe=sing-box.exe
  local base=sing-box-1.14.10-$target
  if [[ ! -s libs/$archive ]]; then
    curl --proto '=https' --proto-redir '=https' -fsSL --retry 2 "https://github.com/SagerNet/sing-box/releases/download/v1.14.10/sing-box-1.14.10-$archive" -o libs/$archive
  fi
  echo "$expected  libs/$archive" | sha256sum -c
  if [[ $archive == *.zip ]];then unzip -qo libs/$archive "$base/$exe" "$base/LICENSE" -d libs
  else tar -C libs -xf libs/$archive "$base/$exe" "$base/LICENSE";fi
}
