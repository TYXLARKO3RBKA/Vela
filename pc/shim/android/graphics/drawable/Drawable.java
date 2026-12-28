package android.graphics.drawable;

import android.graphics.*;

public abstract class Drawable {
    public interface Callback {void invalidateDrawable(Drawable d);}
    private Callback callback;
    private final Rect bounds=new Rect();
    private int[] state={};
    public abstract void draw(Canvas c);
    public void setAlpha(int a){}
    public int getAlpha(){return 255;}
    public void setColorFilter(ColorFilter f){}
    public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    public void setCallback(Callback c){callback=c;}
    public Callback getCallback(){return callback;}
    public void invalidateSelf(){if(callback!=null)callback.invalidateDrawable(this);}
    public Rect getBounds(){return bounds;}
    public void setBounds(int l,int t,int r,int b){
        if(bounds.left==l&&bounds.top==t&&bounds.right==r&&bounds.bottom==b)return;
        bounds.set(l,t,r,b);onBoundsChange(bounds);
    }
    protected void onBoundsChange(Rect r){}
    public void getOutline(Outline o){o.setRoundRect(bounds,0);}
    /** Desktop: where the finger or the mouse is. */
    public void touch(boolean pressed,boolean hovered,float x,float y){}
}
