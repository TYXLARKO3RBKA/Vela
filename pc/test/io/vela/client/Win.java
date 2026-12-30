package io.vela.client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.json.*;

/**
 * The real program on a real Windows: its own cores, the helper with rights, the tunnel and the registry.
 * It changes the network of the computer, so it runs only on a throw-away machine. The server is started here too.
 * Arguments: folder of the program, folder of the data, "check" or "seed".
 */
public final class Win {
    static File log;static Process server;
    static String run(int seconds,String... c)throws Exception{
        Process p=new ProcessBuilder(c).redirectErrorStream(true).start();p.getOutputStream().close();
        StringBuilder out=new StringBuilder();Thread t=new Thread(()->{try{out.append(new String(p.getInputStream().readAllBytes(),StandardCharsets.UTF_8));}catch(IOException e){}});t.start();
        if(!p.waitFor(seconds,TimeUnit.SECONDS)){p.destroyForcibly();return "timeout "+out;}
        t.join(2000);return out.toString().trim();
    }
    static String power(String job)throws Exception{return run(40,Session.power(job).toArray(new String[0]));}
    /** The machines of GitHub have no IPv6, so the server there cannot reach such addresses. The interface thread must go on while a program is waited for. */
    static String web(String... more)throws Exception{
        List<String> c=new ArrayList<>(List.of(Session.WINDOWS?"curl.exe":"curl","-4","-sS","-m","20","-o",Session.WINDOWS?"NUL":"/dev/null","-w","%{http_code}"));c.addAll(List.of(more));c.add("https://www.gstatic.com/generate_204");
        String[] got={null};Thread t=new Thread(()->{try{got[0]=run(30,c.toArray(new String[0]));}catch(Exception e){got[0]=e.toString();}});t.start();
        while(t.isAlive())Checks.turn(50);return got[0];
    }
    static String wait(String job)throws Exception{String[] got={null};Thread t=new Thread(()->{try{got[0]=power(job);}catch(Exception e){got[0]=e.toString();}});t.start();while(t.isAlive())Checks.turn(50);return got[0];}
    static int served()throws IOException{return log.exists()?new String(Files.readAllBytes(log.toPath()),StandardCharsets.UTF_8).split(" accepted ",-1).length-1:0;}

