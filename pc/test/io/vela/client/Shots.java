package io.vela.client;

import android.animation.ValueAnimator;
import android.content.Context;
import android.os.*;
import io.github.humbleui.skija.*;
import java.io.File;
import java.nio.file.*;
import java.util.*;

/** The real interface without a window. Every picture is one state of the program. */
public final class Shots {
    static int w=430,h=900;static float scale=1.5f;static java.nio.file.Path out;static Surface surface;
    static void settle(long ms)throws Exception{
        long end=System.nanoTime()+ms*1000000;
        while(System.nanoTime()<end){Looper.getMainLooper().drain();Desk.frame(surface.getCanvas());Thread.sleep(8);}
    }
    static void shot(String name)throws Exception{
        settle(650);Files.write(out.resolve(name+".png"),EncoderPNG.encode(surface.makeImageSnapshot()).getBytes());System.out.println(name);
    }
    static void boot(File home)throws Exception{
        Desk.prepare(home);
        Desk.core(Thread.currentThread());size(w,h);
        android.view.Window.host=new android.view.Window.Host(){public void redraw(){}public void changed(){}public float width(){return w*scale;}public float height(){return h*scale;}};
    }
    static void size(int a,int b){
        w=a;h=b;if(surface!=null)surface.close();surface=Surface.makeRasterN32Premul(Math.round(w*scale),Math.round(h*scale));Desk.size(Math.round(w*scale),Math.round(h*scale),scale);
    }
    static void window()throws Exception{Desk.open();Desk.show();settle(500);}
    static void closeSheets()throws Exception{
        for(android.view.Window x:new ArrayList<>(android.view.Window.STACK)){android.app.Dialog d=android.app.Dialog.of(x);if(d!=null)d.dismiss();}settle(300);
    }
}
