package android.graphics.drawable;

import android.graphics.*;

public class LayerDrawable extends Drawable implements Drawable.Callback {
    private final Drawable[] layers;
    public LayerDrawable(Drawable[] d){layers=d;for(Drawable x:d)if(x!=null)x.setCallback(this);}
    public int getNumberOfLayers(){return layers.length;}
    public Drawable getDrawable(int i){return layers[i];}
    @Override public void invalidateDrawable(Drawable d){invalidateSelf();}
    @Override protected void onBoundsChange(Rect r){for(Drawable d:layers)if(d!=null)d.setBounds(r.left,r.top,r.right,r.bottom);}
    @Override public void setAlpha(int a){for(Drawable d:layers)if(d!=null)d.setAlpha(a);}
    @Override public void draw(Canvas c){for(Drawable d:layers)if(d!=null)d.draw(c);}
    @Override public void getOutline(Outline o){if(layers.length>0&&layers[0]!=null)layers[0].getOutline(o);}
}
