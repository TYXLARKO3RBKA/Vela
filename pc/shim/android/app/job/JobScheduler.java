package android.app.job;

import android.content.*;
import android.os.*;
import java.util.*;

/** Jobs run while Vela runs. The time of the last run survives a restart. */
public class JobScheduler {
    public static final int RESULT_SUCCESS=1;
    private final Map<Integer,JobInfo> jobs=new HashMap<>();private final Map<Integer,JobService> live=new HashMap<>();
    private final Handler h=new Handler(Looper.getMainLooper());
    private SharedPreferences prefs(){return Context.application.getSharedPreferences("jobs",0);}
    public JobInfo getPendingJob(int id){return jobs.get(id);}
    public void cancel(int id){jobs.remove(id);JobService s=live.remove(id);if(s!=null){s.onStopJob(new JobParameters(id));s.onDestroy();}}
    public int schedule(JobInfo j){jobs.put(j.id,j);wait(j);return RESULT_SUCCESS;}
    private void wait(JobInfo j){
        long now=System.currentTimeMillis(),last=prefs().getLong("job"+j.id,0),left=last<=0||last>now?0:last+j.period-now;
        h.postDelayed(()->run(j),Math.max(20000,Math.min(left,3600000)));
    }
    private void run(JobInfo j){
        if(jobs.get(j.id)!=j)return;
        long now=System.currentTimeMillis(),last=prefs().getLong("job"+j.id,0);
        if(last>0&&last<=now&&now-last<j.period||live.containsKey(j.id)){wait(j);return;}
        prefs().edit().putLong("job"+j.id,now).apply();
        try{
            JobService s=(JobService)j.service.getDeclaredConstructor().newInstance();JobParameters p=new JobParameters(j.id);live.put(j.id,s);
            s.done=()->h.post(()->{if(live.remove(j.id,s))s.onDestroy();});
            if(!s.onStartJob(p)&&live.remove(j.id,s))s.onDestroy();
        }catch(ReflectiveOperationException e){live.remove(j.id);}
        wait(j);
    }
}
