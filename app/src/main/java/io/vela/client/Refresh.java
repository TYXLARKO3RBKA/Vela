package io.vela.client;

import android.app.job.*;
import android.content.*;
import java.net.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CancellationException;

public final class Refresh extends JobService {
    static final int ID=3301;

    // There is one automatic refresh per process. Manual imports do not share
    // this object and cannot inherit an automatic request's authority.
    static final class Run {
        private volatile boolean cancelled;
        private HttpURLConnection current;
        boolean cancelled(){return cancelled;}
        synchronized boolean start(HttpURLConnection conn){
            if(cancelled||current!=null)return false;
            current=conn;return true;
        }
        synchronized void end(){current=null;}
        void cancel(){
            final HttpURLConnection conn;
            synchronized(this){
                if(cancelled)return;
                cancelled=true;conn=current;current=null;
            }
            // disconnect() can block inside a vendor HTTP stack. Don't do it
            // on the main looper or queue it behind the download being stopped.
            if(conn!=null)new Thread(()->{
                try{conn.disconnect();}catch(RuntimeException ignored){}
            },"Vela cancel refresh").start();
        }
        Profile.Batch fetch(String source)throws Exception{return fetch(source,null);}
        Profile.Batch fetch(String source,String consentId)throws Exception{return fetch(source,consentId,null);}
        Profile.Batch fetch(String source,String consentId,Benchmark route)throws Exception{
            if(cancelled)throw new CancellationException();
            URL url=Profile.subscription(source);
            HttpURLConnection conn=route==null?(HttpURLConnection)url.openConnection(Proxy.NO_PROXY):new TunnelRequest(url,route);
            if(!start(conn)){conn.disconnect();throw new CancellationException();}
            try{
                Profile.Batch result=Profile.download(source,conn,consentId,true,this::cancelled);
                if(cancelled)throw new CancellationException();
                return result;
            }finally{end();}
        }
    }

    static void schedule(App app){
        int hours=app.refreshHours();
        if(hours==0&&app.refreshRun!=null)app.refreshRun.cancel();
        JobScheduler scheduler=app.getSystemService(JobScheduler.class);
        JobInfo old=scheduler.getPendingJob(ID);
        if(hours==0){if(old!=null)scheduler.cancel(ID);return;}
        long interval=TimeUnit.HOURS.toMillis(hours);
        if(old!=null&&old.getIntervalMillis()==interval)return;
        JobInfo job=new JobInfo.Builder(ID,new ComponentName(app,Refresh.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true)
            .setPeriodic(interval).build();
        scheduler.schedule(job);
    }
    private volatile int generation;
    private Runnable pending,watch;
    private Run run;
    private void unwatch(App app){
        if(watch!=null){app.listeners.remove(watch);watch=null;}
        if(app.refreshRun==run)app.refreshRun=null;
        run=null;
    }
    private void reset(App app){
        if(run!=null)run.cancel();
        unwatch(app);
        if(pending!=null){app.listeners.remove(pending);pending=null;}
    }
    @Override public boolean onStartJob(JobParameters p){
        int token=++generation;
        App app=(App)getApplication();
        reset(app);
        if(app.refreshHours()==0)return false;
        if(app.busy){
            pending=()->{
                if(app.busy||token!=generation)return;
                app.listeners.remove(pending);pending=null;
                if(!begin(app,p,token))jobFinished(p,false);
            };
            app.listeners.add(pending);
            return true;
        }
        return begin(app,p,token);
    }
    private boolean ready(App app){
        return app.share==null&&!app.locked&&!app.busy&&app.state==App.OFF&&app.trial==null&&app.refreshHours()!=0;
    }
    boolean begin(App app,JobParameters p,int token){
        if(!ready(app)||app.data.feedNames.isEmpty())return false;
        Vault.Data snapshot=app.data;
        Vault.Data staged=new Vault.Data(snapshot);
        Run request=new Run();
        if(app.refreshRun!=null)app.refreshRun.cancel();
        app.refreshRun=run=request;
        watch=()->{if(!ready(app)||snapshot!=app.data)request.cancel();};
        app.listeners.add(watch);
        app.probes.execute(()->{
            boolean changed=false;
            FeedDiff diff=new FeedDiff();
            // Keep only a capped candidate vault plus the current feed. A long
            // list of subscriptions must not retain every response until commit.
            for(String source:snapshot.feedNames.keySet()){
                if(token!=generation)return;
                if(request.cancelled()||app.refreshHours()==0)break;
                try{
                    Profile.Batch batch=request.fetch(source);
                    if(!request.cancelled()){
                        Vault.Data old=new Vault.Data(staged);
                        if(staged.refresh(batch)){changed=true;diff.add(FeedDiff.of(old,staged,source));}
                    }
                }catch(Exception ignored){}
            }
            boolean applied=changed;
            app.ui.post(()->{
                if(token!=generation)return;
                unwatch(app);
                if(request.cancelled()||!ready(app)||snapshot!=app.data||!applied){
                    app.journal.add(Options.Event.SKIP);jobFinished(p,false);return;
                }
                app.update(copy->{
                    if(token!=generation||app.refreshHours()==0||request.cancelled())throw new CancellationException();
                    copy.replace(staged);
                    return "";
                },()->{app.journal.add(Options.Event.REFRESH);if(!diff.empty())app.message(diff.summary());});
                app.io.execute(()->app.ui.post(()->{if(token==generation)jobFinished(p,false);}));
            });
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters p){
        generation++;reset((App)getApplication());return false;
    }
    @Override public void onDestroy(){
        generation++;reset((App)getApplication());super.onDestroy();
    }
}
