package io.vela.client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import static io.vela.client.Profile.*;

/**
 * The part with rights. It owns the TUN for the whole session and changes only the workers behind it,
 * so a new server needs no second password and leaves no moment without the tunnel.
 * It takes links, never ready configurations.
 */
final class Keeper implements AutoCloseable {
    static final int SLOTS=1+AppRouter.MAX;
    private final Bridge[] bridges=new Bridge[SLOTS];
    private final Process[] workers=new Process[SLOTS];
    private final Benchmark test=new Benchmark(Ports.bridge()),door=new Benchmark(Ports.bridge());
    private final JSONObject config;
    private final boolean strict,access;
    private final Firewall firewall=new Firewall();
    private final Map<InetAddress,Integer> endpoints=new HashMap<>();
    private final Map<String,String> known=new ConcurrentHashMap<>();
    private final ExecutorService jobs=Executors.newSingleThreadExecutor();
    private final PrintStream out;
    private final WinLock winLock=new WinLock();
    private volatile Process guard;
    private volatile boolean closed,lost;
    private volatile int serial;
    private volatile String adapter="",target="";
    private int fails;

    Keeper(JSONObject r,PrintStream out)throws Exception{
        this.out=out;access=r.optBoolean("access");strict=r.optBoolean("strict");
        if(strict&&!Session.WINDOWS)endpoints.put(InetAddress.getByName(ASK),443);
        for(int i=0;i<SLOTS;i++)bridges[i]=Ports.bridge();
        config=front(bridges,test,door,r);
    }
    private static JSONArray names(JSONArray list)throws Exception{
        JSONArray out=new JSONArray();
        if(list!=null)for(int i=0;i<list.length();i++){
            String s=list.getString(i);if(!s.matches("[^\\p{Cntrl}/\\\\]{1,120}"))throw new IOException("name");
            out.put(s);
        }
        return out;
    }
    /** Rules of the guard. An option the guard does not know can only make it stricter. */
    static JSONObject front(Bridge[] bridges,Benchmark test,Benchmark door,JSONObject r)throws Exception{
        boolean noBypass=r.optBoolean("guard");
        JSONObject cfg=Session.front(bridges[0],new Routes(r.optString("rules")),r.optBoolean("access"));
        cfg.put("dns",Options.desktopDns(r.getString("dns")));
        JSONObject tun=cfg.getJSONArray("inbounds").getJSONObject(0),route=cfg.getJSONObject("route");
        int mtu=r.optInt("mtu",MTU);if(mtu<1280||mtu>9000)throw new IOException("mtu");
        tun.put("mtu",mtu);
        JSONArray outs=cfg.getJSONArray("outbounds"),old=route.getJSONArray("rules"),rules=arr();
        boolean direct=false;for(int i=0;i<outs.length();i++)direct|="direct".equals(outs.getJSONObject(i).optString("tag"));
        if(!direct)outs.put(obj("type","direct","tag","direct"));
        cfg.getJSONArray("inbounds").put(socks("test",test)).put(socks("door",door));
        rules.put(obj("inbound","test","action","route","outbound","proxy"));
        // The only question asked past the tunnel: the address of a VPN server, over HTTPS.
        rules.put(obj("inbound","door","ip_cidr",arr(ASK+"/32"),"port",443,"action","route","outbound","direct"));
        rules.put(obj("inbound","door","action","reject"));
        int ip=r.optInt("ip");
        if(ip==1||ip==2)rules.put(obj("ip_version",ip==1?6:4,"action","reject"));
        JSONArray only=names(r.optJSONArray("only")),except=names(r.optJSONArray("except"));
        if(noBypass&&only.length()+except.length()>0)throw new IOException("guard");
        if(except.length()>0)rules.put(obj("process_name",except,"action","route","outbound","direct"));
        // Names are often asked by a system service, not by the program itself, so DNS never goes direct here.
        // A connection without a known owner stays in the VPN too.
        if(only.length()>0)rules.put(obj("type","logical","mode","and","rules",arr(obj("process_path_regex","."),
            obj("process_name",only,"invert",true),obj("port",arr(53,853),"invert",true)),"action","route","outbound","direct"));
        JSONObject apps=r.optJSONObject("apps");
        if(apps!=null)for(int slot=1;slot<SLOTS;slot++){
            JSONArray list=new JSONArray();
            for(String name:apps.keySet())if(apps.getInt(name)==slot)list.put(name);
            if(list.length()==0)continue;
            outs.put(bridges[slot].outbound().put("tag","app"+slot));
            rules.put(obj("process_name",names(list),"port",53,"action","hijack-dns"));
            rules.put(obj("process_name",names(list),"action","route","outbound","app"+slot));
        }
        for(int i=0;i<old.length();i++){
            JSONObject rule=old.getJSONObject(i);
            if(noBypass&&"direct".equals(rule.optString("outbound"))){rule.remove("outbound");rule.put("action","reject");}
            rules.put(rule);
        }
        route.put("rules",rules);return cfg;
    }
    private static final String ASK="1.1.1.1";
    private static JSONObject socks(String tag,Benchmark b)throws Exception{
        return obj("type","socks","tag",tag,"listen",Bridge.HOST,"listen_port",b.port,"users",arr(obj("username","vela","password",b.secret)));
    }

