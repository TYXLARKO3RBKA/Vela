"""Loopback speed test. No public connection possible."""
from pathlib import Path
import tempfile,threading,ssl,http.server,os,socket,time,subprocess as sp,json
assert socket.if_nameindex()==[(1,'lo')], 'use unshare -Urn'
sp.run(['ip','link','set','lo','up'],check=True)
root=Path.cwd()
cfg=json.loads(Path('build/test/routes/speed.json').read_text())
class Web(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        assert self.path=='/__down?bytes=4194304'
        self.send_response(200);self.send_header("Transfer-Encoding","chunked");self.end_headers()
        for i in range(256):self.wfile.write(b'4000\r\n'+bytes(16384)+b'\r\n')
        self.wfile.write(b'0\r\n\r\n')
    def do_POST(self):
        assert self.path=='/__up' and int(self.headers['Content-Length'])==1048576
        assert self.rfile.read(1048576)==bytes(1048576)
        self.send_response(200);self.end_headers()
with tempfile.TemporaryDirectory() as temp:
    os.chdir(temp)
    sp.run(['openssl','req','-new','-x509','-days','1','-nodes','-newkey','rsa:2048','-keyout','key','-out','crt','-subj','/CN=speed.cloudflare.com','-addext','subjectAltName=DNS:speed.cloudflare.com'],check=True,stderr=sp.DEVNULL)
    sp.run(['keytool','-importcert','-file','crt','-keystore','test.p12','-storepass','localtest','-noprompt'],check=True)
    web=http.server.HTTPServer(('127.0.0.1',23944),Web)
    tls=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER);tls.load_cert_chain('crt','key')
    web.socket=tls.wrap_socket(web.socket,server_side=True)
    threading.Thread(target=web.serve_forever,daemon=True).start()
    auth=cfg['inbounds'][-1]
    auth['port']=26341;auth['settings']['accounts'][0]['pass']='local-test-password'
    cfg['inbounds']=[auth]
    cfg['outbounds']=[dict(protocol='freedom',settings=dict(redirect='127.0.0.1:23944',finalRules=[dict(action='allow',ip=['127.0.0.1'])]))]
    box=dict(inbounds=[dict(type='socks',listen='127.0.0.1',listen_port=26341,users=[dict(username='vela',password='local-test-password')])],outbounds=[dict(type='direct')],route=dict(rules=[dict(action='route-options',override_address='127.0.0.1',override_port=23944)]))
    for cmd,config in [([os.environ['XRAY'],'run','-format','json','-c','stdin:'],cfg),([os.environ['BOX'],'run','-c','stdin'],box)]:
        proc=sp.Popen(cmd,stdin=sp.PIPE)
        try:
            proc.stdin.write(json.dumps(config).encode());proc.stdin.close()
            time.sleep(.5)
            sp.run(['java','-Djavax.net.ssl.trustStore=test.p12','-Djavax.net.ssl.trustStorePassword=localtest','-cp',str(root/'build/test/classes')+':'+str(root/'libs/json.jar'),'io.vela.client.SpeedTest'],check=True,timeout=18)
        finally:proc.terminate();proc.wait()
