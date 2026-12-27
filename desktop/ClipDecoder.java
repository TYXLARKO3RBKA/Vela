package io.vela.client;

import java.awt.*;
import java.awt.image.*;
import java.io.*;
import org.jcodec.api.*;
import org.jcodec.common.io.NIOUtils;
import org.jcodec.scale.AWTUtil;

/** Standalone video-only decoder. Standard output contains fixed-size BGR frames. */
public final class ClipDecoder {
    static final int WIDTH=800,HEIGHT=320;
    public static void main(String[] args)throws Exception{
        File file=new File(args[0]);
        if(!file.isFile()||file.length()>48L*1024*1024)throw new IOException();
        OutputStream frames=new BufferedOutputStream(new FileOutputStream(FileDescriptor.out));
        System.setOut(System.err);
        BufferedImage image=new BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g=image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        while(true){
            try(var channel=NIOUtils.readableChannel(file)){
                FrameGrab grab=FrameGrab.createFrameGrab(channel);
                PictureWithMetadata meta;
                long start=System.nanoTime(),next=0,elapsed=0;
                while((meta=grab.getNativeFrameWithMetadata())!=null){
                    long delay=(long)(meta.getDuration()*1000000000L);
                    if(delay<1000000||delay>2000000000L)delay=41666667;
                    if(elapsed>=next){
                        BufferedImage frame=AWTUtil.toBufferedImage(meta.getPicture(),meta.getOrientation());
                        double scale=Math.max(WIDTH/(double)frame.getWidth(),HEIGHT/(double)frame.getHeight());
                        int w=(int)Math.ceil(scale*frame.getWidth()),h=(int)Math.ceil(scale*frame.getHeight());
                        g.drawImage(frame,(WIDTH-w)/2,(HEIGHT-h)/2,w,h,null);
                        long wait=(start+elapsed-System.nanoTime())/1000000;
                        if(wait>0)Thread.sleep(wait);
                        frames.write(((DataBufferByte)image.getRaster().getDataBuffer()).getData());frames.flush();
                        next=elapsed+40000000L;
                    }
                    elapsed+=delay;
                }
                if(elapsed==0)throw new IOException();
                long wait=(start+elapsed-System.nanoTime())/1000000;
                if(wait>0)Thread.sleep(wait);
            }
        }
    }
}
