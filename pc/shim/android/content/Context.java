package android.content;

import android.content.pm.PackageManager;
import android.content.res.*;
import java.io.File;
import java.util.*;

public abstract class Context {
    public static final int MODE_PRIVATE=0,RECEIVER_NOT_EXPORTED=4,BIND_AUTO_CREATE=1,TRIM_MEMORY_RUNNING_LOW=10;
    /** Where settings live. The host sets it before anything else runs. */
    public static File home;
    /** The accent of the system, or 0. */
    public static int accent;
    private static final Map<String,SharedPreferences> PREFS=new HashMap<>();
    private static final Map<Class<?>,Object> SERVICES=new HashMap<>();
    private static final Resources RES=new Resources();
    public static android.app.Application application;
    public abstract Context getApplicationContext();
    public String getPackageName(){return "io.vela.client";}
    public Resources getResources(){return RES;}
    public AssetManager getAssets(){return RES.getAssets();}
    public File getFilesDir(){File f=new File(home,"files");f.mkdirs();return f;}
    public File getNoBackupFilesDir(){File f=new File(home,"data");f.mkdirs();return f;}
    public File getCacheDir(){File f=new File(home,"cache");f.mkdirs();return f;}
    public int getColor(int id){return id==android.R.color.system_accent1_600&&accent!=0?accent:0xff2f7fd8;}
    public ContentResolver getContentResolver(){return new ContentResolver();}
    public android.content.pm.ApplicationInfo getApplicationInfo(){return new android.content.pm.ApplicationInfo();}
    public PackageManager getPackageManager(){return new PackageManager();}
    public SharedPreferences getSharedPreferences(String name,int mode){synchronized(PREFS){return PREFS.computeIfAbsent(name,n->new FilePreferences(new File(new File(home,"settings"),n+".json")));}}
    /** Waits for settings that are still on their way to the disk. */
    public static void flush(){FilePreferences.flush();}
    @SuppressWarnings("unchecked") public <T> T getSystemService(Class<T> type){
        synchronized(SERVICES){return (T)SERVICES.computeIfAbsent(type,t->{try{return t.getDeclaredConstructor().newInstance();}catch(ReflectiveOperationException e){return null;}});}
    }
    public void startActivity(Intent i){io.vela.client.Desk.open(i);}
    public ComponentName startForegroundService(Intent i){return startService(i);}
    public ComponentName startService(Intent i){io.vela.client.Desk.service(this,i);return null;}
    public java.util.concurrent.Executor getMainExecutor(){return new android.os.Handler(android.os.Looper.getMainLooper())::post;}
    public int checkSelfPermission(String p){return PackageManager.PERMISSION_GRANTED;}
    public Intent registerReceiver(BroadcastReceiver r,IntentFilter f){return null;}
    public Intent registerReceiver(BroadcastReceiver r,IntentFilter f,int flags){return null;}
    public void unregisterReceiver(BroadcastReceiver r){}
}
