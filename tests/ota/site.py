"""A stand-in for GitHub releases: TLS sites behind a SOCKS proxy that plays the VPN. No external network."""
import datetime,hashlib,ipaddress,json,os,socket,ssl,struct,subprocess,sys,threading
from cryptography import x509
from cryptography.hazmat.primitives import hashes,serialization
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.x509.oid import NameOID
W=os.environ['WORK'];SECRET='s3cret'
APK=os.urandom(5_300_000);SHA=hashlib.sha256(APK).hexdigest()
INFO=dict(package='io.vela.client',code=99,version='9.9.0',minSdk=28,size=len(APK),sha256=SHA,cert='ab'*32,file='Vela-9.9.0.apk',notes=dict(ru='Новые ядра\nСкачай на http://evil.example\nБыстрее',en='New cores'))
log=[];count={};kinds=set()
key=ec.generate_private_key(ec.SECP256R1());name=x509.Name([x509.NameAttribute(NameOID.COMMON_NAME,'Test')]);now=datetime.datetime.now(datetime.timezone.utc)
cert=(x509.CertificateBuilder().subject_name(name).issuer_name(name).public_key(key.public_key()).serial_number(1).not_valid_before(now-datetime.timedelta(1)).not_valid_after(now+datetime.timedelta(2))
 .add_extension(x509.BasicConstraints(True,None),True).add_extension(x509.SubjectAlternativeName([x509.DNSName(n) for n in('github.com','*.githubusercontent.com','evil.example')]),False).sign(key,hashes.SHA256()))
open(W+'/c.pem','wb').write(cert.public_bytes(serialization.Encoding.PEM));open(W+'/k.pem','wb').write(key.private_bytes(serialization.Encoding.PEM,serialization.PrivateFormat.PKCS8,serialization.NoEncryption()))
subprocess.run(['keytool','-importcert','-noprompt','-alias','t','-file',W+'/c.pem','-keystore',W+'/t.p12','-storepass','changeit','-storetype','PKCS12'],check=True,capture_output=True)
ctx=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER);ctx.load_cert_chain(W+'/c.pem',W+'/k.pem')
def http(kind,s):
    head=b''
    while b'\r\n\r\n' not in head:
        d=s.recv(4096)
        if not d:return
        head+=d
    rows=head.decode().split('\r\n');path=rows[0].split()[1];h={r.split(':',1)[0].lower():r.split(':',1)[1].strip() for r in rows[1:] if ':' in r}
    # Java may resolve the name itself and give SOCKS an address, so the site is taken from the request.
    host=h.get('host','').split(':')[0].lower()
    log.append((host,path,h));kinds.add(kind);count[path]=count.get(path,0)+1
    def send(code,extra,body=b''):
        s.sendall((f'HTTP/1.1 {code} X\r\n'+''.join(f'{k}: {v}\r\n' for k,v in extra.items())+'Connection: close\r\n\r\n').encode()+body)
    if host=='github.com':
        repo=path.split('/')[2];file=path.split('/')[-1]
        if repo=='none':return send(404,{'Content-Length':0})
        if repo=='down':return send(503,{'Content-Length':0})
        if repo=='evil':return send(302,{'Location':'https://evil.example/'+file,'Content-Length':0})
        if repo=='plain':return send(302,{'Location':'http://github.com/'+file,'Content-Length':0})
        if repo=='loop':return send(302,{'Location':path,'Content-Length':0})
        if '/latest/' in path:return send(302,{'Location':f'/{path.split("/")[1]}/{repo}/releases/download/v9/{file}','Content-Length':0})
        return send(302,{'Location':f'https://release-assets.githubusercontent.com/{repo}/{file}?sig=abc%2F1','Content-Length':0})
    if host=='evil.example':return send(200,{'Content-Length':4},b'evil')
    repo,file=path.split('?')[0].split('/')[1:3]
    if file=='update.json':
        i=dict(INFO)
        if repo=='broken':i['sha256']='zz'
        if repo=='path':i['file']='../Vela.apk'
        if repo=='huge':i['size']=999999999
        body=json.dumps(i,ensure_ascii=False).encode()
        if repo=='html':body=b'<html>login</html>'
        if repo=='long':body=b' '*20000+body
        if repo=='chunk':return send(200,{'Transfer-Encoding':'chunked'},b'%x\r\n'%len(body)+body+b'\r\n0\r\n\r\n')
        return send(200,{'Content-Length':len(body),'Content-Type':'application/octet-stream'},body)
    data=APK
    if repo=='fake':data=bytes(len(APK)-1)+b'x'
    if repo=='short':data=APK[:-5]
    if repo=='gone':return send(404,{'Content-Length':0})
    at=0;code=200;extra={}
    if 'range' in h and repo!='norange':
        at=int(h['range'][6:-1]);code=206;extra['Content-Range']=f'bytes {at}-{len(data)-1}/{len(data)}'
        if repo=='shift':extra['Content-Range']=f'bytes {at+1}-{len(data)-1}/{len(data)}'
    part=data[at:];extra['Content-Length']=len(part)
    if repo=='cut':part=part[:1_000_000]
    if repo in('norange','shift') and count[path]==1:part=part[:1_000_000]
    if repo=='dead':part=part[:0] if at else part[:300_000]
    send(code,extra,part)
