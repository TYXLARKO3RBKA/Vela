package android.view;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.widget.FrameLayout;
import java.util.*;

/** A layer inside the one real window: the activity or a sheet above it. */
public class Window {
    public static final int FEATURE_NO_TITLE=1;
    public interface Host {void redraw();void changed();float width();float height();}
    public static Host host;
    public static final List<Window> STACK=new ArrayList<>();
    final class Decor extends FrameLayout {
        final FrameLayout content;
        Decor(Context c){super(c);content=new FrameLayout(c);content.setId(android.R.id.content);addView(content,-1,-1);}
        void start(){attach(Window.this);}
        void stop(){detach();}
    }
    private final Decor decor;
    private final WindowManager.LayoutParams params=new WindowManager.LayoutParams();
    private Drawable paper;
    private boolean dirty=true,shown,active,floating;
    View focus;boolean ring;
    private List<View> over=new ArrayList<>();
    private View hot;
    public Runnable outside=()->{};
    /** Lets the activity see a touch before its views. */
    public java.util.function.Predicate<MotionEvent> filter;
    public Window(Context c,boolean floating){decor=new Decor(c);this.floating=floating;}
    public View getDecorView(){return decor;}
    public FrameLayout content(){return decor.content;}
    public void setContentView(View v){decor.content.removeAllViews();decor.content.addView(v,-1,-1);}
    public void setContentView(View v,ViewGroup.LayoutParams p){decor.content.removeAllViews();decor.content.addView(v,p);}
    public WindowManager.LayoutParams getAttributes(){return params;}
    public void setAttributes(WindowManager.LayoutParams p){redraw();}
    public void addFlags(int f){params.flags|=f;redraw();}
    public void clearFlags(int f){params.flags&=~f;redraw();}
    public void setFlags(int f,int mask){params.flags=params.flags&~mask|f&mask;}
    public void setDimAmount(float a){params.dimAmount=a;redraw();}
    public void setGravity(int g){params.gravity=g;layoutNeeded();}
    public void setLayout(int w,int h){params.width=w;params.height=h;layoutNeeded();}
    public void setBackgroundDrawable(Drawable d){paper=d;}
    public void setWindowAnimations(int i){}
    public void setSoftInputMode(int m){}
    public void setDecorFitsSystemWindows(boolean on){}
    public void setHideOverlayWindows(boolean on){}
    public void setStatusBarColor(int c){}
    public void setNavigationBarColor(int c){}
    public void setNavigationBarContrastEnforced(boolean on){}
    public boolean requestFeature(int f){return true;}
    public boolean isActive(){return active;}
    public boolean secret(){return (params.flags&WindowManager.LayoutParams.FLAG_SECURE)!=0;}

    public boolean visible(){return shown;}
    public void open(){
        if(!STACK.contains(this))STACK.add(this);
        if(!decor.isAttachedToWindow()){shown=true;decor.start();}
        show(true);
    }
    public void show(boolean on){
        if(shown!=on||!on){shown=on;decor.windowVisible(on);}else decor.windowVisible(true);
        dirty=true;settle();redraw();
    }
    public void close(){
        if(!STACK.remove(this))return;
        shown=false;if(active){active=false;decor.windowFocus(false);}
        decor.stop();settle();redraw();
    }
    private static boolean real=true;
    /** The real window has gained or lost the keyboard. */
    public static void focusAll(boolean on){real=on;settle();}
    public static Window top(){for(int i=STACK.size()-1;i>=0;i--)if(STACK.get(i).shown)return STACK.get(i);return null;}
    private static void settle(){
        Window top=real?top():null;
        for(Window w:new ArrayList<>(STACK))if(w.active&&w!=top){w.active=false;w.leave();w.decor.windowFocus(false);w.focusChanged(false);}
        if(top!=null&&!top.active){top.active=true;top.decor.windowFocus(true);top.focusChanged(true);}
        if(host!=null)host.changed();
    }
    public java.util.function.Consumer<Boolean> onFocus;
    private void focusChanged(boolean on){if(onFocus!=null)onFocus.accept(on);}
    void layoutNeeded(){dirty=true;redraw();}
    void redraw(){if(host!=null&&shown)host.redraw();}
    void forget(View v){over.remove(v);if(hot==v)hot=null;}

