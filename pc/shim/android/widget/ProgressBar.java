package android.widget;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.util.AttributeSet;

public class ProgressBar extends android.view.View {
    protected int max=100,value;protected float shown;protected Integer tint;
    protected final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    public ProgressBar(Context c){super(c);}
    public ProgressBar(Context c,AttributeSet a,int style){super(c);}
    public void setMax(int n){max=Math.max(1,n);invalidate();}
    public int getMax(){return max;}
    public int getProgress(){return value;}
    public void setProgress(int n){setProgress(n,false);}
    public void setProgress(int n,boolean smooth){value=Math.max(0,Math.min(max,n));shown=value/(float)max;invalidate();}
    public void setProgressTintList(ColorStateList c){tint=c.color;invalidate();}
    public void setProgressBackgroundTintList(ColorStateList c){}
    public void setIndeterminate(boolean on){}
    @Override protected void onMeasure(int w,int h){setMeasuredDimension(getDefaultSize((int)dpi(120),w),resolveSize((int)dpi(8),h));}
    protected float dpi(float n){return n*getResources().getDisplayMetrics().density;}
    protected int on(){return tint==null?CompoundButton.accent:tint;}
    @Override protected void onDraw(Canvas c){
        float h=dpi(5),y=(getHeight()-h)/2,w=getWidth();
        p.setColor(on()&0xffffff|0x30000000);c.drawRoundRect(0,y,w,y+h,h/2,h/2,p);p.setColor(on());if(shown>0)c.drawRoundRect(0,y,Math.max(h,w*shown),y+h,h/2,h/2,p);
    }
}
