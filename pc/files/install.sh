#!/usr/bin/env bash
# Vela for Linux.
#   ./install.sh system     into /opt/vela for everybody, closed to programs without rights (asks for the password)
#   ./install.sh            only a menu entry of this user, the program stays in this folder
#   ./install.sh remove     removes the menu entry of this user
#   ./install.sh uninstall  removes /opt/vela and its menu entry
set -eu
dir=$(dirname "$(readlink -f "$0")")
data=${XDG_DATA_HOME:-$HOME/.local/share}
dst=/opt/vela
entry(){ cat <<D
[Desktop Entry]
Type=Application
Name=Vela
Comment=VPN client
Comment[ru]=VPN-клиент
Exec="$1/vela" %u
Icon=vela
Terminal=false
Categories=Network;
StartupWMClass=vela
MimeType=x-scheme-handler/vless;x-scheme-handler/vmess;x-scheme-handler/trojan;x-scheme-handler/ss;x-scheme-handler/hysteria2;x-scheme-handler/hy2;x-scheme-handler/tuic;
D
}
own_remove(){
  rm -f "$data/applications/vela.desktop" "$data/icons/hicolor/256x256/apps/vela.png"
  case "$(readlink "$HOME/.local/bin/vela" 2>/dev/null || true)" in */vela) rm -f "$HOME/.local/bin/vela";; esac
}
root(){ if [[ $EUID == 0 ]]; then "$@"; elif [[ -x /usr/bin/pkexec && -n "${DISPLAY:-}${WAYLAND_DISPLAY:-}" ]]; then /usr/bin/pkexec "$@"; else sudo "$@"; fi; }
case "${1:-}" in
  system) root /usr/bin/env bash "$dir/install.sh" --copy; own_remove; echo "Готово. Vela стоит в $dst и есть в меню программ.";;
  uninstall) root /usr/bin/env bash "$dir/install.sh" --drop; echo "Vela удалена из системы. Настройки остались в $data/vela5";;
  --copy)
    [[ $EUID == 0 ]] || exit 1
    export PATH=/usr/bin:/bin:/usr/sbin:/sbin; umask 022
    [[ "$dir" != "$dst" ]] || { echo "Vela уже стоит в $dst"; exit 0; }
    new=$(mktemp -d /opt/.vela-XXXXXXXX); trap 'rm -rf "$new"' EXIT
    for f in Vela.jar lib runtime licenses xray sing-box cores.sha256 cores.sig geoip.dat geosite.dat vela install.sh unlock-linux vela.png README.txt; do
      [[ -e "$dir/$f" && ! -L "$dir/$f" ]] || { echo "Нет файла $f"; exit 1; }
      cp -r --no-preserve=all "$dir/$f" "$new/"
    done
    # Java keeps equal licence texts as links to one of its own. Any other link could lead back to a folder of the user.
    while IFS= read -r l; do [[ "$(readlink "$l")" =~ ^\.\./java\.base/[A-Za-z_.]+$ ]] && rm -f "$l"; done < <(find "$new/runtime/legal" -type l 2>/dev/null)
    [[ -z "$(find "$new" ! -type f ! -type d -print -quit)" ]] || { echo "Лишние файлы в папке Vela"; exit 1; }
    chown -R 0:0 "$new"; chmod -R u=rwX,go=rX "$new"
    chmod 755 "$new"/{vela,install.sh,unlock-linux,xray,sing-box} "$new"/runtime/bin/*; [[ ! -e "$new/runtime/lib/jspawnhelper" ]] || chmod 755 "$new/runtime/lib/jspawnhelper"
    # The cores are signed. A damaged copy does not reach the system.
    "$new/runtime/bin/java" -cp "$new/Vela.jar:$new/lib/*" io.vela.client.CoreCheck "$new" linux >/dev/null
    rm -rf "$dst.old"; if [[ -e $dst ]]; then mv "$dst" "$dst.old"; fi
    mv "$new" "$dst"; trap - EXIT; rm -rf "$dst.old"
    mkdir -p /usr/local/bin /usr/share/applications /usr/share/icons/hicolor/256x256/apps
    ln -sfn "$dst/vela" /usr/local/bin/vela; cp "$dst/vela.png" /usr/share/icons/hicolor/256x256/apps/vela.png
    entry "$dst" > /usr/share/applications/vela.desktop;;
  --drop)
    [[ $EUID == 0 ]] || exit 1
    export PATH=/usr/bin:/bin:/usr/sbin:/sbin
    if [[ -x $dst/unlock-linux ]]; then "$dst/unlock-linux" || true; fi
    rm -rf "$dst" /usr/share/applications/vela.desktop /usr/share/icons/hicolor/256x256/apps/vela.png
    if [[ "$(readlink /usr/local/bin/vela 2>/dev/null)" == "$dst/vela" ]]; then rm -f /usr/local/bin/vela; fi;;
  remove) own_remove; echo "Ярлык удалён. Настройки остались в $data/vela5";;
  "")
    case "$dir" in *[\"\`\$\\%]*) echo "Переложи папку: в её пути есть знаки, которые меню не понимает"; exit 1;; esac
    mkdir -p "$data/applications" "$data/icons/hicolor/256x256/apps" "$HOME/.local/bin"
    cp "$dir/vela.png" "$data/icons/hicolor/256x256/apps/vela.png"; entry "$dir" > "$data/applications/vela.desktop"
    if [[ ! -e "$HOME/.local/bin/vela" || -L "$HOME/.local/bin/vela" ]]; then ln -sfn "$dir/vela" "$HOME/.local/bin/vela"; fi
    echo "Готово. Vela есть в меню программ. Надёжнее поставить её в систему: ./install.sh system";;
  *) echo "Не знаю команду $1"; exit 1;;
esac
