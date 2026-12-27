package io.vela.client;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.content.*;
import android.content.res.*;
import android.view.animation.*;
import android.graphics.*;
import java.util.*;
import java.io.*;

/** Verify the two window animations inside the signed APK and preview their timing. */
@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SheetTest {
    static Context fromApk() throws Exception {
        Context app=RuntimeEnvironment.getApplication();
        AssetManager am=AssetManager.class.getDeclaredConstructor().newInstance();
        int cookie=(Integer)AssetManager.class.getMethod("addAssetPath",String.class)
                .invoke(am,new File(System.getProperty("vela.apk")).getAbsolutePath());
        Assert.assertTrue(cookie>0);
        Resources parent=app.getResources();
        Resources res=new Resources(am,parent.getDisplayMetrics(),parent.getConfiguration());
        return new ContextWrapper(app) {
            @Override public Resources getResources(){return res;}
            @Override public AssetManager getAssets(){return am;}
        };
    }
    private static Animation load(Context context,int id,int height) {
        Animation a=AnimationUtils.loadAnimation(context,id);
        a.initialize(800,height,800,1770);
        a.setStartTime(0);a.setFillAfter(true);
        return a;
    }
    private static Bitmap panel(String name){
        Bitmap img=BitmapFactory.decodeFile(name+".png");
        int first=0;
        while(first<img.getHeight() && Color.alpha(img.getPixel(img.getWidth()/2,first))==0)first++;
        int top=Math.max(0,first-36);
        return Bitmap.createBitmap(img,0,top,img.getWidth(),img.getHeight()-top);
    }
    @Test public void windows()throws Exception{
        Context context=fromApk();
        Animation in=load(context,R.anim.vela_enter,1000),out=load(context,R.anim.vela_exit,1000);
        Assert.assertEquals(370,in.computeDurationHint());
        Assert.assertEquals(210,out.computeDurationHint());
        Transformation t=new Transformation();
        in.getTransformation(0,t);Assert.assertEquals(0f,t.getAlpha(),0.01f);
        t.clear();in.getTransformation(378,t);Assert.assertEquals(1f,t.getAlpha(),0.01f);
        t.clear();out.getTransformation(220,t);Assert.assertEquals(0f,t.getAlpha(),0.01f);
        if(!"true".equals(System.getProperty("vela.preview")))return;
        Bitmap base=BitmapFactory.decodeFile("frames/167.png");
        Bitmap dest=Bitmap.createBitmap(base.getWidth(),base.getHeight(),Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(dest);
        Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
        int frame=168;
        for(String name:new String[]{"settings","nick"}){
            Bitmap sheet=panel(name);
            in=load(context,R.anim.vela_enter,sheet.getHeight());
            out=load(context,R.anim.vela_exit,sheet.getHeight());
            for(int i=0;i<57;i++){
                t.clear();
                boolean entering=i<47;
                Animation anim=entering?in:out;
                long ms=(entering?i:i-47)*1000L/30;
                anim.getTransformation(ms,t);
                canvas.drawBitmap(base,0,0,null);
                float alpha=Math.min(1,Math.max(0,t.getAlpha()));
                canvas.drawColor(Color.argb(Math.round(alpha*87),0,0,0));
                canvas.save();canvas.translate(0,base.getHeight()-sheet.getHeight());
                canvas.concat(t.getMatrix());paint.setAlpha(Math.round(alpha*255));
                canvas.drawBitmap(sheet,0,0,paint);canvas.restore();
                try(FileOutputStream file=new FileOutputStream(String.format(Locale.ROOT,"frames/%03d.png",frame++))){
                    dest.compress(Bitmap.CompressFormat.PNG,95,file);
                }
            }
        }
    }
}
