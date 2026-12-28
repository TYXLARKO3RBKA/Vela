package android.widget;

import android.content.Context;
import android.view.*;

public class HorizontalScrollView extends FrameLayout {
    private float startX,lastX;private boolean drag;
    public HorizontalScrollView(Context c){super(c);}
    private int range(){return getChildCount()==0?0:Math.max(0,getChildAt(0).getWidth()-getWidth()+getPaddingLeft()+getPaddingRight());}
    @Override protected void measureChildWithMargins(View v,int w,int a,int h,int b){MarginLayoutParams p=(MarginLayoutParams)v.getLayoutParams();v.measure(MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED),getChildMeasureSpec(h,getPaddingTop()+getPaddingBottom(),p.height));}
    @Override public void scrollTo(int x,int y){super.scrollTo(Math.max(0,Math.min(range(),x)),0);}
    public void smoothScrollTo(int x,int y){scrollTo(x,y);}
    @Override public boolean canScrollVertically(int d){return range()>0;}
    @Override public boolean wheel(float dx,float dy){if(range()==0)return false;float by=dx!=0?dx:dy;int old=getScrollX();scrollBy(-Math.round(by),0);return old!=getScrollX();}
    @Override public boolean onInterceptTouchEvent(MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){startX=lastX=e.getX();drag=false;}
        if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&range()>0&&Math.abs(e.getX()-startX)>dpx(9)){drag=true;lastX=e.getX();((ViewParent)getParent()).requestDisallowInterceptTouchEvent(true);return true;}
        return false;
    }
    private float dpx(float n){return n*getResources().getDisplayMetrics().density;}
    @Override public boolean onTouchEvent(MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN)return range()>0;
        if(e.getActionMasked()==MotionEvent.ACTION_MOVE){scrollBy(-Math.round(e.getX()-lastX),0);lastX=e.getX();}
        return true;
    }
}
