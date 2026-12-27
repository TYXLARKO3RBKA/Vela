package io.vela.client;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.Build;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Local subscription metadata only. Does not refresh feeds or require a network. */
public final class Expiry extends JobService {
    static final String CHANNEL="expiry",ENABLED="expiryAlerts",SENT="expirySent";
    static final int JOB=3302,NOTICE=3303;
    static long seconds(String usage){
        if(usage==null||usage.length()>512)return 0;
        for(String part:usage.split(";")){
            String[] pair=part.split("=",2);
            if(pair.length!=2||!"expire".equalsIgnoreCase(pair[0].trim()))continue;
            String value=pair[1].trim();
            if(!value.matches("[0-9]{1,13}"))return 0;
            long time=Long.parseLong(value);
            if(value.length()==13)time/=1000;
            return time<32503680000L?time:0;
        }
        return 0;
    }
    static int stage(long expiry,long now){
        if(expiry<=0||expiry-now>259200)return 0;
        if(expiry<=now)return 3;
        return expiry-now<=86400?2:1;
    }
    static boolean enabled(App a){return a.prefs.getBoolean(ENABLED,false);}
    static boolean allowed(App a){
        NotificationManager m=a.getSystemService(NotificationManager.class);
        if(m==null||!m.areNotificationsEnabled())return false;
        if(Build.VERSION.SDK_INT>=33&&a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
            !=android.content.pm.PackageManager.PERMISSION_GRANTED)return false;
        NotificationChannel c=m.getNotificationChannel(CHANNEL);
        return c==null||c.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    static void enable(App a,boolean on){
        a.prefs.edit().putBoolean(ENABLED,on).apply();
        sync(a);
    }
    static void sync(App a){
        try{
            JobScheduler scheduler=a.getSystemService(JobScheduler.class);
            NotificationManager m=a.getSystemService(NotificationManager.class);
            if(!enabled(a)){
                if(scheduler.getPendingJob(JOB)!=null)scheduler.cancel(JOB);
                if(a.prefs.contains(SENT)){m.cancel(NOTICE);a.prefs.edit().remove(SENT).apply();}
                return;
            }
            if(a.locked||a.busy)return;
            long now=System.currentTimeMillis()/1000;
            Set<String> seen=a.prefs.getStringSet(SENT,Collections.emptySet());
            Set<String> next=new HashSet<>();
            boolean future=false;
            int urgent=0;
            for(String source:a.data.feedNames.keySet()){
                long end=seconds(a.data.usage.get(source));
                future|=end>now;
                int level=stage(end,now);
                if(level==0)continue;
                String stamp=Profile.hash(source+"\n"+end+"\n"+level);
                next.add(stamp);
                if(!seen.contains(stamp))urgent=Math.max(urgent,level);
            }
            if(!future){if(scheduler.getPendingJob(JOB)!=null)scheduler.cancel(JOB);}
            else if(scheduler.getPendingJob(JOB)==null){
                JobInfo job=new JobInfo.Builder(JOB,new ComponentName(a,Expiry.class))
                    .setPersisted(true).setPeriodic(TimeUnit.HOURS.toMillis(6)).build();
                if(scheduler.schedule(job)!=JobScheduler.RESULT_SUCCESS)a.message("Не удалось запланировать напоминание");
            }
            if(next.isEmpty())m.cancel(NOTICE);
            if(urgent>0){
                if(!allowed(a))return;
                boolean en=a.prefs.getBoolean("en",false);
                m.createNotificationChannel(new NotificationChannel(CHANNEL,en?"Subscriptions":"Срок подписки",NotificationManager.IMPORTANCE_DEFAULT));
                String[] text=en?new String[]{"","Subscription expires within 3 days","Subscription expires within 24 hours","Subscription expired"}:
                    new String[]{"","До конца подписки не больше 3 дней","До конца подписки не больше суток","Срок подписки истёк"};
                Intent i=new Intent(a,Main.class).setAction("io.vela.EXPIRY").setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
                PendingIntent open=PendingIntent.getActivity(a,NOTICE,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
                m.notify(NOTICE,new Notification.Builder(a,CHANNEL).setSmallIcon(R.drawable.sail)
                    .setContentTitle("Vela").setContentText(text[urgent]).setLocalOnly(true)
                    .setVisibility(Notification.VISIBILITY_SECRET).setAutoCancel(true).setContentIntent(open).build());
            }
            if(!seen.equals(next)||!a.prefs.contains(SENT))a.prefs.edit().putStringSet(SENT,next).apply();
        }catch(Exception unavailable){if(enabled(a))a.message("Не удалось запланировать напоминание");}
    }
    private Runnable pending;
    @Override public boolean onStartJob(JobParameters p){
        App a=(App)getApplication();
        if(!a.busy){sync(a);return false;}
        pending=()->{
            if(a.busy||pending==null)return;
            a.listeners.remove(pending);pending=null;
            sync(a);jobFinished(p,false);
        };
        a.listeners.add(pending);return true;
    }
    @Override public boolean onStopJob(JobParameters p){
        if(pending!=null)((App)getApplication()).listeners.remove(pending);
        pending=null;return false;
    }
}
