package android.graphics;

import io.github.humbleui.skija.*;

public class Shader {
    public enum TileMode {CLAMP,REPEAT,MIRROR;
        FilterTileMode skia(){return this==CLAMP?FilterTileMode.CLAMP:this==REPEAT?FilterTileMode.REPEAT:FilterTileMode.MIRROR;}}
    protected io.github.humbleui.skija.Shader base;
    private io.github.humbleui.skija.Shader moved;
    private int version;
    public void setLocalMatrix(Matrix m){
        // The old one may still be part of the frame that is drawn now, so the collector frees it.
        moved=base==null?null:base.makeWithLocalMatrix(m.skia());version++;
    }
    int version(){return version;}
    io.github.humbleui.skija.Shader skia(){return moved==null?base:moved;}
    static GradientStyle style(TileMode mode){return new GradientStyle(mode.skia(),true,null);}
}
