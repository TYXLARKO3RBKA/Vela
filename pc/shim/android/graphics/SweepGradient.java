package android.graphics;

public class SweepGradient extends Shader {
    public SweepGradient(float x,float y,int[] colors,float[] at){
        base=io.github.humbleui.skija.Shader.makeSweepGradient(x,y,0,360,colors,at,style(TileMode.CLAMP));
    }
}
