package android.content;

import android.net.Uri;
import android.os.Parcelable;
import java.util.*;

public class Intent implements Parcelable {
    public static final String ACTION_MAIN="android.intent.action.MAIN",ACTION_VIEW="android.intent.action.VIEW",ACTION_SEND="android.intent.action.SEND",ACTION_OPEN_DOCUMENT="android.intent.action.OPEN_DOCUMENT",
        ACTION_CREATE_DOCUMENT="android.intent.action.CREATE_DOCUMENT",CATEGORY_LAUNCHER="android.intent.category.LAUNCHER",CATEGORY_OPENABLE="android.intent.category.OPENABLE",CATEGORY_BROWSABLE="android.intent.category.BROWSABLE",
        EXTRA_TEXT="android.intent.extra.TEXT",EXTRA_TITLE="android.intent.extra.TITLE",EXTRA_MIME_TYPES="android.intent.extra.MIME_TYPES",EXTRA_INTENT="android.intent.extra.INTENT",EXTRA_STREAM="android.intent.extra.STREAM";
    public static final int FLAG_ACTIVITY_NEW_TASK=1,FLAG_ACTIVITY_SINGLE_TOP=2,FLAG_ACTIVITY_CLEAR_TOP=4,FLAG_ACTIVITY_CLEAR_TASK=8,FLAG_GRANT_READ_URI_PERMISSION=16;
    private String action,type;private Uri data;private Class<?> target;private int flags;
    private final Set<String> categories=new HashSet<>();private final Map<String,Object> extras=new HashMap<>();
    public Intent(){}
    public Intent(String a){action=a;}
    public Intent(String a,Uri d){action=a;data=d;}
    public Intent(Context c,Class<?> t){target=t;}
    public static Intent createChooser(Intent i,CharSequence title){return i;}
    public String getAction(){return action;}
    public Intent setAction(String a){action=a;return this;}
    public Uri getData(){return data;}
    public Intent setData(Uri d){data=d;return this;}
    public String getType(){return type;}
    public Intent setType(String t){type=t;return this;}
    public Class<?> target(){return target;}
    public Intent addCategory(String c){categories.add(c);return this;}
    public boolean hasCategory(String c){return categories.contains(c);}
    public Intent addFlags(int f){flags|=f;return this;}
    public Intent setFlags(int f){flags=f;return this;}
    public Intent setPackage(String p){return this;}
    public int getFlags(){return flags;}
    public Intent putExtra(String k,String v){extras.put(k,v);return this;}
    public Intent putExtra(String k,String[] v){extras.put(k,v);return this;}
    public Intent putExtra(String k,int v){extras.put(k,v);return this;}
    public Intent putExtra(String k,long v){extras.put(k,v);return this;}
    public Intent putExtra(String k,boolean v){extras.put(k,v);return this;}
    public boolean hasExtra(String k){return extras.containsKey(k);}
    public void removeExtra(String k){extras.remove(k);}
    public String getStringExtra(String k){Object v=extras.get(k);return v instanceof String?(String)v:null;}
    public String[] getStringArrayExtra(String k){Object v=extras.get(k);return v instanceof String[]?(String[])v:null;}
    public int getIntExtra(String k,int or){Object v=extras.get(k);return v instanceof Integer?(int)v:or;}
    public long getLongExtra(String k,long or){Object v=extras.get(k);return v instanceof Long?(long)v:or;}
    public boolean getBooleanExtra(String k,boolean or){Object v=extras.get(k);return v instanceof Boolean?(boolean)v:or;}
}
