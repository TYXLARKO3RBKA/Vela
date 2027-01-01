package io.vela.client;

import android.content.SharedPreferences;
import android.net.*;
import java.net.*;
import java.util.*;
import org.json.*;

/** Rules of the maximum protection mode. Each rule is an ordinary setting that can be changed alone. */
final class Shield {
    static final String STRONG="strongOnly45",FEEDS="feedsInVpn45",BEFORE="shieldBefore45";
    static final int NONE=0,WEAK=1,TLS=2,GOOD=3;
    private Shield(){}
    static boolean strong(SharedPreferences p){return p.getBoolean(STRONG,false);}
    static boolean feeds(SharedPreferences p){return p.getBoolean(FEEDS,false);}

    /** Protection of the channel to the server, judged only by what the profile guarantees. */
    static int level(Profile p){
        if(p==null||p.plain||p.blocked)return NONE;
        // ShadowTLS only imitates TLS. The data inside is protected by Shadowsocks alone.
        if(p.protocol.equals("ShadowTLS"))return WEAK;
        if(p.protocol.matches("TUIC|Hysteria( 2)?|WireGuard|AmneziaWG|SSH")||p.transport.contains("REALITY")||p.transport.contains("VLESS Encryption")||vision(p))return GOOD;
        if(p.transport.contains("TLS")||p.protocol.matches("AnyTLS|OpenVPN"))return TLS;
        return WEAK;
    }
    private static boolean vision(Profile p){
        if(!p.protocol.equals("VLESS")||p.config.isEmpty())return false;
        try{
            return new JSONObject(p.config).getJSONArray("outbounds").getJSONObject(0).getJSONObject("settings")
                .optString("flow").startsWith("xtls-rprx-vision");
        }catch(JSONException broken){return false;}
    }
    static String describe(Profile p){
        switch(level(p)){
            case GOOD:return p.transport.contains("VLESS Encryption")?"ML-KEM-768 + X25519":p.protocol.matches("WireGuard|AmneziaWG")?p.protocol+" · ChaCha20-Poly1305":p.protocol.equals("SSH")?"SSH · X25519":"TLS 1.3";
            case TLS:return p.protocol.equals("OpenVPN")?"Зависит от настроек OpenVPN":"TLS, версию выбирает сервер";
            case WEAK:return "Без прямой секретности";
            default:return "Нет шифрования";
        }
    }
    /** Null when this server may be used with the current settings. */
    static String refuse(App app,Profile p){
        if(strong(app.prefs)&&level(p)<TLS)return "Шифрование этого сервера слишком слабое для выбранного режима";
        String other=Host.refuse(app,p);if(other!=null)return other;
        return Chain.problem(app.data,p);
    }

    static final int UNKNOWN=0,FULL=1,PARTIAL=2;
    /** Local check of the Android VPN network. Nothing is sent. */
    static boolean complete(boolean v4,boolean v6,Collection<InetAddress> dns,Tuning tuning){
        if(tuning==null||dns.isEmpty()||v4!=(tuning.ip!=2)||v6!=(tuning.ip!=1))return false;
        // Tuning.dns is a built-in numeric IP literal, never a hostname.
        try{
            InetAddress expected=InetAddress.getByName(tuning.dns);
            for(InetAddress address:dns)if(!expected.equals(address))return false;
            return true;
        }catch(UnknownHostException invalid){return false;}
    }
    static int routes(ConnectivityManager cm,Tuning tuning){
        try{
            for(Network n:cm.getAllNetworks()){
                NetworkCapabilities caps=cm.getNetworkCapabilities(n);
                LinkProperties link=cm.getLinkProperties(n);
                if(caps==null||link==null||!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
                boolean v4=false,v6=false;
                for(RouteInfo r:link.getRoutes())if(r.isDefaultRoute()){
                    if(r.getDestination().getAddress() instanceof Inet4Address)v4=true;else v6=true;
                }
                // Android blocks a family that the VPN did not configure.
                return complete(v4,v6,link.getDnsServers(),tuning)?FULL:PARTIAL;
            }
        }catch(RuntimeException unavailable){}
        return UNKNOWN;
    }

    /** Turns on every setting that does not need Android or the user. Remembers what was changed. */
    static final String[] KEYS={App.PRIVATE,Tuning.GUARD,STRONG,FEEDS,"shieldScreen","clipWipe"};
    private static final Set<String> ON=new HashSet<>(Arrays.asList(App.PRIVATE,"shieldScreen","clipWipe"));
    static boolean on(SharedPreferences p,String key){return p.getBoolean(key,ON.contains(key));}
    static boolean enable(SharedPreferences p){
        Set<String> changed=new HashSet<>(p.getStringSet(BEFORE,Collections.emptySet()));
        SharedPreferences.Editor e=p.edit();
        for(String key:KEYS){if(!on(p,key))changed.add(key);e.putBoolean(key,true);}
        return e.putStringSet(BEFORE,changed).commit();
    }
    static boolean restore(SharedPreferences p){
        Set<String> changed=p.getStringSet(BEFORE,Collections.emptySet());
        SharedPreferences.Editor e=p.edit().remove(BEFORE);
        for(String key:KEYS)if(changed.contains(key))e.putBoolean(key,false);
        return e.commit();
    }
}
