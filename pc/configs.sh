#!/usr/bin/env bash
# The pinned cores read every kind of configuration that the desktop session makes. They only check and exit.
set -uo pipefail
cd "$(dirname "$0")/.."
out=build/pc/configs; rm -rf "$out"; bash pc/shots.sh Configs "$out" || exit 1
work=build/pc/check; mkdir -p "$work"; [[ -x $work/xray ]] || unzip -qo libs/linux-x.zip xray -d "$work"
cp app/src/main/assets/geo{ip,site}.dat "$work/"
box=libs/sing-box-1.14.10-linux-amd64/sing-box; bad=0
for f in "$out"/*.json; do
  name=$(basename "$f" .json)
  if [[ $name == box-* ]]; then log=$("$box" check -c "$f" 2>&1); else log=$("$work/xray" run -test -format json -c "$f" 2>&1); fi
  if (($?)); then echo "FAIL $name: $(tail -2 <<<"$log")"; bad=1; else echo "PASS $name"; fi
done
exit $bad
