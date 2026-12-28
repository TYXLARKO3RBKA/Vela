package android.graphics.drawable;

import android.graphics.*;

public class GradientDrawable extends Drawable {
    private int color,line,alpha=255;
    private float wide,radius;
    private float[] corners;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private Path path;
    public void setColor(int c){color=c;invalidateSelf();}
    public void setCornerRadius(float r){radius=r;corners=null;path=null;invalidateSelf();}
    public void setCornerRadii(float[] r){corners=r.clone();path=null;invalidateSelf();}
    public void setStroke(int w,int c){wide=w;line=c;path=null;invalidateSelf();}
    @Override public void setAlpha(int a){alpha=a;invalidateSelf();}
    @Override protected void onBoundsChange(Rect r){path=null;}
    private int fade(int c){return c&0xffffff|(c>>>24)*alpha/255<<24;}
    private Path path(){
        if(path==null){
            Rect b=getBounds();float in=wide/2,limit=Math.min(b.width(),b.height())/2f;
            float[] r=new float[8];for(int i=0;i<8;i++)r[i]=Math.max(0,Math.min(corners==null?radius:corners[i],limit)-in);
            path=new Path();path.addRoundRect(new RectF(b.left+in,b.top+in,b.right-in,b.bottom-in),r,Path.Direction.CW);
        }
        return path;
    }
    @Override public void draw(Canvas c){
        Rect b=getBounds();if(b.width()<=0||b.height()<=0)return;
        if(fade(color)>>>24!=0){p.setStyle(Paint.Style.FILL);p.setColor(fade(color));c.drawPath(path(),p);}
        if(wide>0&&line>>>24!=0){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(wide);p.setColor(fade(line));c.drawPath(path(),p);}
    }
    void clip(Canvas c){c.clipPath(path());}
    @Override public void getOutline(Outline o){o.setRoundRect(getBounds(),corners==null?Math.min(radius,Math.min(getBounds().width(),getBounds().height())/2f):corners[0]);}
}
