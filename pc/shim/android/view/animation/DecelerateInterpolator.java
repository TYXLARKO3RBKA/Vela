package android.view.animation;

public class DecelerateInterpolator implements Interpolator {
    private final float power;
    public DecelerateInterpolator(){this(1);}
    public DecelerateInterpolator(float f){power=f;}
    @Override public float getInterpolation(float t){return power==1?1-(1-t)*(1-t):(float)(1-Math.pow(1-t,2*power));}
}
