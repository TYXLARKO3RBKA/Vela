package android.widget;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;

public class Switch extends CompoundButton {
    private Integer track;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    public Switch(Context c){super(c);}
    public void setThumbTintList(ColorStateList c){tint=c.color;}
    public void setTrackTintList(ColorStateList c){track=c.color;}
    public void setShowText(boolean on){}
    public void setSwitchPadding(int p){}
    @Override protected int extraWidth(){return (int)dp(text.isEmpty()?46:58);}
    @Override protected void onMeasure(int w,int h){setMinHeight(Math.max(minHeight,(int)dp(27)));super.onMeasure(w,h);}
    @Override public void setMinHeight(int h){if(h!=minHeight)super.setMinHeight(h);}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        float w=dp(46),h=dp(26),x=getWidth()-getPaddingRight()-w,y=(getHeight()-h)/2f;int on=tint==null?accent:tint,off=color&0xffffff|0x2c000000;
        int k=c.save();if(!isEnabled())c.skia().saveLayerAlpha(null,120);
        p.setStyle(Paint.Style.FILL);p.setColor(mix(off,on,part));c.drawRoundRect(x,y,x+w,y+h,h/2,h/2,p);
        float r=dp(8+1.6f*part)+(isPressed()?dp(1):0),cx=x+h/2+(w-h)*part;
        p.setColor(mix(color&0xffffff|0xa0000000,-1,part));c.drawCircle(cx,y+h/2,r,p);c.skia().restoreToCount(k);
    }
}
