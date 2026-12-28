package io.vela.client;

import android.graphics.*;
import android.view.View;

/** The blurred wallpaper over the sharp one. It comes when a page with a list opens and leaves with it. */
final class Haze extends View {
    private final Paint pen=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
    private final RectF place=new RectF();
    private Glass glass;
    private float amount;
    Haze(Art a){super(a.ctx);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void source(Glass g){glass=g;amount(amount);}
    void amount(float part){amount=Math.max(0,Math.min(1,part));setVisibility(glass==null||amount==0?GONE:VISIBLE);invalidate();}
    float amount(){return amount;}
    @Override protected void onDraw(Canvas c){
        if(glass==null||glass.haze==null||amount==0)return;
        // Cells may stand out a little below the screen, so the picture keeps its own proportions.
        float cell=getWidth()/(float)glass.haze.getWidth();
        place.set(0,0,getWidth(),cell*glass.haze.getHeight());
        pen.setAlpha(Math.round(255*amount));c.drawBitmap(glass.haze,null,place,pen);
    }
}
