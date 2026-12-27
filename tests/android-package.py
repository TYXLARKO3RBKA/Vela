"""Check ARM64 payloads in the actual Android package after signing."""
from pathlib import Path
import gzip, hashlib, subprocess, sys, tempfile, zipfile

root = Path(__file__).resolve().parents[1]
apk = Path(sys.argv[1]) if len(sys.argv) > 1 else root / 'build/arm64-v8a/Vela.apk'
vendor = root / 'third-party'

def require(condition, message):
    if not condition:
        raise SystemExit(message)

def sha(data):
    return hashlib.sha256(data).hexdigest()

with zipfile.ZipFile(apk) as package, tempfile.TemporaryDirectory() as work:
    names = package.namelist()
    require(len(names) == len(set(names)), 'duplicate APK entries')
    require(not any(f.lower().endswith(('.p12','.key','.jks','.keystore','.env','.vela')) for f in names), 'unexpected private data file')
    libs = {f for f in names if f.startswith('lib/') and not f.endswith('/')}
    require(libs == {'lib/arm64-v8a/libgojni.so','lib/arm64-v8a/libvelabox.so'}, 'unexpected native library list')
    with zipfile.ZipFile(vendor/'libv2ray-arm64.aar') as aar:
        xray = sha(aar.read('jni/arm64-v8a/libgojni.so'))
    with gzip.open(vendor/'singbox-android/sing-box.gz', 'rb') as binary:
        box = sha(binary.read())
    for name in sorted(libs):
        path = Path(work)/Path(name).name
        data = package.read(name)
        digest = sha(data)
        require(digest == (box if path.name=='libvelabox.so' else xray), 'native binary mismatch')
        path.write_bytes(data)
        info = subprocess.check_output(['go','version','-m',str(path)],text=True)
        require('GOOS=android' in info and 'GOARCH=arm64' in info,'wrong native target')
        if path.name=='libvelabox.so':
            flags = next(s.strip().split('=',1)[1] for s in info.splitlines() if '-tags=' in s).split(',')
            require({'with_quic','with_gvisor','with_openvpn','with_utls'}.issubset(flags), 'missing transport support')
            require(not {'with_usbip','with_clash_api','with_cloudflared','with_tailscale'}.intersection(flags), 'unexpected services')
        print('PASS', name, digest)
print('APK SHA-256', sha(apk.read_bytes()))
