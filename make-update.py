#!/usr/bin/env python3
"""Make update.json for a signed Vela APK. Upload both files to one GitHub release.

Usage: python3 make-update.py Vela-4.7.0-Beta-arm64.apk
Publish one kind only: people with Vela Beta need a Beta APK, people with Vela need the main one.
Needs aapt2 and apksigner from Android build-tools (BUILD_TOOLS, ANDROID_HOME or PATH).
No key or password is needed here.
"""
from pathlib import Path
import hashlib, json, os, re, shutil, subprocess, sys

ROOT = Path(__file__).resolve().parent

def stop(text):
    raise SystemExit(text)

def tool(name):
    for folder in (os.environ.get('BUILD_TOOLS'), os.environ.get('ANDROID_HOME') and os.environ['ANDROID_HOME'] + '/build-tools/35.0.0'):
        if folder and (Path(folder) / name).is_file():
            return str(Path(folder) / name)
    return shutil.which(name) or stop(f'Не найден {name}. Укажи BUILD_TOOLS=путь к build-tools')

def notes(version):
    """First section of CHANGELOG.md as plain text."""
    text = (ROOT / 'CHANGELOG.md').read_text(encoding='utf-8')
    parts = re.split(r'^## ', text, flags=re.M)
    if len(parts) < 2 or not parts[1].startswith(version + ' '):
        stop(f'В CHANGELOG.md первым должен идти раздел про {version}')
    lines = []
    for line in parts[1].split('\n')[1:]:
        line = re.sub(r'\[([^]]*)\]\([^)]*\)', r'\1', line.replace('**', '').replace('`', '')).strip()
        if line:
            lines.append('• ' + line[2:] if line.startswith('- ') else line)
    out = ''
    for line in lines:
        if len(out) + len(line) > 1400:
            break
        out += line + '\n'
    return out.strip()

def main():
    if len(sys.argv) != 2:
        stop(__doc__)
    apk = Path(sys.argv[1])
    if not apk.is_file() or not re.fullmatch(r'[A-Za-z0-9][A-Za-z0-9_-]*(\.[A-Za-z0-9_-]+)*\.apk', apk.name):
        stop('Нужен файл .apk с именем из латинских букв, цифр, точек и дефисов')
    info = subprocess.check_output([tool('aapt2'), 'dump', 'badging', str(apk)], text=True)
    package = re.search(r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", info, re.M) or stop('Не удалось прочитать версию APK')
    minimum = re.search(r"^(?:minSdkVersion|sdkVersion):'(\d+)'", info, re.M) or stop('Не удалось прочитать minSdk')
    certs = subprocess.check_output([tool('apksigner'), 'verify', '--print-certs', str(apk)], text=True)
    signers = re.findall(r'^Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]{64})', certs, re.M)
    if len(signers) != 1:
        stop('APK должен быть подписан одним ключом')
    # Vela and Vela Beta are separate apps with separate keys.
    known = {'io.vela.client': re.search(r'^cert=([0-9a-f]{64})$', (ROOT / 'sign-update.sh').read_text(), re.M).group(1),
             'io.vela.client.beta': re.search(r'^beta=([0-9a-f]{64})$', (ROOT / 'verify-android.sh').read_text(), re.M).group(1)}
    name = 'Vela Beta' if package[1].endswith('.beta') else 'Vela'
    if signers[0].lower() != known.get(package[1]):
        print(f'ВНИМАНИЕ: ключ не тот, которым подписаны прошлые сборки {name}. Те, у кого она стоит, обновиться не смогут.', file=sys.stderr)
    else:
        print(f'Ключ прежний, сборка: {name}')
    address = [l.strip() for l in (ROOT / 'app/src/main/assets/updates.txt').read_text(encoding='utf-8').splitlines() if l.strip() and not l.strip().startswith('#')]
    if not address:
        print('ВНИМАНИЕ: в app/src/main/assets/updates.txt нет адреса. Из этой сборки обновиться дальше не получится.', file=sys.stderr)
    data = apk.read_bytes()
    out = dict(package=package[1], code=int(package[2]), version=package[3], minSdk=int(minimum[1]), size=len(data),
               sha256=hashlib.sha256(data).hexdigest(), cert=signers[0].lower(), file=apk.name, notes=dict(ru=notes(package[3])))
    abi = re.search(r"^native-code: '([^']+)'$", info, re.M) or stop('В APK должен быть один тип процессора')
    target = apk.with_name({'arm64-v8a': 'update.json', 'armeabi-v7a': 'update-arm32.json'}.get(abi[1]) or stop('Нужен APK для ARM'))
    target.write_text(json.dumps(out, ensure_ascii=False, indent=1) + '\n', encoding='utf-8')
    print(f'Готово: {target}\nЗагрузи в один выпуск GitHub два файла: {apk.name} и {target.name}')

main()
