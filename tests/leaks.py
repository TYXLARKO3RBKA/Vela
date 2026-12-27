"""Measure canary egress only on a private dummy WAN in a fresh namespace."""
import os,subprocess as sp, socket,time,json,signal,fcntl,struct,select
assert socket.if_nameindex()==[(1,'lo')], 'use unshare -Urn'
os.environ['XTABLES_LOCKFILE']=os.path.abspath('build/test/leaks.lock')
def ip(command):sp.check_call(['ip']+command.split())
wan=os.open('/dev/net/tun',os.O_RDWR|os.O_NONBLOCK)
fcntl.ioctl(wan,0x400454ca,struct.pack("16sH",b'wan0',0x1001))
for cmd in ['link set lo up','addr add 192.0.2.2/24 dev wan0','link set wan0 up','route add default dev wan0','-6 addr add 2001:db8:20::2/64 dev wan0 nodad','-6 route add default dev wan0']:ip(cmd)
def attempt(blocked):
    markers={b'VELA-v4',b'VELA-v6',b'vela-dns-a',b'vela-dns-b'}
    seen=set()
    for family,addr,label,suffix in [(socket.AF_INET,'198.51.100.55',b'VELA-v4',b'a'),(socket.AF_INET6,'2001:db8:50::2',b'VELA-v6',b'b')]:
        with socket.socket(family,socket.SOCK_DGRAM) as s:
            for data,port in [(label,25000),(bytes.fromhex('abcd01000001000000000000')+b'\x0avela-dns-'+suffix+b'\x07example\x00\x00\x01\x00\x01',53)]:
                try:s.sendto(data,(addr,port))
                except OSError:
                    if not blocked:raise
    until=time.monotonic()+.5
    while time.monotonic()<until:
        if select.select([wan],[],[],.06)[0]:
            data=os.read(wan,65535)
            seen.update(mark for mark in markers if mark in data)
    assert seen==(set() if blocked else markers),(blocked,seen)
os.chdir('build/desktop/Vela-linux')
attempt(False)
p=sp.Popen(['runtime/bin/java','-cp','Vela.jar:json.jar:yaml.jar','io.vela.client.Desktop','--session',os.getcwd()],stdin=sp.PIPE,stdout=sp.PIPE,text=True)
try:
    p.stdin.write(json.dumps(dict(link='ss://aes-128-gcm:demo@192.0.2.33:4567',rules='',strict=True))+'\n');p.stdin.flush()
    assert p.stdout.readline().strip()=='ACTIVE'
    attempt(True)
    children=list(map(int,sp.check_output(["ps","--ppid",str(p.pid),"-o","pid="]).split()))
    os.kill(max(children),signal.SIGKILL)
    assert p.stdout.readline().strip()=='HOLD'
    attempt(True)
    os.kill(min(children),signal.SIGKILL);p.wait(timeout=10)
    attempt(True)
    sp.run(['sh','unlock-linux'],check=True)
    attempt(False)
    print('PASS synthetic IPv4, IPv6 and two DNS canaries observed only before VPN and after explicit recovery')
finally:
    if p.poll() is None:p.stdin.close();p.wait(timeout=10)
    os.close(wan)
