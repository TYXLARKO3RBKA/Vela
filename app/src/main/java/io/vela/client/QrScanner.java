package io.vela.client;

import android.graphics.*;
import android.hardware.Camera;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import java.util.*;

/** One in-process, back-facing preview. No still capture or exported result. */
@SuppressWarnings("deprecation")
final class QrScanner implements TextureView.SurfaceTextureListener {
    private final Panels ui;
    private final Ui.Sheet sheet;
    private final TextureView preview;
    private final HandlerThread thread=new HandlerThread("Vela QR");
    private final Handler worker;
    private Camera camera;
    private volatile boolean closed;
    private boolean done;
    private int width,height;
    QrScanner(Panels ui){
        this.ui=ui;
        sheet=ui.new Sheet("Сканировать QR-код");
        Ui.protectSecret(sheet.dialog.getWindow());
        preview=new TextureView(ui);
        ui.add(sheet.body,preview,Ui.F,Math.min(310,ui.getResources().getConfiguration().screenHeightDp/2));
        ui.space(sheet.body,12);
        sheet.note("Наведи камеру на QR-код. Кадры обрабатываются на телефоне и не сохраняются.");
        sheet.item("file","QR-код из галереи",null,()->ui.pick(true));
        thread.start();worker=new Handler(thread.getLooper());
        sheet.beforeClose=this::release;
        sheet.afterClose=this::release;
        preview.setSurfaceTextureListener(this);
    }
    void show(){sheet.show();}
    void dismiss(){release();sheet.dialog.dismiss();}
    private void release(){
        if(closed)return;
        closed=true;
        if(ui.scanner==this)ui.scanner=null;
        worker.removeCallbacksAndMessages(null);
        worker.post(()->{
            if(camera!=null){
                try{camera.setPreviewCallback(null);camera.stopPreview();}catch(RuntimeException ignored){}
                try{camera.release();}catch(RuntimeException ignored){}
                camera=null;
            }
            thread.quitSafely();
        });
    }
    private void finish(String value){
        if(closed||done)return;
        done=true;
        ui.app.ui.post(()->{
            if(closed||ui.scanner!=this)return;
            dismiss();
            if(ui.isFinishing()||ui.isDestroyed()||ui.sealed)return;
            if(value==null)ui.cameraFallback();
            else ui.confirmScan(value);
        });
    }
    static String decode(byte[] y,int width,int height){
        if(y==null||width<1||height<1||(long)width*height>y.length)return null;
        PlanarYUVLuminanceSource frame=new PlanarYUVLuminanceSource(y,width,height,0,0,width,height,false);
        for(LuminanceSource image:new LuminanceSource[]{frame,frame.invert()}){
            try{
                Result result=new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(image)),
                    Collections.singletonMap(DecodeHintType.TRY_HARDER,Boolean.TRUE));
                return result.getText();
            }catch(ReaderException|RuntimeException ignored){}
        }
        return null;
    }
    private void request(){
        if(closed||done||camera==null)return;
        try{
            camera.setOneShotPreviewCallback((data,source)->{
                String decoded;
                try{
                    if(closed||done)return;
                    decoded=decode(data,width,height);
                }finally{if(data!=null)java.util.Arrays.fill(data,(byte)0);}
                if(decoded!=null)finish(decoded);
                else worker.postDelayed(this::request,150);
            });
        }catch(RuntimeException lost){finish(null);}
    }
    @Override public void onSurfaceTextureAvailable(SurfaceTexture texture,int w,int h){
        int rotation=ui.getWindowManager().getDefaultDisplay().getRotation()*90;
        worker.post(()->{
            try{
                if(closed)return;
                Camera.CameraInfo info=new Camera.CameraInfo();
                int index=0;
                for(;index<Camera.getNumberOfCameras();index++){
                    Camera.getCameraInfo(index,info);
                    if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK)break;
                }
                if(index==Camera.getNumberOfCameras()){finish(null);return;}
                camera=Camera.open(index);
                if(closed)return;
                camera.setErrorCallback((error,cam)->finish(null));
                Camera.Parameters p=camera.getParameters();
                Camera.Size best=Collections.min(p.getSupportedPreviewSizes(),
                    Comparator.comparingLong(s->Math.abs((long)s.width*s.height-1280L*720)));
                width=best.width;height=best.height;
                p.setPreviewSize(width,height);p.setPreviewFormat(ImageFormat.NV21);
                if(p.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                    p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
                camera.setParameters(p);
                int angle=(info.orientation-rotation+360)%360;
                camera.setDisplayOrientation(angle);
                float aspect=angle%180==0?(float)width/height:(float)height/width;
                ui.app.ui.post(()->{
                    if(closed)return;
                    Matrix m=new Matrix();
                    float ratio=aspect*h/w;
                    m.setScale(Math.max(1f,ratio),Math.max(1f,1f/ratio),w*.5f,h*.5f);
                    preview.setTransform(m);
                });
                camera.setPreviewTexture(texture);camera.startPreview();request();
            }catch(Exception unavailable){finish(null);}
        });
    }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture t){release();return true;}
    @Override public void onSurfaceTextureUpdated(SurfaceTexture t){}
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){}
}