    // ---- The way to the server -------------------------------------------------
    /** The adapter with the best route, never the tunnel itself. */
    static String route(InetAddress to,List<String> v4,List<String> v6){
        String best=null;long rank=Long.MAX_VALUE;
        if(to instanceof Inet4Address){
            int ip=java.nio.ByteBuffer.wrap(to.getAddress()).getInt();
            for(String row:v4){
                String[] f=row.trim().split("\\s+");if(f.length<8||f[0].equals("Iface")||f[0].equals("vela0"))continue;
                int dest=Integer.reverseBytes((int)Long.parseLong(f[1],16)),mask=Integer.reverseBytes((int)Long.parseLong(f[7],16)),flags=Integer.parseInt(f[3],16);
                if((flags&1)==0||(flags&0x200)!=0||(ip&mask)!=dest)continue;
                long r=((long)(32-Integer.bitCount(mask))<<40)+Long.parseLong(f[6]);if(r<rank){rank=r;best=f[0];}
            }
        }else{
            byte[] ip=to.getAddress();
            for(String row:v6){
                String[] f=row.trim().split("\\s+");if(f.length<10||f[9].equals("vela0")||f[9].equals("lo"))continue;
                int bits=Integer.parseInt(f[1],16);long flags=Long.parseLong(f[8],16);
                if((flags&1)==0||(flags&0x200)!=0)continue;
                boolean hit=true;for(int i=0;i<bits&&hit;i++){int b=Integer.parseInt(f[0].substring(i/8*2,i/8*2+2),16);hit=((b^ip[i/8])&(128>>(i%8)))==0;}
                if(!hit)continue;
                long r=((long)(128-bits)<<40)+Long.parseLong(f[5],16);if(r<rank){rank=r;best=f[9];}
            }
        }
        return best;
    }
    private static String adapter(InetAddress to,int port,boolean held)throws Exception{
        if(!Session.WINDOWS){
            String n=route(to,Files.readAllLines(Path.of("/proc/net/route")),new File("/proc/net/ipv6_route").exists()?Files.readAllLines(Path.of("/proc/net/ipv6_route")):List.of());
            if(n==null)throw new IOException("network");return n;
        }
        // The quick way asks which card would be used now. Right after another session it may still name the old tunnel.
        if(!held)try{String n=Session.adapter(to,port);if(!n.equals("vela0"))return n;}catch(IOException slow){}
        String shell=System.getenv("SystemRoot")+"\\System32\\WindowsPowerShell\\v1.0\\powershell.exe";
        Process p=new ProcessBuilder(shell,"-NoProfile","-NonInteractive","-Command","[Console]::OutputEncoding=[Text.UTF8Encoding]::new($false);"
            +"Get-NetRoute -DestinationPrefix '"+(to instanceof Inet4Address?"0.0.0.0/0":"::/0")+"' | Where-Object {$_.InterfaceAlias -ne 'vela0'} | Sort-Object {$_.RouteMetric+$_.InterfaceMetric} | Select-Object -First 1 -ExpandProperty InterfaceAlias").start();
        if(!p.waitFor(25,TimeUnit.SECONDS)){p.destroyForcibly();throw new IOException("network");}
        String name=new String(p.getInputStream().readAllBytes(),StandardCharsets.UTF_8).trim();
        if(name.isEmpty())throw new IOException("network");return name;
    }
    /** While the tunnel is up the system resolver leads into it. Then the name is asked through the door. */
    private String resolve(Profile p)throws Exception{
        String host=p.host.replace("[","").replace("]","");
        if(host.contains(":")||host.matches("[0-9.]+"))return host;
        String old=known.get(host);if(old!=null&&fails<2)return old;
        String ip;
        if(guard==null)ip=Bridge.resolve(p);
        else{
            ip=null;
            try{for(int type:new int[]{1,28})if(ip==null)ip=ask(host,type);}
            catch(Exception e){if(old==null)throw new UnknownHostException(host);ip=old;}
            if(ip==null)throw new UnknownHostException(host);
        }
        known.put(host,ip);return ip;
    }
    private String ask(String host,int type)throws Exception{
        try(Socket raw=new Socket(Proxy.NO_PROXY);javax.net.ssl.SSLSocket tls=door.socket(raw,"cloudflare-dns.com",InetAddress.getByName(ASK).getAddress(),8000)){
            tls.getOutputStream().write(("GET /dns-query?name="+URLEncoder.encode(IDN.toASCII(host),StandardCharsets.US_ASCII)+"&type="+type+" HTTP/1.1\r\nHost: cloudflare-dns.com\r\nAccept: application/dns-json\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            InputStream in=new BufferedInputStream(tls.getInputStream());
            if(!Benchmark.headers(in).startsWith("HTTP/1.1 200"))throw new IOException();
            return answer(new String(Profile.read(in,65536),StandardCharsets.UTF_8),type);
        }
    }
    static String answer(String body,int type)throws Exception{
        int a=body.indexOf('{'),b=body.lastIndexOf('}');if(a<0||b<a)throw new IOException();
        JSONArray list=new JSONObject(body.substring(a,b+1)).optJSONArray("Answer");
        if(list!=null)for(int i=0;i<list.length();i++){
            JSONObject o=list.getJSONObject(i);String s=o.optString("data");
            if(o.optInt("type")==type&&(type==1?s.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"):s.matches("[0-9a-fA-F:.]+")))return s;
        }
        return null;
    }

    // ---- Workers ---------------------------------------------------------------
    static Profile profile(JSONObject row)throws Exception{
        Profile p=row.optBoolean("plainConsent")?Profile.withConsent(row.getString("link")):Profile.fromVault(row.getString("link"),row.optBoolean("preferHttp"));
        if(p.blocked)throw new IOException("blocked");
        return p;
    }
    static JSONObject row(Profile p)throws Exception{return obj("link",p.link,"plainConsent",p.plain,"preferHttp",p.mode==Profile.Mode.HTTP);}
    /** The entry of a chain is dialed from here. The exit is known only to the entry. */
    static JSONObject worker(Profile p,Profile hop,Bridge b,String ip,String iface,boolean strong)throws Exception{
        JSONObject cfg;
        if(hop!=null){
            Profile exit=p;cfg=new JSONObject(Chain.build(exit.config,hop));
            JSONObject inbound=Session.worker(hop,b,ip,iface);
            cfg.put("inbounds",inbound.getJSONArray("inbounds"));
            JSONObject entry=inbound.getJSONArray("outbounds").getJSONObject(0).put("tag",Chain.TAG);
            JSONArray outs=cfg.getJSONArray("outbounds");
            for(int i=0;i<outs.length();i++)if(Chain.TAG.equals(outs.getJSONObject(i).optString("tag")))outs.put(i,entry);
        }else cfg=Session.worker(p,b,ip,iface);
        if(p.tuic!=null){
            if(p.protocol.equals("AnyTLS"))cfg.getJSONArray("outbounds").getJSONObject(0).getJSONObject("tls").put("min_version",strong?"1.3":"1.2");
        }else{
            cfg.getJSONArray("inbounds").getJSONObject(0).put("tag","tun");Tuning.dropQuic(cfg);
        }
        return cfg;
    }
    private synchronized void drop(){
        for(int i=0;i<SLOTS;i++){Session.terminate(workers[i]);workers[i]=null;}
    }
    private synchronized void spawn(int slot,Profile p,JSONObject cfg)throws Exception{
        if(closed)throw new IOException();
        workers[slot]=Session.spawn(p.tuic==null?"xray":"sing-box",cfg);
    }
    private void use(int n,JSONObject r){
        String step="settings";
        try{
            drop();adapter="";
            // The session before may still be on its way out. Until it is gone, its adapter answers for the network.
            if(guard==null)for(int i=0;i<100&&up();i++)Thread.sleep(100);
            Profile main=profile(r.getJSONObject("main")),hop=r.has("hop")?profile(r.getJSONObject("hop")):null;
            List<Profile> all=new ArrayList<>(List.of(main));
            JSONArray more=r.optJSONArray("apps");if(more!=null)for(int i=0;i<more.length()&&all.size()<SLOTS;i++)all.add(profile(more.getJSONObject(i)));
            JSONObject[] cfg=new JSONObject[all.size()];
            for(int i=0;i<cfg.length;i++){
                Profile p=all.get(i),in=hop!=null&&!hop.id.equals(p.id)?hop:null,dial=in==null?p:in;
                step="address";String ip=resolve(dial);InetAddress to=InetAddress.getByName(ip);step="card";String iface=adapter(to,dial.port,guard!=null);step="settings";
                if(i==0){adapter=iface;target=ip;}
                if(strict&&!Session.WINDOWS)firewall(to,dial.port);
                cfg[i]=worker(p,in,bridges[i],ip,iface,r.optBoolean("strong"));
            }
            if(n!=serial||closed)return;
            // The cores start while the network is still open. Windows may look a new program up on the internet before it
            // lets it run, and behind a tunnel without a core that question would never be answered.
            step="core";
            for(int turn=0;;turn++)try{
                for(int i=0;i<cfg.length;i++)spawn(i,all.get(i),cfg[i]);
                for(int i=0;i<cfg.length;i++){Process w;synchronized(this){w=workers[i];}if(w==null)return;ready(bridges[i],w);}
                break;
            }catch(IOException fell){
                // A core that did not come up gets two more chances. Nothing has been closed or opened for it yet.
                if(turn==2||n!=serial||closed)throw fell;
                drop();Thread.sleep(700);
            }
            if(n!=serial||closed)return;
            step="tunnel";
            if(guard==null){
                start();
                // A second after the new adapter appears, the tunnel looks at the networks again and drops what was opened
                // meanwhile. The first page of the user must not fall into that moment.
                if(Session.WINDOWS)Thread.sleep(1600);
            }
            if(n!=serial||closed)return;
            fails=0;say("ACTIVE "+n);
        }catch(Exception e){
            fails++;drop();
            if(n==serial&&!closed)say("FAIL "+n+" "+(e instanceof UnknownHostException?"dns":"network".equals(e.getMessage())?"network":"lock".equals(e.getMessage())?"lock":step));
            if(guard==null)close();
        }
    }
    /** A slow computer gets more time, as long as the core is alive. */
    private static void ready(Bridge b,Process w)throws Exception{
        for(int i=0;;i++)try{b.ready(w);return;}catch(IOException slow){if(i==3||!w.isAlive())throw slow;}
    }
    private void firewall(InetAddress to,int port)throws Exception{
        Integer old=endpoints.get(to);if(old!=null&&old==port)return;
        endpoints.put(to,port);if(guard!=null)firewall.allow(to,port);
    }
    private static boolean up()throws Exception{return NetworkInterface.getByInetAddress(InetAddress.getByName("172.29.203.1"))!=null;}
    /** The guard is known to the others only when it stands: a try that failed must not look like a tunnel that was lost. */
    private void start()throws Exception{
        if(NetworkInterface.getByName("vela0")!=null)throw new IOException("busy");
        if(strict&&!Session.WINDOWS)firewall.enable(endpoints);
        if(strict&&Session.WINDOWS)try{winLock.prepare();}catch(Exception e){throw new IOException("lock",e);}
        for(int turn=0;turn<(Session.WINDOWS?4:1);turn++){
            if(turn>0)Thread.sleep(1500);
            if(closed)throw new IOException();
            Process g=Session.spawn("sing-box",config);boolean good=false;
            try{
                for(int i=0;i<120&&g.isAlive()&&!closed;i++){
                    if(up()){
                        // The filters let the tunnel through by its number, so on Windows they come after it. No server is contacted yet.
                        if(strict&&Session.WINDOWS)try{winLock.enable(Session.folder);}catch(Exception e){throw new IOException("lock",e);}
                        synchronized(this){if(closed)throw new IOException();guard=g;good=true;}
                        say("TEST "+test.port+" "+test.secret);return;
                    }
                    Thread.sleep(100);
                }
            }finally{if(!good)Session.terminate(g);}
        }
        if(!Session.WINDOWS)firewall.release();
        throw new IOException("tun");
    }
    private synchronized void say(String s){out.println(s);out.flush();}
    private void watch(){
        try{
            for(int tick=0;!closed;tick++){
                Thread.sleep(200);
                if(guard==null)continue;
                if(!guard.isAlive()){lost=true;say("LOST");close();return;}
                boolean dead=false;synchronized(this){for(Process w:workers)dead|=w!=null&&!w.isAlive();}
                // A worker bound to an adapter that no longer leads out is of no use.
                if(!dead&&!Session.WINDOWS&&tick%15==14&&!adapter.isEmpty())
                    try{dead=!adapter(InetAddress.getByName(target),0,true).equals(adapter);}catch(IOException offline){}
                if(dead&&!closed){int n=serial;adapter="";drop();say("DOWN "+n);}
            }
        }catch(InterruptedException e){}catch(Exception e){close();}
    }
    @Override public void close(){
        synchronized(this){if(closed)return;closed=true;}
        drop();Session.terminate(guard);jobs.shutdownNow();
        // After a crash the lock stays, as the user has asked for.
        if(!lost){firewall.release();winLock.release();}
    }
    void serve(BufferedReader in)throws Exception{
        Thread w=new Thread(this::watch,"vela-watch");w.setDaemon(true);w.start();
        Runtime.getRuntime().addShutdownHook(new Thread(()->{if(!closed)lost=true;close();}));
        try{
            for(String line;!closed;){
                line=in.readLine();
                if(line==null){lost=true;break;}
                if(line.equals("STOP"))break;
                int n=Integer.parseInt(line.split(" ",3)[1]);serial=n;
                if(line.startsWith("HOLD ")){adapter="";drop();}
                else if(line.startsWith("USE ")){JSONObject r=new JSONObject(line.split(" ",3)[2]);drop();jobs.execute(()->use(n,r));}
            }
        }finally{close();}
    }
}
