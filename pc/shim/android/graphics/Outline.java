package android.graphics;

public final class Outline {
    public final Rect rect=new Rect();
    public float radius=-1;
    public void setRoundRect(int l,int t,int r,int b,float radius){rect.set(l,t,r,b);this.radius=radius;}
    public void setRoundRect(Rect r,float radius){setRoundRect(r.left,r.top,r.right,r.bottom,radius);}
}
