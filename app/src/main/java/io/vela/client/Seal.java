package io.vela.client;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.FrameLayout;

/** The sign of a server. The chosen one opens from a circle into a flower, and its row takes the accent colour. */
final class Seal extends FrameLayout {
    private final Art a;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private View bright,plain;
    private Drawable row;
    private float on;
    private ValueAnimator turn;
    Seal(Art art){super(art.ctx);a=art;setWillNotDraw(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);}
    /** Either a flag, which keeps its colours, or an icon in two colours. */
    void sign(View flag){addView(flag,-1,-1);}
    void sign(View usual,View chosen){plain=usual;bright=chosen;addView(usual,-1,-1);addView(chosen,-1,-1);}
    /** The surface of the row. It is glass or a plain card. */
    Drawable row(float top,float bottom){
        GradientDrawable mask=a.plain(0xffffffff,top);float t=a.dp(top),b=a.dp(bottom);if(top!=bottom)mask.setCornerRadii(new float[]{t,t,t,t,b,b,b,b});
        row=a.glass!=null?a.glass.pane(Glass.CARD,a.card,top,bottom):a.plain(a.card,top);
        if(a.glass==null&&top!=bottom)((GradientDrawable)row).setCornerRadii(new float[]{t,t,t,t,b,b,b,b});
        return new RippleDrawable(android.content.res.ColorStateList.valueOf(a.primary&0xffffff|0x2a000000),row,mask);
    }
    private void set(float part){
        on=part;
        if(bright!=null){bright.setAlpha(Math.max(0,Math.min(1,part)));plain.setAlpha(1-Math.max(0,Math.min(1,part)));}
        float flat=Math.max(0,Math.min(1,part));
        if(row instanceof Glass.Pane){((Glass.Pane)row).glow=flat;row.invalidateSelf();}
        else if(row!=null)((GradientDrawable)row).setColor(Art.mix(a.card,a.soft,flat));
        invalidate();
    }
    void show(boolean chosen,boolean before){
        if(turn!=null)turn.cancel();
        if(chosen==before||!ValueAnimator.areAnimatorsEnabled()){set(chosen?1:0);return;}
        set(before?1:0);turn=ValueAnimator.ofFloat(before?1:0,chosen?1:0);turn.setDuration(a.ms(chosen?520:300));
        turn.setInterpolator(chosen?new android.view.animation.OvershootInterpolator(1.6f):new android.view.animation.DecelerateInterpolator());
        turn.addUpdateListener(v->set((float)v.getAnimatedValue()));turn.start();
    }
    @Override protected void onDraw(Canvas c){
        float r=Math.min(getWidth(),getHeight())/2f,flat=Math.max(0,Math.min(1,on));if(r<=0)return;
        path.rewind();float size=r*(1-.05f*flat);
        for(int i=0;i<96;i++){double z=i*Math.PI/48,q=size*(1+.075*on*Math.cos(z*10));float x=(float)(q*Math.cos(z)),y=(float)(q*Math.sin(z));if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}
        path.close();
        c.save();c.translate(getWidth()/2f,getHeight()/2f);c.rotate(on*54);
        pen.setStyle(Paint.Style.FILL);
        if(a.glass!=null){pen.setColor(a.primary);pen.setAlpha(Math.round(255*(.17f+.83f*flat)));}else pen.setColor(Art.mix(a.tint,a.primary,flat));
        c.drawPath(path,pen);
        if(a.glass!=null){pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(a.dp(1));pen.setColor(0xffffffff);pen.setAlpha(a.dark?46:120);c.drawPath(path,pen);}
        c.restore();
    }
    @Override protected void onDetachedFromWindow(){if(turn!=null){turn.end();turn=null;}super.onDetachedFromWindow();}
}
