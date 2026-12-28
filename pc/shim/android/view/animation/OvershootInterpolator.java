package android.view.animation;

public class OvershootInterpolator implements Interpolator {
    private final float s;
    public OvershootInterpolator(){this(2);}
    public OvershootInterpolator(float tension){s=tension;}
    @Override public float getInterpolation(float t){t-=1;return t*t*((s+1)*t+s)+1;}
}
