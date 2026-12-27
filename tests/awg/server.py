"""Simulated AmneziaWG server and plain WireGuard client on both sides of the relay. Needs python3-cryptography."""
import subprocess,sys,hashlib,hmac,os,socket,struct,time,secrets,base64,random
from cryptography.hazmat.primitives.asymmetric.x25519 import X25519PrivateKey as SK,X25519PublicKey as PK
from cryptography.hazmat.primitives.ciphers.aead import ChaCha20Poly1305 as AE
from cryptography.hazmat.primitives.ciphers import Cipher
from cryptography.hazmat.primitives.ciphers.algorithms import ChaCha20
from cryptography.exceptions import InvalidTag
R=lambda k:k.public_key().public_bytes_raw()
def H(*a):return hashlib.blake2s(b''.join(a)).digest()
def mac(k,m):return hashlib.blake2s(m,key=k,digest_size=16).digest()
def hm(k,*a):return hmac.new(k,b''.join(a),hashlib.blake2s).digest()
def kdf(n,k,i):
    t0=hm(k,i);o=[];p=b''
    for j in range(1,n+1):p=hm(t0,p,bytes([j]));o.append(p)
    return o
def non(c):return b'\0'*4+struct.pack('<Q',c)
C0=H(b'Noise_IKpsk2_25519_ChaChaPoly_BLAKE2s');H0=H(C0,b'WireGuard v1 zx2c4 Jason@zx2c4.com')
def rot(v,n):return((v<<n)|(v>>(32-n)))&0xffffffff
def hchacha(key,n16):
    s=list(struct.unpack('<4I',b'expand 32-byte k'))+list(struct.unpack('<8I',key))+list(struct.unpack('<4I',n16))
    def q(a,b,c,d):
        for x,y in((16,12),(8,7)):
            s[a]=(s[a]+s[b])&0xffffffff;s[d]=rot(s[d]^s[a],x);s[c]=(s[c]+s[d])&0xffffffff;s[b]=rot(s[b]^s[c],y)
    for _ in range(10):
        q(0,4,8,12);q(1,5,9,13);q(2,6,10,14);q(3,7,11,15);q(0,5,10,15);q(1,6,11,12);q(2,7,8,13);q(3,4,9,14)
    return struct.pack('<8I',*(s[:4]+s[12:]))
assert hchacha(bytes(range(32)),bytes.fromhex('000000090000004a0000000031415927')).hex()=='82413b4227b27bfed30e42508a877d73a0f9e4d58a74a853c12ec41326d3ecdc'
def xseal(key,n24,pt,ad):return AE(hchacha(key,n24[:16])).encrypt(b'\0'*4+n24[16:],pt,ad)
def chacha(key,n12,d,ctr=0):return Cipher(ChaCha20(key,struct.pack('<I',ctr)+n12),None).encryptor().update(d)

