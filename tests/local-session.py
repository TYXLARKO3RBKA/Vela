"""Integration with a fake WAN in a disposable Linux network namespace."""
import os,subprocess as sp, socket,time,json,select,signal
from pathlib import Path
assert socket.if_nameindex()==[(1,'lo')], 'use unshare -Urn'
def ip(args):return sp.check_output(['ip']+args.split(),text=True)
for command in ['link set lo up','tuntap add dev wan0 mode tun','addr add 192.0.2.2/24 dev wan0','link set wan0 up','route add default dev wan0']:
    ip(command)
os.chdir('build/desktop/Vela-linux')
for link in ['ss://aes-128-gcm:demo@192.0.2.33:4567','tuic://ecabc912-0d1d-457e-b15f-6cec016a6944:demo@192.0.2.33:4567?sni=localhost']:
    p=sp.Popen(['runtime/bin/java','-cp','Vela.jar:json.jar:yaml.jar','io.vela.client.Desktop','--session',os.getcwd()],stdin=sp.PIPE,stdout=sp.PIPE,text=True)
    def expect(word):
        assert select.select([p.stdout],[],[],12)[0],word
        val=p.stdout.readline().strip()
        assert val==word,(val,p.poll(),word)
    try:
        p.stdin.write(json.dumps({'link':link,'rules':'block example.org'})+'\n');p.stdin.flush()
        expect('ACTIVE')
        idx=socket.if_nametoindex('vela0')
        assert 'dev vela0' in ip('route get 198.51.100.1')
        children=list(map(int,sp.check_output(["ps","--ppid",str(p.pid),"-o","pid="]).split()))
        assert len(children)==2
        os.kill(max(children),signal.SIGKILL)
        expect('HOLD')
        assert idx==socket.if_nametoindex('vela0')
        assert 'dev vela0' in ip('route get 198.51.100.1')
        expect('ACTIVE')
        assert idx==socket.if_nametoindex('vela0')
        print('PASS',link.split(':')[0],'auto-restart with same TUN')
    finally:
        p.stdin.close();p.wait(timeout=12)
    assert 'dev wan0' in ip('route get 198.51.100.1')
