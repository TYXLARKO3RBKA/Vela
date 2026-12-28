package android.view;

public abstract class ViewOutlineProvider {
    public static final ViewOutlineProvider BACKGROUND=new ViewOutlineProvider(){
        @Override public void getOutline(View v,android.graphics.Outline o){if(v.getBackground()!=null)v.getBackground().getOutline(o);else o.setRoundRect(0,0,v.getWidth(),v.getHeight(),0);}};
    public abstract void getOutline(View v,android.graphics.Outline o);
}
