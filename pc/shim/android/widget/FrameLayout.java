package android.widget;

import android.content.Context;
import android.view.*;

public class FrameLayout extends ViewGroup {
    public static class LayoutParams extends MarginLayoutParams {
        public int gravity=-1;
        public LayoutParams(int w,int h){super(w,h);}
        public LayoutParams(int w,int h,int g){super(w,h);gravity=g;}
    }
    public FrameLayout(Context c){super(c);}
    @Override protected ViewGroup.LayoutParams generateDefaultLayoutParams(){return new LayoutParams(-1,-1);}
    @Override protected ViewGroup.LayoutParams generateLayoutParams(ViewGroup.LayoutParams p){
        if(p instanceof LayoutParams)return p;
        LayoutParams n=new LayoutParams(p.width,p.height);if(p instanceof MarginLayoutParams){MarginLayoutParams m=(MarginLayoutParams)p;n.setMargins(m.leftMargin,m.topMargin,m.rightMargin,m.bottomMargin);}return n;
    }
    @Override protected void onMeasure(int w,int h){
        int mw=0,mh=0;boolean loose=MeasureSpec.getMode(w)!=MeasureSpec.EXACTLY||MeasureSpec.getMode(h)!=MeasureSpec.EXACTLY;
        for(int i=0;i<getChildCount();i++){
            View v=getChildAt(i);if(v.getVisibility()==GONE)continue;
            measureChildWithMargins(v,w,0,h,0);LayoutParams p=(LayoutParams)v.getLayoutParams();
            mw=Math.max(mw,v.getMeasuredWidth()+p.leftMargin+p.rightMargin);mh=Math.max(mh,v.getMeasuredHeight()+p.topMargin+p.bottomMargin);
        }
        mw=Math.max(mw+getPaddingLeft()+getPaddingRight(),getSuggestedMinimumWidth());mh=Math.max(mh+getPaddingTop()+getPaddingBottom(),getSuggestedMinimumHeight());
        setMeasuredDimension(resolveSize(mw,w),resolveSize(mh,h));
        if(loose)for(int i=0;i<getChildCount();i++){
            View v=getChildAt(i);if(v.getVisibility()==GONE)continue;
            LayoutParams p=(LayoutParams)v.getLayoutParams();if(p.width!=-1&&p.height!=-1)continue;
            int px=getPaddingLeft()+getPaddingRight()+p.leftMargin+p.rightMargin,py=getPaddingTop()+getPaddingBottom()+p.topMargin+p.bottomMargin;
            v.measure(p.width==-1?MeasureSpec.makeMeasureSpec(Math.max(0,getMeasuredWidth()-px),MeasureSpec.EXACTLY):getChildMeasureSpec(w,px,p.width),
                p.height==-1?MeasureSpec.makeMeasureSpec(Math.max(0,getMeasuredHeight()-py),MeasureSpec.EXACTLY):getChildMeasureSpec(h,py,p.height));
        }
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        int w=r-l-getPaddingLeft()-getPaddingRight(),h=b-t-getPaddingTop()-getPaddingBottom();
        for(int i=0;i<getChildCount();i++){
            View v=getChildAt(i);if(v.getVisibility()==GONE)continue;
            LayoutParams p=(LayoutParams)v.getLayoutParams();int g=p.gravity==-1?Gravity.TOP|Gravity.START:p.gravity;float gx=Gravity.x(g),gy=Gravity.y(g);
            int fw=w-v.getMeasuredWidth()-p.leftMargin-p.rightMargin,fh=h-v.getMeasuredHeight()-p.topMargin-p.bottomMargin;
            int x=getPaddingLeft()+p.leftMargin+(int)(fw*gx),y=getPaddingTop()+p.topMargin+(int)(fh*gy);
            v.layout(x,y,x+v.getMeasuredWidth(),y+v.getMeasuredHeight());
        }
    }
}