def client(c):
    try:
        c.settimeout(20)
        def need(n):
            d=b''
            while len(d)<n:
                x=c.recv(n-len(d))
                if not x:raise EOFError
                d+=x
            return d
        n=need(2)[1];m=need(n)
        if 0 not in m:
            c.sendall(b'\5\2');need(1);u=need(need(1)[0]);p=need(need(1)[0]);ok=p==SECRET.encode();c.sendall(b'\1'+(b'\0' if ok else b'\1'))
            if not ok:return
        else:c.sendall(b'\5\0')
        v,cmd,_,t=need(4);host=need(need(1)[0]).decode() if t==3 else '.'.join(map(str,need(4)));port=struct.unpack('>H',need(2))[0]
        if port!=443 or t not in(1,3):c.sendall(b'\5\5\0\1'+bytes(6));return
        c.sendall(b'\5\0\0\1'+bytes(6))
        s=ctx.wrap_socket(c,server_side=True);http(t,s)
        try:s.shutdown(socket.SHUT_RDWR)
        except OSError:pass
        s.close()
    except(EOFError,OSError,ssl.SSLError):pass
    finally:c.close()
def serve():
    l=socket.create_server(('127.0.0.1',0),backlog=64);
    def loop():
        while 1:
            c,_=l.accept();threading.Thread(target=client,args=(c,),daemon=True).start()
    threading.Thread(target=loop,daemon=True).start();return l.getsockname()[1]
port=serve()
if 'serve' in sys.argv:
    INFO['cert']=os.environ.get('CERT',INFO['cert']);print(port,flush=True)
    for line in sys.stdin:
        if line.strip()=='log':print(len(log),flush=True)
    sys.exit()
GOOD='Vela 9.9.0 99 %d'%len(APK);bad=0
WANT={'ok':'READY','cut':'READY','norange':'READY','shift':'READY','chunk':'READY','none':'пока не выложено','down':'ошибкой 503','evil':'чужой адрес','plain':'чужой адрес','loop':'непонятный','broken':'непонятный','path':'непонятный','huge':'непонятный','html':'непонятный','long':'непонятный','fake':'повреждённым','short':'не совпадает','gone':'другая версия','dead':'EOF|Exception'}
import re
for way in('vpn','direct'):
    for repo,want in WANT.items():
        log.clear();count.clear();kinds.clear()
        d=f'{W}/{way}-{repo}'
        o=subprocess.run(['java','-Djavax.net.ssl.trustStore='+W+'/t.p12','-Djavax.net.ssl.trustStorePassword=changeit','-Dfile.encoding=UTF-8','-Dstdout.encoding=UTF-8','-cp',os.environ['CP'],'io.vela.client.OtaMain',way,str(port),SECRET,'https://github.com/dev/'+repo,d],capture_output=True,text=True,timeout=90)
        r=o.stdout.strip().split('\n')[-1];ok=re.search(want,r) is not None
        if want=='READY':
            ok&=r.startswith(GOOD) or 'READY' in r
            f=[x for x in (os.listdir(d) if os.path.isdir(d) else []) if x.endswith('.apk')]
            if f:ok&=len(os.listdir(d))==1 and open(d+'/'+f[0],'rb').read()==APK
            else:ok=False
        else:ok&=not os.path.isdir(d) or not any(x.endswith('.apk') for x in os.listdir(d))
        ok&=all(h.get('user-agent')=='Vela' and 'cookie' not in h and 'referer' not in h for _,_,h in log)
        ok&=not any(x[0]=='evil.example' for x in log)
        # The tunnel must get names. An address would mean a DNS request outside of it.
        if way=='vpn':ok&=kinds=={3}
        bad+=not ok
        print('OK ' if ok else 'BAD',way,repo,'|',r[:120],'| requests',len(log),'' if ok else o.stderr[-600:])
sys.exit(bad)
