"""Local OpenVPN TLS server in a throwaway network namespace; no internet access."""
from pathlib import Path
import os,json,tempfile,socket,subprocess as sp,threading,http.server,time,contextlib
assert socket.if_nameindex()==[(1,'lo')], 'use unshare -Urn'
sp.run(['ip','link','set','lo','up'],check=True)
cfg=json.loads(Path('build/test/routes/openvpn.json').read_text())
@contextlib.contextmanager
def run(cmd,data=None):
    p=sp.Popen(cmd,stdin=sp.PIPE)
    if data:p.stdin.write(json.dumps(data).encode());p.stdin.close()
    try:yield p
    finally:p.terminate();p.wait(timeout=6)
with tempfile.TemporaryDirectory() as temp:
    os.chdir(temp)
    def ssl(cmd):sp.run(['openssl']+cmd.split(),check=True,stderr=sp.DEVNULL)
    ssl('req -new -x509 -nodes -days 1 -newkey rsa:2048 -keyout ca.key -out ca.crt -subj /CN=ca')
    for role in ['server','client']:
        ssl(f'req -new -nodes -newkey rsa:2048 -keyout {role}.key -out {role}.csr -subj /CN={role}')
        Path('ext').write_text(f'keyUsage=digitalSignature,keyEncipherment\nextendedKeyUsage={role}Auth\n')
        ssl(f'x509 -req -in {role}.csr -CA ca.crt -CAkey ca.key -CAcreateserial -days 1 -extfile ext -out {role}.crt')
    ep=cfg['endpoints'][0]
    ep.pop('username');ep.pop('password')
    ep['tls'].update(certificate=Path('ca.crt').read_text(),client_certificate=Path('client.crt').read_text(),client_key=Path('client.key').read_text())
    cfg['inbounds']=[dict(type='socks',listen='127.0.0.1',listen_port=22229)]
    cfg['log']={'level':'info'}
    with run([os.environ.get('OPENVPN','openvpn')]+('--dev tun --server 10.77.0.0 255.255.255.0 --topology subnet --ca ca.crt --key server.key --cert server.crt --dh none --disable-dco --verb 3 --local 127.0.0.1 --port 1194').split()) as server:
        time.sleep(.7)
        Path('hello').write_text('Vela')
        http=http.server.HTTPServer(('10.77.0.1',24888),http.server.SimpleHTTPRequestHandler)
        threading.Thread(target=http.serve_forever,daemon=True).start()
        with run([os.environ['BOX'],'run','-c','stdin'],cfg) as box:
            time.sleep(2)
            assert box.poll() is None
            data=sp.check_output(['curl','--noproxy','','--socks5-hostname','127.0.0.1:22229','-fsS','--max-time','8','http://10.77.0.1:24888/hello'])
            assert data==b'Vela'
            print('PASS OpenVPN TLS client certificate + TCP')
