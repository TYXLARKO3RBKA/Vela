package io.vela.client;

import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import java.util.ArrayList;

/** Only the launcher aliases change. Deep links, widget and VPN intents always use Main. */
final class Launcher {
    static final int[] ICONS={R.mipmap.launcher,R.mipmap.alpine,R.mipmap.orbit,R.mipmap.dawn,R.mipmap.mono};
    static final String[] NAMES={"Парус","Вершина","Орбита","Рассвет","Графит"};
    static ComponentName alias(Context c,int i){return new ComponentName(c,"io.vela.client.Icon"+i);}
    static boolean enabled(Context c,int i){
        int state=c.getPackageManager().getComponentEnabledSetting(alias(c,i));
        return state==PackageManager.COMPONENT_ENABLED_STATE_ENABLED||
            state==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT&&i==0;
    }
    static int index(Context c){
        for(int i=1;i<ICONS.length;i++)if(enabled(c,i))return i;
        return 0;
    }
    static void change(Context c,int index){
        if(index<0||index>=ICONS.length)throw new IllegalArgumentException();
        PackageManager pm=c.getPackageManager();
        if(Build.VERSION.SDK_INT>=33){
            ArrayList<PackageManager.ComponentEnabledSetting> batch=new ArrayList<>();
            for(int i=0;i<ICONS.length;i++)
                batch.add(new PackageManager.ComponentEnabledSetting(alias(c,i),i==index?
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP));
            pm.setComponentEnabledSettings(batch);
        }else{
            // Keep at least one valid entry on older Android versions.
            pm.setComponentEnabledSetting(alias(c,index),PackageManager.COMPONENT_ENABLED_STATE_ENABLED,PackageManager.DONT_KILL_APP);
            for(int i=0;i<ICONS.length;i++)if(i!=index&&enabled(c,i))
                pm.setComponentEnabledSetting(alias(c,i),PackageManager.COMPONENT_ENABLED_STATE_DISABLED,PackageManager.DONT_KILL_APP);
        }
    }
}
