package android.os;

import java.util.PriorityQueue;

/** One queue for the interface and one for every HandlerThread. */
public final class Looper {
    private static final Looper MAIN=new Looper();
    /** Called from any thread when the main queue has something new. */
    public static volatile Runnable wake=()->{};
    static final class Job implements Comparable<Job> {
        final Runnable run;final Object owner;final long at,order;
        Job(Runnable r,Object o,long at,long order){run=r;owner=o;this.at=at;this.order=order;}
        @Override public int compareTo(Job j){return at!=j.at?Long.compare(at,j.at):Long.compare(order,j.order);}
    }
    private final PriorityQueue<Job> jobs=new PriorityQueue<>();
    private long order;
    volatile Thread thread;
    private boolean quit;
    public static Looper getMainLooper(){return MAIN;}
    public static Looper myLooper(){return Thread.currentThread()==MAIN.thread?MAIN:null;}
    public Thread getThread(){return thread;}
    public static void main(Thread t){MAIN.thread=t;}
    boolean put(Runnable r,Object owner,long delay){
        synchronized(jobs){
            if(quit)return false;
            jobs.add(new Job(r,owner,SystemClock.uptimeMillis()+Math.max(0,delay),order++));jobs.notifyAll();
        }
        if(this==MAIN)wake.run();
        return true;
    }
    void remove(Object owner,Runnable r){synchronized(jobs){jobs.removeIf(j->j.owner==owner&&(r==null||j.run==r));}}
    /** Milliseconds to the next job, or -1. */
    public long next(){synchronized(jobs){Job j=jobs.peek();return j==null?-1:Math.max(0,j.at-SystemClock.uptimeMillis());}}
    private Job take(long now){synchronized(jobs){Job j=jobs.peek();return j!=null&&j.at<=now?jobs.poll():null;}}
    /** Runs what is due now. Jobs that these jobs add wait for the next call. */
    public void drain(){
        long now=SystemClock.uptimeMillis();int limit;
        synchronized(jobs){limit=jobs.size();}
        for(Job j;limit-->0&&(j=take(now))!=null;)try{j.run.run();}catch(Throwable t){Thread.UncaughtExceptionHandler h=Thread.getDefaultUncaughtExceptionHandler();if(h==null)t.printStackTrace();else h.uncaughtException(Thread.currentThread(),t);}
    }
    void loop(){
        thread=Thread.currentThread();
        while(true){
            synchronized(jobs){
                if(quit&&next()!=0)return;
                long n=next();
                if(n!=0)try{if(n<0)jobs.wait();else jobs.wait(n);}catch(InterruptedException e){return;}
            }
            drain();
        }
    }
    void quit(){synchronized(jobs){quit=true;jobs.notifyAll();}}
}
