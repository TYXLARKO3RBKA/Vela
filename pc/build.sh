#!/usr/bin/env bash
# Portable x64 packages for Linux and Windows. Needs JDK 21, builds both on Linux.
set -euo pipefail
cd "$(dirname "$0")/.."
version=5.3.4
bash pc/fetch.sh
bash pc/compile.sh build/pc/classes
stamp=2026-01-01T00:00:00Z
"${JAVA_HOME:?}"/bin/jar --create --date=$stamp --file build/pc/Vela.jar -C build/pc/classes .
for os in linux windows; do
  dir=build/pc/Vela-$version-$os; rm -rf "$dir"; mkdir -p "$dir/lib" "$dir/licenses"
  cp build/pc/Vela.jar "$dir/"
  # Xray reads the lists of countries and sites next to its own file.
  cp app/src/main/assets/geo{ip,site}.dat "$dir/"
  cp libs/json.jar libs/zxing.jar third-party/{snakeyaml-2.5,jcodec,jcodec-javase}.jar libs/pc/{types-0.2.0,jwm-0.4.25,skija-shared-0.145.0,skija-$os-x64-0.145.0}.jar "$dir/lib/"
  cp desktop/signatures/$os/cores.* "$dir/"
  cp third-party/JCodec-LICENSE app/src/main/assets/notices/{Apache-2.0,GPL-3,NOTICE.txt,OFL-nunito.txt,OFL-pixel.txt,OFL-mono.txt} pc/files/NOTICE-desktop.txt "$dir/licenses/"
  cp pc/files/README.txt "$dir/README.txt"
  box=libs/sing-box-1.14.10-$os-amd64; cp "$box/LICENSE" "$dir/licenses/LICENSE-sing-box"
  work=$(mktemp -d)
  if [[ $os == linux ]]; then
    cp "$box/sing-box" "$dir/"; unzip -qo libs/linux-x.zip xray LICENSE -d "$work"; cp "$work/xray" "$dir/"
    mkdir "$dir/runtime"; tar -xf libs/linux-jre --strip-components=1 -C "$dir/runtime"
    cp pc/files/{vela,install.sh,unlock-linux} "$dir/"; cp build/pc/classes/res/launcher.png "$dir/vela.png"
    chmod 755 "$dir"/{vela,install.sh,unlock-linux,xray,sing-box}
  else
    cp "$box/sing-box.exe" "$dir/"; unzip -qo libs/windows-x.zip xray.exe LICENSE wintun.dll LICENSE-Wintun -d "$work"; cp "$work"/{xray.exe,wintun.dll} "$dir/"; cp "$work/LICENSE-Wintun" "$dir/licenses/"
    unzip -qo libs/windows-jre -d "$work"; mv "$work"/jdk-21.0.13.1+2-jre "$dir/runtime"
    for f in Vela.cmd Install.cmd Unlock.cmd install.ps1; do sed -e "s/@VERSION@/$version/" -e 's/$/\r/' pc/files/$f > "$dir/$f"; done; cp build/pc/classes/res/launcher.ico "$dir/vela.ico"
  fi
  cp "$work/LICENSE" "$dir/licenses/LICENSE-Xray"; rm -rf "$work"
  # The program refuses other cores, so the package is checked the same way before it leaves.
  "$JAVA_HOME"/bin/java -cp "$dir/Vela.jar:$dir/lib/*" io.vela.client.CoreCheck "$dir" $os
  find "$dir" -exec touch -d "$stamp" {} +
  if [[ $os == linux ]]; then tar --sort=name --owner=0 --group=0 --numeric-owner -C build/pc -cf - "Vela-$version-linux" | gzip -9n > "build/pc/Vela-$version-linux-x64.tar.gz"
  else rm -f "build/pc/Vela-$version-windows-x64.zip"; (cd build/pc && find "Vela-$version-windows" | LC_ALL=C sort | zip -9qX "Vela-$version-windows-x64.zip" -@); fi
done
(cd build/pc && sha256sum Vela-$version-*.{gz,zip})
