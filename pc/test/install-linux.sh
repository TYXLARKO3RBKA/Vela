#!/usr/bin/env bash
# Installs the Linux package into the system of a throw-away machine, tries the network lock and removes everything.
set -uo pipefail
[[ "${GITHUB_ACTIONS:-}" == true ]] || { echo 'Only for a throw-away machine'; exit 1; }
bad=0; check(){ if eval "$2"; then echo "PASS $1"; else echo "FAIL $1"; bad=1; fi; }
unset DISPLAY WAYLAND_DISPLAY
# The machines of GitHub leave /opt open to everybody, a usual system does not.
sudo chmod 755 /opt
work=$(mktemp -d); tar -xzf "$1"/Vela-*-linux-x64.tar.gz -C "$work"; src=$(echo "$work"/Vela-*)
bash "$src/install.sh" && check 'a menu entry for one user' '[[ -s ~/.local/share/applications/vela.desktop ]]'
bash "$src/install.sh" system
check 'installed into /opt/vela' '[[ -x /opt/vela/vela && -s /usr/share/applications/vela.desktop ]]'
check 'the entry of the user gives way' '[[ ! -e ~/.local/share/applications/vela.desktop ]]'
check 'everything belongs to root' '[[ -z "$(find /opt/vela ! -user 0 -print -quit)" ]]'
check 'nobody else can write' '[[ -z "$(find /opt/vela -perm /022 -print -quit)" && -z "$(find /opt/vela -writable -print -quit)" ]]'
check 'no links and nothing left behind' '[[ -z "$(find /opt/vela -type l -print -quit)" && -z "$(find /opt -maxdepth 1 -name ".vela-*" -print -quit)" ]]'
check 'it starts from there' '/opt/vela/vela --help | grep -q "^Vela "'
cat > "$work/P.java" <<'J'
package io.vela.client;
public class P {public static void main(String[] a){for(String s:a)System.out.println(Place.closed(new java.io.File(s)));}}
J
"$JAVA_HOME_21_X64/bin/javac" -cp /opt/vela/Vela.jar -d "$work/p" "$work/P.java"
check 'Vela knows which folder is safe' '[[ "$(/opt/vela/runtime/bin/java -cp "/opt/vela/Vela.jar:/opt/vela/lib/*:$work/p" io.vela.client.P /opt/vela "$src" | paste -sd,)" == true,false ]]'
bash "$src/install.sh" system; check 'installing again over itself' '[[ -x /opt/vela/vela && ! -e /opt/vela.old ]]'
ln -s /etc/shadow "$src/lib/evil.jar"; if bash "$src/install.sh" system 2>/dev/null; then echo 'FAIL a link was followed'; bad=1; else echo 'PASS a link to a foreign file is refused'; fi; rm "$src/lib/evil.jar"
printf x >> "$src/xray"; if bash "$src/install.sh" system 2>/dev/null; then echo 'FAIL a damaged core was installed'; bad=1; else echo 'PASS a damaged core is refused'; fi
check 'and the old copy stays' '/opt/vela/vela --help | grep -q "^Vela "'
/opt/vela/install.sh uninstall; check 'removed' '[[ ! -e /opt/vela && ! -e /usr/share/applications/vela.desktop && ! -L /usr/local/bin/vela ]]'
exit $bad
