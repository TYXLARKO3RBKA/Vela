package android.graphics;

import io.github.humbleui.skija.*;

public class Paint {
    public static final int ANTI_ALIAS_FLAG=1,FILTER_BITMAP_FLAG=2,DITHER_FLAG=4,SUBPIXEL_TEXT_FLAG=128;
    public enum Style {FILL,STROKE,FILL_AND_STROKE}
    public enum Cap {BUTT,ROUND,SQUARE}
    public enum Join {MITER,ROUND,BEVEL}
    public enum Align {LEFT,CENTER,RIGHT}
    private final io.github.humbleui.skija.Paint p=new io.github.humbleui.skija.Paint();
    private Shader shader;private int shaderVersion;
    boolean filter;
    private float size=12,spacing;
    private Typeface face=Typeface.DEFAULT;
    Align align=Align.LEFT;
    private Font font;
    public Paint(){this(0);}
    public Paint(int flags){p.setAntiAlias((flags&1)!=0);p.setDither((flags&4)!=0);filter=(flags&2)!=0;p.setColor(Color.BLACK);}
    public Paint(Paint o){
        p.setAntiAlias(o.p.isAntiAlias());p.setDither(o.p.isDither());p.setColor(o.p.getColor());filter=o.filter;size=o.size;face=o.face;align=o.align;spacing=o.spacing;
        p.setMode(o.p.getMode());p.setStrokeWidth(o.p.getStrokeWidth());p.setStrokeCap(o.p.getStrokeCap());p.setStrokeJoin(o.p.getStrokeJoin());setShader(o.shader);
    }
    public io.github.humbleui.skija.Paint skia(){
        if(shader!=null&&shader.version()!=shaderVersion){shaderVersion=shader.version();p.setShader(shader.skia());}
        return p;
    }
    public void setColor(int c){p.setColor(c);}
    public int getColor(){return p.getColor();}
    public void setAlpha(int a){p.setAlpha(Math.max(0,Math.min(255,a)));}
    public void setStyle(Style s){p.setMode(s==Style.FILL?PaintMode.FILL:s==Style.STROKE?PaintMode.STROKE:PaintMode.STROKE_AND_FILL);}
    public void setStrokeWidth(float w){p.setStrokeWidth(Math.max(0,w));}
    public void setStrokeCap(Cap c){p.setStrokeCap(c==Cap.ROUND?PaintStrokeCap.ROUND:c==Cap.SQUARE?PaintStrokeCap.SQUARE:PaintStrokeCap.BUTT);}
    public void setStrokeJoin(Join j){p.setStrokeJoin(j==Join.ROUND?PaintStrokeJoin.ROUND:j==Join.BEVEL?PaintStrokeJoin.BEVEL:PaintStrokeJoin.MITER);}
    public void setFilterBitmap(boolean on){filter=on;}
    public Shader setShader(Shader s){shader=s;shaderVersion=s==null?0:s.version();p.setShader(s==null?null:s.skia());return s;}
    public PathEffect setPathEffect(PathEffect e){p.setPathEffect(e==null?null:e.skia);return e;}
    public void setTextAlign(Align a){align=a;}
    public void setTextSize(float s){if(s!=size&&s>0){size=s;font=null;}}
    public float getTextSize(){return size;}
    public Typeface setTypeface(Typeface t){t=t==null?Typeface.DEFAULT:t;if(t!=face){face=t;font=null;}return t;}
    public void setLetterSpacing(float em){spacing=em;}
    private Font font(){
        if(font==null){font=new Font(face.skia,size);font.setSubpixel(true);font.setEdging(FontEdging.ANTI_ALIAS);font.setHinting(FontHinting.SLIGHT);}
        return font;
    }
    public float ascent(){return font().getMetrics().getAscent();}
    public float descent(){return font().getMetrics().getDescent();}
    private static final java.util.Map<String,TextLine> LINES=new java.util.LinkedHashMap<>(256,.75f,true){
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String,TextLine> e){return size()>600;}
    };
    /** Shaping finds other fonts for characters that Roboto lacks. */
    private TextLine line(String s){
        String key=face.skia.getUniqueId()+"/"+size+"/"+s;
        synchronized(LINES){return LINES.computeIfAbsent(key,k->TextLine.make(s,font()));}
    }
    public float measureText(String s){return s.isEmpty()?0:line(s).getWidth()+spacing*size*s.codePointCount(0,s.length());}
    void text(io.github.humbleui.skija.Canvas c,String s,float x,float y){
        if(s.isEmpty())return;
        float wide=align==Align.LEFT?0:measureText(s);
        x-=align==Align.CENTER?wide/2:align==Align.RIGHT?wide:0;
        if(spacing==0){c.drawTextLine(line(s),x,y,skia());return;}
        for(int i=0;i<s.length();){
            int n=Character.charCount(s.codePointAt(i));TextLine one=line(s.substring(i,i+n));
            c.drawTextLine(one,x,y,skia());x+=one.getWidth()+spacing*size;i+=n;
        }
    }
}
