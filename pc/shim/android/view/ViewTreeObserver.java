package android.view;

public final class ViewTreeObserver {
    public interface OnPreDrawListener {boolean onPreDraw();}
    public interface OnGlobalLayoutListener {void onGlobalLayout();}
    private final View v;
    ViewTreeObserver(View v){this.v=v;}
    public void addOnPreDrawListener(OnPreDrawListener l){v.post(l::onPreDraw);}
    public void removeOnPreDrawListener(OnPreDrawListener l){}
    public boolean isAlive(){return true;}
}