    /** A server with REALITY on this very computer. Its program has another name, so Vela can keep it out of the tunnel. */
    static String serve(File program,File dir)throws Exception{
        dir.mkdirs();String end=Session.WINDOWS?".exe":"";File exe=new File(dir,"server"+end);Files.copy(new File(program,"xray"+end).toPath(),exe.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.COPY_ATTRIBUTES);
        List<String> keys=new ArrayList<>();for(String s:run(20,exe.getPath(),"x25519").split("\\R")){String v=s.substring(s.lastIndexOf(':')+1).trim();if(v.matches("[A-Za-z0-9_-]{43}"))keys.add(v);}
        String me;try(DatagramSocket s=new DatagramSocket()){s.connect(InetAddress.getByName("1.1.1.1"),443);me=s.getLocalAddress().getHostAddress();}
        if(Session.WINDOWS)Files.copy(Path.of(System.getenv("SystemRoot"),"System32","curl.exe"),new File(dir,"direct.exe").toPath(),StandardCopyOption.REPLACE_EXISTING);
        int port=24443;String id=UUID.randomUUID().toString();log=new File(dir,"access.txt");Files.deleteIfExists(log.toPath());
        JSONObject in=new JSONObject().put("listen","0.0.0.0").put("port",port).put("protocol","vless")
            .put("settings",new JSONObject().put("decryption","none").put("clients",new JSONArray().put(new JSONObject().put("id",id).put("flow","xtls-rprx-vision"))))
            .put("streamSettings",new JSONObject().put("network","tcp").put("security","reality").put("realitySettings",new JSONObject().put("dest","127.0.0.1:24444")
                .put("serverNames",new JSONArray().put("www.example.org")).put("privateKey",keys.get(0)).put("shortIds",new JSONArray().put("a1b2c3d4"))));
        // The site behind REALITY is here too, and what the server sends goes straight to the network card. So the server never
        // depends on the tunnel that it serves, and a failure belongs to Vela and not to the test.
        String made=run(20,exe.getPath(),"tls","cert","--domain=www.example.org");
        JSONObject cert=new JSONObject(made.substring(made.indexOf('{'),made.lastIndexOf('}')+1)),mask=new JSONObject().put("listen","127.0.0.1").put("port",24444).put("protocol","vless").put("tag","mask")
            .put("settings",new JSONObject().put("decryption","none").put("clients",new JSONArray().put(new JSONObject().put("id",UUID.randomUUID().toString()))))
            .put("streamSettings",new JSONObject().put("network","tcp").put("security","tls").put("tlsSettings",new JSONObject().put("alpn",new JSONArray().put("h2").put("http/1.1"))
                .put("certificates",new JSONArray().put(new JSONObject().put("certificate",cert.getJSONArray("certificate")).put("key",cert.getJSONArray("key"))))));
        String card=Session.adapter(InetAddress.getByName("1.1.1.1"),443);
        JSONObject cfg=new JSONObject().put("log",new JSONObject().put("loglevel","warning").put("access",log.getPath()).put("error",new File(dir,"error.txt").getPath()))
            .put("inbounds",new JSONArray().put(in).put(mask)).put("outbounds",new JSONArray().put(new JSONObject().put("protocol","freedom")
                .put("streamSettings",new JSONObject().put("sockopt",new JSONObject().put("interface",card)))));
        File file=new File(dir,"server.json");Files.writeString(file.toPath(),cfg.toString());
        server=new ProcessBuilder(exe.getPath(),"run","-c",file.getPath()).redirectErrorStream(true).redirectOutput(new File(dir,"server.txt")).start();Thread.sleep(1500);
        System.out.println("server "+(server.isAlive()?"runs":"FAILED "+Files.readString(new File(dir,"server.txt").toPath())));
        return "vless://"+id+"@"+me+":"+port+"?type=tcp&security=reality&flow=xtls-rprx-vision&sni=www.example.org&fp=chrome&pbk="+keys.get(1)+"&sid=a1b2c3d4#Test%20server";
    }
    /** What the parts say when the traffic does not pass. The keys here live only as long as the machine. */
    private static void look()throws Exception{
        String[] curl={"-sS","-m","8","-o","NUL","-w","%{http_code} %{local_ip} %{remote_ip}"};String dir=log.getParent();
        System.out.println("     left out of the tunnel: "+run(12,dir+"\\direct.exe",curl[0],curl[1],curl[2],curl[3],curl[4],curl[5],curl[6],"https://1.1.1.1/cdn-cgi/trace").replaceAll("\\R"," "));
        System.out.println("     inside: "+run(12,"curl.exe",curl[0],curl[1],curl[2],curl[3],curl[4],curl[5],curl[6],"http://1.1.1.1/").replaceAll("\\R"," "));
        System.out.println("     routes: "+power("Get-NetRoute -DestinationPrefix '0.0.0.0/0'|%{\"$($_.InterfaceAlias) $($_.NextHop) $($_.RouteMetric)+$($_.InterfaceMetric)\"}").replaceAll("\\s*\\R","; "));
        for(String n:new String[]{"error.txt"}){File f=new File(dir,n);String t=f.exists()?Files.readString(f.toPath()):"-";System.out.println("     "+n+": "+t.substring(Math.max(0,t.length()-7000)).replace("\n","\n       "));}
    }
    /** The helper with its own words, which nobody hears when Windows starts it. */
    private static void helper(File program)throws Exception{
        System.out.println("     alive: "+power("Get-CimInstance Win32_Process|Where-Object {$_.Name -match 'java|xray|sing-box|powershell'}|ForEach-Object {\"$($_.ProcessId) $($_.Name) $($_.CommandLine)\"}").replaceAll("(?m)(.{170}).*","$1").replace("\n","\n       "));
        Process p=new ProcessBuilder(System.getProperty("java.home")+"\\bin\\java.exe","-cp",new File(program,"Vela.jar")+";"+new File(program,"lib")+"\\*","io.vela.client.Root",program.getPath()).redirectErrorStream(true).start();
        try(PrintStream o=new PrintStream(p.getOutputStream(),true,"UTF-8")){o.println(Checks.setup());Thread.sleep(6000);o.println("STOP");}
        if(!p.waitFor(20,TimeUnit.SECONDS))p.destroyForcibly();System.out.println("     helper: "+new String(p.getInputStream().readAllBytes(),StandardCharsets.UTF_8).replace("\n","\n       "));
    }
    /** The first question for a name may get lost while Windows notices a new network. What matters is that it works at once after that. */
    private static void reach(String when)throws Exception{
        long at=System.nanoTime();String got=web();if(got.equals("204"))return;
        System.out.println("     "+when+": "+got.replaceAll("\\R"," ")+" after "+(System.nanoTime()-at)/1000000+" ms, by number "+wait("curl.exe -4 -sS -m 10 -o NUL -w '%{http_code}' https://1.0.0.1/cdn-cgi/trace")
            +", name servers "+wait("(Get-DnsClientServerAddress -AddressFamily IPv4|Where-Object ServerAddresses|ForEach-Object {\"$($_.InterfaceAlias)=$($_.ServerAddresses)\"}) -join '; '")+", cached "+wait("(Get-DnsClientCache -Name www.gstatic.com -ErrorAction SilentlyContinue|ForEach-Object {\"$($_.Status) $($_.Data)\"}) -join ', '"));
        String again=web();if(!again.equals("204")){File f=new File(log.getParentFile(),"access.txt");String t=Files.readString(f.toPath());System.out.println("     last served: "+t.substring(Math.max(0,t.length()-900)).replace("\n","\n       "));}
        Checks.same("204",again);
    }
    /** With the lock on, Windows must keep back everything but Vela, and so the answers of this test server too. What counts then
     * is that questions still reach it through the tunnel. */
    private static void carries(String when)throws Exception{
        int before=served();for(int i=0;i<3&&served()==before;i++)web();Checks.yes(served()>before,"nothing came through: "+when);
    }
    static void step(String s)throws Exception{Checks.app().startService(new android.content.Intent(Checks.app(),Tunnel.class).setAction(s));}
    static void until(int seconds,int state)throws Exception{
        long end=System.nanoTime()+seconds*1_000_000_000L;while(Checks.app().state!=state){if(System.nanoTime()>end)throw new AssertionError("wanted "+state+" state="+Checks.app().state+" "+Checks.app().lastError+" ["+TunLine.last+"]");Checks.turn(30);}
    }
    private static final String PROXY="$p=Get-ItemProperty 'HKCU:\\Software\\Microsoft\\Windows\\CurrentVersion\\Internet Settings';\"$($p.ProxyEnable)|$($p.ProxyServer)|$($p.ProxyOverride)\"";

