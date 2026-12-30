package io.vela.client;

import org.json.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import static io.vela.client.Profile.*;

/** Two processes. The guard owns TUN and has no direct fallback for the worker. */
final class Session implements AutoCloseable {
    static final boolean WINDOWS=File.separatorChar=='\\';
    static File folder=new File(".");
    final Bridge bridge;
    final JSONObject guardConfig;
    JSONObject workerConfig,backupConfig,appConfig;
    String backupName,appName;
    Bridge extra;
    volatile Process appWorker;
    final Firewall firewall=new Firewall();
    final Map<InetAddress,Integer> endpoints=new HashMap<>();
    boolean strict,auto,guardLost;
    Benchmark speed;
    Bridge appProxy;
    static void mapApp(JSONObject guard,JSONArray rules,Bridge bridge,Bridge proxy,String name)throws Exception{
        guard.getJSONArray("outbounds").put(bridge.outbound().put("tag","app"));
        if(!name.equals("@manual"))rules.put(obj("process_name",arr(name),"action","route","outbound","app"));
        guard.getJSONArray("inbounds").put(obj("type","socks","tag","manual","listen",Bridge.HOST,"listen_port",proxy.port,
                "users",arr(obj("username","vela","password",proxy.secret))));
        rules.put(obj("inbound","manual","action","route","outbound","app"));
    }
    String workerName;
    volatile Process guard,worker;
    private volatile boolean closed;

