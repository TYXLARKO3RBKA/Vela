package android.widget;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.text.*;
import android.text.method.TransformationMethod;
import android.view.*;

public class TextView extends View {
    public static final int AUTO_SIZE_TEXT_TYPE_NONE=0;
    public interface OnEditorActionListener {boolean onEditorAction(TextView v,int id,KeyEvent e);}
    String text="";
    protected int color=0xff000000,gravity=Gravity.TOP|Gravity.START,maxLines,minLines,maxWidth=Integer.MAX_VALUE,minWidth,minHeight;
    protected Typeface face=Typeface.DEFAULT;
    protected float size,spacing,lineAdd,lineMult=1;
    private int lo,hi;
    protected boolean single,scrolls;
    private TextUtils.TruncateAt dots;
    private Lines lines;private float forWidth=-1,shownSize;
    protected final TextPaint paint=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    public TextView(Context c){super(c);size=14*sp();}
    float sp(){return getResources().getDisplayMetrics().density*getResources().getConfiguration().fontScale;}
    protected void changed(){lines=null;forWidth=-1;requestLayout();invalidate();}
    public CharSequence getText(){return text;}
    public int length(){return text.length();}
    public void setText(CharSequence s){String t=s==null?"":s.toString();if(t.equals(text))return;text=t;changed();}
    public void setText(int id){setText(String.valueOf(id));}
    public void append(CharSequence s){setText(text+s);}
    public void setTextColor(int c){if(c!=color){color=c;lines=null;invalidate();}}
    public void setTextColor(ColorStateList c){setTextColor(c.color);}
    public int getCurrentTextColor(){return color;}
    public void setTextSize(float n){setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,n);}
    public void setTextSize(int unit,float n){size=unit==0?n:n*sp();changed();}
    public float getTextSize(){return size;}
    public void setTypeface(Typeface t){face=t==null?Typeface.DEFAULT:t;changed();}
    public void setTypeface(Typeface t,int style){setTypeface(style==Typeface.BOLD?Typeface.create((String)null,1):t);}
    public Typeface getTypeface(){return face;}
    public TextPaint getPaint(){paint.setTextSize(size);paint.setTypeface(face);paint.setColor(color);return paint;}
    public void setGravity(int g){gravity=g;lines=null;invalidate();}
    public int getGravity(){return gravity;}
    public void setLetterSpacing(float s){spacing=s;changed();}
    public void setLineSpacing(float add,float mult){lineAdd=add;lineMult=mult;changed();}
    public void setMaxLines(int n){maxLines=n;changed();}
    public void setMinLines(int n){minLines=n;changed();}
    public void setLines(int n){maxLines=minLines=n;changed();}
    public void setSingleLine(){setSingleLine(true);}
    public void setSingleLine(boolean on){single=on;scrolls=on;changed();}
    public void setHorizontallyScrolling(boolean on){scrolls=on;changed();}
    public void setEllipsize(TextUtils.TruncateAt t){dots=t;changed();}
    public void setMaxWidth(int w){maxWidth=w;requestLayout();}
    public void setMinWidth(int w){minWidth=w;requestLayout();}
    public void setMinHeight(int h){minHeight=h;requestLayout();}
    public void setIncludeFontPadding(boolean on){}
    public void setAllCaps(boolean on){}
    public void setTextIsSelectable(boolean on){setOnLongClickListener(on?v->copy():null);}
    private boolean copy(){getContext().getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("",text));return true;}
    public void setAutoSizeTextTypeUniformWithConfiguration(int lo,int hi,int step,int unit){this.lo=lo;this.hi=hi;changed();}
    public void setAutoSizeTextTypeWithDefaults(int t){lo=hi=0;changed();}
    public void setCompoundDrawablePadding(int p){}
    public void setBreakStrategy(int s){}
    public void setHyphenationFrequency(int s){}
    public void setFontFeatureSettings(String s){}
    public void setPaintFlags(int f){}
    public int getPaintFlags(){return 0;}
    public int getLineCount(){return lines==null?1:lines.count();}
    private int most(){return single?1:maxLines;}
    private Lines make(float px,float wide){
        int n=most();boolean end=dots!=null&&(n>0);
        String s=text;
        if(n==1&&dots==TextUtils.TruncateAt.MIDDLE&&wide<1e6){TextPaint p=getPaint();p.setTextSize(px);s=TextUtils.ellipsize(s,p,wide,dots).toString();}
        if(n==1&&!end)wide=1e7f;
        return new Lines(s,face,px,spacing,color,wide,n,end,lineAdd,lineMult,n==1?0:Gravity.x(gravity));
    }
    private float fit(float wide,float high){
        if(hi<=0)return size;
        for(int n=hi;n>lo;n--){
            Lines l=new Lines(text,face,n*sp(),spacing,color,single?1e7f:wide,0,false,lineAdd,lineMult,0);
            if(l.width<=wide&&l.height<=high+1&&(most()==0||l.count()<=most()))return n*sp();
        }
        return lo*sp();
    }
    protected Lines lines(float wide,float high){
        wide=Math.max(1,wide);
        if(lines==null||forWidth!=wide){forWidth=wide;shownSize=fit(wide,high);lines=make(shownSize,wide+1.5f);}
        return lines;
    }
    protected int extraWidth(){return 0;}
    @Override protected void onMeasure(int w,int h){
        int wm=MeasureSpec.getMode(w),ws=MeasureSpec.getSize(w),hm=MeasureSpec.getMode(h),hs=MeasureSpec.getSize(h);
        int px=getPaddingLeft()+getPaddingRight()+extraWidth(),py=getPaddingTop()+getPaddingBottom();
        int limit=wm==MeasureSpec.UNSPECIFIED?1<<24:ws;if(wm!=MeasureSpec.EXACTLY)limit=Math.min(limit,maxWidth);
        Lines l=lines(limit-px,hm==MeasureSpec.UNSPECIFIED?1e7f:hs-py);
        int width=wm==MeasureSpec.EXACTLY?ws:Math.min(limit,Math.max((int)l.width+px,Math.max(minWidth,getSuggestedMinimumWidth())));
        int high=(int)l.height;if(minLines>l.count())high=high*minLines/l.count();
        high=Math.max(Math.max(minHeight,getSuggestedMinimumHeight()),high+py);
        setMeasuredDimension(width,resolveSize(high,h));
    }
    @Override protected void onDraw(Canvas c){
        if(text.isEmpty())return;
        float w=getWidth()-getPaddingLeft()-getPaddingRight()-extraWidth(),h=getHeight()-getPaddingTop()-getPaddingBottom();
        if(w<=0)return;
        Lines l=lines(w,h);
        float y=getPaddingTop()+Math.max(0,(h-l.height)*Gravity.y(gravity)),x=getPaddingLeft();
        // One line stands by its own width. Skia would move it by the space that the ellipsis might need.
        if(most()==1)x+=(w-l.width)*Gravity.x(gravity);
        int s=c.save();c.clipRect(0,0,getWidth(),getHeight()+1);
        if(!isEnabled()&&this instanceof Switch)c.skia().saveLayerAlpha(null,130);
        l.draw(c,x,Math.round(y));c.skia().restoreToCount(s);
    }
    public void setTransformationMethod(TransformationMethod m){}
}
