"""Check ARM payloads in the actual Android package after signing."""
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
    abi = 'armeabi-v7a' if any(f.startswith('lib/armeabi-v7a/') for f in libs) else 'arm64-v8a'
    arch, box_file = {'arm64-v8a': ('arm64', 'sing-box.gz'), 'armeabi-v7a': ('arm', 'sing-box-arm.gz')}[abi]
    require(libs == {f'lib/{abi}/libgojni.so', f'lib/{abi}/libvelabox.so'}, 'unexpected native library list')
    with zipfile.ZipFile(vendor/f'libv2ray-{arch}.aar') as aar:
        xray = sha(aar.read(f'jni/{abi}/libgojni.so'))
    with gzip.open(vendor/'singbox-android'/box_file, 'rb') as binary:
        box = sha(binary.read())
    for name in sorted(libs):
        path = Path(work)/Path(name).name
        data = package.read(name)
        digest = sha(data)
        require(digest == (box if path.name=='libvelabox.so' else xray), 'native binary mismatch')
        path.write_bytes(data)
        info = subprocess.check_output(['go','version','-m',str(path)],text=True)
        require('GOOS=android' in info and info.split('GOARCH=',1)[1].split()[0] == arch,'wrong native target')
        if path.name=='libvelabox.so':
            flags = next(s.strip().split('=',1)[1] for s in info.splitlines() if '-tags=' in s).split(',')
            require({'with_quic','with_gvisor','with_openvpn','with_utls'}.issubset(flags), 'missing transport support')
            require(not {'with_usbip','with_clash_api','with_cloudflared','with_tailscale'}.intersection(flags), 'unexpected services')
        print('PASS', name, digest)
print('APK SHA-256', sha(apk.read_bytes()))
