package android.graphics;

import io.github.humbleui.skija.*;
import java.io.InputStream;

/** Roboto is part of the package, so the interface looks the same on every system. */
public class Typeface {
    public static final int NORMAL=0,BOLD=1;
    public final io.github.humbleui.skija.Typeface skia;
    private Typeface(io.github.humbleui.skija.Typeface t){skia=t;}
    private static io.github.humbleui.skija.Typeface load(String name){
        try(InputStream in=Typeface.class.getResourceAsStream("/fonts/"+name+".ttf")){
            return FontMgr.getDefault().makeFromData(Data.makeFromBytes(in.readAllBytes()));
        }catch(java.io.IOException e){throw new IllegalStateException(e);}
    }
    private static io.github.humbleui.skija.Typeface mono(){
        FontMgr all=FontMgr.getDefault();
        for(String name:new String[]{"JetBrains Mono","Cascadia Mono","DejaVu Sans Mono","Consolas","Liberation Mono","Noto Sans Mono","monospace"}){
            io.github.humbleui.skija.Typeface t=all.matchFamilyStyle(name,FontStyle.NORMAL);
            if(t!=null&&t.getUTF32Glyph('Ж')!=0)return t;
        }
        return null;
    }
    public static final Typeface DEFAULT=new Typeface(load("Roboto-Regular"));
    private static final Typeface MEDIUM=new Typeface(load("Roboto-Medium")),BLACK=new Typeface(load("Roboto-Black"));
    public static final Typeface MONOSPACE;
    static{io.github.humbleui.skija.Typeface m=mono();MONOSPACE=m==null?DEFAULT:new Typeface(m);}
    public static Typeface create(String family,int style){return family!=null&&family.contains("mono")?MONOSPACE:style==BOLD||family!=null&&family.contains("medium")?MEDIUM:DEFAULT;}
    public static Typeface create(Typeface t,int weight,boolean italic){return weight>=800?BLACK:weight>=500?MEDIUM:t==null?DEFAULT:t;}
}
