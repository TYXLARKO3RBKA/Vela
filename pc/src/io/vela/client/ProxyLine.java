package io.vela.client;

import android.net.VpnService;
import java.io.IOException;
import org.json.*;

/** Works without administrator rights. Only programs that use the proxy go through the server. */
final class ProxyLine implements Line {
    static final int PORT=10808;
    private final App app;private final int number;private final Meter meter;private final boolean system;
    private volatile Benchmark test;private volatile RemoteEngine engine;private volatile boolean closed;
    private long up,down;
    static final String USER="vela",AUTH="pcProxyAuth",PASS="pcProxyPass";
    /** Browsers and the system have no place for a password of the system proxy, so it stays open there. */
    static boolean guarded(App app){return app.prefs.getBoolean(AUTH,true)&&!app.prefs.getBoolean(Host.SYSTEM,false);}
    static synchronized String password(App app){
        String s=app.prefs.getString(PASS,"");
        if(!s.matches("[a-z0-9]{20}"))app.prefs.edit().putString(PASS,s=fresh()).commit();
        return s;
    }
    static String fresh(){
        String abc="abcdefghijkmnpqrstuvwxyz23456789";java.security.SecureRandom r=new java.security.SecureRandom();
        StringBuilder b=new StringBuilder();while(b.length()<20)b.append(abc.charAt(r.nextInt(abc.length())));return b.toString();
    }
    static int port(App app){return Tuning.number(app.prefs,Host.PORT,1024,65535,PORT);}
    ProxyLine(App app,int number,VpnService.Builder b)throws Exception{
        this.app=app;this.number=number;
        try{meter=new Meter(port(app));}catch(IOException busy){throw new TunLine.Refused("Порт "+port(app)+" занят другой программой. Выбери другой порт прокси");}
        system=app.prefs.getBoolean(Host.SYSTEM,false);
        if(system)try{SystemProxy.on(app,meter.port());}catch(Exception e){SystemProxy.off(app);meter.close();throw new TunLine.Refused("Не удалось включить системный прокси. Отключи этот пункт и укажи адрес в программе вручную");}
    }
    /** The rules, DNS and MTU of the phone configuration stay. Only its entrance changes. */
    static String local(String config,Bridge in,Benchmark test)throws Exception{return local(config,in,test,"");}
    static String local(String config,Bridge in,Benchmark test,String password)throws Exception{
        JSONObject root=new JSONObject(config);JSONObject old=root.getJSONArray("inbounds").getJSONObject(0);
        JSONObject door=Profile.obj("tag","tun","protocol","socks","listen",Bridge.HOST,"port",in.port,"settings",Profile.obj("auth","noauth","udp",true,"ip",Bridge.HOST));
        if(!password.isEmpty())door.getJSONObject("settings").put("auth","password").put("accounts",Profile.arr(Profile.obj("user",USER,"pass",password)));
        if(old.has("sniffing"))door.put("sniffing",old.get("sniffing"));
        root.put("inbounds",Profile.arr(door));
        return test.attach(root.toString(),true);
    }
    @Override public void use(Profile p,String config,RemoteEngine owner)throws Exception{
        if(closed)throw new IOException();
        Bridge in=Ports.bridge();Benchmark t=new Benchmark(Ports.bridge());
        owner.run(local(config,in,t,guarded(app)?password(app):""));in.ready(owner.core());
        engine=owner;test=t;meter.target(in.port);
    }
    @Override public void hold(){meter.target(0);test=null;engine=null;}
    @Override public boolean active(){RemoteEngine e=engine;return !closed&&e!=null&&e.alive();}
    @Override public Benchmark test(){return test;}
    @Override public synchronized String stats(){
        long u=meter.up.get(),d=meter.down.get();String s="proxy,downlink,"+(d-down)+";proxy,uplink,"+(u-up);up=u;down=d;return s;
    }
    @Override public boolean tun(){return false;}
    @Override public boolean alive(){return !closed;}
    @Override public int number(){return number;}
    @Override public void close(){if(closed)return;closed=true;if(system)SystemProxy.off(app);meter.close();}
}
