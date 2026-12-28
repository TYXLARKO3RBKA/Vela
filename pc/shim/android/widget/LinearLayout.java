package android.widget;

import android.content.Context;
import android.view.*;

public class LinearLayout extends ViewGroup {
    public static final int HORIZONTAL=0,VERTICAL=1;
    public static class LayoutParams extends MarginLayoutParams {
        public float weight;public int gravity=-1;
        public LayoutParams(int w,int h){super(w,h);}
        public LayoutParams(int w,int h,float weight){super(w,h);this.weight=weight;}
    }
    private int way=HORIZONTAL,gravity=Gravity.TOP|Gravity.START;private float sum;
    public LinearLayout(Context c){super(c);}
    public void setOrientation(int o){way=o;requestLayout();}
    public int getOrientation(){return way;}
    public void setGravity(int g){if((g&7)==0)g|=Gravity.LEFT;if((g&112)==0)g|=Gravity.TOP;gravity=g;requestLayout();}
    public void setWeightSum(float s){sum=s;requestLayout();}
    public void setBaselineAligned(boolean on){}
    @Override protected ViewGroup.LayoutParams generateDefaultLayoutParams(){return new LayoutParams(way==VERTICAL?-1:-2,-2);}
    @Override protected ViewGroup.LayoutParams generateLayoutParams(ViewGroup.LayoutParams p){
        if(p instanceof LayoutParams)return p;
        LayoutParams n=new LayoutParams(p.width,p.height);if(p instanceof MarginLayoutParams){MarginLayoutParams m=(MarginLayoutParams)p;n.setMargins(m.leftMargin,m.topMargin,m.rightMargin,m.bottomMargin);}return n;
    }
    @Override protected void onMeasure(int w,int h){
        boolean v=way==VERTICAL;int main=v?h:w,cross=v?w:h,mode=MeasureSpec.getMode(main),size=MeasureSpec.getSize(main);
        int padMain=v?getPaddingTop()+getPaddingBottom():getPaddingLeft()+getPaddingRight(),padCross=v?getPaddingLeft()+getPaddingRight():getPaddingTop()+getPaddingBottom();
        int used=0,wide=0;float weights=0;boolean stretch=false;
        for(int i=0;i<getChildCount();i++){
            View c=getChildAt(i);if(c.getVisibility()==GONE)continue;
            LayoutParams p=(LayoutParams)c.getLayoutParams();int margin=v?p.topMargin+p.bottomMargin:p.leftMargin+p.rightMargin,want=v?p.height:p.width;weights+=p.weight;
            if(p.weight>0&&want==0&&mode==MeasureSpec.EXACTLY){used+=margin;continue;}
            int ask=p.weight>0&&want==0?-2:want;
            // Children without a weight see what is left, a weighted sum waits for the second pass.
            int taken=weights==0||p.weight==0?used:0;measure(c,p,v,main,cross,padMain+margin+taken,padCross,ask);
            used+=(v?c.getMeasuredHeight():c.getMeasuredWidth())+margin;wide=Math.max(wide,cross(c,p,v));
        }
        int total=used+padMain,suggest=v?getSuggestedMinimumHeight():getSuggestedMinimumWidth(),mine=resolveSize(Math.max(total,suggest),main);
        float left=mine-total,all=sum>0?sum:weights;
        if(weights>0&&(mode!=MeasureSpec.UNSPECIFIED||left!=0)){
            wide=0;
            for(int i=0;i<getChildCount();i++){
                View c=getChildAt(i);if(c.getVisibility()==GONE)continue;
                LayoutParams p=(LayoutParams)c.getLayoutParams();int want=v?p.height:p.width;
                if(p.weight>0&&all>0){
                    int share=(int)(left*p.weight/all);left-=share;all-=p.weight;
                    int base=want==0&&mode==MeasureSpec.EXACTLY?0:v?c.getMeasuredHeight():c.getMeasuredWidth();
                    int exact=MeasureSpec.makeMeasureSpec(Math.max(0,base+share),MeasureSpec.EXACTLY);
                    if(v)c.measure(getChildMeasureSpec(w,padCross+p.leftMargin+p.rightMargin,p.width),exact);else c.measure(exact,getChildMeasureSpec(h,padCross+p.topMargin+p.bottomMargin,p.height));
                }
                wide=Math.max(wide,cross(c,p,v));
            }
        }
        wide=Math.max(wide+padCross,v?getSuggestedMinimumWidth():getSuggestedMinimumHeight());int other=resolveSize(wide,cross);
        if(v)setMeasuredDimension(other,mine);else setMeasuredDimension(mine,other);
        if(MeasureSpec.getMode(cross)!=MeasureSpec.EXACTLY)for(int i=0;i<getChildCount();i++){
            View c=getChildAt(i);if(c.getVisibility()==GONE)continue;
            LayoutParams p=(LayoutParams)c.getLayoutParams();if((v?p.width:p.height)!=-1)continue;
            int margin=v?p.leftMargin+p.rightMargin:p.topMargin+p.bottomMargin,exact=MeasureSpec.makeMeasureSpec(Math.max(0,other-padCross-margin),MeasureSpec.EXACTLY);
            if(v)c.measure(exact,MeasureSpec.makeMeasureSpec(c.getMeasuredHeight(),MeasureSpec.EXACTLY));else c.measure(MeasureSpec.makeMeasureSpec(c.getMeasuredWidth(),MeasureSpec.EXACTLY),exact);
        }
    }
    /** A child as wide as its parent does not widen a parent that wraps around the others. */
    private int cross(View c,LayoutParams p,boolean v){return v?c.getMeasuredWidth()+p.leftMargin+p.rightMargin:c.getMeasuredHeight()+p.topMargin+p.bottomMargin;}
    private void measure(View c,LayoutParams p,boolean v,int main,int cross,int usedMain,int padCross,int ask){
        if(v)c.measure(getChildMeasureSpec(cross,padCross+p.leftMargin+p.rightMargin,p.width),getChildMeasureSpec(main,usedMain,ask));
        else c.measure(getChildMeasureSpec(main,usedMain,ask),getChildMeasureSpec(cross,padCross+p.topMargin+p.bottomMargin,p.height));
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        boolean v=way==VERTICAL;int w=r-l,h=b-t,total=0;
        for(int i=0;i<getChildCount();i++){View c=getChildAt(i);if(c.getVisibility()==GONE)continue;LayoutParams p=(LayoutParams)c.getLayoutParams();total+=v?c.getMeasuredHeight()+p.topMargin+p.bottomMargin:c.getMeasuredWidth()+p.leftMargin+p.rightMargin;}
        float at=v?getPaddingTop()+(h-getPaddingTop()-getPaddingBottom()-total)*Gravity.y(gravity):getPaddingLeft()+(w-getPaddingLeft()-getPaddingRight()-total)*Gravity.x(gravity);int pos=(int)at;
        for(int i=0;i<getChildCount();i++){
            View c=getChildAt(i);if(c.getVisibility()==GONE)continue;
            LayoutParams p=(LayoutParams)c.getLayoutParams();int g=p.gravity<0&&p.gravity!=-1?p.gravity:p.gravity==-1?gravity:p.gravity,cw=c.getMeasuredWidth(),ch=c.getMeasuredHeight();
            if(v){
                pos+=p.topMargin;int x=getPaddingLeft()+p.leftMargin+(int)((w-getPaddingLeft()-getPaddingRight()-cw-p.leftMargin-p.rightMargin)*Gravity.x(g));
                c.layout(x,pos,x+cw,pos+ch);pos+=ch+p.bottomMargin;
            }else{
                pos+=p.leftMargin;int y=getPaddingTop()+p.topMargin+(int)((h-getPaddingTop()-getPaddingBottom()-ch-p.topMargin-p.bottomMargin)*Gravity.y((g&112)==0?gravity:g));
                c.layout(pos,y,pos+cw,y+ch);pos+=cw+p.rightMargin;
            }
        }
    }
}
