package io.vela.client;

import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;
import java.net.*;
import org.json.*;
import static io.vela.client.Profile.*;

/** User-initiated, non-sticky proxy session. No credentials in preferences, intents or logs. */
public final class Share extends Service {
    static final class Session {
        final String host,password,profile,name;
        final boolean paired;
        final int socks,http;
        Session(String addr,Vault.Entry e,boolean vpn){
            host=addr;profile=e.p.id;name=e.name();paired=vpn;
            password=UUID.randomUUID().toString().replace("-","").substring(0,20);
            socks=18000+new java.security.SecureRandom().nextInt(10000);http=socks+1;
        }
        String config(String base)throws Exception{
            JSONObject root=new JSONObject(base);
            JSONArray accounts=arr(obj("user","vela","pass",password));
            root.put("inbounds",arr(
                obj("tag","private-socks","listen",host,"port",socks,"protocol","socks",
                    "settings",obj("auth","password","accounts",accounts,"udp",false)),
                obj("tag","private-http","listen",host,"port",http,"protocol","http","settings",obj("accounts",accounts))));
            // Shared clients must never inherit local direct routes or app exceptions.
            root.getJSONArray("outbounds").put(obj("protocol","blackhole","tag","deny-local"));
            root.put("routing",obj("domainStrategy","AsIs","rules",arr(
                obj("type","field","ip",arr("127.0.0.0/8","10.0.0.0/8","172.16.0.0/12","192.168.0.0/16","169.254.0.0/16","::1/128","fc00::/7","fe80::/10"),"outboundTag","deny-local"),
                obj("type","field","network","tcp,udp","outboundTag","proxy"))));
            return root.toString();
        }
    }
    static List<String> addresses(){
        List<String> result=new ArrayList<>();result.add(Bridge.HOST);
        try{
            for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces())){
                if(!n.isUp()||n.isLoopback()||!n.getName().matches("(wlan|swlan|ap|softap|wifi|eth|rndis|br)[a-zA-Z0-9_-]*"))continue;
                for(InetAddress addr:Collections.list(n.getInetAddresses()))
                    if(addr instanceof Inet4Address&&addr.isSiteLocalAddress())result.add(addr.getHostAddress());
            }
        }catch(Exception ignored){}
        return result;
    }
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private App app;
    private Session session;
    private RemoteEngine engine;
    private volatile boolean done;
    private String stop;
    public IBinder onBind(Intent i){return null;}
    public int onStartCommand(Intent intent,int flags,int id){
        if(done)return START_NOT_STICKY;
        if(session!=null){
            if(intent!=null&&stop.equals(intent.getAction()))end("");
            return START_NOT_STICKY;
        }
        app=(App)getApplication();session=app.share;
        stop=UUID.randomUUID().toString();
        // Android kills the app if a started foreground service stops before startForeground().
        try{
            NotificationManager m=getSystemService(NotificationManager.class);
            m.createNotificationChannel(new NotificationChannel("share","Прокси Vela",NotificationManager.IMPORTANCE_LOW));
            PendingIntent cancel=PendingIntent.getService(this,91,new Intent(this,Share.class).setAction(stop),PendingIntent.FLAG_IMMUTABLE);
            Notification n=new Notification.Builder(this,"share").setSmallIcon(R.drawable.sail).setOngoing(true)
                .setContentTitle(session!=null&&session.paired?"Vela · VPN + прокси":"Vela · Только прокси, без VPN")
                .setContentText(session==null||session.host.equals(Bridge.HOST)?"Только на устройстве":"Прокси доступен в локальной сети")
                .setVisibility(Notification.VISIBILITY_SECRET).setLocalOnly(true)
                .setContentIntent(PendingIntent.getActivity(this,92,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE))
                .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this,R.drawable.disconnect),"Остановить прокси",cancel).build()).build();
            startForeground(29,n);
        }catch(RuntimeException failure){end("Android не разрешил запуск прокси");return START_NOT_STICKY;}
        Vault.Entry e=app.data.current();
        if(session==null||e==null||e.p.plain||e.p.blocked||Shield.refuse(app,e.p)!=null||!session.profile.equals(e.p.id)||app.locked||app.busy||
                (session.paired?app.state!=App.ON:app.state!=App.OFF)){end("Проверь выбранный сервер");return START_NOT_STICKY;}
        app.sharing=this;
        engine=new RemoteEngine(app,CoreService.Proxy.class);
        worker.execute(()->{
            try{
                if(!addresses().contains(session.host))throw new Exception();
                engine.start(session.config(engine.prepare(e.p)),-1);
                app.ui.post(()->{if(!done){app.shareReady=true;app.message("Прокси запущен");}});
            }catch(Exception|LinkageError bad){app.ui.post(()->end("Не удалось запустить прокси"));}
        });
        worker.scheduleWithFixedDelay(()->{
            if(!engine.active()||!addresses().contains(session.host))app.ui.post(()->end("Прокси остановлен"));
        },3,3,TimeUnit.SECONDS);
        return START_NOT_STICKY;
    }
    void end(String reason){
        if(done)return;
        done=true;
        if(app!=null){
            if(app.share==session)app.share=null;
            app.sharing=null;app.shareReady=false;app.changed();
            if(!reason.isEmpty())app.message(reason);
        }
        if(engine!=null)worker.execute(engine::close);
        worker.shutdown();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
    public void onDestroy(){end("");super.onDestroy();}
}
