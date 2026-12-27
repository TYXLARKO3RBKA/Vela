"""Loopback-only test. Exercises the app outbounds with a SOCKS test inlet in place of Android's TUN."""
import sys,os,subprocess as sp,threading,socket,json,time,tempfile,copy,contextlib,pathlib,http.server
from pathlib import Path
assert len(sys.argv) in (3,5),"loopback.py /path/to/xray /directory/with/test/configs"
xray=os.path.abspath(sys.argv[1])
folder=Path(sys.argv[2]).resolve()
soak=len(sys.argv)==5
if soak:
    if socket.if_nameindex()!=[(1,'lo')]:raise SystemExit('requires a new offline namespace')
    seconds=int(sys.argv[3])
    assert 2<=seconds<=259200
    report=Path(sys.argv[4]).resolve()
    if report.exists():raise SystemExit("report already exists")
def stability(client,server,port):
    start=time.monotonic()
    attempts=failed=gaps=0
    peak=0
    start_utc=time.strftime("%Y-%m-%dT%H:%M:%SZ",time.gmtime())
    prev=start
    while True:
        t=time.monotonic()
        if t-prev>90:gaps+=1
        prev=t
        good=False
        alive=client.poll() is None and server.poll() is None
        if alive:
            probe=sp.run(["curl","--silent","--noproxy","","--socks5-hostname",f"127.0.0.1:{port}","--max-time","5","http://192.0.2.1:8080/"],stdout=sp.PIPE)
            good=probe.returncode==0 and probe.stdout==b"VELA-OK"
        attempts+=1
        if not good:failed+=1
        try:rss=int(Path(f'/proc/{client.pid}/status').read_text().split('VmRSS:')[1].split()[0])
        except (OSError,IndexError):rss=0
        peak=max(peak,rss)
        elapsed=int(time.monotonic()-start)
        state='running' if alive and elapsed<seconds else 'failed' if failed or gaps else 'passed'
        data=dict(scenario="Local Xray VLESS REALITY TCP, simulated peer, no Android",state=state,start_utc=start_utc,updated_utc=time.strftime("%Y-%m-%dT%H:%M:%SZ",time.gmtime()),duration_s=seconds,elapsed_s=elapsed,attempts=attempts,failed=failed,gaps_over_90s=gaps,client_rss_kib=rss,peak_client_rss_kib=peak)
        tmp=report.with_suffix('.pending')
        tmp.write_text(json.dumps(data,indent=2)+'\n')
        os.replace(tmp,report)
        if state!='running':
            if state!='passed':raise RuntimeError('check soak report')
            return
        time.sleep(min(30,seconds-elapsed))
