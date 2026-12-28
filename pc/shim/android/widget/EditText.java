package android.widget;

import android.content.*;
import android.graphics.*;
import android.text.*;
import android.text.method.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import io.github.humbleui.skija.paragraph.*;
import java.util.*;

/** A text field with a caret, a selection, undo and the clipboard. */
public class EditText extends TextView {
    private String hint="",marked="";
    private int hintColor=0x88888888,type=InputType.TYPE_CLASS_TEXT,ime,from,to;
    private InputFilter[] filters={};
    private boolean secret,multi;
    private CharSequence error;
    private OnEditorActionListener done;
    private final List<TextWatcher> watchers=new ArrayList<>();
    private Lines body;private float bodyWidth,scroll;
    private long blink;
    private final ArrayDeque<Object[]> undo=new ArrayDeque<>();
    private float goal=-1;
    private final Editable edit=new Editable(){
        @Override public void clear(){setText("");undo.clear();}
        @Override public void getChars(int a,int b,char[] out,int at){text.getChars(a,b,out,at);}
        @Override public int length(){return text.length();}
        @Override public char charAt(int i){return text.charAt(i);}
        @Override public CharSequence subSequence(int a,int b){return text.subSequence(a,b);}
        @Override public String toString(){return text;}
    };
    public EditText(Context c){super(c);setFocusable(true);setClickable(true);}
    @Override public Editable getText(){return edit;}
    @Override public void setText(CharSequence s){
        String t=s==null?"":filter(s.toString(),0,text.length());
        boolean same=t.equals(text);text=t;from=to=Math.min(to,t.length());marked="";if(!same)told();
    }
    private void told(){
        body=null;error=null;changed();blink=android.os.SystemClock.uptimeMillis();
        for(TextWatcher w:new ArrayList<>(watchers)){w.beforeTextChanged(text,0,0,0);w.onTextChanged(text,0,0,text.length());w.afterTextChanged(edit);}
    }
    public void addTextChangedListener(TextWatcher w){watchers.add(w);}
    public void removeTextChangedListener(TextWatcher w){watchers.remove(w);}
    public void setHint(CharSequence s){hint=s==null?"":s.toString();body=null;invalidate();}
    public CharSequence getHint(){return hint;}
    public void setHintTextColor(int c){hintColor=c;body=null;invalidate();}
    public void setInputType(int t){
        type=t;multi=(t&15)==1&&(t&InputType.TYPE_TEXT_FLAG_MULTI_LINE)!=0;single=!multi;
        int v=t&0xff0;secret=(t&15)==1&&v==InputType.TYPE_TEXT_VARIATION_PASSWORD||(t&15)==2&&v==InputType.TYPE_NUMBER_VARIATION_PASSWORD;body=null;changed();
    }
    public int getInputType(){return type;}
    public void setImeOptions(int o){ime=o;}
    public int getImeOptions(){return ime;}
    public void setFilters(InputFilter[] f){filters=f.clone();}
    private String filter(String s,int lo,int hi){for(InputFilter f:filters){CharSequence r=f.filter(s,0,s.length(),edit,lo,hi);if(r!=null)s=r.toString();}return s;}
    public void setError(CharSequence s){error=s;invalidate();}
    public CharSequence getError(){return error;}
    public void setOnEditorActionListener(OnEditorActionListener l){done=l;}
    @Override public void setTransformationMethod(TransformationMethod m){secret=m instanceof PasswordTransformationMethod;body=null;invalidate();}
    public void setSelection(int i){from=to=clamp(i);invalidate();}
    public void setSelection(int a,int b){from=clamp(a);to=clamp(b);invalidate();}
    public int getSelectionStart(){return Math.min(from,to);}
    public int getSelectionEnd(){return Math.max(from,to);}
    public void selectAll(){from=0;to=text.length();invalidate();}
    public boolean isSecret(){return secret;}
    private int clamp(int i){return Math.max(0,Math.min(text.length(),i));}

