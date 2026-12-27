"""Process-name rule with a reachable secondary and deliberately unavailable default."""
import subprocess as sp,socket,json,time,os,threading,http.server
from pathlib import Path
assert socket.if_nameindex()==[(1,'lo')], 'use unshare -Urn'
sp.run(['ip','link','set','lo','up'],check=True)
import sys
manual='--manual' in sys.argv
guard=json.loads(Path('build/test/routes/guard.json').read_text())
if manual:
    guard=json.loads(Path('build/test/routes/manual.json').read_text())
    secondary=guard['outbounds'][-1]
    auth=guard['inbounds'][-1]
    auth['users'][0]['password']='localdemo'
else:
    secondary=guard['outbounds'][0].copy()
    secondary['tag']='app'
    guard['outbounds'].append(secondary)
    guard['route']['rules'].append({'process_name':['curl'],'action':'route','outbound':'app'})
guard['outbounds'][0]['server_port']=25965
port=secondary['server_port']
box={'log':{'disabled':True},'inbounds':[{'type':'shadowsocks','listen':'127.0.0.1','listen_port':port,'method':secondary['method'],'password':secondary['password']}],'outbounds':[{'type':'direct'}],'route':{'rules':[{'action':'route-options','override_address':'127.0.0.1'}]}}
class Echo(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        self.send_response(200);self.end_headers();self.wfile.write(b'vela')
for port in [23494,23495]:
    server=http.server.HTTPServer(('127.0.0.1',port),Echo)
    threading.Thread(target=server.serve_forever,daemon=True).start()
children=[]
try:
    for cfg in [box,guard]:
        p=sp.Popen([os.environ['BOX'],'run','-c','stdin'],stdin=sp.PIPE)
        children.append(p);p.stdin.write(json.dumps(cfg).encode());p.stdin.close();time.sleep(.6)
        assert p.poll()==None
    def curl(port,valid=True):
        args=['--noproxy','*']
        if manual:args=['--noproxy','','--socks5-hostname','127.0.0.1:'+str(auth['listen_port']),'--proxy-user','vela:'+('localdemo' if valid else 'invalid')]
        return sp.run(['curl','-s']+args+['--max-time','3','http://198.51.100.1:%s/'%port],stdout=sp.PIPE).stdout
    assert curl(23494)==b'vela'
    assert curl(23495)!=b'vela'
    if manual:assert curl(23494,False)!=b'vela'
    try:
        with socket.create_connection(('198.51.100.1',23494),timeout=2) as s:
            s.sendall(b'GET / HTTP/1.0\r\n\r\n')
            assert b'vela' not in s.makefile('rb').read()
    except OSError:pass
    print('PASS', 'authenticated SOCKS' if manual else 'process name', 'selected server, isolated default, block precedence')
finally:
    for child in children:child.terminate();child.wait()
