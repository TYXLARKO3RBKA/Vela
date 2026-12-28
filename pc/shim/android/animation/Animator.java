package android.animation;

import java.util.*;

public abstract class Animator {
    public interface AnimatorListener {
        default void onAnimationStart(Animator a){}
        default void onAnimationEnd(Animator a){}
        default void onAnimationCancel(Animator a){}
        default void onAnimationRepeat(Animator a){}
    }
    protected List<AnimatorListener> listeners=new ArrayList<>();
    public void addListener(AnimatorListener l){listeners.add(l);}
    public abstract Animator setDuration(long ms);
    public abstract void setInterpolator(TimeInterpolator i);
    public abstract void start();
    public abstract void cancel();
    public abstract void end();
    public abstract boolean isRunning();
}
