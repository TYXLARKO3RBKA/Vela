#!/usr/bin/env bash
# All networked protocol fixtures are run in new, offline Linux network namespaces.
set -euo pipefail
cd "$(dirname "$0")/.."
# Never let a fixture reach the D-Bus, DNS settings or sudo of this computer.
[[ ${VELA_ISOLATED:-} == yes ]] || exec bash tests/isolated.sh bash tests/offline-matrix.sh
: "${XRAY:?Absolute path to Xray required}" "${BOX:?Absolute path to sing-box required}"
reports="${REPORTS:-$PWD/build/matrix}"
mkdir -p "$reports" build/test
test -f libs/json.jar || { echo 'Provide libs/json.jar as pinned by tests/storage.sh'; exit 1; }
cp libs/json.jar build/test/json.jar
failures=0
run_fixture(){
    local label="$1"
    shift
    if timeout 225 "$@" > "$reports/$label.log" 2>&1; then echo "PASS $label"; else echo "FAIL $label"; failures=$((failures+1)); fi
}
run_fixture storage bash tests/storage.sh
run_fixture profiles unshare -Urn bash -c 'ip link set lo up && exec bash tests/check.sh'
run_fixture configs bash tests/v3.sh
run_fixture routes bash tests/routes.sh
run_fixture https bash tests/tls.sh
run_fixture link bash tests/link-check.sh
for fixture in local-extra local-tuic any-local ovpn-local plain-local dot-local dns-privacy speed; do
    run_fixture "$fixture" unshare -Urn python3 "tests/$fixture.py"
done
run_fixture descriptor bash tests/descriptor.sh
exit "$failures"