    private void layout(int w,int h){
        if(!dirty&&decor.getMeasuredWidth()>0&&sizeW==w&&sizeH==h)return;
        for(int i=0;i<4&&(dirty||sizeW!=w||sizeH!=h);i++){
            dirty=false;sizeW=w;sizeH=h;
            int ww=params.width<0?w:Math.min(w,params.width);
            decor.measure(View.MeasureSpec.makeMeasureSpec(ww,floating&&params.width==-2?View.MeasureSpec.AT_MOST:View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h,params.height==-2?View.MeasureSpec.AT_MOST:View.MeasureSpec.EXACTLY));
            int mw=decor.getMeasuredWidth(),mh=decor.getMeasuredHeight();
            int x=floating?(w-mw)/2:0,y=floating?Math.round((h-mh)*Gravity.y(params.gravity)):0;
            decor.layout(x,y,x+mw,y+mh);
        }
    }
    private int sizeW,sizeH;
    public static void layoutAll(int w,int h){for(Window x:new ArrayList<>(STACK))if(x.shown)x.layout(w,h);}
    /** Everything from the bottom to the top. A sheet dims and blurs what is behind it. */
    public static void drawAll(Canvas c,int w,int h){
        io.github.humbleui.skija.Canvas k=c.skia();List<Window> list=new ArrayList<>();for(Window x:STACK)if(x.shown)list.add(x);
        int blurred=0;
        for(int i=list.size()-1;i>0;i--){
            WindowManager.LayoutParams p=list.get(i).params;
            if((p.flags&WindowManager.LayoutParams.FLAG_BLUR_BEHIND)!=0&&p.blur>0){
                float s=p.blur*.5f*list.get(i).presence();
                if(s>.3f)try(io.github.humbleui.skija.ImageFilter f=io.github.humbleui.skija.ImageFilter.makeBlur(s,s,io.github.humbleui.skija.FilterTileMode.CLAMP);
                    io.github.humbleui.skija.Paint q=new io.github.humbleui.skija.Paint().setImageFilter(f)){k.saveLayer(io.github.humbleui.types.Rect.makeWH(w,h),q);blurred=i;}
                break;
            }
        }
        for(int i=0;i<list.size();i++){
            if(i==blurred&&i>0)k.restore();
            Window x=list.get(i);
            if(x.floating&&(x.params.flags&WindowManager.LayoutParams.FLAG_DIM_BEHIND)!=0)c.drawColor(Math.round(255*x.params.dimAmount*x.presence())<<24);
            if(x.paper!=null&&!x.floating){x.paper.setBounds(0,0,w,h);x.paper.draw(c);}
            x.decor.render(c);
        }
        if(tip!=null)drawTip(c,w,h);
    }
    /** How much of a sheet is there while it comes or goes. */
    private float presence(){return Math.max(0,Math.min(1,decor.content.getAlpha()));}

