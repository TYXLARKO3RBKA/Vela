package io.vela.client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.*;

/** Asks Cloudflare which address it sees: through the tunnel, and in the way other programs go. Runs only when the user asks. */
final class Leaks {
    static final int GOOD=0,BAD=1,UNKNOWN=2;
    static final class Seen {
        final String ip,place;Seen(String ip,String place){this.ip=ip;this.place=place;}
        static Seen read(String body){
            String ip="",place="";for(String s:body.split("\n")){if(s.startsWith("ip="))ip=s.substring(3).trim();if(s.startsWith("loc="))place=s.substring(4).trim();}
            return ip.matches("[0-9a-fA-F:.]{3,45}")?new Seen(ip,place.matches("[A-Z0-9]{2}")?place:""):null;
        }
        String text(){return place.isEmpty()?ip:ip+" · "+place;}
    }
    static final class Line {final int state;final String title,text;Line(int state,String title,String text){this.state=state;this.title=title;this.text=text;}}
    Seen tunnel,usual,six;String names="";
    private static final String PATH="/cdn-cgi/trace";
    void run(Benchmark through){
        try(Benchmark.Lease l=through.open();Socket raw=new Socket(Proxy.NO_PROXY);SSLSocket tls=through.socket(raw,"www.cloudflare.com",null,12000)){
            tls.getOutputStream().write(("GET "+PATH+" HTTP/1.1\r\nHost: www.cloudflare.com\r\nUser-Agent: Vela\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            InputStream in=new BufferedInputStream(tls.getInputStream());Benchmark.headers(in);tunnel=Seen.read(new String(Profile.read(in,16384),StandardCharsets.UTF_8));
        }catch(Exception e){tunnel=null;}
        usual=plain("https://1.1.1.1"+PATH);six=plain("https://[2606:4700:4700::1111]"+PATH);
        // Akamai answers this name with the address of the DNS server that has asked.
        try{names=InetAddress.getByName("whoami.akamai.net").getHostAddress();}catch(Exception e){names="";}
    }
    private static Seen plain(String url){
        HttpsURLConnection c=null;
        try{
            c=(HttpsURLConnection)new URL(url).openConnection(Proxy.NO_PROXY);c.setConnectTimeout(7000);c.setReadTimeout(7000);c.setUseCaches(false);c.setRequestProperty("User-Agent","Vela");
            try(InputStream in=c.getInputStream()){return Seen.read(new String(Profile.read(in,16384),StandardCharsets.UTF_8));}
        }catch(Exception e){return null;}finally{if(c!=null)c.disconnect();}
    }
    /** @param inside other programs and Vela itself go into the tunnel, as on a computer. On Android Vela stays outside. */
    List<Line> judge(boolean inside,boolean everything){
        List<Line> out=new ArrayList<>();
        if(tunnel==null){out.add(new Line(BAD,"Через VPN нет ответа","Проверь сервер или выбери другой"));return out;}
        out.add(new Line(GOOD,"Сайты видят",tunnel.text()));
        if(!inside){
            // Vela is left out of its own tunnel on Android, so its usual way shows the real address.
            if(usual==null)out.add(new Line(UNKNOWN,"Твой обычный IP","Не удалось узнать"));
            else out.add(usual.ip.equals(tunnel.ip)?new Line(BAD,"IP не изменился",usual.text()):new Line(GOOD,"Твой обычный IP скрыт",usual.text()));
            return out;
        }
        if(!everything){out.add(new Line(UNKNOWN,"Режим прокси","Программы без прокси идут напрямую"+(usual==null?"":" · "+usual.text())));return out;}
        out.add(usual==null?new Line(UNKNOWN,"Другие программы","Не удалось проверить"):usual.ip.equals(tunnel.ip)||six(tunnel.ip)&&usual.place.equals(tunnel.place)?
            new Line(GOOD,"Другие программы идут через VPN",usual.text()):new Line(BAD,"Другие программы идут мимо VPN",usual.text()));
        out.add(six==null?new Line(GOOD,"IPv6 закрыт","Мимо VPN ничего не уходит"):six.ip.equals(tunnel.ip)||six.place.equals(tunnel.place)?
            new Line(GOOD,"IPv6 идёт через VPN",six.text()):new Line(BAD,"IPv6 идёт мимо VPN",six.text()));
        out.add(names.isEmpty()?new Line(UNKNOWN,"DNS","Не удалось узнать"):new Line(UNKNOWN,"Имена сайтов узнаёт DNS",names));
        return out;
    }
    private static boolean six(String ip){return ip.contains(":");}
}
