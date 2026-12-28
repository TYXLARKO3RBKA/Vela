package android.widget;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.view.*;

public class SeekBar extends ProgressBar {
    public interface OnSeekBarChangeListener {void onProgressChanged(SeekBar b,int value,boolean user);void onStartTrackingTouch(SeekBar b);void onStopTrackingTouch(SeekBar b);}
    private OnSeekBarChangeListener listener;
    private Integer thumb;private boolean drag;
    public SeekBar(Context c){super(c);setClickable(true);setFocusable(true);int s=(int)dpi(12);setPadding(s,0,s,0);}
    public void setThumbTintList(ColorStateList c){thumb=c.color;invalidate();}
    public void setOnSeekBarChangeListener(OnSeekBarChangeListener l){listener=l;}
    public void setSplitTrack(boolean on){}
    @Override protected void onMeasure(int w,int h){setMeasuredDimension(getDefaultSize((int)dpi(160),w),resolveSize((int)dpi(34),h));}
    @Override public void setProgress(int n,boolean smooth){int old=value;super.setProgress(n,smooth);if(old!=value&&listener!=null)listener.onProgressChanged(this,value,false);}
    private void user(int n){n=Math.max(0,Math.min(max,n));if(n==value)return;value=n;shown=n/(float)max;invalidate();if(listener!=null)listener.onProgressChanged(this,n,true);}
    private void at(float x){float w=getWidth()-getPaddingLeft()-getPaddingRight();user(Math.round((x-getPaddingLeft())/Math.max(1,w)*max));}
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!isEnabled())return true;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:drag=true;((ViewParent)getParent()).requestDisallowInterceptTouchEvent(true);if(listener!=null)listener.onStartTrackingTouch(this);at(e.getX());break;
            case MotionEvent.ACTION_MOVE:at(e.getX());break;
            default:if(drag&&listener!=null)listener.onStopTrackingTouch(this);drag=false;
        }
        invalidate();return true;
    }
    @Override public boolean onKeyDown(int code,KeyEvent e){
        int by=code==KeyEvent.KEYCODE_DPAD_LEFT?-1:code==KeyEvent.KEYCODE_DPAD_RIGHT?1:0;if(by==0||!isEnabled())return false;
        if(listener!=null)listener.onStartTrackingTouch(this);user(value+by*Math.max(1,max/20));if(listener!=null)listener.onStopTrackingTouch(this);return true;
    }
    @Override protected void onDraw(Canvas c){
        float a=getPaddingLeft(),w=getWidth()-a-getPaddingRight(),y=getHeight()/2f,h=dpi(5),x=a+w*shown;int k=c.save();if(!isEnabled())c.skia().saveLayerAlpha(null,110);
        p.setColor(on()&0xffffff|0x38000000);c.drawRoundRect(a,y-h/2,a+w,y+h/2,h/2,h/2,p);p.setColor(on());c.drawRoundRect(a,y-h/2,Math.max(a+h,x),y+h/2,h/2,h/2,p);
        if(drag||isHovered()){p.setColor(on()&0xffffff|0x26000000);c.drawCircle(x,y,dpi(drag?17:14),p);}
        p.setColor(thumb==null?on():thumb);c.drawCircle(x,y,dpi(drag?10:9),p);c.skia().restoreToCount(k);
    }
    @Override public void onHoverChanged(boolean on){invalidate();}
}
