package android.net;

import android.os.Handler;
import java.net.*;
import java.util.*;

/** Watches the addresses of the computer. No request leaves it. */
public class ConnectivityManager {
    public static class NetworkCallback {public void onAvailable(Network n){}public void onLost(Network n){}public void onLinkPropertiesChanged(Network n,LinkProperties p){}}
    private static final class Watch {final NetworkCallback c;final Handler h;Network last;Watch(NetworkCallback c,Handler h,Network n){this.c=c;this.h=h;last=n;}}
    private final Map<NetworkCallback,Watch> all=new HashMap<>();private Thread thread;
    /** Adapters that carry traffic, without the tunnel of Vela. Null when there is no link. */
    static String links(){
        TreeSet<String> set=new TreeSet<>();
        try{
            for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces())){
                if(n.isLoopback()||!n.isUp()||n.getName().equals("vela0")||"vela0".equals(n.getDisplayName()))continue;
                for(InetAddress a:Collections.list(n.getInetAddresses()))if(!a.isLinkLocalAddress()&&a instanceof Inet4Address)set.add(n.getName()+"="+a.getHostAddress());
            }
        }catch(SocketException ignored){}
        return set.isEmpty()?null:set.toString();
    }
    public Network getActiveNetwork(){String s=links();return s==null?null:new Network(s);}
    public Network[] getAllNetworks(){Network n=getActiveNetwork();return n==null?new Network[0]:new Network[]{n};}
    public LinkProperties getLinkProperties(Network n){
        if(n==null)return null;
        List<InetAddress> all=new ArrayList<>();for(String s:n.id().replaceAll("[\\[\\] ]","").split(","))try{all.add(InetAddress.getByName(s.substring(s.indexOf('=')+1)));}catch(UnknownHostException ignored){}
        return new LinkProperties(all);
    }
    public NetworkCapabilities getNetworkCapabilities(Network n){return new NetworkCapabilities();}
    public synchronized void registerDefaultNetworkCallback(NetworkCallback c,Handler h){
        Network now=getActiveNetwork();all.put(c,new Watch(c,h,now));if(now!=null)h.post(()->c.onAvailable(now));
        if(thread==null){thread=new Thread(this::loop,"vela-link");thread.setDaemon(true);thread.start();}
    }
    public synchronized void unregisterNetworkCallback(NetworkCallback c){if(all.remove(c)==null)throw new IllegalArgumentException();}
    private void loop(){
        while(true){
            try{Thread.sleep(2000);}catch(InterruptedException e){return;}
            Network now=getActiveNetwork();
            synchronized(this){
                if(all.isEmpty()){thread=null;return;}
                for(Watch w:all.values())if(!Objects.equals(w.last,now)){Network old=w.last;w.last=now;w.h.post(()->{if(now==null)w.c.onLost(old);else w.c.onAvailable(now);});}
            }
        }
    }
}
