package io.vela.client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/**
 * Finds a new Vela and downloads it. The site is not trusted: it can hold an update back, but
 * Android and {@link Updates} accept only an APK with the certificate of the installed app.
 */
final class Ota {
    /** Either the direct network or the tunnel. */
    interface Opener{HttpURLConnection open(URL url)throws IOException;}
    interface Progress{void at(long done);}
    /** Has a text for the user. */
    static final class Failure extends IOException{Failure(String text){super(text);}}

    static final class Release {
        final String raw,pack,version,file,sha,cert;
        final long code;
        final int size,minSdk;
        private final String ru,en;
        Release(String text)throws IOException{
            try{
                JSONObject o=new JSONObject(text);
                raw=text;pack=match(o,"package","[A-Za-z][A-Za-z0-9._]{2,99}");
                version=match(o,"version","[0-9]{1,4}(\\.[0-9]{1,4}){1,3}");
                file=match(o,"file","[A-Za-z0-9][A-Za-z0-9_-]*(\\.[A-Za-z0-9_-]+)*\\.apk");
                sha=match(o,"sha256","[0-9a-f]{64}");cert=match(o,"cert","[0-9a-f]{64}");
                code=number(o,"code",2100000000);size=(int)number(o,"size",UpdateCheck.MAX);minSdk=(int)number(o,"minSdk",1000);
                JSONObject notes=o.optJSONObject("notes");
                ru=notes==null?"":plain(notes.optString("ru"));en=notes==null?"":plain(notes.optString("en"));
            }catch(IOException known){throw known;}catch(Exception bad){throw new Failure(BROKEN);}
        }
        String notes(boolean english){return english&&!en.isEmpty()||ru.isEmpty()?en:ru;}
        private static String match(JSONObject o,String key,String form)throws IOException{
            String v=o.optString(key);
            if(v.length()>128||!v.matches(form))throw new Failure(BROKEN);
            return v;
        }
        private static long number(JSONObject o,String key,long max)throws IOException{
            long v=o.optLong(key,-1);
            if(v<1||v>max)throw new Failure(BROKEN);
            return v;
        }
        /** The notes are not signed. Links and invisible characters are removed, so they cannot lead anywhere. */
        private static String plain(String v){
            StringBuilder out=new StringBuilder();
            for(String line:v.replace('\r','\n').split("\n+")){
                line=line.replaceAll("[\\p{Cntrl}\\p{Cf}]","").trim();
                if(line.isEmpty()||line.matches("(?i).*(://|www\\.|t\\.me|\\S\\.(ru|com|net|org|me|io|app|dev|xyz|site|su)\\b).*"))continue;
                if(out.length()+line.length()>1500)break;
                if(out.length()>0)out.append('\n');
                out.append(line);
            }
            return out.toString();
        }
    }
    static final String WIDE="update.json",NARROW="update-arm32.json";
    /** A phone with a 64-bit processor always gets the usual APK. */
    static String feed(String[] abis){
        List<String> all=Arrays.asList(abis);
        return all.contains("armeabi-v7a")&&!all.contains("arm64-v8a")?NARROW:WIDE;
    }
    static final String BROKEN="Сайт обновлений прислал непонятный ответ. Попробуй позже";

    private final URL home;
    private final Opener opener;
    private volatile boolean cancelled;
    private HttpURLConnection current;
    Ota(String home,Opener opener)throws IOException{this.home=new URL(home);this.opener=opener;}

