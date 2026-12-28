package io.vela.client;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.view.*;
import android.widget.FrameLayout;

/** A square switch with an icon. When it turns on, it fills with the accent and its corners become round. */
final class Flip extends FrameLayout {
    private final Art a;
    private final View usual,bright;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float on;
    private ValueAnimator turn;
    Flip(Art art,String icon,boolean checked){
        super(art.ctx);a=art;setWillNotDraw(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        usual=a.icon(icon,a.primary,23);bright=a.icon(icon,a.onPrimary,23);addView(usual,-1,-1);addView(bright,-1,-1);set(checked?1:0);
    }
    private void set(float part){on=part;float p=Math.max(0,Math.min(1,part));bright.setAlpha(p);usual.setAlpha(1-p);invalidate();}
    void show(boolean checked){
        if(turn!=null)turn.cancel();
        if(!ValueAnimator.areAnimatorsEnabled()||!isAttachedToWindow()){set(checked?1:0);return;}
        turn=ValueAnimator.ofFloat(on,checked?1:0);turn.setDuration(a.ms(checked?420:260));
        turn.setInterpolator(checked?new android.view.animation.OvershootInterpolator(2.2f):new android.view.animation.DecelerateInterpolator());
        turn.addUpdateListener(v->set((float)v.getAnimatedValue()));turn.start();
    }
    @Override protected void onDraw(Canvas c){
        float w=getWidth(),h=getHeight(),p=Math.max(0,Math.min(1,on)),in=Math.min(w,h)*(.04f*(1-on)),r=Math.min(w,h)*(.27f+.13f*p);
        pen.setStyle(Paint.Style.FILL);pen.setColor(Art.mix(a.soft,a.primary,p));if(a.glass!=null)pen.setAlpha(Math.round(255*(1-(1-a.glass.veil(a.primary,a.onPrimary,true))*p)));
        c.drawRoundRect(in,in,w-in,h-in,r,r,pen);
        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(a.dp(1));pen.setColor(0xffffffff);pen.setAlpha(a.dark?42:110);
        if(a.glass!=null&&!a.glass.matte)c.drawRoundRect(in+1,in+1,w-in-1,h-in-1,r,r,pen);
    }
    @Override protected void onDetachedFromWindow(){if(turn!=null)turn.cancel();super.onDetachedFromWindow();}
}