    // Pointer
    private static Window pressed;
    public static void pointer(int action,float x,float y){
        Window w=action==MotionEvent.ACTION_DOWN?top():pressed!=null?pressed:top();
        if(w==null)return;
        tip=null;if(action==MotionEvent.ACTION_DOWN){pressed=w;w.ring=false;}
        MotionEvent e=MotionEvent.of(action,x-w.decor.getLeft(),y-w.decor.getTop());
        if(action==MotionEvent.ACTION_DOWN){
            View f=w.focus;List<View> hit=w.at(x,y);
            if(f instanceof android.widget.EditText&&!hit.contains(f))w.focus(null);
            if(w.floating&&w.free(hit)){pressed=null;w.outside.run();return;}
        }
        if(w.filter==null||!w.filter.test(e))w.decor.dispatchTouchEvent(e);
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)pressed=null;
    }
    /** The right button does what a long press does on a phone, but at once. */
    public static void menu(float x,float y){
        Window w=top();if(w==null||pressed!=null)return;
        tip=null;for(View v:w.at(x,y))if(v.isLongClickable()&&v.isEnabled()){v.performLongClick();return;}
    }
    /** Only the empty frame around a sheet was hit. */
    private boolean free(List<View> hit){for(View v:hit)if(v!=decor&&v!=decor.content&&!(v.getParent()==decor.content))return false;return true;}
    public List<View> at(float x,float y){List<View> out=new ArrayList<>();float a=x-decor.getLeft(),b=y-decor.getTop();if(a>=0&&b>=0&&a<decor.getWidth()&&b<decor.getHeight())decor.under(a,b,out);return out;}
    /** Moves the light under the mouse. Returns 1 for a hand, 2 for a text cursor. */
    public static int hover(float x,float y){
        Window w=top();if(w==null)return 0;
        List<View> now=w.at(x,y);View first=null;boolean text=false;
        for(View v:now){if(v instanceof android.widget.EditText)text=true;if(first==null&&v.isClickable()&&v.isEnabled())first=v;}
        if(first!=w.hot){
            if(w.hot!=null)w.hot.setHovered(false);
            w.hot=first;if(first!=null)first.setHovered(true);w.over=now;hint(w,first,x,y);
        }
        return text?2:first!=null?1:0;
    }
    public void leave(){if(hot!=null)hot.setHovered(false);hot=null;hint(this,null,0,0);}
    public static void scroll(float x,float y,float dx,float dy){
        Window w=top();if(w==null)return;
        tip=null;for(View v:w.at(x,y))if(v.wheel(dx,dy))return;
    }

    // Keyboard
    void focus(View v){
        if(v==focus)return;
        View old=focus;focus=v;if(old!=null)old.focused(false);if(v!=null)v.focused(true);if(host!=null)host.changed();
    }
    public View focus(){return focus;}
    public boolean key(KeyEvent e){
        if(focus!=null&&focus.isShown()&&focus.onKeyDown(e.code,e))return true;
        if(e.code==KeyEvent.KEYCODE_TAB){
            List<View> all=new ArrayList<>();decor.collect(all);if(all.isEmpty())return true;
            int i=all.indexOf(focus);i=i<0?e.shift?all.size()-1:0:(i+(e.shift?-1:1)+all.size())%all.size();
            ring=true;View v=all.get(i);focus(v);
            for(ViewGroup p=v.parent;p!=null;p=p.parent)if(p instanceof android.widget.ScrollView)((android.widget.ScrollView)p).reveal(v);
            redraw();return true;
        }
        return false;
    }

    // Tooltips: round buttons without a word tell what they do
    private static String tip;private static float tipX,tipY;private static final android.os.Handler LATER=new android.os.Handler(android.os.Looper.getMainLooper());
    private static void hint(Window w,View v,float x,float y){
        LATER.removeCallbacksAndMessages(null);if(tip!=null){tip=null;w.redraw();}
        if(v==null||v.getContentDescription()==null||worded(v))return;
        LATER.postDelayed(()->{if(w.hot!=v||!v.isShown())return;int[] p=new int[2];v.getLocationInWindow(p);tip=v.getContentDescription().toString();tipX=p[0]+v.getWidth()/2f;tipY=p[1]+v.getHeight();w.redraw();},650);
    }
    private static boolean worded(View v){
        if(v instanceof android.widget.TextView)return true;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)if(worded(((ViewGroup)v).getChildAt(i)))return true;
        return v.getWidth()>v.dp(150);
    }
    private static void drawTip(Canvas c,int w,int h){
        Window t=top();if(t==null)return;
        float d=t.decor.dp(1);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setTextSize(13*d);
        String s=tip.length()>70?tip.substring(0,69)+"…":tip;
        float wide=p.measureText(s)+20*d,x=Math.max(6*d,Math.min(w-wide-6*d,tipX-wide/2)),y=tipY+6*d;if(y+28*d>h)y=tipY-90*d;
        p.setColor(0xee20262e);c.drawRoundRect(x,y,x+wide,y+27*d,9*d,9*d,p);p.setColor(0xfff2f5f8);c.drawText(s,x+10*d,y+18*d,p);
    }
}
