"""Linux-only synthetic Android routing policy test. Run after tests/v3.sh.
Requires a NEW network namespace. No provider, real device, or external network.
The loopback test adapter stands in for a VPN peer and records TLS requests.
"""
from pathlib import Path
import fcntl, ipaddress, json, os, select, socket, socketserver, ssl, struct
import subprocess as sp, tempfile, threading, time

if not __debug__ or socket.if_nameindex()!=[(1,'lo')]:
    raise SystemExit('Use unshare -Urn python3 tests/dns-privacy.py')
def ip(cmd):
    sp.run(['ip']+cmd.split(), check=True)
ip('link set lo up')
wan=os.open('/dev/net/tun',os.O_RDWR|os.O_NONBLOCK)
fcntl.ioctl(wan,0x400454ca,struct.pack('16sH',b'wtest',0x1001))
for cmd in ('addr add 192.0.2.2/24 dev wtest','link set wtest up',
            'route add default dev wtest','-6 addr add 2001:db8:9::2/64 dev wtest nodad',
            '-6 route add default dev wtest'):
    ip(cmd)

def egress(window):
    end=time.monotonic()+window
    sent=[]
    while time.monotonic()<end:
        if not select.select([wan],[],[],0.03)[0]:
            continue
        b=os.read(wan,65535)
        dst=ipaddress.ip_address(b[16:20] if b[0]>>4==4 else b[24:40])
        if not dst.is_multicast:sent.append(b)
    return sent
for family,addr,tag in [(socket.AF_INET,'198.51.100.1',b'control4'),(socket.AF_INET6,'2001:db8:7::1',b'control6')]:
    with socket.socket(family,socket.SOCK_DGRAM) as s:s.sendto(tag,(addr,53))
control=egress(.25)
assert all(any(t in b for b in control) for t in (b'control4',b'control6')), 'test WAN not observing both families'

def readn(stream,n):
    data=stream.read(n)
    if len(data)!=n:raise EOFError
    return data

answers={1:socket.inet_pton(socket.AF_INET,'192.0.2.71'),28:socket.inet_pton(socket.AF_INET6,'2001:db8::71')}
class Resolver(socketserver.BaseRequestHandler):
    def handle(self):
        self.request.settimeout(4)
        self.server.opened.set()
        try:
            with self.server.context.wrap_socket(self.request,server_side=True) as tls, tls.makefile('rb') as src:
                while True:
                    q=readn(src,int.from_bytes(readn(src,2),'big'))
                    end=q.index(0,12)+5
                    kind=int.from_bytes(q[end-4:end-2],'big')
                    if kind not in answers: return
                    self.server.types.add(kind)
                    a=answers[kind]
                    reply=q[:2]+bytes.fromhex('81800001000100000000')+q[12:end]+bytes.fromhex('c00c')+struct.pack('!HHIH',kind,1,30,len(a))+a
                    tls.sendall(len(reply).to_bytes(2,'big')+reply)
        except (OSError,EOFError):
            pass
def query(kind,transport,valid):
    token=bytes([23,kind])
    label=('demo'+str(kind)+str(transport)).encode()
    payload=token+bytes.fromhex('01000001000000000000')+bytes([len(label)])+label+b'\x07example\x00'+struct.pack('!HH',kind,1)
    reply=b''
    with socket.socket(socket.AF_INET,transport) as sock:
        sock.settimeout(2.0)
        sock.connect(('127.0.0.1',25053))
        try:
            if transport==socket.SOCK_DGRAM:
                sock.send(payload);reply=sock.recv(4096)
            else:
                sock.sendall(len(payload).to_bytes(2,'big')+payload)
                with sock.makefile('rb') as src:
                    reply=readn(src,int.from_bytes(readn(src,2),'big'))
        except (socket.timeout,EOFError,ConnectionResetError):
            if valid:raise
    if valid:
        assert reply[:2]==token and answers[kind] in reply,(kind,transport,len(reply))
    else:
        assert not reply or (len(reply)>=12 and int.from_bytes(reply[6:8],'big')==0), 'unverified DNS answer'

class Local(socketserver.ThreadingTCPServer):
    daemon_threads=True
    allow_reuse_address=True

def run(valid):
    cfg=json.loads(Path('build/test/routes/guarded-dot.json').read_text())
    assert cfg['dns']['disableFallback'] and cfg['dns']['servers']==['tcp://1.1.1.1:853']
    assert not any(o.get('tag')=='direct' for o in cfg['outbounds'])
    with tempfile.TemporaryDirectory() as tmp,Local(('127.0.0.1',0),Resolver) as server:
        cert=tmp+'/cert';key=tmp+'/key'
        san='1.1.1.1' if valid else '192.0.2.99'
        sp.run(['openssl','req','-x509','-newkey','rsa:2048','-nodes','-days','1',
            '-subj','/CN=fixture','-addext','subjectAltName=IP:'+san,'-keyout',key,
            '-out',cert],stderr=sp.DEVNULL,check=True)
        server.opened=threading.Event();server.types=set()
        server.context=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        server.context.set_alpn_protocols(['dot']);server.context.load_cert_chain(cert,key)
        threading.Thread(target=server.serve_forever,daemon=True).start()
        cfg['inbounds']=[dict(protocol='dokodemo-door',tag='tun',listen='127.0.0.1',port=25053,
            settings=dict(address='1.1.1.1',port=53,network='tcp,udp'))]
        cfg['outbounds'][0]=dict(tag='proxy',protocol='freedom',settings=dict(
            redirect='127.0.0.1:'+str(server.server_address[1]),finalRules=[dict(action='allow',ip=['127.0.0.1'])]))
        dot=next(o for o in cfg['outbounds'] if o['tag']=='dot')
        assert dot['streamSettings']['sockopt']['dialerProxy']=='proxy'
        dot['streamSettings']['tlsSettings']['certificates']=[{'usage':'verify','certificateFile':cert}]
        p=sp.Popen([os.environ['XRAY'],'run','-format','json','-c','stdin:'],
            stdin=sp.PIPE,env={**os.environ,'SSL_CERT_FILE':cert})
        try:
            p.stdin.write(json.dumps(cfg).encode());p.stdin.close()
            for _ in range(80):
                assert p.poll() is None
                try:
                    with socket.create_connection(('127.0.0.1',25053),.1):break
                except OSError:time.sleep(.05)
            else:raise AssertionError('fixture failed to start')
            if valid:
                for kind in (1,28):
                    for protocol in (socket.SOCK_DGRAM,socket.SOCK_STREAM):query(kind,protocol,True)
                assert server.types=={1,28}
            else:
                query(1,socket.SOCK_DGRAM,False)
                assert not server.types
            assert server.opened.is_set() and p.poll() is None
            assert not egress(.4),'unexpected unicast on dummy WAN'
        finally:
            p.terminate();p.wait(timeout=8);server.shutdown()
    print('PASS '+('A and AAAA over both UDP and TCP through TLS' if valid else 'wrong certificate name rejected')+', no unicast via synthetic WAN')

try:
    run(True);run(False)
finally:os.close(wan)