    private static final String[] MATCH={"domain_keyword","domain_regex","domain_suffix","domain"};
    /** Fields of one rule that name a site are alternatives for sing-box. */
    private static void sites(JSONObject rule,String code)throws Exception{
        for(Geo.Site s:Geo.sites(code)){
            if(s.type>=0&&s.type<MATCH.length)rule.append(MATCH[s.type],s.value);
        }
    }
    static JSONObject front(Bridge bridge,Routes policy)throws Exception{
        return front(bridge,policy,false);
    }
    static JSONObject front(Bridge bridge,Routes policy,boolean access)throws Exception{
        JSONArray rules=arr(obj("port",53,"action","hijack-dns"));
        if(access)rules.put(obj("port",443,"network","udp","action","reject"));
        rules.put(obj("action","sniff"));
        JSONArray outputs=arr(bridge.outbound());
        boolean direct=false;
        for(Routes.Rule r:policy.rules){
            JSONObject rule=new JSONObject();
            if(Geo.list(r.kind)&&!Geo.known(r.kind,r.value))continue;
            switch(r.kind){
                case "geoip":rule.put("ip_cidr",new JSONArray(Geo.ranges(r.value)));break;
                case "geosite":sites(rule,r.value);break;
                case "ip":rule.put("ip_cidr",arr(r.value));break;
                case "domain":rule.put("domain_suffix",arr(r.value));break;
                default:rule.put("network",r.kind).put("port",Integer.parseInt(r.value));
            }
            if(r.action.equals("block"))rule.put("action","reject");
            else rule.put("action","route").put("outbound",r.action.equals("vpn")?"proxy":"direct");
            direct|=r.action.equals("direct");
            rules.put(rule);
        }
        if(direct)outputs.put(obj("type","direct","tag","direct"));
        JSONObject tun=obj("type","tun","interface_name","vela0","address",arr("172.29.203.1/30","fd67:7665:6c61::1/126"),
            "mtu",MTU,"auto_route",true,"strict_route",true,"stack","gvisor");
        return obj("log",obj("disabled",true),"inbounds",arr(tun),"outbounds",outputs,
            "dns",obj("servers",arr(obj("type","https","tag","remote","server","1.1.1.1","detour","proxy"))),
            "route",obj("auto_detect_interface",true,"rules",rules,"final","proxy"));
    }
    static String adapter(InetAddress endpoint,int port)throws Exception{
        NetworkInterface nic;
        try(DatagramSocket socket=new DatagramSocket()){
            socket.connect(endpoint,port);
            nic=NetworkInterface.getByInetAddress(socket.getLocalAddress());
        }
        if(nic==null||nic.isLoopback())throw new IOException();
        if(!WINDOWS)return nic.getName();
        // Windows Java uses synthetic names. Go uses the alias of the adapter.
        String shell=System.getenv("SystemRoot")+"\\System32\\WindowsPowerShell\\v1.0\\powershell.exe";
        Process ps=new ProcessBuilder(shell,"-NoProfile","-NonInteractive","-Command",
            "[Console]::OutputEncoding=[Text.UTF8Encoding]::new($false); (Get-NetAdapter -IncludeHidden -InterfaceIndex "+nic.getIndex()+").Name").start();
        if(!ps.waitFor(25,TimeUnit.SECONDS)){ps.destroyForcibly();throw new IOException();}
        String name=new String(ps.getInputStream().readAllBytes(),StandardCharsets.UTF_8).trim();
        if(name.isEmpty()||ps.exitValue()!=0)throw new IOException();
        return name;
    }
    /**
     * Windows gives a program one line, and quotes inside a script get lost on the way there.
     * The encoded form has none, so paths with spaces and scripts with quotes arrive unchanged.
     */
    static List<String> power(String script){
        return List.of(System.getenv("SystemRoot")+"\\System32\\WindowsPowerShell\\v1.0\\powershell.exe","-NoLogo","-NoProfile","-NonInteractive","-EncodedCommand",
            Base64.getEncoder().encodeToString(("$ProgressPreference='SilentlyContinue';"+script).getBytes(StandardCharsets.UTF_16LE)));
    }
    static JSONObject worker(Profile p,Bridge bridge,String ip,String iface)throws Exception{
        // The relay for AmneziaWG and a changing port exist only on Android.
        if(p.awg!=null||p.tuic!=null&&p.tuic.contains("\"server_ports\""))throw new IOException("Not supported on this system");
        if(p.tuic!=null){
            JSONObject cfg=bridge.tuic(p);
            Bridge.dialer(cfg,p).put("server",ip).put("bind_interface",iface);
            return cfg;
        }
        JSONObject cfg=new JSONObject(p.config);
        JSONObject ss=obj("listen",Bridge.HOST,"port",bridge.port,"protocol","shadowsocks","settings",
            obj("network","tcp,udp","method",Bridge.METHOD,"password",bridge.secret));
        cfg.put("inbounds",arr(ss));
        JSONObject out=cfg.getJSONArray("outbounds").getJSONObject(0);
        JSONObject settings=out.getJSONObject("settings");
        if("wireguard".equals(out.getString("protocol"))){
            settings.getJSONArray("peers").getJSONObject(0).put("endpoint",(ip.contains(":")?"["+ip+"]":ip)+":"+p.port);
        }else settings.put("address",ip);
        if(!out.has("streamSettings"))out.put("streamSettings",new JSONObject());
        out.getJSONObject("streamSettings").put("sockopt",obj("interface",iface));
        return cfg;
    }
    Session(Profile p,Routes routes,boolean access)throws Exception{
        InetAddress endpoint=InetAddress.getByName(p.host);
        String iface=adapter(endpoint,p.port);
        endpoints.put(endpoint,p.port);
        bridge=new Bridge();
        guardConfig=front(bridge,routes,access);
        workerConfig=worker(p,bridge,endpoint.getHostAddress(),iface);
        workerName=p.tuic==null?"xray":"sing-box";
    }
    JSONObject routeProfile(Profile p,Bridge b)throws Exception{
        if(p.blocked||p.plain)throw new IOException();
        InetAddress ip=InetAddress.getByName(p.host);
        if(strict&&endpoints.containsKey(ip)&&endpoints.get(ip)!=p.port)throw new IOException();
        endpoints.put(ip,p.port);
        return worker(p,b,ip.getHostAddress(),adapter(ip,p.port));
    }
    void options(JSONObject req,Profile main)throws Exception{
        strict=req.optBoolean("strict",false);
        if(strict&&WINDOWS)throw new IOException();
        if(!req.optString("dns").isEmpty())guardConfig.put("dns",Options.desktopDns(req.getString("dns")));
        JSONObject route=guardConfig.getJSONObject("route");JSONArray rules=route.getJSONArray("rules");
        JSONArray ordered=arr();
        if(req.optBoolean("speed",false)){
            speed=new Benchmark();
            guardConfig.getJSONArray("inbounds").put(obj("type","socks","tag","test","listen",Bridge.HOST,"listen_port",speed.port,
                "users",arr(obj("username","vela","password",speed.secret))));
            ordered.put(obj("inbound","test","action","route","outbound","proxy"));
        }
        for(int i=0;i<rules.length();i++)ordered.put(rules.get(i));
        if(!req.optString("app").isEmpty()){
            String name=req.getString("app");
            if(!name.equals("@manual")&&!name.matches("[a-zA-Z0-9._+ -]{1,100}"))throw new IOException();
            Profile target=Profile.parse(req.getString("target"));
            extra=new Bridge();appConfig=routeProfile(target,extra);appName=target.tuic==null?"xray":"sing-box";
            if(req.optBoolean("manual",false)){
                appProxy=new Bridge();mapApp(guardConfig,ordered,extra,appProxy,name);
            }else{
                guardConfig.getJSONArray("outbounds").put(extra.outbound().put("tag","app"));
                ordered.put(obj("process_name",arr(name),"action","route","outbound","app"));
            }
        }
        route.put("rules",ordered);
        if(!main.plain&&!req.optString("backup").isEmpty()){
            Profile backup=Profile.parse(req.getString("backup"));
            backupConfig=routeProfile(backup,bridge);backupName=backup.tuic==null?"xray":"sing-box";
            auto=speed!=null;
        }
    }
    static Process spawn(String name,JSONObject config)throws Exception{
        String exe=new File(folder,name+(WINDOWS?".exe":"")).getCanonicalPath();
        ProcessBuilder pb=name.equals("xray")?new ProcessBuilder(exe,"run","-format","json","-c","stdin:"):
            new ProcessBuilder(exe,"run","-c","stdin");
        pb.directory(folder);pb.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
        Process child=pb.start();
        try(OutputStream s=child.getOutputStream()){
            s.write(config.toString().getBytes(StandardCharsets.UTF_8));
        }catch(Exception e){terminate(child);throw e;}
        return child;
    }
    static void terminate(Process p){
        if(p==null||!p.isAlive())return;
        p.destroy();
        try{if(!p.waitFor(3,TimeUnit.SECONDS))p.destroyForcibly().waitFor(3,TimeUnit.SECONDS);}
        catch(InterruptedException e){p.destroyForcibly();Thread.currentThread().interrupt();}
    }
    synchronized void startGuard()throws Exception{
        if(closed||NetworkInterface.getByName("vela0")!=null)throw new IOException();
        if(strict)firewall.enable(endpoints);
        try{guard=spawn("sing-box",guardConfig);}catch(Exception failed){firewall.release();throw failed;}
    }
    synchronized void startWorker()throws Exception{
        if(closed||!guard.isAlive())throw new IOException();
        if(appConfig!=null)appWorker=spawn(appName,appConfig);
        worker=spawn(workerName,workerConfig);
    }
    @Override public synchronized void close(){
        closed=true;terminate(worker);terminate(appWorker);terminate(guard);
        if(!guardLost)firewall.release();
    }
    void supervise()throws Exception{
        startGuard();
        for(int i=0;i<100&&guard.isAlive();i++){
            boolean found=false;
            for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces()))
                if(n.isUp()&&Collections.list(n.getInetAddresses()).contains(InetAddress.getByName("172.29.203.1"))){found=true;break;}
            if(found)break;
            Thread.sleep(100);
            if(i==99)throw new IOException();
        }
        int failures=0;
        while(!closed&&guard.isAlive()){
            long since=System.nanoTime();
            try{
                startWorker();
                bridge.ready(worker);
                if(extra!=null)extra.ready(appWorker);
                if(speed!=null)System.out.println("TEST "+speed.port+" "+speed.secret);
                if(appProxy!=null)System.out.println("APP "+appProxy.port+" "+appProxy.secret);
                System.out.println("ACTIVE");
                int misses=0;long next=System.nanoTime()+10_000_000_000L;
                while(!closed&&guard.isAlive()&&worker.isAlive()&&(extra==null||appWorker.isAlive())){
                    Thread.sleep(150);
                    if(auto&&System.nanoTime()>=next){
                        next=System.nanoTime()+30_000_000_000L;
                        try(Socket raw=new Socket();javax.net.ssl.SSLSocket tls=speed.socket(raw,"connectivitycheck.gstatic.com")){misses=0;}
                        catch(Exception lost){if(++misses>=3)break;}
                    }
                }
            }catch(IOException unavailable){
                // TUN stays up even if the worker cannot be started.
            }finally{terminate(worker);terminate(appWorker);}
            if(closed||!guard.isAlive())break;
            System.out.println("HOLD");
            if(auto){
                JSONObject cfg=backupConfig;backupConfig=workerConfig;workerConfig=cfg;
                String name=backupName;backupName=workerName;workerName=name;
                System.out.println("SWITCH");
            }
            if(System.nanoTime()-since>30_000_000_000L)failures=0;
            int seconds=Math.min(30,2<<Math.min(4,failures++));
            for(int i=0;i<seconds*10&&!closed&&guard.isAlive();i++)Thread.sleep(100);
        }
        if(!closed){guardLost=true;throw new IOException();}
    }
    static void serve()throws Exception{
        CoreUpdate.verify(folder.toPath(),WINDOWS);
        BufferedReader in=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8));
        JSONObject request=new JSONObject(in.readLine());
        String link=request.getString("link");
        Profile profile=request.optBoolean("plainConsent",false)?Profile.withConsent(link):Profile.parse(link);
        try(Session session=new Session(profile,new Routes(request.getString("rules")),request.optBoolean("access",false))){
            session.options(request,profile);
            Runtime.getRuntime().addShutdownHook(new Thread(()->{
                if(!session.closed)session.guardLost=true;
                session.close();
            }));
            Thread stop=new Thread(()->{
                try{if(!"STOP".equals(in.readLine()))session.guardLost=true;}catch(IOException ignored){session.guardLost=true;}
                session.close();
            });
            stop.setDaemon(true);stop.start();
            session.supervise();
        }
    }
}