class Peer:
    """Plain WireGuard, or AmneziaWG when awg is set."""
    def __init__(s,sk,pub,psk,awg=None):
        s.sk,s.pub,s.psk,s.awg=sk,pub,psk,awg;s.cookie=None;s.need=False;s.secret=os.urandom(32);s.log=[];s.keys=None;s.c=0
    def T(s,k):
        if not s.awg:return k+1
        a,b=s.awg['h'][k];return random.randint(a,b)
    def macs(s,m):
        s.last=mac(H(b'mac1----',s.pub),m);m+=s.last
        return m+(mac(s.cookie,m) if s.cookie else b'\0'*16)
    def wrap(s,k,m):
        a=s.awg
        if not a:return m
        pre=os.urandom(a['s'][k]);n=16 if k==3 else len(m)
        if a.get('hpk'):m=chacha(a['hpk'],pre[:12],m[:n])+m[n:]
        if a.get('tail') and k<3:m+=os.urandom(random.randint(0,300))
        return pre+m
    def unwrap(s,d):
        a=s.awg
        if not a:
            t=struct.unpack('<I',d[:4])[0]
            return (t-1,d) if t in(1,2,3,4) else (None,d)
        for k,size in enumerate((148,92,64)):
            p=a['s'][k]
            if len(d)==p+size or a.get('tail') and len(d)>p+size:
                m=d[p:p+size]
                if a.get('hpk'):m=chacha(a['hpk'],d[:12],m)
                lo,hi=a['h'][k]
                if lo<=struct.unpack('<I',m[:4])[0]<=hi:return k,m
        p=a['s'][3];m=d[p:]
        if len(m)>=32:
            if a.get('hpk'):m=chacha(a['hpk'],d[:12],m[:16])+m[16:]
            lo,hi=a['h'][3]
            if lo<=struct.unpack('<I',m[:4])[0]<=hi:return 3,m
        return None,d
    def init(s):
        s.e=SK.generate();s.idx=secrets.randbits(32)
        h=H(H0,s.pub);e=R(s.e);c=kdf(1,C0,e)[0];h=H(h,e)
        c,k=kdf(2,c,s.e.exchange(PK.from_public_bytes(s.pub)));es=AE(k).encrypt(non(0),R(s.sk),h);h=H(h,es)
        c,k=kdf(2,c,s.sk.exchange(PK.from_public_bytes(s.pub)));et=AE(k).encrypt(non(0),struct.pack('>QI',2**62+10+int(time.time()),time.time_ns()%10**9),h);h=H(h,et)
        s.ck,s.h=c,h
        return s.wrap(0,s.macs(struct.pack('<II',s.T(0),s.idx)+e+es+et))
    def check(s,m):return m[-32:-16]==mac(H(b'mac1----',R(s.sk)),m[:-32])
    def response(s,m):
        assert s.check(m),'mac1'
        them=struct.unpack('<I',m[4:8])[0];e=m[8:40];h=H(H0,R(s.sk));c=kdf(1,C0,e)[0];h=H(h,e)
        c,k=kdf(2,c,s.sk.exchange(PK.from_public_bytes(e)));st=AE(k).decrypt(non(0),m[40:88],h);assert st==s.pub;h=H(h,m[40:88])
        c,k=kdf(2,c,s.sk.exchange(PK.from_public_bytes(s.pub)));AE(k).decrypt(non(0),m[88:116],h);h=H(h,m[88:116])
        ee=SK.generate();E=R(ee);c=kdf(1,c,E)[0];h=H(h,E)
        c=kdf(1,c,ee.exchange(PK.from_public_bytes(e)))[0];c=kdf(1,c,ee.exchange(PK.from_public_bytes(s.pub)))[0]
        c,t,k=kdf(3,c,s.psk);h=H(h,t);em=AE(k).encrypt(non(0),b'',h)
        r,sd=kdf(2,c,b'');s.keys=(sd,r);s.c=0;s.them=them;s.idx=secrets.randbits(32)
        return s.wrap(1,s.macs(struct.pack('<III',s.T(1),s.idx,them)+E+em))
    def finish(s,m):
        assert s.check(m),'mac1 response'
        s.them,me=struct.unpack('<II',m[4:12]);assert me==s.idx;E=m[12:44];c,h=s.ck,s.h
        c=kdf(1,c,E)[0];h=H(h,E);c=kdf(1,c,s.e.exchange(PK.from_public_bytes(E)))[0];c=kdf(1,c,s.sk.exchange(PK.from_public_bytes(E)))[0]
        c,t,k=kdf(3,c,s.psk);h=H(h,t);AE(k).decrypt(non(0),m[44:60],h)
        sd,r=kdf(2,c,b'');s.keys=(sd,r);s.c=0
    def data(s,p):
        p+=b'\0'*(-len(p)%16);m=struct.pack('<IIQ',s.T(3),s.them,s.c)+AE(s.keys[0]).encrypt(non(s.c),p,b'');s.c+=1
        return s.wrap(3,m)
    def read(s,m):
        i,c=struct.unpack('<IQ',m[4:16]);assert i==s.idx;return AE(s.keys[1]).decrypt(non(c),m[16:],b'')
    def reply(s,m,addr):
        ck=mac(s.secret,addr);n=os.urandom(24)
        return ck,s.wrap(2,struct.pack('<I',s.T(2))+m[4:8]+n+xseal(H(b'cookie--',R(s.sk)),n,ck,m[-32:-16]))

