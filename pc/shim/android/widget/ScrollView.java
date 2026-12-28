package android.widget;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.*;

public class ScrollView extends FrameLayout {
    private boolean fill,drag;
    private float startY,lastY,speed;private long lastTime;
    private ValueAnimator glide;private float goal;
    private float bar;private ValueAnimator fade;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    public ScrollView(Context c){super(c);}
    public void setFillViewport(boolean on){fill=on;requestLayout();}
    private int range(){return getChildCount()==0?0:Math.max(0,getChildAt(0).getHeight()+margins()-(getHeight()-getPaddingTop()-getPaddingBottom()));}
    private int margins(){MarginLayoutParams m=(MarginLayoutParams)getChildAt(0).getLayoutParams();return m.topMargin+m.bottomMargin;}
    @Override protected void onMeasure(int w,int h){
        int mw=0,mh=0;
        if(getChildCount()>0){
            View v=getChildAt(0);LayoutParams q=(LayoutParams)v.getLayoutParams();int side=getChildMeasureSpec(w,getPaddingLeft()+getPaddingRight()+q.leftMargin+q.rightMargin,q.width);
            v.measure(side,MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));int room=MeasureSpec.getSize(h)-getPaddingTop()-getPaddingBottom()-q.topMargin-q.bottomMargin;
            if(fill&&MeasureSpec.getMode(h)!=MeasureSpec.UNSPECIFIED&&v.getMeasuredHeight()<room)v.measure(side,MeasureSpec.makeMeasureSpec(room,MeasureSpec.EXACTLY));
            mw=v.getMeasuredWidth()+q.leftMargin+q.rightMargin;mh=v.getMeasuredHeight()+q.topMargin+q.bottomMargin;
        }
        setMeasuredDimension(resolveSize(mw+getPaddingLeft()+getPaddingRight(),w),resolveSize(mh+getPaddingTop()+getPaddingBottom(),h));
    }
    @Override protected void onLayout(boolean c,int l,int t,int r,int b){
        if(getChildCount()>0){View v=getChildAt(0);LayoutParams q=(LayoutParams)v.getLayoutParams();int x=getPaddingLeft()+q.leftMargin,y=getPaddingTop()+q.topMargin;v.layout(x,y,x+v.getMeasuredWidth(),y+v.getMeasuredHeight());}
        scrollTo(getScrollX(),getScrollY());
    }
    @Override public void scrollTo(int x,int y){int old=getScrollY();super.scrollTo(x,Math.max(0,Math.min(range(),y)));if(old!=getScrollY()&&isAttachedToWindow())flash();}
    @Override public boolean canScrollVertically(int d){return d<0?getScrollY()>0:getScrollY()<range();}
    public void smoothScrollTo(int x,int y){run(Math.max(0,Math.min(range(),y)),320);}
    public void smoothScrollBy(int x,int y){smoothScrollTo(x,getScrollY()+y);}
    public boolean fullScroll(int d){smoothScrollTo(0,d==FOCUS_DOWN?range():0);return true;}
    public static final int FOCUS_UP=33,FOCUS_DOWN=130;
    public void fling(int v){run(Math.max(0,Math.min(range(),getScrollY()+v*.28f)),650);}
    private void run(float to,long ms){
        if(glide!=null)glide.cancel();
        goal=to;if(!ValueAnimator.areAnimatorsEnabled()){scrollTo(0,Math.round(to));return;}
        float from=getScrollY();glide=ValueAnimator.ofFloat(0,1);glide.setDuration(ms);glide.setInterpolator(t->1-(float)Math.pow(1-t,3.2));
        glide.addUpdateListener(v->scrollTo(getScrollX(),Math.round(from+(to-from)*(float)v.getAnimatedValue())));glide.start();
    }
    @Override public boolean wheel(float dx,float dy){
        if(range()==0)return false;
        float from=glide!=null&&glide.isRunning()?goal:getScrollY(),to=Math.max(0,Math.min(range(),from-dy));
        if(to==from)return true;
        run(to,230);return true;
    }
    /** Brings a view that got the keyboard into sight. */
    public void reveal(View v){
        int[] a=new int[2],b=new int[2];v.getLocationInWindow(a);getLocationInWindow(b);int top=a[1]-b[1],low=top+v.getHeight()-getHeight(),gap=(int)(24*getResources().getDisplayMetrics().density);
        if(top<gap)smoothScrollBy(0,top-gap);else if(low>-gap)smoothScrollBy(0,low+gap);
    }
    private float slopPx(){return 9*getResources().getDisplayMetrics().density;}
    @Override public boolean onInterceptTouchEvent(MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:startY=lastY=e.getY();speed=0;lastTime=e.getEventTime();drag=glide!=null&&glide.isRunning();if(glide!=null)glide.cancel();return false;
            case MotionEvent.ACTION_MOVE:if(range()>0&&Math.abs(e.getY()-startY)>slopPx()){drag=true;lastY=e.getY();return true;}
        }
        return false;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:return range()>0;
            case MotionEvent.ACTION_MOVE:
                if(!drag&&Math.abs(e.getY()-startY)>slopPx()){drag=true;lastY=e.getY();}
                if(drag){float dy=e.getY()-lastY;long dt=Math.max(1,e.getEventTime()-lastTime);speed=speed*.6f+dy/dt*1000*.4f;scrollBy(0,-Math.round(dy));lastY=e.getY();lastTime=e.getEventTime();}
                return true;
            case MotionEvent.ACTION_UP:if(drag&&e.getEventTime()-lastTime<60&&Math.abs(speed)>200)fling(Math.round(-speed));drag=false;return true;
            default:drag=false;return true;
        }
    }
    private final Runnable hide=()->show(0);
    private void flash(){show(1);removeCallbacks(hide);postDelayed(hide,900);}
    private float barGoal;
    private void show(float to){
        if(to==barGoal&&(fade==null||!fade.isRunning())&&bar==to||to==barGoal&&fade!=null&&fade.isRunning())return;
        barGoal=to;if(fade!=null)fade.cancel();float from=bar;fade=ValueAnimator.ofFloat(0,1);fade.setDuration(180);fade.addUpdateListener(v->{bar=from+(to-from)*(float)v.getAnimatedValue();invalidate();});fade.start();
    }
    @Override public void onDrawForeground(Canvas c){
        int all=range();if(bar<=0||all<=0)return;
        float d=getResources().getDisplayMetrics().density,h=getHeight(),len=Math.max(34*d,h*h/(h+all)),y=getScrollY()+(h-len)*getScrollY()/all,x=getWidth()-5*d;
        p.setColor(Math.round(110*bar)<<24|0x7f8c99);c.drawRoundRect(x,y+3*d,x+3.4f*d,y+len-3*d,2*d,2*d,p);
    }
    @Override protected void onDetachedFromWindow(){if(glide!=null)glide.cancel();removeCallbacks(hide);super.onDetachedFromWindow();}
}
