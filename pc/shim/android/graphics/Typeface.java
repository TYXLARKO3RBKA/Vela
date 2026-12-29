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
    /** Only what the fonts of the interface need: a variable file from the assets and its weight. */
    public static final class Builder {
        private final android.content.res.AssetManager assets;private final String path;private float weight=400;
        public Builder(android.content.res.AssetManager assets,String path){this.assets=assets;this.path=path;}
        public Builder setFontVariationSettings(String s){weight=Float.parseFloat(s.replaceAll("[^0-9.]",""));return this;}
        public Typeface build(){
            try(InputStream in=assets.open(path)){
                io.github.humbleui.skija.Typeface t=FontMgr.getDefault().makeFromData(Data.makeFromBytes(in.readAllBytes()));if(t==null)return null;
                for(FontVariationAxis axis:t.getVariationAxes())if(axis.getTag().equals("wght"))return new Typeface(t.makeClone(new FontVariation("wght",Math.max(axis.getMinValue(),Math.min(axis.getMaxValue(),weight)))));
                return new Typeface(t);
            }catch(java.io.IOException e){return null;}
        }
    }
    public static Typeface create(String family,int style){return family!=null&&family.contains("mono")?MONOSPACE:style==BOLD||family!=null&&family.contains("medium")?MEDIUM:DEFAULT;}
    public static Typeface create(Typeface t,int weight,boolean italic){return weight>=800?BLACK:weight>=500?MEDIUM:t==null?DEFAULT:t;}
}
