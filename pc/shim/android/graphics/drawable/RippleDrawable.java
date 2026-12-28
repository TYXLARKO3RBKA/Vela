package android.graphics.drawable;

import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.graphics.*;

/** A wave from the pointer, and a light veil under the mouse. */
public class RippleDrawable extends LayerDrawable {
    private final int color;
    private final Drawable mask;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float x,y,grow,fade,over;
    private boolean pressed,hovered;
    private ValueAnimator wave,veil;
    public RippleDrawable(ColorStateList c,Drawable content,Drawable mask){super(new Drawable[]{content});color=c.color;this.mask=mask;}
    @Override protected void onBoundsChange(Rect r){super.onBoundsChange(r);if(mask!=null)mask.setBounds(r.left,r.top,r.right,r.bottom);}
    @Override public void touch(boolean down,boolean hover,float px,float py){
        if(hover!=hovered){
            hovered=hover;if(veil!=null)veil.cancel();
            float from=over;veil=ValueAnimator.ofFloat(0,1);veil.setDuration(140);
            veil.addUpdateListener(v->{over=from+((hovered?1:0)-from)*(float)v.getAnimatedValue();invalidateSelf();});veil.start();
        }
        if(down==pressed)return;
        pressed=down;if(wave!=null)wave.cancel();
        if(down){
            x=px;y=py;grow=0;fade=1;wave=ValueAnimator.ofFloat(0,1);wave.setDuration(320);
            wave.addUpdateListener(v->{float t=(float)v.getAnimatedValue();grow=1-(1-t)*(1-t);invalidateSelf();});
        }else{
            float from=grow,strong=fade;wave=ValueAnimator.ofFloat(0,1);wave.setDuration(300);
            wave.addUpdateListener(v->{float t=(float)v.getAnimatedValue();grow=from+(1-from)*Math.min(1,t*1.6f);fade=strong*(1-t);invalidateSelf();});
        }
        wave.start();
    }
    @Override public void draw(Canvas c){
        super.draw(c);
        if(over<=0&&fade<=0)return;
        Rect b=getBounds();c.save();
        if(mask instanceof GradientDrawable)((GradientDrawable)mask).clip(c);else c.clipRect(b.left,b.top,b.right,b.bottom);
        if(over>0){p.setColor(color&0xffffff|Math.round((color>>>24)*.42f*over)<<24);c.drawRect(b.left,b.top,b.right,b.bottom,p);}
        if(fade>0&&grow>0){
            float far=(float)Math.hypot(Math.max(x-b.left,b.right-x),Math.max(y-b.top,b.bottom-y));
            p.setColor(color&0xffffff|Math.round((color>>>24)*fade)<<24);c.drawCircle(x,y,far*grow,p);
        }
        c.restore();
    }
}
