package android.os;

import java.util.*;

public class Bundle {
    private final Map<String,Object> m=new HashMap<>();
    public void putInt(String k,int v){m.put(k,v);}
    public int getInt(String k){return getInt(k,0);}
    public int getInt(String k,int or){Object v=m.get(k);return v instanceof Integer?(int)v:or;}
}
