package io.vela.client;

import android.os.SystemClock;
import java.net.*;
import java.util.*;
import java.util.function.BiConsumer;

/** Looks for another entry of a chain while the tunnel stays open, so nothing goes past it. Started only by the user. */
final class Rescue {
    static final int MOST=8;
    private static final long READY=15000;
    private final App app;private final Tunnel tunnel;private final String before;
    private final List<Vault.Entry> left;private final BiConsumer<Integer,Vault.Entry> tell;
    private int tried;private boolean over;
    static final int TRYING=0,FOUND=1,NOTHING=2,STOPPED=3;
    /** Entries that can carry this exit. The known and fast ones come first, one per host. */
    static List<Vault.Entry> candidates(Vault.Data d,Map<String,Long> ping){
        Vault.Entry exit=d.current();List<Vault.Entry> out=new ArrayList<>();if(exit==null)return out;
        Set<String> hosts=new HashSet<>();Vault.Entry old=d.entries.get(d.hop);if(old!=null)hosts.add(old.p.host.toLowerCase(Locale.ROOT));
        List<Vault.Entry> all=new ArrayList<>(d.entries.values());
        all.sort(Comparator.comparingLong(e->{Long ms=ping.get(e.id);return ms==null?5000:ms<0?90000:ms;}));
        for(Vault.Entry e:all)if(!e.p.blocked&&!e.p.plain&&Chain.fits(e.p)&&!Chain.same(e.p,exit.p)&&hosts.add(e.p.host.toLowerCase(Locale.ROOT)))out.add(e);
        return out.size()>MOST?new ArrayList<>(out.subList(0,MOST)):out;
    }
    Rescue(App a,BiConsumer<Integer,Vault.Entry> tell){app=a;tunnel=a.tunnel;before=a.data.hop;left=candidates(a.data,a.ping);this.tell=tell;}
    int count(){return left.size();}
    void start(){next();}
    void stop(){if(!over)finish(STOPPED,null);}
    private boolean mine(){return !over&&app.tunnel==tunnel&&tunnel!=null&&app.state!=App.OFF&&app.state!=App.STOPPING;}
    private void next(){
        if(over)return;
        if(!mine()){finish(STOPPED,null);return;}
        if(tried==left.size()){finish(NOTHING,null);return;}
        Vault.Entry e=left.get(tried++);tell.accept(TRYING,e);
        if(!tunnel.chain(e.id)){next();return;}
        poll(e,SystemClock.elapsedRealtime()+READY);
    }
    private void poll(Vault.Entry e,long end){
        app.ui.postDelayed(()->{
            if(over)return;if(!mine()){finish(STOPPED,null);return;}
            Benchmark b=app.state==App.ON||app.state==App.VERIFY||app.state==App.UNREACHABLE?tunnel.speed:null;
            if(b==null){if(SystemClock.elapsedRealtime()>end)next();else poll(e,end);return;}
            String site=app.probe();
            new Thread(()->{boolean ok=answers(b,site);app.ui.post(()->{if(over)return;if(ok&&mine())finish(FOUND,e);else next();});},"vela-rescue").start();
        },400);
    }
    static boolean answers(Benchmark b,String site){
        try{
            URL u=new URL(site);
            try(Benchmark.Lease l=b.open();Socket raw=new Socket(Proxy.NO_PROXY);javax.net.ssl.SSLSocket tls=b.socket(raw,u.getHost(),null,8000)){
                tls.getOutputStream().write(("GET "+u.getFile()+" HTTP/1.1\r\nHost: "+u.getHost()+"\r\nUser-Agent: Vela\r\nConnection: close\r\n\r\n").getBytes("US-ASCII"));
                return Benchmark.headers(tls.getInputStream()).matches("(?s)HTTP/1\\.[01] 2.*");
            }
        }catch(Exception|LinkageError e){return false;}
    }
    private void finish(int how,Vault.Entry e){
        boolean alive=mine();over=true;
        // Without a better one the old entry returns. The chain is never dropped silently.
        if(how!=FOUND&&alive&&!app.data.hop.equals(before))tunnel.chain(before);
        tell.accept(how,e);
    }
}
