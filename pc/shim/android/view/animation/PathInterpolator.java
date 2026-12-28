package android.view.animation;

/** A cubic curve from 0,0 to 1,1. */
public class PathInterpolator implements Interpolator {
    private final float a,b,c,d;
    public PathInterpolator(float x1,float y1,float x2,float y2){a=x1;b=y1;c=x2;d=y2;}
    private static float at(float p,float q,float t){float u=1-t;return 3*u*u*t*p+3*u*t*t*q+t*t*t;}
    @Override public float getInterpolation(float x){
        if(x<=0)return 0;if(x>=1)return 1;
        float lo=0,hi=1;
        for(int i=0;i<22;i++){float m=(lo+hi)/2;if(at(a,c,m)<x)lo=m;else hi=m;}
        return at(b,d,(lo+hi)/2);
    }
}
