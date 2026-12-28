package android.content;

import java.util.*;

public interface SharedPreferences {
    interface OnSharedPreferenceChangeListener {void onSharedPreferenceChanged(SharedPreferences p,String key);}
    interface Editor {
        Editor putString(String k,String v);Editor putStringSet(String k,Set<String> v);Editor putInt(String k,int v);Editor putLong(String k,long v);
        Editor putFloat(String k,float v);Editor putBoolean(String k,boolean v);Editor remove(String k);Editor clear();boolean commit();void apply();
    }
    Map<String,?> getAll();
    String getString(String k,String or);Set<String> getStringSet(String k,Set<String> or);int getInt(String k,int or);long getLong(String k,long or);float getFloat(String k,float or);boolean getBoolean(String k,boolean or);
    boolean contains(String k);Editor edit();
    void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l);
    void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l);
}
