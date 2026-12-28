package android.graphics;

import io.github.humbleui.skija.*;
import java.io.*;
import java.nio.*;

public final class Bitmap {
    public enum Config {ARGB_8888}
    public enum CompressFormat {JPEG,PNG,WEBP}
    final io.github.humbleui.skija.Bitmap skia;
    private final int w,h;
    private Image image;
    private Bitmap(int w,int h){
        if(w<=0||h<=0)throw new IllegalArgumentException("width and height must be > 0");
        this.w=w;this.h=h;skia=new io.github.humbleui.skija.Bitmap();
        if(!skia.allocPixels(info(ColorAlphaType.PREMUL)))throw new OutOfMemoryError();
        skia.erase(0);
    }
    private ImageInfo info(ColorAlphaType alpha){return new ImageInfo(w,h,ColorType.BGRA_8888,alpha);}
    public static Bitmap createBitmap(int w,int h,Config c){return new Bitmap(w,h);}
    public static Bitmap createBitmap(int[] pixels,int w,int h,Config c){Bitmap b=new Bitmap(w,h);b.setPixels(pixels,0,w,0,0,w,h);return b;}
    public static Bitmap of(Image from,int w,int h){
        Bitmap b=new Bitmap(w,h);Canvas c=new Canvas(b);
        c.skia().drawImageRect(from,io.github.humbleui.types.Rect.makeWH(from.getWidth(),from.getHeight()),io.github.humbleui.types.Rect.makeWH(w,h),
            new FilterMipmap(FilterMode.LINEAR,MipmapMode.LINEAR),null,true);
        b.touch();return b;
    }
    public static Bitmap createScaledBitmap(Bitmap from,int w,int h,boolean filter){return w==from.w&&h==from.h?from:of(from.image(),w,h);}
    public int getWidth(){return w;}
    public int getHeight(){return h;}
    void touch(){image=null;}
    public Image image(){if(image==null)image=Image.makeRasterFromBitmap(skia);return image;}
    public void getPixels(int[] out,int offset,int stride,int x,int y,int width,int height){
        byte[] raw=skia.readPixels(new ImageInfo(width,height,ColorType.BGRA_8888,ColorAlphaType.UNPREMUL),width*4L,x,y);
        IntBuffer in=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
        for(int i=0;i<height;i++)in.get(out,offset+i*stride,width);
    }
    public void setPixels(int[] in,int offset,int stride,int x,int y,int width,int height){
        ByteBuffer raw=ByteBuffer.allocate(width*height*4).order(ByteOrder.LITTLE_ENDIAN);IntBuffer out=raw.asIntBuffer();
        for(int j=0;j<height;j++)for(int i=0;i<width;i++){
            int c=in[offset+j*stride+i],a=c>>>24;
            if(a<255)c=a<<24|((c>>16&255)*a+127)/255<<16|((c>>8&255)*a+127)/255<<8|((c&255)*a+127)/255;
            out.put(c);
        }
        ImageInfo part=new ImageInfo(width,height,ColorType.BGRA_8888,ColorAlphaType.PREMUL);
        try(Image piece=Image.makeRasterFromBytes(part,raw.array(),width*4L);io.github.humbleui.skija.Canvas c=new io.github.humbleui.skija.Canvas(skia);
            io.github.humbleui.skija.Paint p=new io.github.humbleui.skija.Paint().setBlendMode(BlendMode.SRC)){c.drawImage(piece,x,y,p);}
        touch();
    }
    public void setPixel(int x,int y,int c){setPixels(new int[]{c},0,1,x,y,1,1);}
    public boolean compress(CompressFormat f,int quality,OutputStream out){
        try{
            Data d=image().encodeToData(f==CompressFormat.JPEG?EncodedImageFormat.JPEG:f==CompressFormat.PNG?EncodedImageFormat.PNG:EncodedImageFormat.WEBP,quality);
            if(d==null)return false;
            out.write(d.getBytes());return true;
        }catch(IOException e){return false;}
    }
    public void recycle(){}
}
