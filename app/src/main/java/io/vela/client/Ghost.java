package io.vela.client;

import android.graphics.*;
import android.view.View;

/** The page that goes away, as a recording of its last look. The real views are free at once. */
final class Ghost extends View {
    private Picture picture;
    Ghost(Art a){super(a.ctx);setVisibility(GONE);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    boolean take(View content,int width,int height,int scrolled){
        clear();
        if(content==null||width<8||height<8||content.getHeight()<8)return false;
        try{
            Picture p=new Picture();Canvas c=p.beginRecording(width,height);
            c.clipRect(0,0,width,height);c.translate(content.getLeft(),content.getTop()-scrolled);content.draw(c);p.endRecording();
            picture=p;setVisibility(VISIBLE);invalidate();return true;
        }catch(RuntimeException unsupported){return false;}
    }
    void clear(){picture=null;setTranslationX(0);setVisibility(GONE);}
    @Override protected void onDraw(Canvas c){if(picture!=null)c.drawPicture(picture);}
}
