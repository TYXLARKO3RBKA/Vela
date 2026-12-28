package android.app.job;

public class JobInfo {
    public static final int NETWORK_TYPE_ANY=1;
    int id;long period;Class<?> service;
    public long getIntervalMillis(){return period;}
    public static class Builder {
        private final JobInfo j=new JobInfo();
        public Builder(int id,android.content.ComponentName c){j.id=id;j.service=c.type;}
        public Builder setRequiredNetworkType(int t){return this;}
        public Builder setPersisted(boolean on){return this;}
        public Builder setPeriodic(long ms){j.period=ms;return this;}
        public JobInfo build(){return j;}
    }
}
