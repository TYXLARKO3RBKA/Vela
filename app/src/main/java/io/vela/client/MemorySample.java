package io.vela.client;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Debug;
import android.os.Process;
import java.util.*;

/** One local snapshot requested by the user. PSS apportions shared pages.
 * Standalone native processes are not enumerated by ActivityManager. */
final class MemorySample {
    long mainKiB,otherKiB;
    int others;
    boolean incomplete;
    static boolean owned(String pkg,ActivityManager.RunningAppProcessInfo p){
        return p!=null&&p.pid>0&&p.pid!=Process.myPid()&&p.uid==Process.myUid()
            &&p.processName!=null&&p.processName.startsWith(pkg+":");
    }
    static MemorySample read(Context context){
        MemorySample sample=new MemorySample();
        try{
            Debug.MemoryInfo self=new Debug.MemoryInfo();
            Debug.getMemoryInfo(self);sample.mainKiB=self.getTotalPss();
        }catch(RuntimeException ignored){sample.incomplete=true;}
        try{
            ActivityManager manager=context.getSystemService(ActivityManager.class);
            List<ActivityManager.RunningAppProcessInfo> running=manager.getRunningAppProcesses();
            if(running==null){sample.incomplete=true;return sample;}
            int[] pids=running.stream().filter(p->owned(context.getPackageName(),p))
                .mapToInt(p->p.pid).distinct().toArray();
            if(pids.length==0)return sample;
            Debug.MemoryInfo[] data=manager.getProcessMemoryInfo(pids);
            if(data==null){sample.incomplete=true;return sample;}
            if(data.length!=pids.length)sample.incomplete=true;
            for(Debug.MemoryInfo m:data){
                int size=m==null?0:m.getTotalPss();
                if(size<=0){sample.incomplete=true;continue;}
                sample.otherKiB+=size;sample.others++;
            }
        }catch(RuntimeException ignored){sample.incomplete=true;}
        return sample;
    }
    static String size(long kib,boolean en){
        if(kib<=0)return "—";
        return String.format(en?Locale.US:Locale.forLanguageTag("ru"),"%.1f %s",kib/1024.0,en?"MiB":"МиБ");
    }
}
