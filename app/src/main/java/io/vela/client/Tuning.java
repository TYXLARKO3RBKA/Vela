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
    static boolean requireDns(SharedPreferences p){
        return p.getBoolean("strict",false)||p.getBoolean(GUARD,false)
            ||p.getBoolean(App.PRIVATE,true)||p.getBoolean("strictDns",true);
    }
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
        strict=requireDns(p);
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
        dropQuic(root);
        return root.toString();
    }
    /**
     * A server with Vision carries no QUIC, so the bundled core throws it away. But it keeps the UDP
     * port of every such attempt until the tunnel is closed (Xray issue 7784). After some hours most ports are
     * taken, and DNS queries from them get no answer. The same packets are refused by a rule here,
     * before they reach the server. Such a refusal releases the port at once.
     */
    static void dropQuic(JSONObject root)throws Exception{
        JSONArray outs=root.getJSONArray("outbounds");
        if(!vision(outs))return;
        JSONObject routing=root.optJSONObject("routing");
        if(routing==null)root.put("routing",routing=obj("domainStrategy","AsIs","rules",arr()));
        JSONArray old=routing.getJSONArray("rules"),rules=new JSONArray();
        JSONObject refuse=obj("type","field","inboundTag",arr("tun"),"network","udp","port",443,"outboundTag","block");
        for(int i=0;i<old.length();i++){
            JSONObject rule=old.getJSONObject(i);
            // A rule of the user that sends something through the server keeps everything but QUIC.
            if(rule.optString("outboundTag").equals("proxy")&&rule.optJSONArray("inboundTag")!=null&&"tun".equals(rule.getJSONArray("inboundTag").optString(0))
                &&!rule.optString("network").equals("tcp")&&rule.optInt("port",443)==443)
                rules.put(new JSONObject(rule.toString()).put("network","udp").put("port",443).put("outboundTag","block"));
            rules.put(rule);
        }
        routing.put("rules",rules.put(refuse));
        for(int i=0;i<outs.length();i++)if(outs.getJSONObject(i).optString("tag").equals("block"))return;
        outs.put(obj("tag","block","protocol","blackhole"));
    }
    /** The plain Vision flow only. With "-udp443" the server does carry QUIC. */
    private static boolean vision(JSONArray outs)throws Exception{
        JSONObject out=outs.getJSONObject(0),set=out.optJSONObject("settings");
        return out.optString("protocol").equals("vless")&&set!=null&&set.optString("flow").equals("xtls-rprx-vision");
    }
}
