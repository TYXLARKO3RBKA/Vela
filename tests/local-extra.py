"""Loopback HTTP through real WireGuard, HTTPS CONNECT and SOCKS5/TLS peers."""
import os,subprocess as sp,threading,socket,json,time,tempfile,base64,http.server
from contextlib import contextmanager
from pathlib import Path
from cryptography.hazmat.primitives.asymmetric.x25519 import X25519PrivateKey
assert socket.if_nameindex()==[(1,'lo')], 'use unshare -Urn'
sp.run(['ip','link','set','lo','up'],check=True)
root=Path("build/test/configs").resolve()
@contextmanager
def run(config):
    config['log']={'loglevel':'info'}
    p=sp.Popen([os.environ['XRAY'],'run','-format','json','-c','stdin:'],stdin=sp.PIPE)
    p.stdin.write(json.dumps(config).encode());p.stdin.close()
    try:
        time.sleep(.45)
        assert p.poll() is None
        yield
    finally:
        p.terminate();p.wait()
class Echo(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        self.send_response(200);self.end_headers();self.wfile.write(b'vela')
    def log_message(self,*args):pass
server=http.server.HTTPServer(('127.0.0.1',23494),Echo)
threading.Thread(target=server.serve_forever,daemon=True).start()
def keypair():
    k=X25519PrivateKey.generate()
    return [base64.b64encode(b).decode() for b in (k.private_bytes_raw(),k.public_key().public_bytes_raw())]
def test(i):
    cfg=json.loads((root/('ext%d.json'%i)).read_text())
    out=cfg['outbounds'][0];proto=out['protocol']
    cfg['inbounds']=[dict(listen='127.0.0.1',port=23493,protocol='socks',settings={'auth':'noauth'})]
    inbound=dict(listen='127.0.0.1',port=23492,protocol=proto)
    if i==0:
        mine,my_pub=keypair();peer,peer_pub=keypair()
        inbound['settings']=dict(secretKey=peer,peers=[dict(publicKey=my_pub,allowedIPs=['10.4.4.2/32'])],noKernelTun=True,address=['10.4.4.1/32'])
        out['settings'].update(secretKey=mine,peers=[dict(publicKey=peer_pub,endpoint='127.0.0.1:23492')])
    else:
        out['settings'].update(address='127.0.0.1',port=23492)
        out['streamSettings']['tlsSettings']=dict(serverName='localhost',certificates=[dict(usage='verify',certificateFile=os.path.abspath('cert.pem'))])
        inbound['settings']=dict(accounts=[dict(user='alice',**{'pass':'demo'})],auth='password')
        inbound['streamSettings']=dict(network='tcp',security='tls',tlsSettings=dict(alpn=['http/1.1'],certificates=[dict(certificateFile=os.path.abspath('cert.pem'),keyFile=os.path.abspath('key.pem'))]))
    servercfg=dict(inbounds=[inbound],outbounds=[dict(protocol='freedom',settings=dict(finalRules=[dict(action='allow',ip=['127.0.0.1'])],redirect='127.0.0.1:23494'))])
    with run(servercfg),run(cfg):
        r=sp.run(['curl','-sfS','--noproxy','','--socks5-hostname','127.0.0.1:23493','--max-time','5','http://192.0.2.1:8080/'],stdout=sp.PIPE)
        assert r.stdout==b'vela',proto
        print("PASS",proto,flush=True)
with tempfile.TemporaryDirectory() as tmp:
    os.chdir(tmp)
    sp.run(['openssl','req','-x509','-newkey','rsa:2048','-nodes','-days','1','-subj','/CN=localhost','-addext','subjectAltName=DNS:localhost','-keyout','key.pem','-out','cert.pem'],check=True,stderr=sp.DEVNULL)
    for i in (2,3,0):test(i)
