package io.vela.client;

import org.json.*;
import static io.vela.client.Profile.*;

/**
 * Two servers in a row. The entry sees the phone address but only an encrypted stream to the exit.
 * The exit sees the sites but only the address of the entry. A broken chain never falls back
 * to a direct connection: callers get a reason and must not start.
 */
final class Chain {
    static final String TAG="entry",HINT="Этот сервер не работает в цепочке.";
    private Chain(){}
    /** Both hops need their own encrypted TCP channel inside Xray. */
    static boolean fits(Profile p){
        if(p==null||p.tuic!=null||p.config.isEmpty()||!p.suitableForAccess()||!p.protocol.matches("VLESS|VMess|Trojan"))return false;
        try{
            JSONObject tls=stream(new JSONObject(p.config)).optJSONObject("tlsSettings");
            JSONArray alpn=tls==null?null:tls.optJSONArray("alpn");
            // XHTTP over HTTP/3 is UDP and cannot be carried by every entry.
            if(alpn!=null)for(int i=0;i<alpn.length();i++)if("h3".equals(alpn.getString(i)))return false;
            return true;
        }catch(JSONException broken){return false;}
    }
    private static JSONObject stream(JSONObject config)throws JSONException{
        return config.getJSONArray("outbounds").getJSONObject(0).getJSONObject("streamSettings");
    }
    static boolean same(Profile a,Profile b){return a.id.equals(b.id)||a.host.equalsIgnoreCase(b.host);}
    /** Null when the chain is off or can be used with this exit. */
    static String problem(Vault.Data d,Profile exit){
        if(d.hop.isEmpty())return null;
        Vault.Entry in=d.entries.get(d.hop);
        if(in==null)return "Входной сервер цепочки пропал из списка. Выбери другой";
        if(!fits(in.p))return "Входной сервер не подходит для цепочки. Выбери другой";
        if(exit==null)return null;
        if(same(in.p,exit))return "Вход и выход цепочки совпадают. Выбери разные серверы";
        return fits(exit)?null:"Этот сервер не работает в цепочке. Нужен VLESS, VMess или Trojan с TLS или REALITY";
    }
    static final long WINDOW=30000;
    /**
     * Judges only by the counters of the tunnel and sends nothing, so strict privacy stays strict.
     * @param lately received and sent bytes, see {@link Flow#lately}
     * @return true: questions go out and no answers come; false: it answers; null: too little traffic to tell
     */
    static Boolean silent(long[] lately){
        // A large upload also receives little, but a dead chain cannot take one.
        if(lately==null||lately[1]<1500||lately[1]>400000)return null;
        return lately[0]*2<lately[1];
    }
    static String build(String exit,Profile entry)throws Exception{
        JSONObject root=new JSONObject(exit);
        need(fits(entry),HINT);
        JSONObject stream=stream(root),socket=stream.optJSONObject("sockopt");
        if(socket==null)socket=new JSONObject();
        // Xray refuses the connection if this outbound is missing. It never dials directly.
        stream.put("sockopt",socket.put("dialerProxy",TAG));
        root.getJSONArray("outbounds").put(new JSONObject(entry.config).getJSONArray("outbounds").getJSONObject(0).put("tag",TAG));
        return root.toString();
    }
}