    /** One address from assets/updates.txt. Empty when the build has none. */
    static String home(String text){
        for(String line:text.split("[\\r\\n]+")){
            line=line.trim();
            if(line.isEmpty()||line.startsWith("#"))continue;
            while(line.endsWith("/"))line=line.substring(0,line.length()-1);
            if(line.matches("https://github\\.com/[A-Za-z0-9-]{1,39}/[A-Za-z0-9._-]{1,100}"))return line+"/releases/latest/download/";
            return line.matches("https://[A-Za-z0-9.-]+(:[0-9]{2,5})?(/[A-Za-z0-9._~/-]*)?")&&!line.contains("..")&&!line.startsWith("https://github.com")?line+"/":"";
        }
        return "";
    }
    /** GitHub keeps the files on its own second domain. Any other jump is refused. */
    static boolean allowed(URL home,URL next){
        if(!"https".equals(next.getProtocol())||next.getUserInfo()!=null||next.getHost()==null)return false;
        String a=home.getHost().toLowerCase(Locale.ROOT),b=next.getHost().toLowerCase(Locale.ROOT);
        return port(home)==port(next)&&(b.equals(a)||a.equals("github.com")&&b.endsWith(".githubusercontent.com"));
    }
    private static int port(URL url){return url.getPort()<0?443:url.getPort();}
    private synchronized void hold(HttpURLConnection c)throws IOException{
        if(cancelled){if(c!=null)c.disconnect();throw new InterruptedIOException();}
        current=c;
    }
    boolean cancelled(){return cancelled;}
    void cancel(){
        final HttpURLConnection c;
        synchronized(this){cancelled=true;c=current;current=null;}
        // disconnect() can wait inside the HTTP stack of a vendor.
        if(c!=null)new Thread(()->{try{c.disconnect();}catch(RuntimeException ignored){}},"vela-update-stop").start();
    }
    private HttpURLConnection open(String name,long from)throws IOException{
        URL url=new URL(home,name);
        for(int hop=0;hop<6;hop++){
            HttpURLConnection c=opener.open(url);
            hold(c);
            try{
                c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(20000);c.setUseCaches(false);
                // Without this Android would send the phone model.
                c.setRequestProperty("User-Agent","Vela");
                if(!(c instanceof TunnelRequest))c.setRequestProperty("Accept-Encoding","identity");
                if(from>0)c.setRequestProperty("Range","bytes="+from+"-");
                int status=c.getResponseCode();
                if(status<301||status>308||status==304)return c;
                String to=c.getHeaderField("Location");
                URL next=to==null?null:new URL(url,to);
                if(next==null||!allowed(home,next))throw new Failure("Сайт обновлений ведёт на чужой адрес. Загрузка остановлена");
                url=next;
            }catch(IOException|RuntimeException e){c.disconnect();throw e;}
            c.disconnect();
        }
        throw new Failure(BROKEN);
    }
    private static InputStream body(HttpURLConnection c)throws IOException{
        return c instanceof TunnelRequest?((TunnelRequest)c).stream():c.getInputStream();
    }
    Release check()throws IOException{
        HttpURLConnection c=open(Host.feed(),0);
        try{
            int status=c.getResponseCode();
            if(status==404)throw new Failure("Обновлений для Vela пока не выложено");
            if(status!=200)throw new Failure("Сайт обновлений ответил ошибкой "+status);
            byte[] text;
            try(InputStream in=c.getInputStream()){text=Profile.read(in,16384);}
            catch(Profile.Problem large){throw new Failure(BROKEN);}
            return new Release(new String(text,StandardCharsets.UTF_8));
        }finally{c.disconnect();}
    }
    private static byte[] digest(File file,int size)throws IOException{
        try(InputStream in=new FileInputStream(file)){
            return UpdateCheck.copy(in,new OutputStream(){
                @Override public void write(int b){}
                @Override public void write(byte[] b,int off,int len){}
            },size);
        }
    }
    static File target(File dir,Release r){return new File(dir,r.sha.substring(0,24)+".apk");}
    /** Continues a broken download. The finished file appears only after its checksum is right. */
    File download(Release r,File dir,Progress progress)throws IOException{
        File ready=target(dir,r),part=new File(dir,r.sha.substring(0,24)+".part");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new Failure("Нет места для обновления");
        File[] old=dir.listFiles();
        if(old!=null)for(File f:old)if(!f.equals(ready)&&!f.equals(part))f.delete();
        if(ready.length()==r.size&&UpdateCheck.hex(digest(ready,r.size)).equals(r.sha)){progress.at(r.size);return ready;}
        ready.delete();
        if(part.length()>r.size)part.delete();
        // Android needs its own copy while it installs.
        if(dir.getUsableSpace()<2L*r.size-part.length()+16777216L)throw new Failure("Мало места. Освободи хотя бы "+(2L*r.size/1048576+16)+" МБ");
        for(int fails=0,total=0;part.length()<r.size;total++){
            long before=part.length();
            try{piece(r,part,before,progress);}
            catch(Failure e){throw e;}
            catch(IOException e){
                if(cancelled)throw new InterruptedIOException();
                fails=part.length()>before?0:fails+1;
                if(fails>=3||total>=60)throw e;
                try{Thread.sleep(700L*(fails+1));}catch(InterruptedException stop){throw new InterruptedIOException();}
            }
        }
        if(cancelled)throw new InterruptedIOException();
        if(!UpdateCheck.hex(digest(part,r.size)).equals(r.sha)){
            part.delete();throw new Failure("Файл пришёл повреждённым и удалён. Попробуй ещё раз");
        }
        if(!part.renameTo(ready))throw new Failure("Нет места для обновления");
        return ready;
    }
    private void piece(Release r,File part,long from,Progress progress)throws IOException{
        HttpURLConnection c=open(r.file,from);
        try{
            int status=c.getResponseCode();
            if(status==404)throw new Failure("Пока шла загрузка, вышла другая версия. Проверь обновления ещё раз");
            if(status==416){part.delete();throw new IOException();}
            boolean rest=status==206&&from>0;
            if(rest)rest=String.valueOf(c.getHeaderField("Content-Range")).trim().equals("bytes "+from+"-"+(r.size-1)+"/"+r.size);
            if(!rest&&status!=200){
                if(status==206){part.delete();throw new IOException();}
                throw new Failure("Сайт обновлений ответил ошибкой "+status);
            }
            long done=rest?from:0;
            String length=c.getHeaderField("Content-Length");
            if(length!=null&&!length.trim().equals(String.valueOf(r.size-done)))throw new Failure("Файл на сайте не совпадает с описанием. Попробуй позже");
            byte[] chunk=new byte[65536];
            try(InputStream in=body(c);OutputStream out=new FileOutputStream(part,rest)){
                progress.at(done);
                while(done<r.size){
                    if(cancelled)throw new InterruptedIOException();
                    int n=in.read(chunk,0,(int)Math.min(chunk.length,r.size-done));
                    if(n<=0)throw new EOFException();
                    out.write(chunk,0,n);done+=n;progress.at(done);
                }
            }
        }finally{c.disconnect();}
    }
}