    public static void main(String[] a)throws Exception{
        if(!Session.WINDOWS||!"true".equals(System.getenv("GITHUB_ACTIONS")))throw new IllegalStateException("This check changes the network. It is only for a throw-away Windows machine");
        File program=new File(a[0]).getCanonicalFile(),home=new File(a[1]);Session.folder=program;boolean seed=a[2].equals("seed");
        String link=serve(program,new File(home.getAbsoluteFile().getParentFile(),"vela-server"+(seed?"2":"")));
        Shots.boot(home);Shots.size(1000,700);Shots.window();App app=Desk.app;
        if(seed)link+="\n"+Tour.link(2,"Хельсинки")+"\n"+Tour.link(3,"Франкфурт")+"\n"+Tour.link(4,"Варшава");
        app.acceptBatch(Profile.review(link),false,null);Checks.until("saved",()->!app.busy&&app.data.current()!=null);
        app.prefs.edit().putStringSet("excluded",new HashSet<>(Set.of("server.exe","direct.exe"))).commit();
        if(seed){app.prefs.edit().putInt("updateDaily",2).putBoolean("notified",true).commit();android.content.Context.flush();System.out.println("seeded "+app.data.entries.size());System.exit(0);}

        System.out.println("before: web "+web()+", adapters "+wait("(Get-NetAdapter|Where Status -eq Up).Name -join ','"));
        Checks.check("the vault key is sealed for this account and opens again",()->{
            byte[] raw=Files.readAllBytes(Files.walk(home.toPath()).filter(p->p.toString().endsWith(".key")).findFirst().get());Checks.yes(raw.length>32,"plain key "+raw.length);
            android.security.keystore.KeyBox.install(new File(home,"keys"));app.vault.load();
            for(Path p:Files.walk(home.toPath()).filter(Files::isRegularFile).toList())Checks.yes(!new String(Files.readAllBytes(p),StandardCharsets.ISO_8859_1).contains("reality"),"open link in "+p);
        });
        Checks.check("whole computer: the tunnel comes up and carries the traffic",()->{
            step(Tunnel.START);until(100,App.ON);System.out.println("     "+wait("Get-NetAdapter vela0|Select Name,Status,InterfaceDescription|Format-List|Out-String").replaceAll("\\s+"," "));
            int before=served();String got=web();if(!got.equals("204"))look();Checks.same("204",got);Checks.yes(served()>before,"the request went past the server");
            int count=served();String past=wait("& '"+log.getParent()+"\\direct.exe' -4 -sS -m 15 -o NUL -w '%{http_code}' https://1.0.0.1/cdn-cgi/trace");Checks.same("200",past);
            Checks.yes(!Files.readString(log.toPath()).contains("tcp:1.0.0.1:443"),"a left out program went through the server "+count);
            Checks.yes(wait("(Resolve-DnsName github.com -Type A -DnsOnly|Select -First 1).IPAddress").matches("(?s).*\\d+\\.\\d+.*"),"no names");
            Desk.main.page(0);long end=System.nanoTime()+15_000_000_000L;while(app.rx==0&&System.nanoTime()<end){web();Checks.turn(300);}Checks.yes(app.rx>0,"the counter stands");System.out.println("     rx "+app.rx+" tx "+app.tx);
        });
        Checks.check("the helper starts every time",()->{
            for(int i=0;i<6;i++){if(app.state!=App.OFF)step(Tunnel.STOP);until(60,App.OFF);Checks.turn(800);step(Tunnel.START);until(100,App.ON);}
        });
        Checks.check("a killed core is replaced, the tunnel stays",()->{
            Checks.yes(app.state==App.ON,"not connected");wait("Get-Process xray|Stop-Process -Force");long end=System.nanoTime()+15_000_000_000L;
            while(app.state==App.ON&&System.nanoTime()<end)Checks.turn(30);Checks.yes(app.state!=App.ON,"not noticed");
            Checks.yes(wait("(Get-NetAdapter vela0).Status").contains("Up"),"the tunnel went away");until(60,App.ON);int before=served();Checks.same("204",web());Checks.yes(served()>before,"past the server");
        });
        Checks.check("after a disconnect the usual network is back",()->{
            if(app.state!=App.OFF)step(Tunnel.STOP);until(40,App.OFF);Checks.turn(1500);Checks.yes(!wait("(Get-NetAdapter).Name -join ','").contains("vela0"),"adapter left");
            int before=served();Checks.same("204",web());Checks.same(before,served());Checks.same("0",wait("@(Get-Process xray,sing-box -ErrorAction SilentlyContinue).Count"));
        });
        Checks.check("proxy mode: the system setting is made and given back",()->{
            String old=wait(PROXY);app.prefs.edit().putInt(Host.MODE,1).putBoolean(Host.SYSTEM,true).commit();
            step(Tunnel.START);until(60,App.ON);Checks.turn(3000);String now=wait(PROXY);System.out.println("     "+now);Checks.yes(now.startsWith("1|127.0.0.1:"+ProxyLine.port(app)+"|"),now);
            int before=served();Checks.same("204",web("-x","http://127.0.0.1:"+ProxyLine.port(app)));Checks.yes(served()>before,"past the server");
            step(Tunnel.STOP);until(40,App.OFF);Checks.turn(3000);String back=wait(PROXY);Checks.yes(back.replaceAll("^0?\\|","").equals(old.replaceAll("^0?\\|","")),old+" became "+back);
            app.prefs.edit().putInt(Host.MODE,0).putBoolean(Host.SYSTEM,false).commit();
        });
        Checks.check("the lock of the network holds after a crash and is taken away",()->{
            // First by hand beside a usual tunnel: here a refusal of Windows is seen in words.
            step(Tunnel.START);try{until(100,App.ON);}catch(AssertionError e){helper(program);throw e;}WinLock hand=new WinLock();hand.enable(program);Checks.yes(WinLock.marked(),"no mark");carries("lock");hand.release();Checks.yes(!WinLock.marked(),"mark left");step(Tunnel.STOP);until(60,App.OFF);Checks.turn(1000);
            app.prefs.edit().putBoolean(Host.LOCK,true).commit();step(Tunnel.START);until(100,App.ON);carries("lock");
            // The interface thread stands still here, so Vela cannot repair anything meanwhile.
            power("Get-CimInstance Win32_Process|Where-Object {$_.CommandLine -match 'io.vela.client.Root'}|ForEach-Object {Stop-Process -Id $_.ProcessId -Force};Get-Process sing-box,xray -ErrorAction SilentlyContinue|Stop-Process -Force;Start-Sleep 2");
            String open=run(15,"curl.exe","-4","-sS","-m","6","-o","NUL","-w","%{http_code}","https://1.0.0.1/cdn-cgi/trace"),name=run(15,"curl.exe","-4","-sS","-m","6","-o","NUL","-w","%{http_code}","https://www.gstatic.com/generate_204");
            System.out.println("     while locked: "+open.replaceAll("\\R"," ")+" / "+name.replaceAll("\\R"," "));
            WinLock.off();String after=run(25,"curl.exe","-4","-sS","-m","20","-o","NUL","-w","%{http_code}","https://1.0.0.1/cdn-cgi/trace");
            Checks.yes(open.contains("000")&&name.contains("000"),"traffic went out: "+open+" "+name);Checks.same("200",after);
            if(app.state!=App.OFF)step(Tunnel.STOP);until(60,App.OFF);
            for(int i=1;i<=6;i++){
                step(Tunnel.START);until(100,App.ON);carries("locked tunnel "+i);step(Tunnel.STOP);until(60,App.OFF);Checks.turn(1500);reach("after it "+i);
            }
            app.prefs.edit().putBoolean(Host.LOCK,false).commit();
        });
        Checks.check("the network has a name for the rule",()->{Nets.Net n=Nets.windows(run(20,Nets.command()));System.out.println("     "+n.name+" · id "+!n.id.isEmpty()+" · router "+!n.mac.isEmpty());Checks.yes(!n.name.isEmpty(),"no name");Checks.yes(!n.id.isEmpty(),"no id");});
        Checks.check("start with the system: written and removed",()->{
            for(int i=0;i<5;i++){Autostart.set(true);Checks.yes(Autostart.on(),"not set");Autostart.set(false);Checks.yes(!Autostart.on(),"left");}
            Autostart.set(true);Checks.yes(Autostart.on(),"not set");String s=wait("(Get-ItemProperty 'HKCU:\\Software\\Microsoft\\Windows\\CurrentVersion\\Run').Vela");Checks.yes(s.contains("Vela.cmd\" --hidden"),s);
            Autostart.set(false);Checks.yes(!Autostart.on(),"left");
        });
        server.destroyForcibly();
        System.out.println("windows checks: "+Checks.passed+" passed, "+Checks.bad.size()+" failed "+Checks.bad);System.exit(Checks.bad.isEmpty()?0:1);
    }
}
