"""Fail CI on a new permission, exposed service, app backup or accidental private output."""
from pathlib import Path
import sys, zipfile, re
import xml.etree.ElementTree as ET

root=Path(__file__).resolve().parents[1]
def require(value, message):
    if not value: raise SystemExit(message)
a='{http://schemas.android.com/apk/res/android}'
manifest=ET.parse(root/'app/src/main/AndroidManifest.xml').getroot()
app=manifest.find('application')
for flag in ('allowBackup','fullBackupContent','usesCleartextTraffic'):
    require(app.get(a+flag)=='false',flag)
for flag in ('debuggable','testOnly'):
    require(app.get(a+flag,'false')=='false',flag)
require(app.get(a+'dataExtractionRules')=='@xml/private_data','data extraction rules')
rules=ET.parse(root/'app/src/main/res/xml/private_data.xml').getroot()
domains=set('root file database sharedpref external device_root device_file device_database device_sharedpref'.split())
for channel in ('cloud-backup','device-transfer'):
    sections=rules.findall(channel)
    require(len(sections)==1,channel)
    excluded={e.get('domain') for e in sections[0].findall('exclude') if e.get('path')=='.'}
    require(domains<=excluded and not sections[0].findall('include'),channel+' must exclude private data')
allowed=set(('INTERNET CAMERA ACCESS_NETWORK_STATE FOREGROUND_SERVICE FOREGROUND_SERVICE_SYSTEM_EXEMPTED '
             'WAKE_LOCK FOREGROUND_SERVICE_SPECIAL_USE POST_NOTIFICATIONS USE_BIOMETRIC HIDE_OVERLAY_WINDOWS '
             'RECEIVE_BOOT_COMPLETED VIBRATE REQUEST_INSTALL_PACKAGES').split())
permissions={p.get(a+'name') for p in manifest if p.tag.startswith('uses-permission')}
require(permissions=={'android.permission.'+p for p in allowed},'Permission change requires review')
for entry in app:
    name=entry.get(a+'name')
    if entry.tag not in ('service','receiver','provider','activity','activity-alias'):continue
    require(entry.get(a+'exported') in ('true','false'),'Explicit exported required')
    if entry.get(a+'exported')=='false':continue
    if entry.tag=='activity' and name=='.Main':continue
    if entry.tag=='activity-alias' and entry.get(a+'targetActivity')=='io.vela.client.Main' and name in {'io.vela.client.Icon'+str(i) for i in range(5)}:continue
    bind={'.Expiry':'BIND_JOB_SERVICE','.Refresh':'BIND_JOB_SERVICE','.Quick$Switch':'BIND_QUICK_SETTINGS_TILE'}
    require(entry.tag=='service' and name in bind and entry.get(a+'permission')=='android.permission.'+bind[name],
            'Unexpected export '+str(name))
tv=[x for x in app if x.tag=='activity-alias' and any(c.get(a+'name')=='android.intent.category.LEANBACK_LAUNCHER' for c in x.iter('category'))]
require(len(tv)==5 and app.get(a+'banner')=='@drawable/banner','every icon must open the app on a TV')
features={f.get(a+'name'):f.get(a+'required') for f in manifest if f.tag=='uses-feature'}
require(features.get('android.hardware.touchscreen')=='false' and features.get('android.software.leanback')=='false','a TV has no touchscreen')
print('PASS Android manifest, permissions and component visibility')
if len(sys.argv)>1:
    with zipfile.ZipFile(sys.argv[1]) as bundle:
        files=bundle.namelist()
        require(len(set(files))==len(files),'Repeated source path')
        for n in files:
            p=Path(n)
            require(not p.is_absolute() and '..' not in p.parts and not set(p.parts)&{'.git','libs','build','.idea','__pycache__'}, 'Unexpected path '+n)
            require(not n.endswith(('.apk','.aab','.p12','.key','.jks','.pfx','.keystore','.env','.vela','.log','.pcap','.ovpn','.token')),'Private file '+n)
            require((bundle.getinfo(n).external_attr>>16)&0o170000!=0o120000,'Symlink '+n)
            if p.suffix in {'.java','.sh','.js','.xml','.html','.yml','.py','.md','.txt','.json','.properties','.go','.gradle'}:
                data=bundle.read(n)
                require(not re.search(rb'-----BEGIN (?:RSA |OPENSSH |EC |ENCRYPTED )?PRIVATE KEY-----|gh[pousr]_[a-zA-Z0-9]{30,}|github_pat_[A-Za-z0-9_]{40,}',data),'Unexpected credential marker '+n)
        print('PASS source archive checks',len(files))
