package io.vela.client;

import android.content.Context;

/** The icon of the window, the panel and the tray. */
final class Launcher {
    static final int[] ICONS={R.mipmap.launcher,R.mipmap.alpine,R.mipmap.orbit,R.mipmap.dawn,R.mipmap.mono};
    static final String[] NAMES={"Парус","Вершина","Орбита","Рассвет","Графит"};
    private static final String KEY="pcIcon";
    static int index(Context c){return Tuning.index(((App)c.getApplicationContext()).prefs,KEY,ICONS.length);}
    static void change(Context c,int index){
        if(index<0||index>=ICONS.length)throw new IllegalArgumentException();
        ((App)c.getApplicationContext()).prefs.edit().putInt(KEY,index).apply();Desk.icon();
    }
}
