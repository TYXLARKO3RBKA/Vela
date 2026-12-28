package android.graphics;

public class RadialGradient extends Shader {
    public RadialGradient(float x,float y,float r,int[] colors,float[] at,TileMode mode){
        base=io.github.humbleui.skija.Shader.makeRadialGradient(x,y,Math.max(.001f,r),colors,at,style(mode));
    }
    public RadialGradient(float x,float y,float r,int from,int to,TileMode mode){this(x,y,r,new int[]{from,to},null,mode);}
}
