#!/usr/bin/env bash
# Adds Vela to the menu of this user. Nothing outside the home folder is changed.
set -eu
dir=$(dirname "$(readlink -f "$0")")
data=${XDG_DATA_HOME:-$HOME/.local/share}
if [[ "${1:-}" == remove ]]; then
  rm -f "$data/applications/vela.desktop" "$data/icons/hicolor/256x256/apps/vela.png"
  if [[ "$(readlink "$HOME/.local/bin/vela" 2>/dev/null)" == "$dir/vela" ]]; then rm -f "$HOME/.local/bin/vela"; fi
  echo "Ярлык удалён. Настройки остались в $data/vela5"; exit 0
fi
case "$dir" in *[\"\`\$\\%]*) echo "Переложи папку: в её пути есть знаки, которые меню не понимает"; exit 1;; esac
mkdir -p "$data/applications" "$data/icons/hicolor/256x256/apps" "$HOME/.local/bin"
cp "$dir/vela.png" "$data/icons/hicolor/256x256/apps/vela.png"
cat > "$data/applications/vela.desktop" <<D
[Desktop Entry]
Type=Application
Name=Vela
Comment=VPN client
Comment[ru]=VPN-клиент
Exec="$dir/vela" %u
Icon=vela
Terminal=false
Categories=Network;
StartupWMClass=vela
MimeType=x-scheme-handler/vless;x-scheme-handler/vmess;x-scheme-handler/trojan;x-scheme-handler/ss;x-scheme-handler/hysteria2;x-scheme-handler/hy2;x-scheme-handler/tuic;
D
if [[ ! -e "$HOME/.local/bin/vela" || -L "$HOME/.local/bin/vela" ]]; then ln -sfn "$dir/vela" "$HOME/.local/bin/vela"; fi
echo "Готово. Vela есть в меню программ."
