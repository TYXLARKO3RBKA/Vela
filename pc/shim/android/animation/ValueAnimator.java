package android.animation;

import android.os.*;
import java.util.*;

public class ValueAnimator extends Animator {
    public interface AnimatorUpdateListener {void onAnimationUpdate(ValueAnimator a);}
    public static final int INFINITE=-1,RESTART=1,REVERSE=2;
    /** The host asks for a frame while something moves. */
    public static volatile Runnable frame=()->{};
    public static volatile boolean enabled=true;
    private static final Set<ValueAnimator> LIVE=new LinkedHashSet<>();
    private float[] values={0,1};
    private long length=300,delay,begin=-1;
    private int repeat,mode=RESTART,round;
    private float part,now;
    private boolean running,reversed;
    private TimeInterpolator curve=t->(float)(Math.cos((t+1)*Math.PI)/2+.5);
    private final List<AnimatorUpdateListener> updates=new ArrayList<>();
    public static ValueAnimator ofFloat(float... v){ValueAnimator a=new ValueAnimator();a.values=v.clone();a.now=v[0];return a;}
    public static boolean areAnimatorsEnabled(){return enabled;}
    public static boolean busy(){return !LIVE.isEmpty();}
    /** One step for everything that moves. Called before a frame is drawn. */
    public static void step(){
        if(LIVE.isEmpty())return;
        long t=SystemClock.uptimeMillis();
        for(ValueAnimator a:new ArrayList<>(LIVE))if(a.running)a.at(t);
    }
    public void addUpdateListener(AnimatorUpdateListener l){updates.add(l);}
    public void removeAllUpdateListeners(){updates.clear();}
    @Override public ValueAnimator setDuration(long ms){length=ms;return this;}
    public long getDuration(){return length;}
    public void setStartDelay(long ms){delay=ms;}
    @Override public void setInterpolator(TimeInterpolator i){curve=i==null?t->t:i;}
    public void setRepeatCount(int n){repeat=n;}
    public void setRepeatMode(int m){mode=m;}
    public Object getAnimatedValue(){return now;}
    public float getAnimatedFraction(){return part;}
    @Override public boolean isRunning(){return running;}
    public boolean isStarted(){return running;}
    protected void prepare(){}
    @Override public void start(){
        if(running){running=false;LIVE.remove(this);}
        running=true;reversed=false;round=0;begin=SystemClock.uptimeMillis()+delay;prepare();LIVE.add(this);
        for(AnimatorListener l:new ArrayList<>(listeners))l.onAnimationStart(this);
        if(delay<=0)apply(0);
        if(length<=0&&delay<=0){finish();return;}
        frame.run();
    }
    public void reverse(){float[] v=new float[values.length];for(int i=0;i<v.length;i++)v[i]=values[v.length-1-i];values=v;start();}
    protected void apply(float t){
        part=curve.getInterpolation(t);
        if(values.length==1)now=values[0];
        else{float x=part*(values.length-1);int i=Math.max(0,Math.min(values.length-2,(int)Math.floor(x)));now=values[i]+(values[i+1]-values[i])*(x-i);}
        update(part);
        for(AnimatorUpdateListener l:new ArrayList<>(updates))l.onAnimationUpdate(this);
    }
    protected void update(float part){}
    private void at(long t){
        if(t<begin)return;
        float x=length<=0?1:(t-begin)/(float)length;
        if(x>=1&&(repeat<0||round<repeat)&&length>0){
            int turns=(int)x;round+=turns;begin+=turns*length;x-=turns;if(mode==REVERSE&&turns%2==1)reversed=!reversed;
            for(AnimatorListener l:new ArrayList<>(listeners))l.onAnimationRepeat(this);
        }
        boolean over=x>=1;x=Math.min(1,x);
        apply(reversed?1-x:x);
        if(over&&running)finish();
    }
    private void finish(){
        if(!running)return;
        running=false;LIVE.remove(this);
        for(AnimatorListener l:new ArrayList<>(listeners))l.onAnimationEnd(this);
    }
    @Override public void cancel(){
        if(!running)return;
        for(AnimatorListener l:new ArrayList<>(listeners))l.onAnimationCancel(this);
        finish();
    }
    @Override public void end(){if(!running){start();if(!running)return;}apply(1);finish();}
}
