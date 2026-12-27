"""Loopback-only test for explicit opt-in, using synthetic data."""
from pathlib import Path
import os,json,socket,subprocess as sp,threading,time,http.server
assert socket.if_nameindex()==[(1,'lo')], 'use unshare -Urn'
sp.run(['ip','link','set','lo','up'],check=True)
cfg=json.loads(Path('build/test/routes/open.json').read_text())
out=cfg['outbounds'][0]
assert out['streamSettings']['security']=='none'
assert out['settings']['encryption']=='none'
cfg['inbounds']=[dict(protocol='socks',listen='127.0.0.1',port=23493,settings=dict(auth='noauth'))]
class Echo(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        self.send_response(200);self.end_headers();self.wfile.write(b'vela')
server=http.server.HTTPServer(('127.0.0.1',23494),Echo)
threading.Thread(target=server.serve_forever,daemon=True).start()
peer=dict(log=dict(loglevel='none'),inbounds=[dict(listen='127.0.0.1',port=23492,protocol='vless',
    settings=dict(clients=[dict(id=out['settings']['id'])],decryption='none'))],
    outbounds=[dict(protocol='freedom',settings=dict(finalRules=[dict(action='allow',ip=['127.0.0.1'])],redirect='127.0.0.1:23494'))])
children=[]
try:
    for obj in [peer,cfg]:
        proc=sp.Popen([os.environ['XRAY'],'run','-format','json','-c','stdin:'],stdin=sp.PIPE)
        children.append(proc)
        proc.stdin.write(json.dumps(obj).encode());proc.stdin.close()
    time.sleep(.5)
    body=sp.check_output(['curl','-sfS','--noproxy','','--socks5-hostname','127.0.0.1:23493','--max-time','5','http://192.0.2.1:8080/'])
    assert body==b'vela'
    print('PASS explicit opt-in VLESS transport')
finally:
    for p in children:p.terminate();p.wait()
