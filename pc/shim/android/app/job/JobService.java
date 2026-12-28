package android.app.job;

public abstract class JobService extends android.app.Service {
    Runnable done=()->{};
    public abstract boolean onStartJob(JobParameters p);
    public abstract boolean onStopJob(JobParameters p);
    public final void jobFinished(JobParameters p,boolean again){done.run();}
}
