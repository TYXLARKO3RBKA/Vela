package android.widget;

import android.content.Context;
import android.graphics.*;

public class CheckBox extends CompoundButton {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    public CheckBox(Context c){super(c);}
    private boolean shifted;
    @Override protected int extraWidth(){return (int)dp(32);}
    @Override protected void onDraw(Canvas c){
        c.save();c.translate(dp(32),0);super.onDraw(c);c.restore();
        float s=dp(20),x=getPaddingLeft()+dp(3),y=(getHeight()-s)/2;int on=tint==null?accent:tint;
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(mix(color&0xffffff|0x99000000,on,part));c.drawRoundRect(x+dp(1),y+dp(1),x+s-dp(1),y+s-dp(1),dp(5),dp(5),p);
        if(part>0){
            p.setStyle(Paint.Style.FILL);p.setColor(on&0xffffff|Math.round(255*part)<<24);c.drawRoundRect(x,y,x+s,y+s,dp(6),dp(6),p);
            Path t=new Path();t.moveTo(x+s*.25f,y+s*.52f);t.lineTo(x+s*.44f,y+s*.7f);t.lineTo(x+s*.76f,y+s*.33f);
            p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setColor(0xffffff|Math.round(255*part)<<24);c.drawPath(t,p);
        }
    }
}
