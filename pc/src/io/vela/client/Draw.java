package io.vela.client;

import io.github.humbleui.jwm.*;
import io.github.humbleui.jwm.skija.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * Chooses how the window is painted on Windows. Without a driver of the video card, as in many virtual machines and
 * remote desktops, OpenGL does not refuse but kills the whole program. So a small process tries it first.
 */
final class Draw {
    static final String TRY="--try-draw";
    private static final String FAST="gl",SLOW="raster",OPEN="opening";
    private static boolean wait;
    private Draw(){}
    private static Path note(){return new File(android.content.Context.home,"draw").toPath();}
    private static void write(String s){try{Files.writeString(note(),s+" "+Desk.VERSION);}catch(IOException e){}}
    /** A good answer is kept. A slow one is asked again, because a driver may have been installed since. */
    static boolean fast(){
        if(!Session.WINDOWS)return true;
        String known="";try{known=Files.readString(note());}catch(IOException first){}
        boolean ok=known.equals(FAST+" "+Desk.VERSION)||test();
        write(ok?OPEN:SLOW);wait=ok;return ok;
    }
    /** The first picture is on the screen. Until then the note says that the window did not open. */
    static void done(){if(wait){wait=false;write(FAST);}}
    private static boolean test(){
        try{
            Path report=Files.createTempFile("vela-draw",".txt");
            try{
                Process p=new ProcessBuilder(System.getProperty("java.home")+"\\bin\\javaw.exe","-Xmx64m","-XX:+UseSerialGC","-XX:-CreateCoredumpOnCrash","-XX:ErrorFile="+report,
                    "-cp",System.getProperty("java.class.path"),Desk.class.getName(),TRY).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
                if(!p.waitFor(15,TimeUnit.SECONDS)){p.destroyForcibly();return false;}
                return p.exitValue()==0;
            }finally{Files.deleteIfExists(report);}
        }catch(IOException e){return false;}catch(InterruptedException e){Thread.currentThread().interrupt();return false;}
    }
    /** Runs in the small process. Only a painted frame counts. The window is far from the visible screen. */
    static void attempt(){
        io.github.humbleui.jwm.App.start(()->{
            Window w=io.github.humbleui.jwm.App.makeWindow();
            w.setEventListener(e->{if(e instanceof EventFrameSkija){((EventFrameSkija)e).getSurface().getCanvas().clear(0xff101418);io.github.humbleui.jwm.App.runOnUIThread(()->Runtime.getRuntime().halt(0));}});
            w.setTitle("Vela");w.setContentSize(120,80);w.setWindowPosition(-20000,-20000);
            try{w.setLayer(new LayerGLSkija());}catch(RuntimeException|LinkageError e){Runtime.getRuntime().halt(3);}
            w.setVisible(true);w.requestFrame();
        });
    }
}
