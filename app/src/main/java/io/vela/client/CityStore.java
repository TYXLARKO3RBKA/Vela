package io.vela.client;

import android.content.SharedPreferences;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import org.json.JSONObject;

/** Serialise the selected location on App.io. Never fall back to plaintext. */
final class CityStore {
    static final String RECORD="weatherCity401";
    private volatile int change;
    private Weather.City selected;
    Weather.City get(){return selected;}

    void load(App app){
        int ticket=change;
        app.io.execute(()->{
            SharedPreferences p=app.prefs;
            boolean legacy=p.contains("meteoName")||p.contains("meteoPoint");
            Weather.City city=null;
            boolean failed=false;
            try{
                if(p.getInt("sky",Weather.CLOUD)!=Weather.CITY){
                    if(legacy||p.contains(RECORD))failed=!clear(p).commit();
                }else if(p.contains(RECORD)){
                    String saved=p.getString(RECORD,"");
                    Benchmark.check(saved.length()<=4096);
                    byte[] raw=app.vault.city(Base64.getDecoder().decode(saved),false);
                    try{
                        JSONObject d=new JSONObject(new String(raw,StandardCharsets.UTF_8));
                        city=new Weather.City(d.getString("label"),d.getString("point"));
                    }finally{Arrays.fill(raw,(byte)0);}
                    if(legacy)failed=!removeLegacy(p).commit();
                }else if(legacy){
                    city=new Weather.City(p.getString("meteoName",""),p.getString("meteoPoint",""));
                    failed=!save(app,city);
                }
            }catch(Exception invalid){
                if(legacy)removeLegacy(p).commit();
                failed=true;
            }
            Weather.City loaded=city;boolean alert=failed;
            app.ui.post(()->{
                if(ticket!=change)return;
                selected=loaded;
                if(alert)warn(app);
            });
        });
    }
    private static SharedPreferences.Editor removeLegacy(SharedPreferences p){
        return p.edit().remove("meteoName").remove("meteoPoint");
    }
    private static SharedPreferences.Editor clear(SharedPreferences p){return removeLegacy(p).remove(RECORD);}
    private static boolean save(App app,Weather.City city)throws Exception{
        if(city==null)return clear(app.prefs).commit();
        byte[] raw=Profile.obj("label",city.label,"point",city.location).toString().getBytes(StandardCharsets.UTF_8);
        try{
            String text=Base64.getEncoder().encodeToString(app.vault.city(raw,true));
            return removeLegacy(app.prefs).putString(RECORD,text).commit();
        }finally{Arrays.fill(raw,(byte)0);}
    }
    private static void warn(App app){app.message("Проверь выбранный город. Защищённое хранилище погоды недоступно.");}
    void choose(App app,Weather.City city){
        final int ticket=++change;selected=city;
        // Drop an older selection immediately, including legacy data.
        clear(app.prefs).apply();
        app.io.execute(()->{
            if(ticket!=change)return;
            boolean ok;
            try{ok=save(app,city);}catch(Exception error){ok=false;}
            if(!ok)app.ui.post(()->{if(ticket==change)warn(app);});
        });
    }
}
