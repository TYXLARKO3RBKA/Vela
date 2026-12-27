"""Fresh Linux namespace only. Test app routing, automatic fallback, full guard crash and explicit unlock."""
import os,subprocess as sp, socket,time,json,select,signal,sys
assert socket.if_nameindex()==[(1,'lo')], 'use unshare -Urn'
os.environ['XTABLES_LOCKFILE']=os.path.abspath('build/test/xtables.lock')
def ip(args):return sp.check_output(['ip']+args.split(),text=True)
for command in ['link set lo up','tuntap add dev wan0 mode tun','addr add 192.0.2.2/24 dev wan0','link set wan0 up','route add default dev wan0']:
    ip(command)
os.chdir('build/desktop/Vela-linux')
def locked():
    return all(sp.run(['/usr/sbin/'+cmd,'-C','OUTPUT','-j','VELA3_LOCK'],stderr=sp.DEVNULL).returncode==0 for cmd in ['iptables-nft','ip6tables-nft'])
for crash in [False,True]:
    p=sp.Popen(['runtime/bin/java','-cp','Vela.jar:json.jar:yaml.jar','io.vela.client.Desktop','--session',os.getcwd()],stdin=sp.PIPE,stdout=sp.PIPE,text=True)
    def expect(word):
        val=p.stdout.readline().strip()
        assert val.split(' ')[0]==word,(word,p.poll())
        return val
    try:
        req=dict(link='ss://aes-128-gcm:demo@192.0.2.33:4567',rules='block example.org',strict=True,manual=True,app='curl',target='ss://aes-128-gcm:demo@192.0.2.34:4567',dns='tls://1.1.1.1',speed=True,backup='anytls://example@192.0.2.35:443?sni=example.org')
        p.stdin.write(json.dumps(req)+'\n');p.stdin.flush()
        test=expect('TEST');expect('APP');expect('ACTIVE')
        assert locked()
        idx=socket.if_nametoindex('vela0')
        def children():return list(map(int,sp.check_output(["ps","--ppid",str(p.pid),"-o","pid="]).split()))
        assert len(children())==3,children()
        if crash:
            os.kill(min(children()),signal.SIGKILL)
            p.wait(timeout=12)
            assert locked() and 'dev wan0' in ip('route get 198.51.100.1')
            sp.run(['sh','unlock-linux'],check=True);print('PASS Linux guard loss, IPv4/IPv6 firewall survives; recovery script',flush=True)
        else:
            for i in range(int(os.environ.get("CYCLES","2"))):
                os.kill(max(children()),signal.SIGKILL)
                expect('HOLD');expect('SWITCH');expect('TEST');expect('APP');expect('ACTIVE')
                assert locked() and idx==socket.if_nametoindex('vela0')
                print('PASS automatic switch, protected TUN and per-process worker',i+1,flush=True)
            p.stdin.write("STOP\n");p.stdin.flush();p.wait(timeout=11)
        assert not locked()
    finally:
        if p.poll()==None:p.stdin.close();p.wait(timeout=12)
