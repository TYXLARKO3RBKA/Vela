package android.view;

import android.animation.StateListAnimator;
import android.content.Context;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.*;
import android.util.*;
import java.util.*;

public class View implements Drawable.Callback {
    public static final int VISIBLE=0,INVISIBLE=4,GONE=8,NO_ID=-1;
    public static final int IMPORTANT_FOR_ACCESSIBILITY_AUTO=0,IMPORTANT_FOR_ACCESSIBILITY_YES=1,IMPORTANT_FOR_ACCESSIBILITY_NO=2,IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS=4;
    public static final int IMPORTANT_FOR_AUTOFILL_NO=2,IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS=8,IMPORTANT_FOR_CONTENT_CAPTURE_NO=2,IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS=8;
    public static final int ACCESSIBILITY_LIVE_REGION_POLITE=1,LAYER_TYPE_NONE=0,LAYER_TYPE_SOFTWARE=1,LAYER_TYPE_HARDWARE=2,OVER_SCROLL_NEVER=2;
    public static final int SYSTEM_UI_FLAG_LIGHT_STATUS_BAR=8192,SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR=16,SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION=512;
    public static final int LAYOUT_DIRECTION_LTR=0,TEXT_ALIGNMENT_CENTER=4;
    public interface OnClickListener {void onClick(View v);}
    public interface OnLongClickListener {boolean onLongClick(View v);}
    public interface OnTouchListener {boolean onTouch(View v,MotionEvent e);}
    public interface OnFocusChangeListener {void onFocusChange(View v,boolean focus);}
    public interface OnLayoutChangeListener {void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob);}
    public interface OnScrollChangeListener {void onScrollChange(View v,int x,int y,int ox,int oy);}
    public interface OnApplyWindowInsetsListener {WindowInsets onApplyWindowInsets(View v,WindowInsets i);}
    public interface OnAttachStateChangeListener {void onViewAttachedToWindow(View v);void onViewDetachedFromWindow(View v);}
    public static class AccessibilityDelegate {public void onInitializeAccessibilityNodeInfo(View v,android.view.accessibility.AccessibilityNodeInfo i){}
        public boolean performAccessibilityAction(View v,int action,Bundle b){return false;}}
    public static class BaseSavedState implements Parcelable {}
    public static final class MeasureSpec {
        public static final int UNSPECIFIED=0,EXACTLY=1<<30,AT_MOST=2<<30;
        public static int makeMeasureSpec(int size,int mode){return size&0x3fffffff|mode;}
        public static int getMode(int s){return s&0xc0000000;}
        public static int getSize(int s){return s&0x3fffffff;}
    }
    private abstract static class Part extends Property<View,Float> {Part(String n){super(Float.class,n);}}
    public static final Property<View,Float> SCALE_X=new Part("scaleX"){@Override public Float get(View v){return v.sx;}@Override public void set(View v,Float f){v.setScaleX(f);}},
        SCALE_Y=new Part("scaleY"){@Override public Float get(View v){return v.sy;}@Override public void set(View v,Float f){v.setScaleY(f);}},
        ALPHA=new Part("alpha"){@Override public Float get(View v){return v.alpha;}@Override public void set(View v,Float f){v.setAlpha(f);}};

    protected final Context mContext;
    ViewGroup parent;
    Window root;
    ViewGroup.LayoutParams params;
    private int left,top,right,bottom,mw,mh,minW,minH,id=NO_ID,lastW=-1,lastH=-1;
    private boolean measured,forced=true,relayout=true,wasMeasured;
    private int pl,pt,pr,pb,visibility;
    int scrollX,scrollY;
    private float alpha=1,tx,ty,sx=1,sy=1,rot,rotX,rotY,px=Float.NaN,py=Float.NaN,camera,elevation;
    private float revealX,revealY,reveal=-1;
    private boolean enabled=true,pressed,selected,hovered,clipOutline,clickable,longClickable,focusable,focused,shownAll;
    private Drawable background,cover;
    private Object tag;
    private CharSequence description;
    private ViewOutlineProvider outline=ViewOutlineProvider.BACKGROUND;
    private OnClickListener click;private OnLongClickListener longClick;private OnTouchListener touch;private OnFocusChangeListener focusListener;
    private OnApplyWindowInsetsListener insets;OnScrollChangeListener scrollListener;
    private final List<OnLayoutChangeListener> layouts=new ArrayList<>();
    private final List<OnAttachStateChangeListener> attaches=new ArrayList<>();
    private StateListAnimator states;
    private ViewPropertyAnimator mover;
    private ViewTreeObserver tree;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());

    public View(Context c){mContext=c;}
    public final Context getContext(){return mContext;}
    public Resources getResources(){return mContext.getResources();}
    public float dp(float n){return n*getResources().getDisplayMetrics().density;}

    // Tree
    public ViewParent getParent(){return parent;}
    public View getRootView(){View v=this;while(v.parent!=null)v=v.parent;return v;}
    public boolean isAttachedToWindow(){return root!=null;}
    public Window window(){return root;}
    public void attach(Window w){root=w;onAttachedToWindow();for(OnAttachStateChangeListener l:new ArrayList<>(attaches))l.onViewAttachedToWindow(this);aggregate(isShown()&&w.visible());}
    public void detach(){
        if(root==null)return;
        aggregate(false);if(root.focus==this)root.focus(null);root.forget(this);pressed=false;
        onDetachedFromWindow();for(OnAttachStateChangeListener l:new ArrayList<>(attaches))l.onViewDetachedFromWindow(this);root=null;
    }
    void aggregate(boolean shown){if(shown!=shownAll){shownAll=shown;onVisibilityAggregated(shown);}}
    protected void onAttachedToWindow(){}
    protected void onDetachedFromWindow(){}
    public void onVisibilityAggregated(boolean shown){}
    protected void onWindowVisibilityChanged(int v){}
    protected void onVisibilityChanged(View v,int visibility){}
    public void onWindowFocusChanged(boolean focus){}
    public boolean hasWindowFocus(){return root!=null&&root.isActive();}
    public int getWindowVisibility(){return root!=null&&root.visible()?VISIBLE:GONE;}
    public void windowFocus(boolean focus){onWindowFocusChanged(focus);}
    public void windowVisible(boolean on){onWindowVisibilityChanged(on?VISIBLE:GONE);aggregate(on&&isShown());}
    public void addOnAttachStateChangeListener(OnAttachStateChangeListener l){attaches.add(l);}
    public ViewTreeObserver getViewTreeObserver(){if(tree==null)tree=new ViewTreeObserver(this);return tree;}
    public int getId(){return id;}
    public void setId(int i){id=i;}
    @SuppressWarnings("unchecked") public <T extends View> T findViewById(int i){return (T)find(i);}
    View find(int i){return id==i?this:null;}
    public <T extends View> T findViewWithTag(Object t){return seek(t);}
    @SuppressWarnings("unchecked") <T extends View> T seek(Object t){return t!=null&&t.equals(tag)?(T)this:null;}
    public Object getTag(){return tag;}
    public void setTag(Object o){tag=o;}

    // Layout
    public ViewGroup.LayoutParams getLayoutParams(){return params;}
    public void setLayoutParams(ViewGroup.LayoutParams p){params=p;requestLayout();}
    public void requestLayout(){
        forced=relayout=true;
        if(parent!=null){if(!((View)parent).forced||!((View)parent).relayout)parent.requestLayout();}
        else if(root!=null)root.layoutNeeded();
    }
    public void forceLayout(){forced=relayout=true;}
    public boolean isLayoutRequested(){return forced;}
    public final void measure(int w,int h){
        if(!forced&&wasMeasured&&w==lastW&&h==lastH)return;
        lastW=w;lastH=h;measured=false;onMeasure(w,h);
        if(!measured)throw new IllegalStateException("setMeasuredDimension was not called: "+getClass());
        forced=false;relayout=wasMeasured=true;
    }
    protected void onMeasure(int w,int h){setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(),w),getDefaultSize(getSuggestedMinimumHeight(),h));}
    protected int getSuggestedMinimumWidth(){return minW;}
    protected int getSuggestedMinimumHeight(){return minH;}
    public static int getDefaultSize(int size,int spec){return MeasureSpec.getMode(spec)==MeasureSpec.UNSPECIFIED?size:MeasureSpec.getSize(spec);}
    public static int resolveSize(int size,int spec){int m=MeasureSpec.getMode(spec),s=MeasureSpec.getSize(spec);return m==MeasureSpec.EXACTLY?s:m==MeasureSpec.AT_MOST?Math.min(s,size):size;}
    protected final void setMeasuredDimension(int w,int h){mw=w;mh=h;measured=true;}
    public final int getMeasuredWidth(){return mw;}
    public final int getMeasuredHeight(){return mh;}
    public void layout(int l,int t,int r,int b){
        int ol=left,ot=top,or=right,ob=bottom;boolean changed=l!=left||t!=top||r!=right||b!=bottom;
        if(changed){
            left=l;top=t;right=r;bottom=b;
            if(r-l!=or-ol||b-t!=ob-ot)onSizeChanged(r-l,b-t,or-ol,ob-ot);
            invalidate();
        }
        if(changed||relayout){
            relayout=false;onLayout(changed,l,t,r,b);
            for(OnLayoutChangeListener x:new ArrayList<>(layouts))x.onLayoutChange(this,l,t,r,b,ol,ot,or,ob);
        }
    }
    protected void onLayout(boolean changed,int l,int t,int r,int b){}
    protected void onSizeChanged(int w,int h,int ow,int oh){}
    public void addOnLayoutChangeListener(OnLayoutChangeListener l){layouts.add(l);}
    public void removeOnLayoutChangeListener(OnLayoutChangeListener l){layouts.remove(l);}
    public final int getWidth(){return right-left;}
    public final int getHeight(){return bottom-top;}
    public final int getLeft(){return left;}
    public final int getTop(){return top;}
    public final int getRight(){return right;}
    public final int getBottom(){return bottom;}
    public float getX(){return left+tx;}
    public float getY(){return top+ty;}
    public void setX(float x){setTranslationX(x-left);}
    public void setY(float y){setTranslationY(y-top);}
    public void setMinimumWidth(int w){minW=w;requestLayout();}
    public void setMinimumHeight(int h){minH=h;requestLayout();}
    public int getMinimumHeight(){return minH;}
    public int getMinimumWidth(){return minW;}
    public void setPadding(int l,int t,int r,int b){if(l==pl&&t==pt&&r==pr&&b==pb)return;pl=l;pt=t;pr=r;pb=b;requestLayout();invalidate();}
    public int getPaddingLeft(){return pl;}
    public int getPaddingTop(){return pt;}
    public int getPaddingRight(){return pr;}
    public int getPaddingBottom(){return pb;}
    public int getPaddingStart(){return pl;}
    public int getPaddingEnd(){return pr;}
    public void getLocationInWindow(int[] out){
        float[] p={0,0};View v=this;
        while(v!=null){v.toParent(p);if(v.parent!=null){p[0]-=v.parent.scrollX;p[1]-=v.parent.scrollY;}v=v.parent;}
        out[0]=Math.round(p[0]);out[1]=Math.round(p[1]);
    }
    public void getLocationOnScreen(int[] out){getLocationInWindow(out);}
    public boolean getGlobalVisibleRect(Rect r){int[] p=new int[2];getLocationInWindow(p);r.set(p[0],p[1],p[0]+getWidth(),p[1]+getHeight());return isShown()&&getWidth()>0;}
    /** Rotation around Y is only used by cards that turn, and nobody asks for points on them. */
    private void toParent(float[] p){
        float ax=pivotX(),ay=pivotY(),x=(p[0]-ax)*sx,y=(p[1]-ay)*sy;
        if(rot!=0){double z=Math.toRadians(rot);float s=(float)Math.sin(z),c=(float)Math.cos(z),q=x*c-y*s;y=x*s+y*c;x=q;}
        p[0]=x+ax+left+tx;p[1]=y+ay+top+ty;
    }
    void fromParent(float[] p){
        float ax=pivotX(),ay=pivotY(),x=p[0]-left-tx-ax,y=p[1]-top-ty-ay;
        if(rot!=0){double z=Math.toRadians(-rot);float s=(float)Math.sin(z),c=(float)Math.cos(z),q=x*c-y*s;y=x*s+y*c;x=q;}
        p[0]=x/(sx==0?1:sx)+ax;p[1]=y/(sy==0?1:sy)+ay;
    }

    // Look
    public int getVisibility(){return visibility;}
    public void setVisibility(int v){
        if(v==visibility)return;
        boolean gone=v==GONE||visibility==GONE;visibility=v;
        if(gone)requestLayout();
        invalidate();onVisibilityChanged(this,v);
        if(root!=null)refreshShown(root.visible()&&(parent==null||parent.isShown()));
        if(v!=VISIBLE&&root!=null){if(root.focus!=null&&!root.focus.isShown())root.focus(null);}
    }
    void refreshShown(boolean above){aggregate(above&&visibility==VISIBLE);}
    public boolean isShown(){for(View v=this;v!=null;v=v.parent)if(v.visibility!=VISIBLE)return false;return true;}
    public void setAlpha(float a){if(a!=alpha){alpha=a;invalidate();}}
    public float getAlpha(){return alpha;}
    public void setTranslationX(float v){if(v!=tx){tx=v;invalidate();}}
    public void setTranslationY(float v){if(v!=ty){ty=v;invalidate();}}
    public float getTranslationX(){return tx;}
    public float getTranslationY(){return ty;}
    public void setTranslationZ(float z){}
    public void setScaleX(float v){if(v!=sx){sx=v;invalidate();}}
    public void setScaleY(float v){if(v!=sy){sy=v;invalidate();}}
    public float getScaleX(){return sx;}
    public float getScaleY(){return sy;}
    public void setRotation(float v){if(v!=rot){rot=v;invalidate();}}
    public float getRotation(){return rot;}
    public void setRotationX(float v){rotX=v;invalidate();}
    public void setRotationY(float v){rotY=v;invalidate();}
    public float getRotationY(){return rotY;}
    public void setPivotX(float v){px=v;invalidate();}
    public void setPivotY(float v){py=v;invalidate();}
    private float pivotX(){return Float.isNaN(px)?getWidth()/2f:px;}
    private float pivotY(){return Float.isNaN(py)?getHeight()/2f:py;}
    public float getPivotX(){return pivotX();}
    public float getPivotY(){return pivotY();}
    public void setCameraDistance(float f){camera=f;}
    public void setElevation(float e){elevation=e;}
    public float getElevation(){return elevation;}
    public void setBackground(Drawable d){
        if(background==d)return;
        if(background!=null)background.setCallback(null);
        background=d;if(d!=null)d.setCallback(this);invalidate();
    }
    public Drawable getBackground(){return background;}
    public void setForeground(Drawable d){if(cover!=null)cover.setCallback(null);cover=d;if(d!=null)d.setCallback(this);invalidate();}
    public Drawable getForeground(){return cover;}
    public void setBackgroundColor(int c){setBackground(new android.graphics.drawable.ColorDrawable(c));}
    public void setClipToOutline(boolean on){clipOutline=on;invalidate();}
    public void setOutlineProvider(ViewOutlineProvider p){outline=p;invalidate();}
    public void invalidateOutline(){invalidate();}
    public void setWillNotDraw(boolean no){}
    public void setLayerType(int t,Paint p){}
    void reveal(float x,float y,float r){revealX=x;revealY=y;reveal=r;invalidate();}
    public void invalidate(){if(root!=null)root.redraw();}
    public void postInvalidate(){invalidate();}
    public void postInvalidateOnAnimation(){invalidate();}
    protected boolean verifyDrawable(Drawable d){return d==background||d!=null&&d==cover;}
    @Override public void invalidateDrawable(Drawable d){if(verifyDrawable(d))invalidate();}
    protected void drawableStateChanged(){}
    public int[] getDrawableState(){return pressed?new int[]{android.R.attr.state_pressed}:new int[0];}

    /** Draws at 0,0 as a picture of its own. */
    public void draw(Canvas c){
        if(background!=null){background.setBounds(0,0,getWidth(),getHeight());int s=c.save();c.translate(scrollX,scrollY);background.draw(c);c.skia().restoreToCount(s);}
        onDraw(c);dispatchDraw(c);onDrawForeground(c);
        if(cover!=null){cover.setBounds(0,0,getWidth(),getHeight());int s=c.save();c.translate(scrollX,scrollY);cover.draw(c);c.skia().restoreToCount(s);}
    }
    protected void onDraw(Canvas c){}
    protected void dispatchDraw(Canvas c){}
    public void onDrawForeground(Canvas c){}
    public void render(Canvas c){
        if(visibility!=VISIBLE||alpha<=0||getWidth()<=0&&getHeight()<=0)return;
        io.github.humbleui.skija.Canvas k=c.skia();int s=c.save();
        c.translate(left+tx,top+ty);
        if(sx!=1||sy!=1||rot!=0||rotY!=0||rotX!=0){
            float ax=pivotX(),ay=pivotY();c.translate(ax,ay);
            if(rotY!=0||rotX!=0){
                float far=camera>0?camera:1280*getResources().getDisplayMetrics().density;
                double z=Math.toRadians(rotY),w=Math.toRadians(rotX);float si=(float)Math.sin(z),co=(float)Math.cos(z),sj=(float)Math.sin(w),cj=(float)Math.cos(w);
                k.concat(new io.github.humbleui.skija.Matrix44(co,0,si,0, 0,cj,-sj,0, -si,sj,co*cj,0, si/far,-sj/far,0,1));
            }
            if(rot!=0)c.rotate(rot);
            c.scale(sx,sy);c.translate(-ax,-ay);
        }
        int w=getWidth(),h=getHeight();
        if(alpha<1){float m=dp(48);k.saveLayerAlpha(io.github.humbleui.types.Rect.makeLTRB(-m,-m,w+m,h+m),Math.round(alpha*255));}
        Outline o=null;
        if(clipOutline||elevation>0){o=new Outline();outline.getOutline(this,o);}
        if(elevation>0&&background!=null){
            io.github.humbleui.types.RRect r=io.github.humbleui.types.RRect.makeLTRB(o.rect.left,o.rect.top,o.rect.right,o.rect.bottom,Math.max(0,o.radius));
            k.drawRectShadowNoclip(r,0,elevation*.4f,elevation*1.6f,0,0x38000000);
        }
        if(clipOutline)k.clipRRect(io.github.humbleui.types.RRect.makeLTRB(o.rect.left,o.rect.top,o.rect.right,o.rect.bottom,Math.max(0,o.radius)),true);
        if(reveal>=0){Path p=new Path();p.addCircle(revealX,revealY,reveal,Path.Direction.CW);c.clipPath(p);}
        c.translate(-scrollX,-scrollY);draw(c);
        if(root!=null&&root.ring&&root.focus==this&&!(this instanceof android.widget.EditText)){
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(0xb04c9dff);float r=Math.min(dp(18),Math.min(w,h)/2f);
            c.drawRoundRect(scrollX+dp(1),scrollY+dp(1),scrollX+w-dp(1),scrollY+h-dp(1),r,r,p);
        }
        k.restoreToCount(s);
    }
    public int getSolidColor(){return 0;}

    // Scrolling
    public int getScrollX(){return scrollX;}
    public int getScrollY(){return scrollY;}
    public void scrollTo(int x,int y){
        if(x==scrollX&&y==scrollY)return;
        int ox=scrollX,oy=scrollY;scrollX=x;scrollY=y;invalidate();
        if(scrollListener!=null)scrollListener.onScrollChange(this,x,y,ox,oy);
    }
    public void scrollBy(int x,int y){scrollTo(scrollX+x,scrollY+y);}
    public void setOnScrollChangeListener(OnScrollChangeListener l){scrollListener=l;}
    public boolean canScrollVertically(int d){return false;}
    public void setVerticalScrollBarEnabled(boolean on){}
    public void setHorizontalScrollBarEnabled(boolean on){}
    public void setOverScrollMode(int m){}
    /** The wheel. True when the view has moved. */
    public boolean wheel(float dx,float dy){return false;}

    // Input
    public void setEnabled(boolean on){if(on==enabled)return;enabled=on;if(!on)setPressed(false);invalidate();}
    public boolean isEnabled(){return enabled;}
    public boolean isPressed(){return pressed;}
    private float hotX,hotY;
    public void drawableHotspotChanged(float x,float y){hotX=x;hotY=y;}
    public void setPressed(boolean on){
        if(on==pressed)return;
        pressed=on;if(background!=null)background.touch(pressed,hovered,hotX,hotY);if(cover!=null)cover.touch(pressed,hovered,hotX,hotY);
        if(states!=null)states.setState(on);
        drawableStateChanged();invalidate();
    }
    public boolean isHovered(){return hovered;}
    public void setHovered(boolean on){if(on==hovered)return;hovered=on;if(background!=null)background.touch(pressed,on&&enabled,hotX,hotY);if(cover!=null)cover.touch(pressed,on&&enabled,hotX,hotY);onHoverChanged(on);}
    public void onHoverChanged(boolean on){}
    public boolean isSelected(){return selected;}
    public void setSelected(boolean on){selected=on;}
    public boolean isActivated(){return false;}
    public void setStateListAnimator(StateListAnimator s){states=s;}
    public boolean isClickable(){return clickable;}
    public void setClickable(boolean on){clickable=on;}
    public void setLongClickable(boolean on){longClickable=on;}
    public boolean isLongClickable(){return longClickable;}
    public void setOnClickListener(OnClickListener l){click=l;clickable=l!=null||clickable;}
    public boolean hasOnClickListeners(){return click!=null;}
    public void setOnLongClickListener(OnLongClickListener l){longClick=l;longClickable=l!=null;}
    public void setOnTouchListener(OnTouchListener l){touch=l;}
    public boolean performClick(){if(click==null)return false;click.onClick(this);return true;}
    public boolean callOnClick(){return performClick();}
    public boolean performLongClick(){return longClick!=null&&longClick.onLongClick(this);}
    public boolean performHapticFeedback(int kind){return false;}
    public boolean performHapticFeedback(int kind,int flags){return false;}
    public void setHapticFeedbackEnabled(boolean on){}
    public void setSoundEffectsEnabled(boolean on){}
    private boolean held;private float downX,downY;
    private final Runnable hold=()->{if(pressed&&!held&&longClickable){held=performLongClick();if(held)setPressed(false);}};
    boolean slop(MotionEvent e){return e.getX()<-dp(8)||e.getY()<-dp(8)||e.getX()>getWidth()+dp(8)||e.getY()>getHeight()+dp(8);}
    public boolean onTouchEvent(MotionEvent e){
        if(!clickable&&!longClickable)return false;
        if(!enabled)return true;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:held=false;downX=e.getX();downY=e.getY();drawableHotspotChanged(downX,downY);setPressed(true);if(longClickable)postDelayed(hold,450);break;
            case MotionEvent.ACTION_MOVE:if(slop(e)){setPressed(false);removeCallbacks(hold);}break;
            case MotionEvent.ACTION_CANCEL:setPressed(false);removeCallbacks(hold);break;
            case MotionEvent.ACTION_UP:
                removeCallbacks(hold);
                if(pressed){setPressed(false);if(!held)post(this::performClick);}
                break;
        }
        return true;
    }
    public boolean dispatchTouchEvent(MotionEvent e){
        if(touch!=null&&enabled&&touch.onTouch(this,e))return true;
        return onTouchEvent(e);
    }
    public boolean onKeyDown(int code,KeyEvent e){
        if((code==KeyEvent.KEYCODE_ENTER||code==KeyEvent.KEYCODE_SPACE)&&clickable&&enabled){performClick();return true;}
        return false;
    }
    public boolean onText(String s){return false;}
    public void setFocusable(boolean on){focusable=on;}
    public boolean isFocusable(){return focusable&&enabled&&isShown();}
    public void setFocusableInTouchMode(boolean on){focusable|=on;}
    public boolean requestFocus(){if(root==null)return false;root.focus(this);return true;}
    public void clearFocus(){if(root!=null&&root.focus==this)root.focus(null);}
    public boolean isFocused(){return focused;}
    public boolean hasFocus(){return focused;}
    public View findFocus(){return root!=null&&root.focus!=null&&root.focus.within(this)?root.focus:null;}
    boolean within(View v){for(View x=this;x!=null;x=x.parent)if(x==v)return true;return false;}
    void focused(boolean on){focused=on;onFocusChanged(on,0,null);if(focusListener!=null)focusListener.onFocusChange(this,on);invalidate();}
    protected void onFocusChanged(boolean on,int direction,Rect from){}
    public void setOnFocusChangeListener(OnFocusChangeListener l){focusListener=l;}
    /** Where a tooltip for this view comes from. */
    public CharSequence getContentDescription(){return description;}
    public void setContentDescription(CharSequence s){description=s;}

    // Jobs
    public ViewPropertyAnimator animate(){if(mover==null)mover=new ViewPropertyAnimator(this);return mover;}
    public boolean post(Runnable r){return MAIN.post(r);}
    public boolean postDelayed(Runnable r,long ms){return MAIN.postDelayed(r,ms);}
    public void postOnAnimation(Runnable r){MAIN.postDelayed(r,16);}
    public boolean removeCallbacks(Runnable r){MAIN.removeCallbacks(r);return true;}
    public void setOnApplyWindowInsetsListener(OnApplyWindowInsetsListener l){insets=l;requestApplyInsets();}
    public void requestApplyInsets(){if(insets!=null)insets.onApplyWindowInsets(this,new WindowInsets());}
    public WindowInsets getRootWindowInsets(){return new WindowInsets();}

    // What a computer has no use for
    public void setSystemUiVisibility(int f){}
    public int getSystemUiVisibility(){return 0;}
    public WindowInsetsController getWindowInsetsController(){return null;}
    public void setFitsSystemWindows(boolean on){}
    public void setFilterTouchesWhenObscured(boolean on){}
    public void setImportantForAccessibility(int v){}
    public void setImportantForAutofill(int v){}
    public void setImportantForContentCapture(int v){}
    public void setAccessibilityLiveRegion(int v){}
    public void setAccessibilityHeading(boolean on){}
    public void setAccessibilityDelegate(AccessibilityDelegate d){}
    public void setAccessibilityPaneTitle(CharSequence s){}
    public void setStateDescription(CharSequence s){}
    public void announceForAccessibility(CharSequence s){}
    public void sendAccessibilityEvent(int type){}
    public CharSequence getAccessibilityClassName(){return "";}
    public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo i){}
    public boolean performAccessibilityAction(int action,Bundle b){return false;}
    public void setSaveEnabled(boolean on){}
    public void setTooltipText(CharSequence s){}
    public void setForceDarkAllowed(boolean on){}
    public void setTextAlignment(int v){}
    public void setLayoutDirection(int v){}
    public void setKeepScreenOn(boolean on){}
    public boolean isInEditMode(){return false;}
    public void bringToFront(){if(parent!=null)parent.bringChildToFront(this);}
}
