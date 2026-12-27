"""Run only with unshare -Urn, after tests/routes.sh. Never contacts an external server."""
import json,os,sys,subprocess as sp,threading,socket,tempfile,time,http.server
from pathlib import Path
from contextlib import contextmanager
assert socket.if_nameindex()==[(1,'lo')], 'use a fresh network namespace'
sp.run(['ip','link','set','lo','up'],check=True)
d=Path('build/test/routes').resolve()
box,xray=os.environ['BOX'],os.environ['XRAY']
def data(name): return json.loads((d/(name+'.json')).read_text())
@contextmanager
def run(config,x=False):
    if os.getenv('DEBUG'):config['log']={'loglevel':'info'} if x else {'level':'info'}
    p=sp.Popen([xray,'run','-format','json','-c','stdin:'] if x else [box,'run','-c','stdin'],stdin=sp.PIPE)
    p.stdin.write(json.dumps(config).encode());p.stdin.close()
    try:
        time.sleep(.45)
        assert p.poll() is None
        yield p
    finally:
        p.terminate();p.wait(timeout=4)
class Echo(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        self.send_response(200);self.end_headers();self.wfile.write(b'vela')
    def log_message(self,*args):pass
def http_test(host='198.51.100.1',port=23494,socks=False):
    args=['curl','-s','--noproxy','','--max-time','2']
    if socks:args+=['--socks5-hostname','127.0.0.1:23493']
    return sp.run(args+['http://%s:%d/'%(host,port)],stdout=sp.PIPE,env={'PATH':os.environ['PATH']}).stdout==b'vela'
def udp_echo():
    with socket.socket(socket.AF_INET,socket.SOCK_DGRAM) as s:
        s.bind(('127.0.0.1',23494))
        while True:
            data,addr=s.recvfrom(1024);s.sendto(data,addr)
def udp():
    with socket.socket(socket.AF_INET,socket.SOCK_DGRAM) as s:
        s.settimeout(3);s.sendto(b'vela',('198.51.100.1',23494));assert s.recv(64)==b'vela'
def tunnel():
    for ip in ['198.51.100.1','2001:4860::1']:
        assert 'dev vela0' in sp.check_output(['ip','route','get',ip],text=True)
    return socket.if_nametoindex('vela0')
for port in (23494,23495):
    server=http.server.HTTPServer(('127.0.0.1',port),Echo)
    threading.Thread(target=server.serve_forever,daemon=True).start()
threading.Thread(target=udp_echo,daemon=True).start()
with tempfile.TemporaryDirectory() as tmp:
    os.chdir(tmp)
    sp.run(['openssl','req','-x509','-newkey','rsa:2048','-nodes','-days','1','-subj','/CN=localhost','-addext','subjectAltName=DNS:localhost','-keyout','key.pem','-out','cert.pem'],check=True,stderr=sp.DEVNULL)
    cli=data('box');out=data('any')['outbounds'][0];cli['outbounds']=[out]
    out['tls']['certificate_path']='cert.pem'
    server={'log':{'disabled':True},'inbounds':[{'type':'anytls','listen':'127.0.0.1','listen_port':23491,'users':[{'password':out['password']}],'tls':{'enabled':True,'certificate_path':'cert.pem','key_path':'key.pem'}}],
       'outbounds':[{'type':'direct'}],'route':{'rules':[{'action':'route-options','override_address':'127.0.0.1'}]}}
    mobile=data('mobile')
    mobile['inbounds']=[dict(mobile['inbounds'][0],listen='127.0.0.1',port=23493,protocol='socks',settings={'auth':'noauth'})]
    with run(server):
        with run(cli),run(mobile,True):
            assert http_test(socks=True)
            assert not http_test(port=23495,socks=True)
            print('PASS Xray → AnyTLS + block',flush=True)
        with run(data('guard')):
            idx=tunnel()
            with run(cli) as p:
                assert http_test()
                assert not http_test(port=23495)
                assert not http_test('203.0.113.1')
                udp()
                print('PASS Linux TUN → AnyTLS, TCP + UDP and route rules',flush=True)
                p.kill();p.wait()
                assert idx==tunnel() and not http_test()
            with run(cli):
                assert idx==tunnel() and http_test()
                print('PASS same IPv4/IPv6 TUN during worker death and recovery',flush=True)
            out['tls']['server_name']='wrong.invalid'
            with run(cli):
                assert not http_test()
                print('PASS AnyTLS incorrect certificate name rejected',flush=True)
    # Repeat with Xray as the worker instead of TUIC.
    ss={'protocol':'shadowsocks','listen':'127.0.0.1','port':23492,'settings':{'method':'aes-128-gcm','password':'demo','network':'tcp,udp'}}
    local={'log':{'loglevel':'none'},'inbounds':[ss],'outbounds':[{'protocol':'freedom','settings':{'finalRules':[{'action':'allow','ip':['127.0.0.1']}],'redirect':'127.0.0.1:23494'}}]}
    with run(local,True),run(data('guard')),run(data('Shadowsocks'),True):
        assert http_test()
        udp()
        def via(host):
            cmd=['curl','-s','--noproxy','*','--max-time','2','--resolve',host+':23494:198.51.100.1','http://'+host+':23494/']
            return sp.run(cmd,stdout=sp.PIPE).stdout==b'vela'
        assert via('api.example.org') and not via('www.example.org')
        print('PASS Linux TUN → Xray TCP/UDP and ordered domain rules',flush=True)
