"""Offline Xray DNS routing through a local test endpoint with a temporary CA."""
from pathlib import Path
import subprocess as sp,socket,ssl,http.server,os,json,tempfile,threading,time
assert socket.if_nameindex()==[(1,'lo')], 'use unshare -Urn'
sp.run(['ip','link','set','lo','up'],check=True)
cfg=json.loads(Path('build/test/routes/access.json').read_text())
assert cfg['dns']['servers']==['https://1.1.1.1/dns-query']
assert cfg['routing']['rules'][2]['network']=='udp' and cfg['routing']['rules'][2]['port']==443
cfg['inbounds']=[{'protocol':'dokodemo-door','tag':'tun','listen':'127.0.0.1','port':25053,'settings':{'address':'1.1.1.1','port':53,'network':'udp'}}]
cfg['outbounds'][0]={'tag':'proxy','protocol':'freedom','settings':{'redirect':'127.0.0.1:24943','finalRules':[{'action':'allow','ip':['127.0.0.1']}]}}
cfg['log']={'loglevel':'info'}
import h2.config,h2.connection,h2.events,socketserver
class Resolver(socketserver.BaseRequestHandler):
    def handle(self):
        c=h2.connection.H2Connection(config=h2.config.H2Configuration(client_side=False))
        c.initiate_connection()
        self.request.sendall(c.data_to_send())
        data=b''
        while block:=self.request.recv(65535):
            for event in c.receive_data(block):
                if isinstance(event,h2.events.RequestReceived):
                    assert dict(event.headers)[b':path']==b'/dns-query'
                if isinstance(event,h2.events.DataReceived):
                    data+=event.data
                if isinstance(event,h2.events.StreamEnded):
                    q=data[12:data.index(b'\x00',12)+5]
                    reply=data[:2]+bytes.fromhex('81800001000100000000')+q+bytes.fromhex('c00c000100010000001e0004c0000201')
                    c.send_headers(event.stream_id,[(':status','200'),('content-type','application/dns-message')])
                    c.send_data(event.stream_id,reply,end_stream=True)
            self.request.sendall(c.data_to_send())
with tempfile.TemporaryDirectory() as tmp:
    os.chdir(tmp)
    sp.run(['openssl','req','-x509','-newkey','rsa:2048','-nodes','-days','1','-subj','/CN=localhost','-addext','subjectAltName=IP:1.1.1.1','-keyout','key.pem','-out','cert.pem'],check=True,stderr=sp.DEVNULL)
    web=socketserver.TCPServer(('127.0.0.1',24943),Resolver)
    tls=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    tls.set_alpn_protocols(['h2'])
    tls.load_cert_chain('cert.pem','key.pem')
    web.socket=tls.wrap_socket(web.socket,server_side=True)
    threading.Thread(target=web.serve_forever,daemon=True).start()
    p=sp.Popen([os.environ['XRAY'],'run','-format','json','-c','stdin:'],stdin=sp.PIPE,env={**os.environ,'SSL_CERT_FILE':os.path.abspath('cert.pem')})
    try:
        p.stdin.write(json.dumps(cfg).encode());p.stdin.close();time.sleep(.4)
        with socket.socket(socket.AF_INET,socket.SOCK_DGRAM) as sock:
            sock.settimeout(4)
            sock.sendto(bytes.fromhex('abcd01000001000000000000')+b'\x04demo\x07example\x00\x00\x01\x00\x01',('127.0.0.1',25053))
            reply=sock.recv(512)
            assert reply[:2]==b'\xab\xcd' and b'\xc0\x00\x02\x01' in reply
            print('PASS DNS → HTTPS through proxy route')
    finally:
        p.terminate();p.wait()
