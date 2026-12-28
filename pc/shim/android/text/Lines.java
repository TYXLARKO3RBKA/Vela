package android.text;

import android.graphics.*;
import io.github.humbleui.skija.*;
import io.github.humbleui.skija.paragraph.*;
import java.util.*;

/** Text of one style in several lines, laid out by Skia. */
public final class Lines {
    private static final TypefaceFontProvider OWN=new TypefaceFontProvider();
    private static final FontCollection FONTS=new FontCollection();
    private static final Set<Integer> KNOWN=new HashSet<>();
    static{FONTS.setAssetFontManager(OWN);FONTS.setDefaultFontManager(FontMgr.getDefault());FONTS.setEnableFallback(true);}
    private static String family(android.graphics.Typeface t){
        int id=t.skia.getUniqueId();String name="vela-"+id;
        if(KNOWN.add(id))OWN.registerTypeface(t.skia,name);
        return name;
    }
    public final Paragraph text;
    public final float width,height;
    /** Lines may be 0 for any number. The width may be infinite. */
    public Lines(String s,android.graphics.Typeface face,float size,float spacing,int color,float wide,int lines,boolean dots,float add,float mult,float gravity){
        TextStyle st=new TextStyle().setFontFamilies(new String[]{family(face)}).setFontStyle(face.skia.getFontStyle()).setFontSize(size).setColor(color).setLetterSpacing(spacing*size);
        ParagraphStyle ps=new ParagraphStyle().setTextStyle(st).setAlignment(gravity==0?Alignment.LEFT:gravity==1?Alignment.RIGHT:Alignment.CENTER);
        if(add!=0||mult!=1){
            io.github.humbleui.skija.FontMetrics m=metrics(face,size);float usual=m.getDescent()-m.getAscent();
            st.setHeight((usual*mult+add)/size);ps.setTextStyle(st).setHeightMode(HeightMode.DISABLE_ALL);
        }
        if(lines>0)ps.setMaxLinesCount(lines);
        if(dots)ps.setEllipsis("…");
        try(ParagraphBuilder b=new ParagraphBuilder(ps,FONTS)){b.pushStyle(st).addText(s.isEmpty()?"\u200b":s);text=b.build();}
        text.layout(wide);
        // A second pass gives the exact box, so centered lines stand where they should.
        width=(float)Math.ceil(Math.max(text.getLongestLine(),lines==1?Math.min(text.getMaxIntrinsicWidth(),wide):0)-.01f);height=(float)Math.ceil(text.getHeight()-.3f);
    }
    public static io.github.humbleui.skija.FontMetrics metrics(android.graphics.Typeface face,float size){try(Font f=new Font(face.skia,size)){return f.getMetrics();}}
    public boolean cut(){return text.didExceedMaxLines();}
    public int count(){return Math.max(1,(int)text.getLineNumber());}
    public void draw(android.graphics.Canvas c,float x,float y){text.paint(c.skia(),x,y);}
}
