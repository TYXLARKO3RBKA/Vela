package android.graphics.drawable;

import android.graphics.*;
import io.github.humbleui.skija.*;

public class AnimatedImageDrawable extends Drawable {
    public static final int REPEAT_INFINITE=-1;
    private final Codec codec;
    private final AnimationFrameInfo[] frames;
    private final io.github.humbleui.skija.Bitmap raw;
    public final int width,height;
    private Image image;private int at=-1,serial;private boolean running;
    private final android.os.Handler clock=new android.os.Handler(android.os.Looper.getMainLooper());
    public AnimatedImageDrawable(Codec c,int w,int h){
        codec=c;frames=c.getFramesInfo();width=w;height=h;raw=new io.github.humbleui.skija.Bitmap();raw.allocPixels(c.getImageInfo());next();
    }
    private void next(){at=(at+1)%frames.length;codec.readPixels(raw,at);image=Image.makeRasterFromBitmap(raw);}
    public void setRepeatCount(int n){}
    public void start(){if(running)return;running=true;step(++serial);}
    public void stop(){running=false;serial++;}
    private void step(int mine){
        if(!running||mine!=serial)return;
        next();invalidateSelf();clock.postDelayed(()->step(mine),Math.max(20,frames[at].getDuration()));
    }
    @Override public void draw(android.graphics.Canvas c){
        android.graphics.Rect b=getBounds();
        c.skia().drawImageRect(image,io.github.humbleui.types.Rect.makeWH(image.getWidth(),image.getHeight()),
            io.github.humbleui.types.Rect.makeLTRB(b.left,b.top,b.right,b.bottom),SamplingMode.LINEAR,null,true);
    }
}
