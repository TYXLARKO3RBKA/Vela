package io.vela.client;

import android.app.ActivityManager;
import android.content.*;
import android.net.*;
import android.os.Build;
import android.os.SystemClock;
import org.json.*;
import static io.vela.client.Profile.*;

/** Freeze options for the lifetime of the system TUN, including worker restarts. */
final class Tuning {
    static final int[] SIZES={0,1280,1320,1360,1400,1420,1500};
    static final int[] BUFFERS={0,16,64,256,-1};
    static final String[] IP={"IPv4 + IPv6","IPv4","IPv6"};
    static final String[] DNS6={"2606:4700:4700::1111","2620:fe::fe","2001:4860:4860::8888"};
    static final String[] SECURE={Options.DOH,"https://dns.quad9.net/dns-query","https://dns.google/dns-query"};
    static final String[] MODES={"Авто","Низкая задержка","Обычный"};
    final int mtu,ip,buffer,mode;
    final String dns,resolver;
    static final String GUARD="noBypass401";
    final boolean adaptive,fast,strict,guard;
    static boolean only(SharedPreferences p){
        return !p.getBoolean(GUARD,false)&&p.getBoolean("onlyApps",false);
    }
    static java.util.Set<String> appList(SharedPreferences p){
        if(p.getBoolean(GUARD,false))return java.util.Collections.emptySet();
        return p.getStringSet(only(p)?"included":"excluded",java.util.Collections.emptySet());
    }
    final Network network;
    // A conservative size hint, for this Android network and profile only. No disk history.
    static final class Hint {
        private Network link;
        private String id;
        private long until;
        private int limit;
        void accept(Network n,String profile,int size,long now){
            if(n!=null&&size>=1280&&size<=1400){
                link=n;id=profile;limit=size;until=now+1800000;
            }
        }
        int cap(Network n,String profile,long now){
            return link!=null&&link.equals(n)&&id.equals(profile)&&now<until?limit:1400;
        }
    }
    static int index(SharedPreferences p,String key,int count){
        return number(p,key,0,count-1,0);
    }
    static int number(SharedPreferences p,String key,int min,int max,int fallback){
        try{
            int n=p.getInt(key,fallback);
            return n>=min&&n<=max?n:fallback;
        }catch(ClassCastException stale){return fallback;}
    }
    static int choose(int network){
        return network<=0?1400:Math.min(1400,Math.max(1280,network-80));
    }
    Tuning(SharedPreferences p,int network,boolean low){
        this(p,network,low,null,"",false,null,1400);
    }
    Tuning(SharedPreferences p,int link,boolean low,Profile profile,String custom,boolean access,Network n,int cap){
        network=n;
        boolean auto=p.getBoolean("tuneAuto",true);
        int size=auto?0:SIZES[index(p,"mtuChoice",SIZES.length)];
        adaptive=size==0;
        mtu=adaptive?Math.min(choose(link),cap):size;
        ip=auto?0:index(p,"ipChoice",IP.length);
        mode=index(p,"delayMode",MODES.length);
        fast=mode==1||mode==0&&auto&&profile!=null&&profile.protocol.equals("VLESS")&&
            profile.transport.startsWith("REALITY · TCP");
        int chosen=auto?0:BUFFERS[index(p,"bufferChoice",BUFFERS.length)];
        buffer=chosen==0?(low||fast?16:64):chosen;
        int choice=index(p,"dns",App.DNS.length);
        dns=(ip==2?DNS6:App.DNS)[choice];
        guard=p.getBoolean(GUARD,false);
        strict=guard||p.getBoolean(App.PRIVATE,true)||p.getBoolean("strictDns",true);
        resolver=!custom.isEmpty()?custom:strict?SECURE[choice]:access?Options.DOH:"";
    }
    private Tuning(Tuning old,SharedPreferences p){
        ip=old.ip;mtu=old.mtu;mode=old.mode;adaptive=old.adaptive;
        fast=old.fast;network=old.network;dns=old.dns;buffer=old.buffer;
        guard=old.guard;strict=true;resolver=old.resolver.isEmpty()?SECURE[index(p,"dns",App.DNS.length)]:old.resolver;
    }
    Tuning withStrictDns(SharedPreferences p){return strict?this:new Tuning(this,p);}
    static Tuning read(App app){
        int mtu=0;boolean low=false;Network network=null;
        try{
            ConnectivityManager cm=app.getSystemService(ConnectivityManager.class);
            network=cm.getActiveNetwork();
            LinkProperties props=cm.getLinkProperties(network);
            if(props!=null){
                if(Build.VERSION.SDK_INT>=29)mtu=props.getMtu();
                if(mtu<=0&&props.getInterfaceName()!=null)
                    mtu=java.net.NetworkInterface.getByName(props.getInterfaceName()).getMTU();
            }
        }catch(Exception ignored){}
        try{
            ActivityManager am=app.getSystemService(ActivityManager.class);
            low=am.isLowRamDevice()||am.getMemoryClass()<=128;
        }catch(RuntimeException ignored){}
        Vault.Entry current=app.data.current();
        int cap=current==null?1400:app.mtuHint.cap(network,current.p.id,SystemClock.elapsedRealtime());
        return new Tuning(app.prefs,mtu,low,current==null?null:current.p,app.data.resolver,app.data.access,network,cap);
    }
    String apply(String config)throws Exception{
        JSONObject root=new JSONObject(config);
        root.getJSONArray("inbounds").getJSONObject(0).getJSONObject("settings").put("mtu",mtu);
        if(buffer>0)root.getJSONObject("policy").put("levels",obj("0",obj("bufferSize",buffer)));
        return root.toString();
    }
}
