#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${XRAY:?Set XRAY to an absolute path}"
[[ -f build/test/configs/test16.json ]] || { echo "Run tests/check.sh first."; exit 1; }
exec unshare -Urn bash -c 'ip link set lo up && exec python3 tests/loopback.py "$XRAY" build/test/configs "$1" "$2"' bash "$1" "$2"
