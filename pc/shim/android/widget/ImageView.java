package android.widget;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;

public class ImageView extends android.view.View {
    public enum ScaleType {CENTER,CENTER_CROP,CENTER_INSIDE,FIT_CENTER,FIT_XY,MATRIX}
    private ScaleType type=ScaleType.FIT_CENTER;
    private Bitmap picture;private Drawable drawing;private boolean adjust;
    private final Paint p=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
    public ImageView(Context c){super(c);}
    public void setScaleType(ScaleType t){type=t;invalidate();}
    public void setAdjustViewBounds(boolean on){adjust=on;requestLayout();}
    public void setImageBitmap(Bitmap b){picture=b;drawing=null;requestLayout();invalidate();}
    public void setImageDrawable(Drawable d){if(drawing!=null)drawing.setCallback(null);drawing=d;picture=null;if(d!=null)d.setCallback(this);requestLayout();invalidate();}
    public Drawable getDrawable(){return drawing;}
    public void setImageResource(int id){setImageBitmap(getResources().picture(id));}
    public void setImageAlpha(int a){p.setAlpha(a);invalidate();}
    public void setImageTintList(android.content.res.ColorStateList c){}
    public void setImageMatrix(Matrix m){}
    @Override protected boolean verifyDrawable(Drawable d){return d==drawing||super.verifyDrawable(d);}
    private int iw(){return picture!=null?picture.getWidth():drawing instanceof AnimatedImageDrawable?((AnimatedImageDrawable)drawing).width:0;}
    private int ih(){return picture!=null?picture.getHeight():drawing instanceof AnimatedImageDrawable?((AnimatedImageDrawable)drawing).height:0;}
    @Override protected void onMeasure(int w,int h){
        int a=resolveSize(iw()+getPaddingLeft()+getPaddingRight(),w),b=resolveSize(ih()+getPaddingTop()+getPaddingBottom(),h);
        if(adjust&&iw()>0&&MeasureSpec.getMode(h)!=MeasureSpec.EXACTLY)b=resolveSize(a*ih()/iw(),h);
        setMeasuredDimension(a,b);
    }
    @Override protected void onDraw(Canvas c){
        float w=getWidth()-getPaddingLeft()-getPaddingRight(),h=getHeight()-getPaddingTop()-getPaddingBottom();int iw=iw(),ih=ih();
        if(w<=0||h<=0||picture==null&&drawing==null)return;
        c.save();c.translate(getPaddingLeft(),getPaddingTop());c.clipRect(0,0,w,h);
        if(iw<=0||ih<=0){drawing.setBounds(0,0,(int)w,(int)h);drawing.draw(c);c.restore();return;}
        float s=type==ScaleType.CENTER?1:type==ScaleType.CENTER_CROP?Math.max(w/iw,h/ih):type==ScaleType.CENTER_INSIDE?Math.min(1,Math.min(w/iw,h/ih)):Math.min(w/iw,h/ih),sy=s;
        if(type==ScaleType.FIT_XY){s=w/iw;sy=h/ih;}
        float x=(w-iw*s)/2,y=(h-ih*sy)/2;
        if(picture!=null)c.drawBitmap(picture,null,new RectF(x,y,x+iw*s,y+ih*sy),p);
        else{drawing.setBounds((int)x,(int)y,Math.round(x+iw*s),Math.round(y+ih*sy));drawing.draw(c);}
        c.restore();
    }
}
