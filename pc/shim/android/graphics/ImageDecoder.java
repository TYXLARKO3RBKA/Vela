package android.graphics;

import android.content.ContentResolver;
import android.graphics.drawable.*;
import android.net.Uri;
import android.util.Size;
import io.github.humbleui.skija.*;
import java.io.*;

public final class ImageDecoder {
    public static final int ALLOCATOR_SOFTWARE=1;
    public static class Source {final Opener in;Source(Opener in){this.in=in;}}
    interface Opener {InputStream open()throws IOException;}
    public static class ImageInfo {private final Size size;ImageInfo(Size s){size=s;}public Size getSize(){return size;}}
    public interface OnHeaderDecodedListener {void onHeaderDecoded(ImageDecoder d,ImageInfo info,Source s);}
    private int sample=1,w,h;
    public void setAllocator(int kind){}
    public void setTargetSampleSize(int n){sample=Math.max(1,n);}
    public void setTargetSize(int w,int h){this.w=w;this.h=h;}
    public static Source createSource(ContentResolver r,Uri uri){return new Source(()->r.openInputStream(uri));}
    public static Source createSource(File f){return new Source(()->new FileInputStream(f));}
    private static byte[] read(Source s)throws IOException{try(InputStream in=s.in.open()){return in.readNBytes(64*1024*1024);}}
    private static ImageDecoder header(Codec codec,Source s,OnHeaderDecodedListener l){
        ImageDecoder d=new ImageDecoder();int w=codec.getWidth(),h=codec.getHeight();
        if(l!=null)l.onHeaderDecoded(d,new ImageInfo(new Size(w,h)),s);
        if(d.w<=0){d.w=Math.max(1,w/d.sample);d.h=Math.max(1,h/d.sample);}
        return d;
    }
    public static android.graphics.Bitmap decodeBitmap(Source s,OnHeaderDecodedListener l)throws IOException{
        try{
            byte[] raw=read(s);
            try(Codec codec=Codec.makeFromData(Data.makeFromBytes(raw))){
                ImageDecoder d=header(codec,s,l);
                return android.graphics.Bitmap.of(Image.makeDeferredFromEncodedBytes(raw),d.w,d.h);
            }
        }catch(RuntimeException broken){throw new IOException("Unsupported picture");}
    }
    public static android.graphics.drawable.Drawable decodeDrawable(Source s,OnHeaderDecodedListener l)throws IOException{
        try{
            Codec codec=Codec.makeFromData(Data.makeFromBytes(read(s)));ImageDecoder d=header(codec,s,l);
            if(codec.getFrameCount()<2){codec.close();return new ColorDrawable(0);}
            return new AnimatedImageDrawable(codec,d.w,d.h);
        }catch(RuntimeException broken){throw new IOException("Unsupported picture");}
    }
}