    private String shown(){String t=text.substring(0,to)+marked+text.substring(to);return secret?"•".repeat(t.length()):t;}
    private Lines body(){
        float w=multi?Math.max(1,getMeasuredWidth()-getPaddingLeft()-getPaddingRight()):1e7f;
        if(body==null||bodyWidth!=w){bodyWidth=w;String s=shown();body=new Lines(s,face,size,spacing,color,w,0,false,lineAdd,lineMult,0);}
        return body;
    }
    private float lineHeight(){io.github.humbleui.skija.FontMetrics m=Lines.metrics(face,size);return m.getDescent()-m.getAscent();}
    @Override protected void onMeasure(int w,int h){
        int width=MeasureSpec.getMode(w)==MeasureSpec.UNSPECIFIED?(int)dp(200):MeasureSpec.getSize(w);
        setMeasuredDimension(width,0);float line=lineHeight();
        float high=multi?Math.max(line,body().height):line;
        if(minLines>0)high=Math.max(high,minLines*line);if(maxLines>0)high=Math.min(high,maxLines*line);
        setMeasuredDimension(width,resolveSize(Math.max(minHeight,(int)Math.ceil(high)+getPaddingTop()+getPaddingBottom()),h));
    }
    /** The caret in the text: x, top, bottom. */
    private float[] caret(int at){
        Lines l=body();String s=shown();float line=lineHeight();
        if(s.isEmpty())return new float[]{0,0,line};
        if(at>0&&s.charAt(at-1)!='\n'){TextBox[] b=l.text.getRectsForRange(at-1,at,RectHeightMode.TIGHT,RectWidthMode.TIGHT);if(b.length>0){io.github.humbleui.types.Rect r=b[b.length-1].getRect();return new float[]{r.getRight(),r.getTop(),r.getBottom()};}}
        if(at<s.length()&&s.charAt(at)!='\n'){TextBox[] b=l.text.getRectsForRange(at,at+1,RectHeightMode.TIGHT,RectWidthMode.TIGHT);if(b.length>0){io.github.humbleui.types.Rect r=b[0].getRect();return new float[]{r.getLeft(),r.getTop(),r.getBottom()};}}
        int row=0;for(int i=0;i<at;i++)if(s.charAt(i)=='\n')row++;
        LineMetrics[] m=l.text.getLineMetrics();float y=0;for(int i=0;i<m.length&&m[i].getStartIndex()<at;i++)y=(float)(m[i].getBaseline()+m[i].getDescent());
        return new float[]{0,y,y+line};
    }
    private float shift(){float h=getHeight()-getPaddingTop()-getPaddingBottom(),t=multi?body().height:lineHeight();return getPaddingTop()+(t<h?(h-t)*Gravity.y(gravity):0);}
    private float side(){float w=getWidth()-getPaddingLeft()-getPaddingRight();return multi||body().width>=w?0:(w-body().width)*Gravity.x(gravity);}
    private void follow(){
        float[] k=caret(to+marked.length());float w=getWidth()-getPaddingLeft()-getPaddingRight(),h=getHeight()-getPaddingTop()-getPaddingBottom();
        if(multi){if(k[1]-scroll<0)scroll=k[1];if(k[2]-scroll>h)scroll=k[2]-h;scroll=Math.max(0,Math.min(scroll,Math.max(0,body().height-h)));}
        else{if(k[0]-scroll<0)scroll=k[0];if(k[0]-scroll>w-dp(2))scroll=k[0]-w+dp(2);scroll=Math.max(0,Math.min(scroll,Math.max(0,body().width-w+dp(2))));}
    }
    @Override protected void onDraw(Canvas c){
        float x=getPaddingLeft()+side(),y=shift();follow();
        int s=c.save();c.clipRect(getPaddingLeft()-dp(2),Math.max(0,getPaddingTop()-dp(3)),getWidth()-getPaddingRight()+dp(2),getHeight()-Math.max(0,getPaddingBottom()-dp(3)));
        if(text.isEmpty()&&marked.isEmpty()){
            float w=getWidth()-getPaddingLeft()-getPaddingRight();
            Lines l=new Lines(hint,face,size,spacing,hintColor,Math.max(1,w),multi?0:1,true,lineAdd,lineMult,Gravity.x(gravity));l.draw(c,getPaddingLeft(),y);
        }else{
            float ox=x-(multi?0:scroll),oy=y-(multi?scroll:0);
            if(from!=to){
                Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(color&0xffffff|0x38000000);
                for(TextBox b:body().text.getRectsForRange(Math.min(from,to),Math.max(from,to),RectHeightMode.MAX,RectWidthMode.TIGHT)){io.github.humbleui.types.Rect r=b.getRect();c.drawRect(ox+r.getLeft(),oy+r.getTop(),ox+r.getRight(),oy+r.getBottom(),p);}
            }
            body().draw(c,ox,oy);
        }
        if(isFocused()&&window()!=null&&window().isActive()){
            long t=(android.os.SystemClock.uptimeMillis()-blink)%1060;
            if(t<560){float[] k=caret(to+marked.length());Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(color);float cx=x+k[0]-(multi?0:scroll),cy=y-(multi?scroll:0);
                c.drawRoundRect(cx-dp(.9f),cy+k[1],cx+dp(.9f),cy+k[2],dp(1),dp(1),p);}
        }
        c.skia().restoreToCount(s);
        if(error!=null){
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1.6f));p.setColor(0xffd9534f);
            float r=Math.min(dp(18),getHeight()/2f);c.drawRoundRect(dp(1),dp(1),getWidth()-dp(1),getHeight()-dp(1),r,r,p);
            if(error.length()>0){
                Lines l=new Lines(error.toString(),Typeface.DEFAULT,12*sp(),0,-1,getWidth()-dp(40),2,true,0,1,0);float ex=getWidth()-l.width-dp(26),ey=getHeight()-dp(6)-l.height;
                p.setStyle(Paint.Style.FILL);c.drawRoundRect(ex-dp(9),ey-dp(4),ex+l.width+dp(9),ey+l.height+dp(4),dp(9),dp(9),p);l.draw(c,ex,ey);
            }
        }
    }
    private final Runnable tick=new Runnable(){@Override public void run(){if(!isFocused()||!isAttachedToWindow())return;invalidate();postDelayed(this,530);}};
    @Override protected void onFocusChanged(boolean on,int direction,Rect r){
        super.onFocusChanged(on,direction,r);removeCallbacks(tick);blink=android.os.SystemClock.uptimeMillis();
        if(on)postDelayed(tick,560);else{marked="";body=null;from=to;}
    }
    private int hit(MotionEvent e){
        float x=e.getX()-getPaddingLeft()-side()+(multi?0:scroll),y=e.getY()-shift()+(multi?scroll:0);
        return text.isEmpty()?0:clamp(body().text.getGlyphPositionAtCoordinate(x,multi?y:lineHeight()/2).getPosition());
    }
    private long lastTap;private int taps;
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!isEnabled())return true;
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
            requestFocus();((ViewParent)getParent()).requestDisallowInterceptTouchEvent(true);
            taps=e.getEventTime()-lastTap<360?taps+1:1;lastTap=e.getEventTime();from=to=hit(e);
            if(taps==2){while(from>0&&!Character.isWhitespace(text.charAt(from-1)))from--;while(to<text.length()&&!Character.isWhitespace(text.charAt(to)))to++;}
            if(taps>2)selectAll();
        }else if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&taps==1)to=hit(e);
        blink=android.os.SystemClock.uptimeMillis();invalidate();return true;
    }
    @Override public void setTextIsSelectable(boolean on){}
    private boolean allowed(int c){
        if(c=='\n')return multi;
        if(c<32||c==127)return false;
        return (type&15)!=2||c>='0'&&c<='9'||c=='-'&&(type&InputType.TYPE_NUMBER_FLAG_SIGNED)!=0||c=='.'&&(type&InputType.TYPE_NUMBER_FLAG_DECIMAL)!=0;
    }
    private void save(){if(secret)return;undo.push(new Object[]{text,from,to});while(undo.size()>100)undo.removeLast();}
    private void replace(String s){
        StringBuilder b=new StringBuilder();s.replace("\r\n","\n").codePoints().filter(this::allowed).forEach(b::appendCodePoint);
        int a=Math.min(from,to),z=Math.max(from,to);
        String add=filter(b.toString(),a,z);
        if(add.isEmpty()&&a==z)return;
        save();text=text.substring(0,a)+add+text.substring(z);from=to=a+add.length();marked="";told();
    }
    @Override public boolean onText(String s){if(!isEnabled())return false;marked="";replace(s);return true;}
    public void mark(String s){marked=s;body=null;blink=android.os.SystemClock.uptimeMillis();invalidate();}
    private int step(int i,int by,boolean word){
        if(!word){i=clamp(i+by);if(i>0&&i<text.length()&&Character.isLowSurrogate(text.charAt(i)))i+=by;return clamp(i);}
        if(by<0){while(i>0&&!Character.isLetterOrDigit(text.charAt(i-1)))i--;while(i>0&&Character.isLetterOrDigit(text.charAt(i-1)))i--;}
        else{while(i<text.length()&&!Character.isLetterOrDigit(text.charAt(i)))i++;while(i<text.length()&&Character.isLetterOrDigit(text.charAt(i)))i++;}
        return i;
    }
    private ClipboardManager clip(){return getContext().getSystemService(ClipboardManager.class);}
    @Override public boolean onKeyDown(int code,KeyEvent e){
        boolean move=true,vertical=false;int at=to;
        switch(code){
            case KeyEvent.KEYCODE_DPAD_LEFT:at=from!=to&&!e.shift&&!e.ctrl?Math.min(from,to):step(to,-1,e.ctrl);break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:at=from!=to&&!e.shift&&!e.ctrl?Math.max(from,to):step(to,1,e.ctrl);break;
            case KeyEvent.KEYCODE_MOVE_HOME:at=e.ctrl||!multi?0:text.lastIndexOf('\n',to-1)+1;break;
            case KeyEvent.KEYCODE_MOVE_END:{int n=text.indexOf('\n',to);at=e.ctrl||!multi||n<0?text.length():n;break;}
            case KeyEvent.KEYCODE_DPAD_UP:case KeyEvent.KEYCODE_DPAD_DOWN:{
                if(!multi)return false;
                float[] k=caret(to);if(goal<0)goal=k[0];float y=code==KeyEvent.KEYCODE_DPAD_UP?k[1]-lineHeight()/2:k[2]+lineHeight()/2;
                at=y<0?0:y>body().height?text.length():clamp(body().text.getGlyphPositionAtCoordinate(goal,y).getPosition());vertical=true;break;}
            default:move=false;
        }
        if(move){if(!vertical)goal=-1;to=at;if(!e.shift)from=to;blink=android.os.SystemClock.uptimeMillis();invalidate();return true;}
        goal=-1;
        if(e.ctrl)switch(code){
            case KeyEvent.KEYCODE_A:selectAll();return true;
            case KeyEvent.KEYCODE_C:case KeyEvent.KEYCODE_X:
                if(from!=to&&!secret){clip().setPrimaryClip(ClipData.newPlainText("",text.substring(Math.min(from,to),Math.max(from,to))));if(code==KeyEvent.KEYCODE_X)replace("");}return true;
            case KeyEvent.KEYCODE_V:{ClipData d=clip().getPrimaryClip();if(d!=null&&d.getItemCount()>0&&d.getItemAt(0).getText()!=null)replace(d.getItemAt(0).getText().toString());return true;}
            case KeyEvent.KEYCODE_Z:{Object[] o=undo.poll();if(o!=null){text=(String)o[0];from=(int)o[1];to=(int)o[2];told();}return true;}
        }
        switch(code){
            case KeyEvent.KEYCODE_DEL:if(from==to)from=step(to,-1,e.ctrl);if(from!=to)replace("");return true;
            case KeyEvent.KEYCODE_FORWARD_DEL:if(from==to)from=step(to,1,e.ctrl);if(from!=to)replace("");return true;
            case KeyEvent.KEYCODE_ENTER:
                if(multi&&!e.ctrl){replace("\n");return true;}
                if(done!=null)done.onEditorAction(this,(ime&EditorInfo.IME_MASK_ACTION)==0?EditorInfo.IME_ACTION_DONE:ime&EditorInfo.IME_MASK_ACTION,null);
                return true;
            case KeyEvent.KEYCODE_SPACE:return true;
        }
        return false;
    }
    /** Where an input method may put its window. */
    public float[] place(){int[] p=new int[2];getLocationInWindow(p);float[] k=caret(to);return new float[]{p[0]+getPaddingLeft()+k[0]-(multi?0:scroll),p[1]+shift()+k[1]-(multi?scroll:0),p[1]+shift()+k[2]-(multi?scroll:0)};}
}
