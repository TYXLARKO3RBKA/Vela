package android.view;

import android.content.Context;
import android.graphics.Canvas;
import java.util.*;

public abstract class ViewGroup extends View implements ViewParent {
    public static final int FOCUS_BLOCK_DESCENDANTS=0x60000;
    public static class LayoutParams {
        public static final int MATCH_PARENT=-1,WRAP_CONTENT=-2;
        public int width,height;
        public LayoutParams(int w,int h){width=w;height=h;}
    }
    public static class MarginLayoutParams extends LayoutParams {
        public int leftMargin,topMargin,rightMargin,bottomMargin;
        public MarginLayoutParams(int w,int h){super(w,h);}
        public void setMargins(int l,int t,int r,int b){leftMargin=l;topMargin=t;rightMargin=r;bottomMargin=b;}
        public void setMarginStart(int m){leftMargin=m;}
        public void setMarginEnd(int m){rightMargin=m;}
    }
    private final List<View> children=new ArrayList<>();
    private boolean clip=true,clipPadding=true,disallow;
    private View target;
    public ViewGroup(Context c){super(c);}
    public int getChildCount(){return children.size();}
    public View getChildAt(int i){return i<0||i>=children.size()?null:children.get(i);}
    public int indexOfChild(View v){return children.indexOf(v);}
    protected LayoutParams generateDefaultLayoutParams(){return new LayoutParams(-2,-2);}
    protected LayoutParams generateLayoutParams(LayoutParams p){return p;}
    public void addView(View v){addView(v,-1,v.params==null?generateDefaultLayoutParams():v.params);}
    public void addView(View v,int index){addView(v,index,v.params==null?generateDefaultLayoutParams():v.params);}
    public void addView(View v,int w,int h){LayoutParams p=generateDefaultLayoutParams();p.width=w;p.height=h;addView(v,-1,p);}
    public void addView(View v,LayoutParams p){addView(v,-1,p);}
    public void addView(View v,int index,LayoutParams p){
        if(v.parent!=null)throw new IllegalStateException("The specified child already has a parent");
        v.params=generateLayoutParams(p);v.parent=this;
        if(index<0||index>children.size())children.add(v);else children.add(index,v);
        v.forceLayout();requestLayout();invalidate();
        if(root!=null)v.attach(root);
    }
    public void removeView(View v){int i=children.indexOf(v);if(i>=0)removeViewAt(i);}
    public void removeViewAt(int i){View v=children.remove(i);if(target==v)target=null;v.detach();v.parent=null;requestLayout();invalidate();}
    public void removeAllViews(){for(int i=children.size()-1;i>=0;i--)removeViewAt(i);}
    public void bringChildToFront(View v){if(children.remove(v)){children.add(v);requestLayout();invalidate();}}
    @Override public void attach(Window w){super.attach(w);for(View v:new ArrayList<>(children))if(v.root==null)v.attach(w);}
    @Override public void detach(){for(View v:new ArrayList<>(children))v.detach();super.detach();}
    @Override public void windowFocus(boolean f){super.windowFocus(f);for(View v:new ArrayList<>(children))v.windowFocus(f);}
    @Override public void windowVisible(boolean f){super.windowVisible(f);for(View v:new ArrayList<>(children))v.windowVisible(f);}
    @Override void refreshShown(boolean above){super.refreshShown(above);for(View v:new ArrayList<>(children))v.refreshShown(above&&getVisibility()==VISIBLE);}
    @Override View find(int id){View r=super.find(id);for(int i=0;r==null&&i<children.size();i++)r=children.get(i).find(id);return r;}
    @Override <T extends View> T seek(Object t){T r=super.seek(t);for(int i=0;r==null&&i<children.size();i++)r=children.get(i).seek(t);return r;}
    @Override public boolean hasFocus(){return root!=null&&root.focus!=null&&root.focus.within(this);}
    public void setClipChildren(boolean on){clip=on;}
    public void setClipToPadding(boolean on){clipPadding=on;}
    public void setDescendantFocusability(int v){}
    public void setMotionEventSplittingEnabled(boolean on){}
    public void setLayoutTransition(Object t){}
    protected void measureChildren(int w,int h){for(View v:children)if(v.getVisibility()!=GONE)measureChild(v,w,h);}
    protected void measureChild(View v,int w,int h){v.measure(getChildMeasureSpec(w,getPaddingLeft()+getPaddingRight(),v.params.width),getChildMeasureSpec(h,getPaddingTop()+getPaddingBottom(),v.params.height));}
    protected void measureChildWithMargins(View v,int w,int usedW,int h,int usedH){
        MarginLayoutParams p=(MarginLayoutParams)v.params;
        v.measure(getChildMeasureSpec(w,getPaddingLeft()+getPaddingRight()+p.leftMargin+p.rightMargin+usedW,p.width),
            getChildMeasureSpec(h,getPaddingTop()+getPaddingBottom()+p.topMargin+p.bottomMargin+usedH,p.height));
    }
    public static int getChildMeasureSpec(int spec,int padding,int want){
        int mode=MeasureSpec.getMode(spec),size=Math.max(0,MeasureSpec.getSize(spec)-padding);
        if(want>=0)return MeasureSpec.makeMeasureSpec(want,MeasureSpec.EXACTLY);
        if(mode==MeasureSpec.UNSPECIFIED)return MeasureSpec.makeMeasureSpec(size,MeasureSpec.UNSPECIFIED);
        return MeasureSpec.makeMeasureSpec(size,want==LayoutParams.MATCH_PARENT?mode:MeasureSpec.AT_MOST);
    }
    @Override protected void dispatchDraw(Canvas c){
        int s=c.save();
        if(clip)c.clipRect(scrollX,scrollY,scrollX+getWidth(),scrollY+getHeight());
        for(int i=0;i<children.size();i++)drawChild(c,children.get(i),0);
        c.skia().restoreToCount(s);
    }
    protected boolean drawChild(Canvas c,View v,long time){v.render(c);return false;}

