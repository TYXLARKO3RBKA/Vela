package io.vela.client;

import android.content.SharedPreferences;
import java.util.*;
import org.json.*;

/** Remembers how servers answered at this time of the day and in this kind of network. Only on this device:
 * short marks of servers, never names or addresses. It measures nothing itself and learns from the usual checks. */
final class Habit {
    static final String ON="smartChoice",KEY="habit";
    private static final int MOST=400,LEAST=3;
    private static final long FAIL=1500;
    private final SharedPreferences prefs;
    /** "mark|time|network" → average of answers, count of checks, share of failures in thousandths. */
    private final LinkedHashMap<String,long[]> known=new LinkedHashMap<>(64,.75f,true);
    Habit(SharedPreferences p){
        prefs=p;
        try{
            JSONObject o=new JSONObject(p.getString(KEY,"{}"));
            for(Iterator<String> i=o.keys();i.hasNext();){String k=i.next();JSONArray v=o.getJSONArray(k);known.put(k,new long[]{v.getLong(0),v.getLong(1),v.getLong(2)});}
        }catch(JSONException broken){known.clear();}
    }
    /** Night, morning, day, evening. */
    static int part(int hour){return hour<6?0:hour<12?1:hour<18?2:3;}
    static String mark(String id){return UpdateCheck.hex(UpdateCheck.sha256().digest(id.getBytes(java.nio.charset.StandardCharsets.UTF_8))).substring(0,16);}
    private static String key(String id,int hour,String net){return mark(id)+"|"+part(hour)+"|"+net;}
    void add(String id,long ms,int hour,String net){
        String k=key(id,hour,net);long[] v=known.get(k);if(v==null)known.put(k,v=new long[]{0,0,0});
        double part=1d/Math.min(8,v[1]+1);
        if(ms>=0)v[0]=v[0]==0?ms:Math.round(v[0]+(Math.min(ms,20000)-v[0])*Math.max(part,.2));
        v[2]=Math.round(v[2]+((ms<0?1000:0)-v[2])*part);v[1]=Math.min(1000,v[1]+1);
        while(known.size()>MOST)known.remove(known.keySet().iterator().next());
        JSONObject o=new JSONObject();
        try{for(Map.Entry<String,long[]> e:known.entrySet())o.put(e.getKey(),new JSONArray(Arrays.asList(e.getValue()[0],e.getValue()[1],e.getValue()[2])));}catch(JSONException never){return;}
        prefs.edit().putString(KEY,o.toString()).apply();
    }
    /** Smaller is better. Null while too little is known about this time and network. */
    Long score(String id,int hour,String net){
        long[] v=known.get(key(id,hour,net));
        return v==null||v[1]<LEAST||v[0]==0?null:v[0]+FAIL*v[2]/1000*4;
    }
    int count(){return known.size();}
    void clear(){known.clear();prefs.edit().remove(KEY).apply();}
    /** The best server of the list, or the current one when the gain is small or nothing is known. */
    Vault.Entry best(Collection<Vault.Entry> all,Vault.Entry current,int hour,String net){
        Vault.Entry best=current;Long now=score(current.id,hour,net);long least=now==null?Long.MAX_VALUE:Math.round(now*.8);
        for(Vault.Entry e:all){Long s=score(e.id,hour,net);if(s!=null&&s<least&&e!=current){least=s;best=e;}}
        return best;
    }
}
