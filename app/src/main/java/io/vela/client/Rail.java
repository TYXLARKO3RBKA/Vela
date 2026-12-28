package io.vela.client;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.view.View;

/** A thin line at the right edge that shows the place in a long page and fades away. */
final class Rail extends View {
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Art a;
    private float from,part,shown;
    private ValueAnimator fade;
    private final Runnable leave=this::leave;
    private void leave(){
        if(!ValueAnimator.areAnimatorsEnabled()){shown=0;invalidate();return;}
        fade=ValueAnimator.ofFloat(shown,0);fade.setDuration(a.ms(320));
        fade.addUpdateListener(v->{shown=(float)v.getAnimatedValue();invalidate();});fade.start();
    }
    Rail(Art art){super(art.ctx);a=art;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void at(int scrolled,int range,int extent){
        removeCallbacks(leave);if(fade!=null)fade.cancel();
        if(range<extent*1.2f||extent<=0){if(shown!=0){shown=0;invalidate();}return;}
        part=Math.max(.09f,extent/(float)range);from=Math.max(0,Math.min(1,scrolled/(float)(range-extent)))*(1-part);
        shown=1;invalidate();postDelayed(leave,750);
    }
    @Override protected void onDraw(Canvas c){
        if(shown<=0)return;
        float w=a.dp(3.5f),edge=a.dp(4),top=a.dp(10),h=getHeight()-a.dp(24);
        pen.setColor(a.ink);pen.setAlpha(Math.round(165*shown));
        c.drawRoundRect(getWidth()-edge-w,top+h*from,getWidth()-edge,top+h*(from+part),w/2,w/2,pen);
    }
    @Override protected void onDetachedFromWindow(){removeCallbacks(leave);if(fade!=null)fade.cancel();shown=0;super.onDetachedFromWindow();}
}
