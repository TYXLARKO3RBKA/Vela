package android.view;

import android.animation.*;

public final class ViewAnimationUtils {
    public static Animator createCircularReveal(View v,int x,int y,float from,float to){
        ValueAnimator a=ValueAnimator.ofFloat(from,to);
        a.addUpdateListener(z->v.reveal(x,y,(float)z.getAnimatedValue()));
        a.addListener(new AnimatorListenerAdapter(){@Override public void onAnimationEnd(Animator z){v.reveal(0,0,-1);}});
        return a;
    }
}
