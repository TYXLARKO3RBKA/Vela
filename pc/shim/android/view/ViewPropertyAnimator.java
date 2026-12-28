package android.view;

import android.animation.*;
import java.util.*;

public class ViewPropertyAnimator {
    private static final int ALPHA=0,X=1,Y=2,SX=3,SY=4,ROT=5,RY=6;
    private final View v;
    private final Map<Integer,Float> next=new LinkedHashMap<>();
    private final Map<Integer,ValueAnimator> live=new HashMap<>();
    private long length=300,delay;
    private TimeInterpolator curve;
    private Runnable after;
    private boolean queued;
    ViewPropertyAnimator(View v){this.v=v;}
    private float get(int k){return k==ALPHA?v.getAlpha():k==X?v.getTranslationX():k==Y?v.getTranslationY():k==SX?v.getScaleX():k==SY?v.getScaleY():k==ROT?v.getRotation():v.getRotationY();}
    private void set(int k,float f){
        switch(k){case ALPHA:v.setAlpha(f);break;case X:v.setTranslationX(f);break;case Y:v.setTranslationY(f);break;case SX:v.setScaleX(f);break;case SY:v.setScaleY(f);break;case ROT:v.setRotation(f);break;default:v.setRotationY(f);}
    }
    private ViewPropertyAnimator to(int k,float f){
        next.put(k,f);
        if(!queued){queued=true;v.post(()->{if(queued)start();});}
        return this;
    }
    public ViewPropertyAnimator alpha(float f){return to(ALPHA,f);}
    public ViewPropertyAnimator translationX(float f){return to(X,f);}
    public ViewPropertyAnimator translationY(float f){return to(Y,f);}
    public ViewPropertyAnimator scaleX(float f){return to(SX,f);}
    public ViewPropertyAnimator scaleY(float f){return to(SY,f);}
    public ViewPropertyAnimator rotation(float f){return to(ROT,f);}
    public ViewPropertyAnimator rotationY(float f){return to(RY,f);}
    public ViewPropertyAnimator setDuration(long ms){length=ms;return this;}
    public ViewPropertyAnimator setStartDelay(long ms){delay=ms;return this;}
    public ViewPropertyAnimator setInterpolator(TimeInterpolator i){curve=i;return this;}
    public ViewPropertyAnimator withEndAction(Runnable r){after=r;return this;}
    public ViewPropertyAnimator withLayer(){return this;}
    public void start(){
        queued=false;Runnable job=after;after=null;
        if(next.isEmpty()){if(job!=null)v.post(job);return;}
        Map<Integer,Float> goal=new LinkedHashMap<>(next),from=new HashMap<>();next.clear();
        ValueAnimator a=ValueAnimator.ofFloat(0,1);a.setDuration(length);a.setStartDelay(delay);if(curve!=null)a.setInterpolator(curve);
        for(int k:goal.keySet()){from.put(k,get(k));live.put(k,a);}
        a.addUpdateListener(x->{float t=x.getAnimatedFraction();for(Map.Entry<Integer,Float> e:goal.entrySet())if(live.get(e.getKey())==a)set(e.getKey(),from.get(e.getKey())+(e.getValue()-from.get(e.getKey()))*t);});
        a.addListener(new AnimatorListenerAdapter(){
            boolean canceled;
            @Override public void onAnimationCancel(Animator x){canceled=true;}
            @Override public void onAnimationEnd(Animator x){live.values().removeIf(y->y==a);if(!canceled&&job!=null)job.run();}
        });
        a.start();
    }
    public void cancel(){next.clear();queued=false;after=null;for(ValueAnimator a:new ArrayList<>(new HashSet<>(live.values())))a.cancel();live.clear();}
}
