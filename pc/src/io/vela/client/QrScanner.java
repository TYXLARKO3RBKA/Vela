package io.vela.client;

import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import java.util.*;

/** On a computer a code comes from a picture or from the clipboard. The camera is never opened. */
final class QrScanner {
    QrScanner(Panels ui){this.ui=ui;}
    private final Panels ui;
    void show(){ui.scanner=null;ui.pick(true);}
    void dismiss(){}
    static String decode(byte[] y,int width,int height){
        if(y==null||width<1||height<1||(long)width*height>y.length)return null;
        PlanarYUVLuminanceSource frame=new PlanarYUVLuminanceSource(y,width,height,0,0,width,height,false);
        for(LuminanceSource image:new LuminanceSource[]{frame,frame.invert()})try{
            return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(image)),Collections.singletonMap(DecodeHintType.TRY_HARDER,Boolean.TRUE)).getText();
        }catch(ReaderException|RuntimeException ignored){}
        return null;
    }
}
