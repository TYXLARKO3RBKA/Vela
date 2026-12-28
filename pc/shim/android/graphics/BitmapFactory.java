package android.graphics;

import io.github.humbleui.skija.*;
import java.io.*;

public class BitmapFactory {
    public static class Options {public boolean inJustDecodeBounds,inScaled;public int inSampleSize=1,outWidth=-1,outHeight=-1;}
    public static Bitmap decodeByteArray(byte[] b,int offset,int length,Options o){
        try{
            byte[] raw=java.util.Arrays.copyOfRange(b,offset,offset+length);
            try(Codec codec=Codec.makeFromData(Data.makeFromBytes(raw))){
                int w=codec.getWidth(),h=codec.getHeight();
                if(o!=null){o.outWidth=w;o.outHeight=h;if(o.inJustDecodeBounds)return null;}
                int n=o==null?1:Math.max(1,o.inSampleSize);
                return Bitmap.of(Image.makeDeferredFromEncodedBytes(raw),Math.max(1,w/n),Math.max(1,h/n));
            }
        }catch(RuntimeException broken){return null;}
    }
    public static Bitmap decodeStream(InputStream in,Rect pad,Options o){
        try{byte[] b=in.readAllBytes();return decodeByteArray(b,0,b.length,o);}catch(IOException e){return null;}
    }
}
