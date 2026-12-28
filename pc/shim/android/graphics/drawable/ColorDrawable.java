package android.graphics.drawable;

import android.graphics.*;

public class ColorDrawable extends Drawable {
    private final Paint p=new Paint();
    public ColorDrawable(int c){p.setColor(c);}
    @Override public void draw(Canvas c){Rect b=getBounds();if(Color.alpha(p.getColor())>0)c.drawRect(b.left,b.top,b.right,b.bottom,p);}
}
