package android.graphics;

public class DashPathEffect extends PathEffect {
    public DashPathEffect(float[] steps,float phase){skia=io.github.humbleui.skija.PathEffect.makeDash(steps,phase);}
}
