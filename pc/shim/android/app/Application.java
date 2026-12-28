package android.app;

import android.content.*;

public class Application extends Context {
    public Application(){application=this;}
    public void onCreate(){}
    @Override public Context getApplicationContext(){return this;}
    public static String getProcessName(){return "io.vela.client";}
}
