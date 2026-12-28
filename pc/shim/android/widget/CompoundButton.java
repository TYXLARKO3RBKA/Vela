package android.widget;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;

public abstract class CompoundButton extends TextView {
    public interface OnCheckedChangeListener {void onCheckedChanged(CompoundButton b,boolean on);}
    private boolean checked;
    private OnCheckedChangeListener listener;
    protected float part;
    protected Integer tint;
    private ValueAnimator move;
    CompoundButton(Context c){super(c);gravity=android.view.Gravity.CENTER_VERTICAL;setClickable(true);setFocusable(true);}
    public boolean isChecked(){return checked;}
    public void toggle(){setChecked(!checked);}
    public void setChecked(boolean on){
        if(on==checked)return;
        checked=on;if(move!=null)move.cancel();
        if(isAttachedToWindow()&&ValueAnimator.areAnimatorsEnabled()){
            float from=part;move=ValueAnimator.ofFloat(0,1);move.setDuration(230);move.setInterpolator(new android.view.animation.DecelerateInterpolator());
            move.addUpdateListener(v->{part=from+((checked?1:0)-from)*(float)v.getAnimatedValue();invalidate();});move.start();
        }else part=on?1:0;
        invalidate();if(listener!=null)listener.onCheckedChanged(this,on);
    }
    public void setOnCheckedChangeListener(OnCheckedChangeListener l){listener=l;}
    @Override public boolean performClick(){toggle();super.performClick();return true;}
    public void setButtonTintList(ColorStateList c){tint=c.color;invalidate();}
    static int mix(int a,int b,float t){int r=0;for(int s=0;s<32;s+=8)r|=Math.round((a>>>s&255)+((b>>>s&255)-(a>>>s&255))*t)<<s;return r;}
    /** Desktop: the accent of the theme that is on. */
    public static int accent=0xff2f7fd8;
}
