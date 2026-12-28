package android.app;

import android.content.*;

public class PendingIntent {
    public static final int FLAG_MUTABLE=4,FLAG_IMMUTABLE=1,FLAG_UPDATE_CURRENT=2;
    public final Context context;public final Intent intent;public final boolean service;
    private PendingIntent(Context c,Intent i,boolean s){context=c;intent=i;service=s;}
    public static PendingIntent getActivity(Context c,int id,Intent i,int f){return new PendingIntent(c,i,false);}
    public static PendingIntent getService(Context c,int id,Intent i,int f){return new PendingIntent(c,i,true);}
    public static PendingIntent getBroadcast(Context c,int id,Intent i,int f){return new PendingIntent(c,i,false);}
    public Object getIntentSender(){return this;}
    public void cancel(){}
}
