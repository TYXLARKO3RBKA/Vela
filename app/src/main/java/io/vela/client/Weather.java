package io.vela.client;

import android.os.SystemClock;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.SSLSocket;
import org.json.*;

/** Optional city-level conditions. Never ask Android for a location or use a direct socket. */
final class Weather {
    static final int CLEAR=0,CLOUD=1,RAIN=2,SNOW=3,FOG=4,CITY=5;
    static final String[] LABELS={"Ясно","Облака","Дождь","Снег","Туман","По городу"};
    static final int LIMIT=65536;
    private static final String SEARCH="geocoding-api.open-meteo.com",METEO="api.open-meteo.com";
    private long next,validUntil;
    private boolean running;
    private int effect=CLOUD,epoch;
    String status="";
    static int condition(int code){
        if(code==0||code==1)return CLEAR;
        if(code==2||code==3)return CLOUD;
        if(code==45||code==48)return FOG;
        if(code>=71&&code<=77||code==85||code==86)return SNOW;
        if(code>=51&&code<=67||code>=80&&code<=82||code>=95&&code<=99)return RAIN;
        return CLOUD;
    }
    static final class City {
        final String label,location;
        City(String name,String point)throws Exception{
            Benchmark.check(name!=null&&!name.isEmpty()&&name.length()<=220&&point!=null&&
                point.matches("-?[0-9]{1,2}\\.[0-9],-?[0-9]{1,3}\\.[0-9]"));
            String[] parts=point.split(",");
            Benchmark.check(Math.abs(Double.parseDouble(parts[0]))<=90&&Math.abs(Double.parseDouble(parts[1]))<=180);
            label=name;location=point;
        }
        City(JSONObject item)throws Exception{
            String name=HomeStyle.clean(item.getString("name"),36);
            String area=HomeStyle.clean(item.optString("admin1",""),29);
            String country=HomeStyle.clean(item.optString("country",""),30);
            label=name+(area.isEmpty()||area.equals(name)?"":", "+area)+(country.isEmpty()?"":", "+country);
            double lat=item.getDouble("latitude"),lon=item.getDouble("longitude");
            Benchmark.check(!name.isEmpty()&&Math.abs(lat)<=90&&Math.abs(lon)<=180);
            location=String.format(Locale.ROOT,"%.1f,%.1f",lat,lon);
        }
    }
    static Benchmark tunnel(App app){
        Tunnel t=app.tunnel;
        return !app.privateMode()&&app.state==App.ON&&t!=null&&t.canCheck()?t.speed:null;
    }
    static byte[] body(InputStream input,String headers)throws IOException{
        String head=headers.toLowerCase(Locale.ROOT);
        Benchmark.check(head.startsWith("http/1.1 200 ")||head.startsWith("http/1.0 200 "));
        if(!head.contains("transfer-encoding: chunked"))return Profile.read(input,LIMIT);
        DataInputStream in=new DataInputStream(input);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        for(int count=0;count<256;count++){
            int n=0,digits=0;
            while(true){
                int c=in.readUnsignedByte();
                if(c=='\r')break;
                int digit=Character.digit(c,16);
                Benchmark.check(digit>=0&&++digits<=8&&n<=LIMIT/16);
                n=n*16+digit;
            }
            Benchmark.check(digits>0&&in.readUnsignedByte()=='\n'&&n<=LIMIT-out.size());
            if(n==0)return out.toByteArray();
            byte[] data=new byte[n];in.readFully(data);out.write(data);
            Benchmark.check(in.readUnsignedShort()==0x0d0a);
        }
        throw new IOException();
    }
    private final java.util.HashSet<Socket> active=new java.util.HashSet<>();
    private volatile int revision;
    int revision(){return revision;}
    synchronized void register(Socket socket,int ticket)throws IOException{
        Benchmark.check(ticket==revision);active.add(socket);
    }
    private synchronized void release(Socket socket){active.remove(socket);}
    private static JSONObject get(App app,Benchmark b,String host,String path,int ticket)throws Exception{
        Benchmark.check(!app.privateMode()&&b!=null&&(host.equals(SEARCH)||host.equals(METEO)));
        try(Benchmark.Lease lease=b.open();Socket local=new Socket(Proxy.NO_PROXY)){
            Runnable cancel=()->{try{local.close();}catch(IOException ignored){}};
            app.weather.register(local,ticket);
            app.ui.postDelayed(cancel,15000);
            try(SSLSocket tls=b.socket(local,host,null,6500)){
                Benchmark.check(ticket==app.weather.revision()&&!app.privateMode());
                OutputStream out=tls.getOutputStream();
                out.write(("GET "+path+" HTTP/1.1\r\nHost: "+host+
                    "\r\nAccept-Encoding: identity\r\nConnection: close\r\nAccept: application/json\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
                out.flush();
                BufferedInputStream in=new BufferedInputStream(tls.getInputStream());
                return new JSONObject(new String(body(in,Benchmark.headers(in)),StandardCharsets.UTF_8));
            }finally{app.ui.removeCallbacks(cancel);app.weather.release(local);}
        }
    }
    static List<City> search(App app,Benchmark b,String name,boolean english,int ticket)throws Exception{
        JSONObject root=get(app,b,SEARCH,"/v1/search?count=5&language="+(english?"en":"ru")+
            "&name="+URLEncoder.encode(name,"UTF-8"),ticket);
        List<City> cities=new ArrayList<>();
        JSONArray data=root.optJSONArray("results");
        if(data!=null)for(int i=0;i<Math.min(5,data.length());i++)cities.add(new City(data.getJSONObject(i)));
        return cities;
    }
    void reset(){
        Socket[] old;
        synchronized(this){revision++;old=active.toArray(new Socket[0]);active.clear();}
        for(Socket socket:old)try{socket.close();}catch(IOException ignored){}
        epoch++;running=false;next=validUntil=0;status="";effect=CLOUD;
    }
    int current(){return SystemClock.elapsedRealtime()<validUntil?effect:CLOUD;}
    // Called only for a visible, unlocked mountain view. The result is kept in RAM.
    void refresh(App app){
        if(app.privateMode()||app.locked||app.busy||running||app.prefs.getInt("sky",CLOUD)!=CITY||SystemClock.elapsedRealtime()<next)return;
        City city=app.city.get();if(city==null)return;
        String location=city.location;
        Benchmark proxy=tunnel(app);
        if(proxy==null||!location.matches("-?[0-9]{1,2}\\.[0-9],-?[0-9]{1,3}\\.[0-9]"))return;
        int ticket=++epoch,version=revision;
        running=true;status="Обновление…";
        String[] parts=location.split(",");
        app.probes.execute(()->{
            int result=-1;
            try{
                JSONObject response=get(app,proxy,METEO,"/v1/forecast?latitude="+parts[0]+
                    "&longitude="+parts[1]+"&current=weather_code",version);
                result=condition(response.getJSONObject("current").getInt("weather_code"));
            }catch(Exception ignored){}
            int value=result;
            app.ui.post(()->{
                if(epoch!=ticket)return;
                running=false;
                if(proxy!=tunnel(app)){status="";return;}
                long now=SystemClock.elapsedRealtime();
                if(value>=0){
                    effect=value;next=now+1800000;validUntil=now+21600000;
                    status=LABELS[effect];
                }else{next=now+300000;status="Нет данных о погоде";}
            });
        });
    }
}