    // Touch
    public boolean onInterceptTouchEvent(MotionEvent e){return false;}
    @Override public void requestDisallowInterceptTouchEvent(boolean no){disallow=no;if(parent!=null)parent.requestDisallowInterceptTouchEvent(no);}
    private MotionEvent local(View v,MotionEvent e){float[] p={e.getX()+scrollX,e.getY()+scrollY};v.fromParent(p);return e.at(p[0],p[1]);}
    static boolean inside(View v,float x,float y){return x>=0&&y>=0&&x<v.getWidth()&&y<v.getHeight();}
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        int action=e.getActionMasked();boolean down=action==MotionEvent.ACTION_DOWN;
        if(down){target=null;disallow=false;}
        boolean take=(down||target!=null)&&!disallow&&onInterceptTouchEvent(e);
        if(down&&!take){
            for(int i=children.size()-1;i>=0;i--){
                View v=children.get(i);if(v.getVisibility()!=VISIBLE)continue;
                MotionEvent m=local(v,e);if(!inside(v,m.getX(),m.getY()))continue;
                if(v.dispatchTouchEvent(m)){target=v;return true;}
            }
        }
        if(target==null)return super.dispatchTouchEvent(e);
        View v=target;
        if(take){v.dispatchTouchEvent(local(v,e).as(MotionEvent.ACTION_CANCEL));target=null;return true;}
        boolean done=v.dispatchTouchEvent(local(v,e));
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)target=null;
        return done;
    }
    /** Views under a point, the deepest first. */
    public void under(float x,float y,List<View> out){
        for(int i=children.size()-1;i>=0;i--){
            View v=children.get(i);if(v.getVisibility()!=VISIBLE)continue;
            float[] p={x+scrollX,y+scrollY};v.fromParent(p);if(!inside(v,p[0],p[1]))continue;
            int before=out.size();
            if(v instanceof ViewGroup)((ViewGroup)v).under(p[0],p[1],out);
            v.drawableHotspotChanged(p[0],p[1]);out.add(v);
            if(v.isClickable()||v.canScrollVertically(1)||v.canScrollVertically(-1)||out.size()>before+1)return;
        }
    }
    public void collect(List<View> out){for(View v:children)if(v.getVisibility()==VISIBLE){if(v.isFocusable()&&(v.isClickable()||v instanceof android.widget.EditText))out.add(v);if(v instanceof ViewGroup)((ViewGroup)v).collect(out);}}
}
