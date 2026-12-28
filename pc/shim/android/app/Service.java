package android.app;

import android.content.*;
import android.os.IBinder;

public abstract class Service extends ContextWrapper {
    public static final int START_STICKY=1,START_NOT_STICKY=2,STOP_FOREGROUND_REMOVE=1;
    private boolean stopped;
    public Service(){super(null);}
    public Application getApplication(){return application;}
    public void onCreate(){}
    public void onDestroy(){}
    public int onStartCommand(Intent i,int flags,int id){return START_NOT_STICKY;}
    public IBinder onBind(Intent i){return null;}
    public void onTaskRemoved(Intent i){}
    public void startForeground(int id,Notification n){getSystemService(NotificationManager.class).notify(id,n);last=id;}
    public void startForeground(int id,Notification n,int type){startForeground(id,n);}
    private int last;
    public void stopForeground(int mode){getSystemService(NotificationManager.class).cancel(last);}
    public void stopSelf(){if(stopped)return;stopped=true;io.vela.client.Desk.ended(this);}
    public void stopSelf(int id){stopSelf();}
}
