package android.view;

import android.content.Context;
import android.graphics.*;

/** Shows frames of a video that is decoded by Vela itself. */
public class TextureView extends View {
    public interface SurfaceTextureListener {
        void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h);
        void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h);
        boolean onSurfaceTextureDestroyed(SurfaceTexture t);
        void onSurfaceTextureUpdated(SurfaceTexture t);
    }
    private SurfaceTextureListener listener;private SurfaceTexture texture;private boolean told;
    private Matrix matrix=new Matrix();
    private final Paint p=new Paint(Paint.FILTER_BITMAP_FLAG);
    public TextureView(Context c){super(c);}
    public void setSurfaceTextureListener(SurfaceTextureListener l){listener=l;begin();}
    public void setTransform(Matrix m){matrix=m;invalidate();}
    public void setOpaque(boolean on){}
    public boolean isAvailable(){return texture!=null;}
    private void begin(){
        if(told||listener==null||getWidth()<=0||!isAttachedToWindow())return;
        told=true;texture=new SurfaceTexture();texture.update=()->{invalidate();if(listener!=null)listener.onSurfaceTextureUpdated(texture);};listener.onSurfaceTextureAvailable(texture,getWidth(),getHeight());
    }
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){if(told&&listener!=null)listener.onSurfaceTextureSizeChanged(texture,w,h);else post(this::begin);}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();post(this::begin);}
    @Override protected void onDetachedFromWindow(){if(told&&listener!=null)listener.onSurfaceTextureDestroyed(texture);told=false;texture=null;super.onDetachedFromWindow();}
    private void paint(Canvas c,float w,float h){
        Bitmap b=texture==null?null:texture.frame;if(b==null)return;
        c.save();c.clipRect(0,0,w,h);c.scale(w/Math.max(1,getWidth()),h/Math.max(1,getHeight()));c.skia().concat(matrix.skia());c.drawBitmap(b,null,new RectF(0,0,getWidth(),getHeight()),p);c.restore();
    }
    public Bitmap getBitmap(int w,int h){if(texture==null||texture.frame==null)return null;Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);paint(new Canvas(b),w,h);return b;}
    @Override protected void onDraw(Canvas c){paint(c,getWidth(),getHeight());}
}