b64=lambda b:base64.b64encode(b).decode()
CONF=os.path.join(os.environ['WORK'],'client.conf')
CASES={
 '1.0':(dict(s=[33,77,0,0],h=[(1234567890,)*2,(2345678901,)*2,(345678901,)*2,(4294967295,)*2]),'Jc = 5\nJmin = 40\nJmax = 90\nS1 = 33\nS2 = 77\nH1 = 1234567890\nH2 = 2345678901\nH3 = 345678901\nH4 = 4294967295\nI1 = \nI2 = '),
 'same sizes':(dict(s=[20,76,104,0],h=[(5,5),(6,6),(7,7),(8,8)]),'Jc = 1\nJmin = 10\nJmax = 10\nS1 = 20\nS2 = 76\nS3 = 104\nH1 = 5\nH2 = 6\nH3 = 7\nH4 = 8'),
 '1.5':(dict(s=[0,0,0,0],h=[(1,1),(2,2),(3,3),(4,4)]),'Jc = 0\nI1 = <b 0xc70000000108ce1bf31eec7d93360000449e227e4596ed7f><r 16><t><rc 5><rd 7><c>\nI3 = <r 1000>'),
 '2.0':(dict(s=[60,61,62,31],h=[(100,2**31),(2**31+1,2**31+500000),(2**31+600000,2**31+900000),(3*10**9,2**32-1)]),'Jc = 4\nJmin = 8\nJmax = 80\nS1 = 60\nS2 = 61\nS3 = 62\nS4 = 31\nH1 = 100-2147483648\nH2 = 2147483649-2147983648\nH3 = 2148083648-2148383648\nH4 = 3000000000-4294967295'),
 '3.0':(dict(s=[122,134,13,13],h=[(1,1),(2,2),(3,3),(4,4)],hpk=1),'Jc = 3\nJmin = 472\nJmax = 1277\nS1 = 122\nS2 = 134\nS3 = 13\nS4 = 13\nH1 = 1\nH2 = 2\nH3 = 3\nH4 = 4\nContentPaddingAddition = 10-50\nRekeyAfterTime = 100-150\nHeaderProtectionKey = %HPK%'),
 '3.1':(dict(s=[16]*4,h=[(1,1),(2,2),(3,3),(4,4)],hpk=1,tail=1),'S1 = 16\nS2 = 16\nS3 = 16\nS4 = 16\nHeaderProtectionKey = %HPK%\nRandomTrailers = on\nDisableCookies = on'),
 '3.1 ranges':(dict(s=[0,0,0,0],h=[(10,2**30),(2**30+1,2**31),(2**31+1,3*2**30),(3*2**30+1,2**32-1)],tail=1),'H1 = 10-1073741824\nH2 = 1073741825-2147483648\nH3 = 2147483649-3221225472\nH4 = 3221225473-4294967295\nRandomTrailers = on'),
}
def udp(p=0):
    s=socket.socket(socket.AF_INET,socket.SOCK_DGRAM);s.bind(('127.0.0.1',p));s.settimeout(2);s.setsockopt(socket.SOL_SOCKET,socket.SO_RCVBUF,1<<22);return s
