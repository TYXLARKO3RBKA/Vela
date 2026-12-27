package io.vela.client;

import java.awt.image.*;
import java.io.*;
import java.nio.file.*;
import javax.swing.*;

/** Only used on the EDT. The decoder runs with a separate bounded heap. */
final class ClipPlayer {
    final Tablet ui;
    BufferedImage frame;
    Process process;
    long lastFrame;
    ClipPlayer(Tablet ui){this.ui=ui;}
    void stop(){
        if(process!=null)process.destroyForcibly();
        process=null;frame=null;
    }
    void failed(){
        stop();ui.prefs.putInt("scene",0);ui.message("Не удалось воспроизвести видео");
    }
    void advance(boolean visible){
        if(!visible){stop();return;}
        if(process!=null){
            if(System.nanoTime()-lastFrame>10000000000L)failed();
            return;
        }
        try{
            String java=Path.of(System.getProperty("java.home"),"bin",File.separatorChar=='/'?"java":"java.exe").toString();
            String cp=String.join(File.pathSeparator,"Vela.jar","jcodec.jar","jcodec-javase.jar");
            String path=ui.prefs.get("clip","");
            Process decoder=new ProcessBuilder(java,"-Xmx192m","-Djava.awt.headless=true","-cp",cp,
                "io.vela.client.ClipDecoder",path).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            process=decoder;lastFrame=System.nanoTime();
            Thread reader=new Thread(()->{
                try(DataInputStream in=new DataInputStream(decoder.getInputStream())){
                    while(decoder.isAlive()){
                        BufferedImage next=new BufferedImage(ClipDecoder.WIDTH,ClipDecoder.HEIGHT,BufferedImage.TYPE_3BYTE_BGR);
                        in.readFully(((DataBufferByte)next.getRaster().getDataBuffer()).getData());
                        SwingUtilities.invokeAndWait(()->{
                            if(process!=decoder)return;
                            frame=next;lastFrame=System.nanoTime();
                            if(ui.banner!=null)ui.banner.repaint();
                        });
                    }
                }catch(Exception ignored){}
                finally{SwingUtilities.invokeLater(()->{if(process==decoder)failed();});}
            },"Vela banner");
            reader.setDaemon(true);reader.start();
        }catch(Exception e){failed();}
    }
}
