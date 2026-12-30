package io.vela.client;

import android.net.VpnService;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

final class TunLine implements Line {
    /** Has a text for the user. */
    static final class Refused extends IOException {Refused(String s){super(s);}}
    private static final long BOOT=120;
    private final App app;private final int number;
    private final Process child;private final Socket link;private final PrintStream out;
    private final BlockingQueue<String> answers=new LinkedBlockingQueue<>();
    private volatile Benchmark test;private volatile boolean closed,live,ready;
    private volatile int serial;
    /** The step where the helper gave up: address, card, core, tunnel, lock. */
    static volatile String last="";
    private long[] seen={0,0};private WindowsCount count;

    TunLine(App app,int number,VpnService.Builder b)throws Exception{
        this.app=app;this.number=number;
        Tuning t=app.tunnel==null?Tuning.read(app):app.tunnel.tuning;
        JSONObject r=Profile.obj("mtu",b.mtu,"ip",b.v4&&b.v6?0:b.v4?1:2,"rules",app.live().routes,"access",app.live().access,
            "guard",t.guard,"strict",app.prefs.getBoolean(Host.LOCK,false),
            "dns",t.resolver.isEmpty()?"https://"+(b.dns.contains(":")?"["+b.dns+"]":b.dns)+"/dns-query":t.resolver,
            "only",new JSONArray(b.only),"except",new JSONArray(b.except));
        JSONObject apps=new JSONObject();List<String> ids=targets(app);
        for(Map.Entry<String,String> e:app.live().apps.entrySet())if(ids.contains(e.getValue()))apps.put(e.getKey(),1+ids.indexOf(e.getValue()));
        r.put("apps",apps);
        File jre=new File(System.getProperty("java.home"),Session.WINDOWS?"bin\\javaw.exe":"bin/java");
        List<String> cmd=new ArrayList<>(List.of(jre.getPath(),"-Xmx96m","-XX:+UseSerialGC","-cp",System.getProperty("java.class.path"),Root.class.getName(),Session.folder.getCanonicalPath()));
        String helper=System.getProperty("vela.helper");
        InputStream in;
        if(helper!=null){// Tests only. It gives no rights, it only replaces the program that asks for them.
            child=new ProcessBuilder(helper.split("\\|")).redirectError(ProcessBuilder.Redirect.DISCARD).start();link=null;in=child.getInputStream();out=stream(child.getOutputStream());
        }else if(!Session.WINDOWS){
            if(new File("/usr/bin/pkexec").canExecute())cmd.add(0,"/usr/bin/pkexec");
            else throw new Refused("Для VPN на весь компьютер нужен polkit (pkexec). Установи его или включи режим прокси");
            absolute(cmd);
            child=new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();link=null;in=child.getInputStream();out=stream(child.getOutputStream());
        }else{
            absolute(cmd);
            byte[] raw=new byte[24];SecureRandom rnd=new SecureRandom();rnd.nextBytes(raw);String one=Base64.getUrlEncoder().encodeToString(raw);rnd.nextBytes(raw);String two=Base64.getUrlEncoder().encodeToString(raw);
            Path note=Files.createTempFile(app.getCacheDir().toPath(),"helper",".txt");
            try(ServerSocket s=new ServerSocket(0,1,InetAddress.getByName(Bridge.HOST))){
                Files.writeString(note,s.getLocalPort()+" "+one+" "+two);cmd.add(note.toString());
                StringBuilder args=new StringBuilder();for(String c:cmd.subList(1,cmd.size()))args.append(args.length()==0?"":" ").append('"').append(c).append('"');
                String job="$ErrorActionPreference='Stop';Start-Process -FilePath '"+cmd.get(0).replace("'","''")+"' -ArgumentList '"+args.toString().replace("'","''")+"' -WorkingDirectory '"+Session.folder.getCanonicalPath().replace("'","''")+"' -Verb RunAs -WindowStyle Hidden";
                child=new ProcessBuilder(Session.power(job)).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
                if(!child.waitFor(BOOT,TimeUnit.SECONDS)||child.exitValue()!=0)throw new Refused("Windows не дала права администратора. Подтверди запрос или включи режим прокси");
                Socket got=null;long end=System.nanoTime()+20_000_000_000L;
                while(got==null){
                    s.setSoTimeout((int)Math.max(1,(end-System.nanoTime())/1000000));Socket c;
                    try{c=s.accept();}catch(SocketTimeoutException e){throw new Refused("Служебный процесс Vela не запустился");}
                    c.setSoTimeout(3000);String line="";
                    try{line=read(c.getInputStream());}catch(IOException e){}
                    if(java.security.MessageDigest.isEqual(line.getBytes(StandardCharsets.UTF_8),one.getBytes(StandardCharsets.UTF_8))){c.setSoTimeout(0);got=c;}else c.close();
                }
                link=got;in=link.getInputStream();out=stream(link.getOutputStream());out.println(two);
            }finally{Files.deleteIfExists(note);}
        }
        out.println(r);out.flush();
        BufferedReader lines=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8));
        Thread reader=new Thread(()->{try{for(String s;(s=lines.readLine())!=null;)accept(s);}catch(IOException e){}finally{dead();}},"vela-line");
        reader.setDaemon(true);reader.start();
        String first=answers.poll(BOOT,TimeUnit.SECONDS);
        if(!"READY".equals(first)){close();throw new Refused(link==null&&helper==null?"Не получены права администратора. Подтверди запрос пароля или включи режим прокси":"Служебный процесс Vela не запустился. Возможно, файлы ядер изменены");}
        ready=true;if(Session.WINDOWS)count=new WindowsCount();
    }
    private static void absolute(List<String> cmd)throws IOException{
        int i=cmd.indexOf("-cp")+1;List<String> all=new ArrayList<>();
        for(String s:cmd.get(i).split(File.pathSeparator))all.add(new File(s).getCanonicalPath());
        cmd.set(i,String.join(File.pathSeparator,all));
    }
    private static String read(InputStream in)throws IOException{StringBuilder s=new StringBuilder();for(int c;(c=in.read())>=0&&c!='\n'&&s.length()<200;)if(c!='\r')s.append((char)c);return s.toString();}
    private static PrintStream stream(OutputStream o)throws IOException{return new PrintStream(o,true,"UTF-8");}
    static List<String> targets(App app){return new ArrayList<>(new TreeSet<>(app.live().apps.values()));}
    private void accept(String s){
        String[] f=s.split(" ");
        switch(f[0]){
            case "TEST":test=new Benchmark(Integer.parseInt(f[1]),f[2]);break;
            case "DOWN":if(Integer.parseInt(f[1])==serial)live=false;break;
            case "LOST":dead();break;
            default:answers.add(s);
        }
    }
    private void dead(){closed=true;live=false;answers.add("END");}
    @Override public synchronized void use(Profile p,String config,RemoteEngine owner)throws Exception{
        int n=++serial;answers.clear();
        Vault.Data d=app.live();Vault.Entry hop=d.entries.get(d.hop);
        JSONObject r=Profile.obj("main",Keeper.row(p),"strong",Shield.strong(app.prefs));
        if(hop!=null)r.put("hop",Keeper.row(hop.p));
        JSONArray more=new JSONArray();for(String id:targets(app)){Vault.Entry e=d.entries.get(id);if(e==null||e.p.plain||e.p.blocked)throw new IOException("Invalid application rule");more.put(Keeper.row(e.p));}
        r.put("apps",more);
        if(closed)throw new IOException();
        out.println("USE "+n+" "+r);out.flush();
        long end=System.nanoTime()+(Session.WINDOWS?90:40)*1_000_000_000L;
        for(String s;(s=answers.poll(Math.max(1,end-System.nanoTime()),TimeUnit.NANOSECONDS))!=null;){
            if(s.equals("ACTIVE "+n)){live=true;return;}
            if(s.startsWith("FAIL "+n+" ")){
                String why=s.substring(s.lastIndexOf(' ')+1);
                Host.failure=why.equals("dns")?"Не удалось узнать адрес сервера. Проверь интернет":why.equals("network")?"Нет подключения к интернету":why.equals("lock")?"Не удалось включить блокировку сети. Без неё Vela не подключается, пока она выбрана в настройках":"Туннель не запустился. Проверь, не включён ли другой VPN";
                last=why;
                throw new IOException("Startup failed");
            }
            if(s.equals("END"))break;
        }
        throw new IOException("Startup failed");
    }
    @Override public void hold(){live=false;int n=++serial;if(!closed){out.println("HOLD "+n);out.flush();}}
    @Override public boolean active(){return live&&!closed;}
    @Override public Benchmark test(){return test;}
    @Override public boolean tun(){return true;}
    @Override public boolean alive(){return ready&&!closed;}
    @Override public int number(){return number;}
    @Override public synchronized String stats(){
        long[] now=count!=null?count.read():new long[]{disk("rx_bytes"),disk("tx_bytes")};
        if(now==null)return "";
        String s="proxy,downlink,"+Math.max(0,now[0]-seen[0])+";proxy,uplink,"+Math.max(0,now[1]-seen[1]);seen=now;return s;
    }
    private static long disk(String name){try{return Long.parseLong(Files.readString(Path.of("/sys/class/net/vela0/statistics",name)).trim());}catch(IOException|RuntimeException e){return 0;}}
    @Override public void close(){
        if(ready&&!closed){out.println("STOP");out.flush();}
        live=false;
        // The helper takes the tunnel down itself. Only a silent one is stopped.
        try{if(link!=null){for(int i=0;i<100&&!closed;i++)Thread.sleep(100);link.close();}else if(!child.waitFor(10,TimeUnit.SECONDS))child.destroy();}
        catch(InterruptedException e){Thread.currentThread().interrupt();}catch(IOException e){}
        out.close();closed=true;if(count!=null)count.close();
    }
    /** Windows keeps the counters behind PowerShell. One quiet process reads them once a second. */
    private static final class WindowsCount {
        private final Process p;private volatile long[] last={0,0};
        WindowsCount()throws IOException{
            p=new ProcessBuilder(Session.power("while($true){$s=Get-NetAdapterStatistics -Name 'vela0' -ErrorAction SilentlyContinue;if($s){[Console]::Out.WriteLine(\"$($s.ReceivedBytes) $($s.SentBytes)\")};Start-Sleep -Seconds 1}")).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            Thread t=new Thread(()->{try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream(),StandardCharsets.US_ASCII))){
                for(String s;(s=r.readLine())!=null;){String[] f=s.trim().split(" ");if(f.length==2&&f[0].matches("[0-9]{1,18}")&&f[1].matches("[0-9]{1,18}"))last=new long[]{Long.parseLong(f[0]),Long.parseLong(f[1])};}
            }catch(IOException e){}},"vela-count");t.setDaemon(true);t.start();
        }
        long[] read(){return last;}
        void close(){p.destroyForcibly();}
    }
}