class Respond(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        self.send_response(200)
        self.send_header("Content-Length","7")
        self.end_headers()
        self.wfile.write(b"VELA-OK")
    def log_message(self, *args):pass
def available():
    with socket.socket() as s:
        s.bind(('127.0.0.1',0))
        return s.getsockname()[1]
@contextlib.contextmanager
def run(config,fname):
    file=Path(fname+'.json')
    file.write_text(json.dumps(config))
    with open(fname+'.log','wb') as log:
        proc=sp.Popen([xray,'run','-c',str(file)],stdout=log,stderr=log,env={**os.environ,"SSL_CERT_FILE":str(Path("cert.pem").resolve())})
        try:
            time.sleep(.80)
            if proc.poll() is not None:raise RuntimeError(Path(fname+'.log').read_text()[-800:])
            yield proc
        finally:
            proc.terminate();proc.wait()
def test(i, wrong_name=False):
    profile=json.loads((folder/f'test{i}.json').read_text())
    out=profile["outbounds"][0]
    proto=out["protocol"]; st=out["settings"]; tr=out["streamSettings"]
    if i in (15,16,17,18):
        assert tr["security"]==("tls" if i%2 else "reality") and tr["network"]=="tcp"
        assert ("tcpSettings" in tr)==(i>=17) and bool(st.get("flow"))==(i<=16)
    if wrong_name and "tlsSettings" not in tr: return
    listen=available()
    st.update(address="127.0.0.1",port=listen)
    listenClient=available()
    assert listen!=listenClient
    if "tlsSettings" in tr: tr["tlsSettings"]["serverName"]="different-name.invalid" if wrong_name else "localhost"
    if 'wsSettings' in tr:tr["wsSettings"]["host"]="localhost"
    if 'httpupgradeSettings' in tr:tr["httpupgradeSettings"]["host"]="localhost"
    serverStream=copy.deepcopy(tr)
    if "tlsSettings" in tr: tr["tlsSettings"]["certificates"]=[{"usage":"verify","certificateFile":str(Path("cert.pem").resolve())}]
    if "tlsSettings" in tr:serverStream["tlsSettings"]={"certificates":[{"certificateFile":str(Path("cert.pem").resolve()),"keyFile":str(Path("key.pem").resolve())}],"alpn":["h2","http/1.1"]}
    if proto=='vless':
        serverSettings={"clients":[{"id":st["id"],"flow":st.get("flow","").removesuffix("-udp443")}],"decryption":"none"}
        if tr["security"]=="reality":
            keys=sp.check_output([xray,"x25519"]).decode().splitlines()
            sec=keys[0].split(": ")[-1]
            pub=keys[1].split(": ")[-1]
            reality=tr["realitySettings"]
            reality["password"]=pub
            serverStream["realitySettings"]={"target":"127.0.0.1:"+str(target),"serverNames":[reality["serverName"]],"shortIds":[reality["shortId"]],"privateKey":sec}
    elif proto=='vmess':serverSettings={"clients":[{"id":st["id"]}]}
    elif proto=='trojan':serverSettings={"clients":[{"password":st["password"]}]}
    elif proto=='shadowsocks':serverSettings={"method":st["method"],"password":st["password"],"network":"tcp,udp"}
    elif proto=='hysteria':
        serverSettings={"version":2,"clients":[{"auth":serverStream["hysteriaSettings"].pop("auth")}]}
        serverStream["tlsSettings"]["alpn"]=["h3"]
    else: raise ValueError(proto)
    profile["inbounds"]=[{"listen":"127.0.0.1","port":listenClient,"protocol":"socks","settings":{"auth":"noauth"}}]
    profile["log"]={"loglevel":"debug" if wrong_name else "warning"}
    server={"inbounds":[{"listen":"127.0.0.1","port":listen,"protocol":proto,"settings":serverSettings,"streamSettings":serverStream}],"outbounds":[{"protocol":"freedom","settings":{"finalRules":[{"action":"allow","ip":["127.0.0.1"]}],"redirect":"127.0.0.1:"+str(http.server_port)}}]}
    with run(server,'s') as srv,run(profile,'c') as cli:
        if soak:return stability(cli,srv,listenClient)
        result=sp.run(['curl','-sfS','--noproxy','','--socks5-hostname','127.0.0.1:'+str(listenClient),'--max-time','5','http://192.0.2.1:8080/'],stdout=sp.PIPE,stderr=sp.PIPE)
        if wrong_name:
            if result.returncode==0 or result.stdout==b'VELA-OK':
                raise RuntimeError("accepted a certificate for a different name")
            log=Path("c.log").read_text().lower()
            if "certificate" not in log and "x509" not in log:
                raise RuntimeError("missing certificate refusal: "+log[-280:])
            print("PASS wrong certificate name rejected",proto,tr["network"],tr["security"],flush=True)
            return
        if result.returncode or result.stdout!=b'VELA-OK':
            raise RuntimeError(Path('s.log').read_text()[-700:]+Path('c.log').read_text()[-700:])
        print("PASS",proto,tr["network"],tr["security"],"TCP + HTTP" if "tcpSettings" in tr else st.get("flow",""),flush=True)
http=http.server.HTTPServer(('127.0.0.1',0), Respond)
threading.Thread(target=http.serve_forever,daemon=True).start()
errors=[]
with tempfile.TemporaryDirectory() as temp:
    orig=os.getcwd()
    os.chdir(temp)
    sp.run(['openssl','req','-x509','-newkey','rsa:2048','-nodes','-days','4','-subj','/CN=localhost','-addext','subjectAltName=DNS:localhost','-keyout','key.pem','-out','cert.pem'],check=True,stderr=sp.DEVNULL)
    target=available()
    sim=sp.Popen(["openssl","s_server","-accept","127.0.0.1:"+str(target),"-cert","cert.pem","-key","key.pem","-alpn","h2","-tls1_3","-www","-quiet"],stderr=sp.DEVNULL,stdout=sp.DEVNULL)
    for i in ([16] if soak else [19,20,15,16,17,18,11,12,13,14,0,10,1,2,3,4,5,6,7,8,9]):
        try:
            test(i)
            if not soak:test(i,wrong_name=True)
        except Exception as e:
            print("FAIL",i,e,flush=True);errors.append(i)
    sim.terminate();sim.wait()
    os.chdir(orig)
http.shutdown()
assert not errors,errors
