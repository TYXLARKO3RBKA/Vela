package io.vela.client;

import java.io.*;
import java.net.*;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

/** Desktop version: every core is a process of its own, and a dead one is never replaced silently. */
final class RemoteEngine implements Tunnel.Engine,AutoCloseable {
    private final App app;private final boolean main;
    private volatile Process core,sidecar;private volatile Relay relay;private volatile Line line;private volatile Profile profile;
    private volatile boolean closed;
    RemoteEngine(App app){this(app,CoreService.class);}
    RemoteEngine(App app,Class<? extends CoreService> cls){this.app=app;main=cls==CoreService.class;}
    String prepare(Profile p)throws Exception{return prepare(p,false);}
    private String prepare(Profile p,boolean probe)throws Exception{
        profile=p;Vault.Data data=app.live();Vault.Entry entry=data.entries.get(data.hop);
        boolean first=probe&&entry!=null&&entry.p.id.equals(p.id);
        if(!first){
            String reason=Chain.problem(data,p);
            if(reason!=null){if(probe)throw new IllegalStateException(Chain.HINT);throw new Profile.Problem(reason);}
        }
        // The helper of the system tunnel makes its own configuration from the link.
        if(main&&Host.tun(app))return new Bridge().android();
        if(!first&&!data.hop.isEmpty())return Chain.build(p.config,entry.p);
        if(p.awg!=null){
            relay=new Relay(p.awg,InetAddress.getByName(Bridge.resolve(p)),p.port);return relay.config(p.config);
        }
        if(p.tuic==null)return p.config;
        String address=Bridge.resolve(p);Bridge bridge=Ports.bridge();
        genuine();sidecar=Session.spawn("sing-box",bridge.tuic(p,address,Shield.strong(app.prefs)));
        bridge.ready(sidecar);return bridge.android();
    }
    long probe(Profile p,String site)throws Exception{
        Benchmark b=new Benchmark(Ports.bridge());run(b.standalone(prepare(p,true)));ready(b);
        return request(b,site,true);
    }
    private void ready(Benchmark b)throws Exception{new Bridge(b.port,b.secret).ready(core);}
    /** One HTTPS answer through the core. The time of the last request alone is the ping. */
    static long request(Benchmark b,String site,boolean cold)throws Exception{
        URL u=new URL(site);
        try(Socket raw=new Socket(Proxy.NO_PROXY);javax.net.ssl.SSLSocket tls=b.socket(raw,u.getHost(),null,12000)){
            InputStream in=new BufferedInputStream(tls.getInputStream());
            long at=System.nanoTime();
            tls.getOutputStream().write(("GET "+u.getFile()+" HTTP/1.1\r\nHost: "+u.getHost()+"\r\nUser-Agent: Vela\r\nConnection: close\r\n\r\n").getBytes("US-ASCII"));
            String head=Benchmark.headers(in);
            if(!head.matches("(?s)HTTP/1\\.[01] 2.*"))throw new IOException("invalid status: "+head.split(" ",3)[1]);
            return Math.max(1,(System.nanoTime()-at)/1000000);
        }
    }
    synchronized void run(String config)throws Exception{
        if(closed)throw new InterruptedIOException();
        genuine();core=Session.spawn("xray",new JSONObject(config));
    }
    private static volatile boolean checked;
    /** The cores are signed. They are checked before the first start here and before every start with rights. */
    private static void genuine()throws Exception{if(!checked){CoreUpdate.verify(Session.folder.toPath(),Session.WINDOWS);checked=true;}}
    Process core(){return core;}
    @Override public void start(String config,int fd)throws Exception{
        if(fd<0){
            run(config);JSONObject in=new JSONObject(config).getJSONArray("inbounds").getJSONObject(0);
            new Bridge(in.getInt("port"),"").ready(core);return;
        }
        Line l=Desk.line(fd);if(l==null)throw new IOException("Startup failed");
        line=l;l.use(profile,config,this);
    }
    boolean alive(){return !closed&&core!=null&&core.isAlive()&&(sidecar==null||sidecar.isAlive())&&(relay==null||relay.alive());}
    @Override public boolean active(){Line l=line;return l!=null?l.active():alive();}
    @Override public boolean healthy(){return active();}
    @Override public void stop(){close();}
    @Override public synchronized void close(){
        closed=true;Line l=line;line=null;if(l!=null)l.hold();
        for(Process p:new Process[]{core,sidecar})Session.terminate(p);
        core=sidecar=null;if(relay!=null){relay.close();relay=null;}
    }
    @Override public long measure()throws Exception{
        Line l=line;Benchmark b=l==null?null:l.test();if(b==null)throw new IOException("Startup failed");
        int first=app.probeIndex();
        try{return request(b,App.TEST_URLS[first],false);}
        catch(Exception failed){if(!app.prefs.getBoolean("secondSite",false)||!active()||Thread.currentThread().isInterrupted())throw failed;}
        return request(b,App.TEST_URLS[(first+1)%App.TEST_URLS.length],false);
    }
    @Override public String stats(){Line l=line;return l==null?"":l.stats();}
}
