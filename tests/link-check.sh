#!/bin/bash
# Linux only. All traffic stays inside a disposable network namespace.
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ ${1:-} != isolated ]];then
    exec unshare -Urn bash tests/link-check.sh isolated
fi
ip link set lo up
ip addr add 1.1.1.1/32 dev lo
ip -6 addr add 2606:4700:4700::1111/128 dev lo nodad
d=$(mktemp -d)
trap 'kill ${mock:-} ${core:-} 2>/dev/null || true; rm -rf "$d"' EXIT
base=app/src/main/java/io/vela/client
cp="$d:libs/json.jar:third-party/snakeyaml-2.5.jar"
javac --release 11 -cp "$cp" -d "$d" "$base"/{Profile,Formats,Ovpn,Side,Awg,Crypt,Amnezia,Options,Bridge,Routes,Geo,Benchmark,LinkCheck}.java tests/LinkCheckIT.java
openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj /CN=one.one.one.one -addext "subjectAltName=DNS:one.one.one.one" -keyout "$d/key" -out "$d/crt" 2>/dev/null
keytool -importcert -alias localhost -keystore "$d/store" -file "$d/crt" -storepass changeit -noprompt
java -cp "$cp" io.vela.client.LinkCheckIT config "$d/test.json"
"$XRAY" run -config "$d/test.json" &
core=$!
python3 -u - "$d" <<'PY' &
import socket, ssl, threading, sys
d=sys.argv[1]
def tls(addr):
    ctx=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    ctx.load_cert_chain(d+'/crt',d+'/key')
    with socket.socket(socket.AF_INET6 if ':' in addr else socket.AF_INET) as server:
        server.bind((addr,443))
        server.listen()
        while True:
            client,_=server.accept()
            with ctx.wrap_socket(client,server_side=True): pass
for addr in ('1.1.1.1','2606:4700:4700::1111'):
    threading.Thread(target=tls,args=(addr,),daemon=True).start()
s=socket.socket(socket.AF_INET,socket.SOCK_DGRAM)
s.bind(('127.0.0.1',3478))
index=0
while True:
    data,peer=s.recvfrom(2048)
    index+=1
    assert data[:2]==bytes((0,1)) and int.from_bytes(data[2:4],"big")==len(data)-20
    if index==8 or len(data)>1332: continue
    reply=bytes((1,1,0,0))+data[4:20]
    s.sendto(reply,peer)
    if index==9: s.sendto(reply,peer)
PY
mock=$!
sleep 0.6
java -Djavax.net.ssl.trustStore="$d/store" -Djavax.net.ssl.trustStorePassword=changeit -cp "$cp" io.vela.client.LinkCheckIT run
