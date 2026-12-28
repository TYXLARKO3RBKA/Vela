package android.content;

import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Settings in one JSON file. Every value keeps its type. */
final class FilePreferences implements SharedPreferences {
    private final AtomicFile file;
    private final Map<String,Object> all=new HashMap<>();
    private final Object disk=new Object();
    private long version,written;
    private static final java.util.concurrent.ExecutorService WRITER=java.util.concurrent.Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"vela-settings");t.setDaemon(true);return t;});
    static void flush(){try{WRITER.submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);}catch(Exception ignored){}}
    FilePreferences(File f){
        file=new AtomicFile(f);
        try{
            JSONObject o=new JSONObject(new String(file.readFully(),StandardCharsets.UTF_8));
            for(Iterator<String> i=o.keys();i.hasNext();){
                String k=i.next();JSONArray v=o.getJSONArray(k);
                switch(v.getString(0)){
                    case "i":all.put(k,v.getInt(1));break;case "l":all.put(k,v.getLong(1));break;case "f":all.put(k,(float)v.getDouble(1));break;case "b":all.put(k,v.getBoolean(1));break;case "s":all.put(k,v.getString(1));break;
                    case "t":{Set<String> s=new LinkedHashSet<>();for(int n=1;n<v.length();n++)s.add(v.getString(n));all.put(k,s);}
                }
            }
        }catch(IOException missing){}
        catch(JSONException broken){all.clear();f.renameTo(new File(f.getPath()+".broken"));}
    }
    private boolean write(){
        String text;long mine;
        synchronized(all){
            mine=version;JSONObject o=new JSONObject();
            try{for(Map.Entry<String,Object> e:all.entrySet()){
                JSONArray a=new JSONArray();Object v=e.getValue();
                if(v instanceof Set){a.put("t");for(Object x:(Set<?>)v)a.put(x);}
                else if(v instanceof Float)a.put("f").put((double)(Float)v);
                else a.put(v instanceof Integer?"i":v instanceof Long?"l":v instanceof Boolean?"b":"s").put(v);
                o.put(e.getKey(),a);
            }}catch(JSONException e){return false;}
            text=o.toString();
        }
        synchronized(disk){
            if(mine<written)return true;
            FileOutputStream out=null;
            try{out=file.startWrite();out.write(text.getBytes(StandardCharsets.UTF_8));file.finishWrite(out);written=mine;return true;}
            catch(IOException|UncheckedIOException e){file.failWrite(out);return false;}
        }
    }
    @Override public Map<String,?> getAll(){synchronized(all){return new HashMap<>(all);}}
    @SuppressWarnings("unchecked") private <T> T get(String k,T or){synchronized(all){Object v=all.get(k);return v==null?or:(T)v;}}
    @Override public String getString(String k,String or){return get(k,or);}
    @Override public Set<String> getStringSet(String k,Set<String> or){Set<String> s=get(k,or);return s==null?null:new LinkedHashSet<>(s);}
    @Override public int getInt(String k,int or){return get(k,or);}
    @Override public long getLong(String k,long or){return get(k,or);}
    @Override public float getFloat(String k,float or){return get(k,or);}
    @Override public boolean getBoolean(String k,boolean or){return get(k,or);}
    @Override public boolean contains(String k){synchronized(all){return all.containsKey(k);}}
    @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}
    @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}
    @Override public Editor edit(){return new Editor(){
        private final Map<String,Object> next=new LinkedHashMap<>();private boolean wipe;
        private Editor put(String k,Object v){next.put(k,v);return this;}
        @Override public Editor putString(String k,String v){return put(k,v);}
        @Override public Editor putStringSet(String k,Set<String> v){return put(k,v==null?null:new LinkedHashSet<>(v));}
        @Override public Editor putInt(String k,int v){return put(k,v);}
        @Override public Editor putLong(String k,long v){return put(k,v);}
        @Override public Editor putFloat(String k,float v){return put(k,v);}
        @Override public Editor putBoolean(String k,boolean v){return put(k,v);}
        @Override public Editor remove(String k){return put(k,null);}
        @Override public Editor clear(){wipe=true;return this;}
        private void merge(){synchronized(all){if(wipe)all.clear();wipe=false;for(Map.Entry<String,Object> e:next.entrySet())if(e.getValue()==null)all.remove(e.getKey());else all.put(e.getKey(),e.getValue());next.clear();version++;}}
        @Override public boolean commit(){merge();return write();}
        @Override public void apply(){merge();WRITER.execute(FilePreferences.this::write);}
    };}
}
