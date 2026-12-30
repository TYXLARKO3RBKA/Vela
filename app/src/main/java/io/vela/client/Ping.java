package io.vela.client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.regex.*;

/**
 * The quick checks: a TCP connection or an ICMP echo straight to the server. They show the way to the server only.
 * Whether the VPN works is known from HTTPS alone, so auto-select and the backup server never look at these numbers.
 */
final class Ping {
    static final int HTTPS=0,TCP=1,ICMP=2,LIMIT=8;
    static final String METHOD="pingWay",WAIT="pingWait",TRIES="pingTries";
    static final String[] NAMES={"HTTPS через сервер","TCP","ICMP"};
    static final String[] ABOUT={"Полная проверка: ключ, шифрование и выход в интернет","Время соединения с портом сервера","Обычный ping до адреса сервера"};
    static final String[] WAITS={"1 секунда","2 секунды","3 секунды","5 секунд"},COUNTS={"1 раз","3 раза","5 раз"};
    static final int[] SECONDS={1,2,3,5},TIMES={1,3,5};
    static final String NO_TOOL="В системе нет программы ping. Выбери TCP или HTTPS.",SILENT="Сервер не ответил на ping. Многие серверы не отвечают на ICMP, хотя VPN через них работает.";
    private Ping(){}

    static int chosen(App app){return Tuning.index(app.prefs,METHOD,NAMES.length);}
    /** Why a direct check is not possible now, or null. Only from what is on the screen: an empty Vela must not speak of a hidden chain. */
    static String barrier(App app){
        if(!app.data.hop.isEmpty())return "Включена цепочка, поэтому проверка идёт по HTTPS. Прямой запрос показал бы выходному серверу твой IP.";
        // A program inside the tunnel would get the answer of the tunnel itself.
        if(app.state!=App.OFF&&Host.tun(app))return "Пока VPN включён для всего компьютера, проверка идёт по HTTPS. Прямой запрос попал бы в туннель.";
        return null;
    }
    static int method(App app){int m=chosen(app);
        // The same data as in RemoteEngine: a tunnel that outlives the second code keeps its chain.
        return m==HTTPS||!app.live().hop.isEmpty()||barrier(app)!=null?HTTPS:m;
    }
    static int wait(App app){return SECONDS[Tuning.number(app.prefs,WAIT,0,SECONDS.length-1,1)]*1000;}
    static int tries(App app){return TIMES[Tuning.number(app.prefs,TRIES,0,TIMES.length-1,1)];}

    /** Nothing listens on a TCP port of these servers. */
    static boolean udp(Profile p){
        return p.awg!=null||p.protocol.matches("WireGuard|AmneziaWG|TUIC|Hysteria( 2)?")||p.transport.matches("(?i).*(QUIC|KCP|UDP).*");
    }
    /** The middle of the answers in milliseconds. */
    static long run(Profile p,int method,int wait,int tries,BooleanSupplier stop)throws Exception{
        InetAddress to=InetAddress.getByName(Bridge.resolve(p));
        boolean echo=method==ICMP||udp(p);long[] got=new long[tries];int n=0;Exception last=null;
        for(int i=0;i<tries&&!stop.getAsBoolean();i++){
            try{got[n]=echo?echo(to,wait):connect(to,p.port,wait);n++;}
            catch(IOException|IllegalStateException e){last=e;if(n==0&&(i>0||!echo))break;}
        }
        if(n==0)throw last==null?new InterruptedIOException():last;
        Arrays.sort(got,0,n);return got[n/2];
    }
    private static long connect(InetAddress to,int port,int wait)throws IOException{
        try(Socket s=new Socket(Proxy.NO_PROXY)){
            long at=System.nanoTime();s.connect(new InetSocketAddress(to,port),wait);
            return Math.max(1,(System.nanoTime()-at)/1000000);
        }
    }
    static List<String> command(InetAddress to,int wait,boolean windows)throws IOException{
        String ip=to.getHostAddress();
        if(windows)return Arrays.asList(System.getenv("SystemRoot")+"\\System32\\ping.exe","-n","1","-w",""+wait,ip);
        for(String s:new String[]{"/system/bin/ping","/usr/bin/ping","/bin/ping","/run/wrappers/bin/ping"})
            if(new File(s).canExecute())return Arrays.asList(s,"-n","-c","1","-W",""+Math.max(1,wait/1000),ip);
        throw new IllegalStateException(NO_TOOL);
    }
    private static long echo(InetAddress to,int wait)throws Exception{
        boolean windows=System.getProperty("os.name","").startsWith("Windows");
        ProcessBuilder b=new ProcessBuilder(command(to,wait,windows)).redirectErrorStream(true);b.environment().put("LC_ALL","C");
        Process p=b.start();
        try{
            p.getOutputStream().close();
            // The answer is a few lines, so it fits into the pipe and nobody has to read it before the end.
            if(!p.waitFor(wait+2000L,TimeUnit.MILLISECONDS))throw new SocketTimeoutException("timeout");
            long ms=time(new String(Profile.read(p.getInputStream(),16384),StandardCharsets.ISO_8859_1),windows);
            if(ms<0)throw new IllegalStateException(SILENT);
            return ms;
        }finally{p.destroy();}
    }
    // Windows answers in the language of the system: "time=12ms", "время=12мс", "temps<1ms", "Zeit=12ms".
    private static final Pattern UNIX=Pattern.compile("time[=<]([0-9]+(?:\\.[0-9]+)?) ?ms"),WINDOWS=Pattern.compile("[=<] ?([0-9]+) ?[^\\s0-9,.()]{2,4}(?=\\s|$)");
    static long time(String text,boolean windows){
        Matcher m=(windows?WINDOWS:UNIX).matcher(text);
        return m.find()?Math.max(1,Math.round(Double.parseDouble(m.group(1)))):-1;
    }
}
