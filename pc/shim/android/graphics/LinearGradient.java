package android.graphics;

public class LinearGradient extends Shader {
    public LinearGradient(float x,float y,float a,float b,int[] colors,float[] at,TileMode mode){
        base=io.github.humbleui.skija.Shader.makeLinearGradient(x,y,a,b,colors,at,style(mode));
    }
    public LinearGradient(float x,float y,float a,float b,int from,int to,TileMode mode){this(x,y,a,b,new int[]{from,to},null,mode);}
}