def run(name,awg,conf):
    awg=dict(awg);cs,ss=SK.generate(),SK.generate();psk=os.urandom(32);hpk=os.urandom(32)
    if awg.get('hpk'):awg['hpk']=hpk
    net=udp();port=net.getsockname()[1]
    text=f'[Interface]\nPrivateKey = {b64(cs.private_bytes_raw())}\nAddress = 10.8.1.2/32\nDNS = 1.1.1.1, 1.0.0.1\nMTU = 1376\n{conf.replace("%HPK%",b64(hpk))}\n\n[Peer]\nPublicKey = {b64(R(ss))}\nPresharedKey = {b64(psk)}\nAllowedIPs = 0.0.0.0/0, ::/0\nEndpoint = 127.0.0.1:{port}\nPersistentKeepalive = 22-30\n'
    open(CONF,'w').write(text)
    pr=subprocess.Popen(['java','-cp',os.environ['CP'],'io.vela.client.RelayMain',CONF],stdin=subprocess.PIPE,stdout=subprocess.PIPE,text=True)
    first=pr.stdout.readline();rp=int(first.split()[0]);relay=('127.0.0.1',rp)
    c=Peer(cs,R(ss),psk);s=Peer(ss,R(cs),psk,awg);app=udp()
    other=udp();other.sendto(os.urandom(148),relay);other.sendto(struct.pack('<I',4)+os.urandom(60),relay);other.sendto(struct.pack('<I',1)+os.urandom(144),relay)
    seen=[]
    def server(want,sock=None):
        while 1:
            d,a=(sock or net).recvfrom(4096);k,m=s.unwrap(d);seen.append((len(d),k))
            if k==want and (k>1 or s.check(m)):return m,a
    app.sendto(c.init(),relay);m,a=server(0);before=[x for x in seen]
    net.sendto(s.response(m),a);d,_=app.recvfrom(4096);c.finish(d);assert d[:4]==b'\2\0\0\0' and len(d)==92
    for n in (0,1,16,100,132-32,1280,1376):
        p=os.urandom(n);app.sendto(c.data(p),relay);m,a=server(3);assert s.read(m)[:n]==p,n
        p=os.urandom(n);net.sendto(s.data(p),a);d,_=app.recvfrom(4096);assert c.read(d)[:n]==p,('down',n)
    # Many sizes: nothing may be taken for a handshake.
    for i in range(400):
        p=os.urandom(16*random.randint(0,86));net.sendto(s.data(p),a);d,_=app.recvfrom(4096);assert c.read(d)[:len(p)]==p,('down',i)
    # An empty packet without the prefix is still understood when there is no key.
    if awg['s'][3] and not awg.get('hpk'):
        q=s.data(b'')[awg['s'][3]:];net.sendto(q,a);d,_=app.recvfrom(4096);assert c.read(d)==b''
    # Server under load: cookie first, then the same client must send a valid mac2.
    app.sendto(c.init(),relay);m,a=server(0);assert m[-16:]==b'\0'*16
    ck,r=s.reply(m,b'addr');net.sendto(b'junk'*30,a);net.sendto(r,a);time.sleep(.15)
    app.sendto(c.init(),relay);m,a=server(0);assert m[-16:]==mac(ck,m[:-16]),'mac2'
    net.sendto(s.response(m),a);d,_=app.recvfrom(4096);c.finish(d)
    app.sendto(c.data(b'x'*16),relay);m,a=server(3);assert s.read(m)==b'x'*16
    # Server starts a handshake itself.
    net.sendto(s.init(),a);d,_=app.recvfrom(4096);assert d[:4]==b'\1\0\0\0' and len(d)==148
    app.sendto(c.response(d),relay);m,a=server(1);s.finish(m)
    net.sendto(s.data(b'y'*32),a);d,_=app.recvfrom(4096);assert c.read(d)==b'y'*32
    # A stranger on this device gets nothing out and nothing back.
    other.sendto(c.data(b'z'*16),relay);other.settimeout(.2)
    try:other.recvfrom(100);assert 0
    except TimeoutError:pass
    net.settimeout(.2)
    try:net.recvfrom(4096);assert 0,'stranger passed'
    except TimeoutError:pass
    # The engine may reopen its socket on a new port.
    app2=udp();app2.sendto(c.init(),relay);net.settimeout(2);m,a=server(0);net.sendto(s.response(m),a);d,_=app2.recvfrom(4096);c.finish(d)
    # Server disappears and comes back.
    net.close()
    for _ in range(5):app2.sendto(c.data(b'q'*16),relay);time.sleep(.03)
    time.sleep(.8);app2.sendto(c.data(b'q'*16),relay);time.sleep(.2)
    net2=udp(port);app2.sendto(c.init(),relay);m,a=server(0,net2);net2.sendto(s.response(m),a);d,_=app2.recvfrom(4096);c.finish(d)
    pr.stdin.write('x\n');pr.stdin.flush();end=pr.stdout.read().strip();pr.wait()
    print('OK ',name,'|',first.strip().split(' ',1)[1],'| before start:',[x[0] for x in before],'|',end)
for n,(a,t) in CASES.items():
    if len(sys.argv)<2 or sys.argv[1]==n:run(n,a,t)
