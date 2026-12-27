#!/usr/bin/env bash
# Run a test command cut off from the host: own network, processes and /run.
# sing-box runs resolvectl for its TUN. Without isolation the call reaches the system D-Bus and shows a polkit password prompt.
# Usage: bash tests/isolated.sh COMMAND [ARGS]
set -euo pipefail
[[ $# -gt 0 ]] || { echo 'Usage: bash tests/isolated.sh COMMAND [ARGS]' >&2; exit 2; }
if [[ ${VELA_ISOLATED:-} != stage ]]; then
  self=$(realpath -- "$0")
  exec env -u DBUS_SESSION_BUS_ADDRESS -u DBUS_SYSTEM_BUS_ADDRESS -u XDG_RUNTIME_DIR -u DISPLAY -u WAYLAND_DISPLAY \
    VELA_ISOLATED=stage unshare -Urnm --pid --fork --kill-child --mount-proc bash "$self" "$@"
fi
mount -t tmpfs tmpfs /run
for name in resolvectl systemd-resolve busctl dbus-send gdbus nmcli networkctl systemctl pkexec sudo su doas run0; do
  file=$(readlink -f "/usr/bin/$name" || true)
  # Multi-call binaries keep working under their other names.
  if [[ -f $file ]]; then mount --bind /dev/null "$file"; fi
done
[[ ! -e /run/dbus/system_bus_socket && ! -e /run/user && ! -e /run/systemd ]] || { echo 'Host sockets are still visible' >&2; exit 1; }
for name in resolvectl busctl pkexec sudo; do
  file=$(type -P "$name" || true)
  if [[ -n $file && -x $file ]]; then echo "$name is still available" >&2; exit 1; fi
done
[[ $(ip -o link | wc -l) == 1 ]] || { echo 'Expected only lo' >&2; exit 1; }
ip link set lo up
export VELA_ISOLATED=yes
exec setpriv --no-new-privs "$@"
