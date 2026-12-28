package android.media;

import java.io.*;
import java.nio.ByteBuffer;
import org.jcodec.api.*;
import org.jcodec.common.Demuxer;
import org.jcodec.common.io.ByteBufferSeekableByteChannel;
import org.jcodec.common.model.*;

/** An MP4 with H.264, decoded in Java. The sound is never read. */
final class Film {
    final int width,height;final double length;
    private final FrameGrab grab;private final int turn;
    static byte[] bytes(FileDescriptor fd)throws IOException{
        // The stream belongs to the caller, so it is not closed here.
        FileInputStream in=new FileInputStream(fd);in.getChannel().position(0);return in.readNBytes(128*1024*1024);
    }
    Film(byte[] raw)throws IOException{
        try{
            grab=FrameGrab.createFrameGrab(ByteBufferSeekableByteChannel.readFromByteBuffer(ByteBuffer.wrap(raw)));
            Size s=grab.getMediaInfo().getDim();width=s.getWidth();height=s.getHeight();length=grab.getVideoTrack().getMeta().getTotalDuration();turn=0;
        }catch(org.jcodec.api.JCodecException|RuntimeException e){throw new IOException("Unsupported video");}
    }
    void seek(double at)throws IOException{try{grab.seekToSecondSloppy(at);}catch(org.jcodec.api.JCodecException|RuntimeException e){throw new IOException(e);}}
    static final class Shot {android.graphics.Bitmap picture;double at,length;}
    Shot next(int most)throws IOException{
        PictureWithMetadata f;try{f=grab.getNativeFrameWithMetadata();}catch(RuntimeException e){throw new IOException(e);}
        if(f==null)return null;
        Shot s=new Shot();s.at=f.getTimestamp();s.length=f.getDuration();s.picture=paint(f.getPicture(),most);return s;
    }
    /** Colours are found only for the points that will be shown. */
    private static android.graphics.Bitmap paint(Picture p,int most){
        int w=p.getCroppedWidth(),h=p.getCroppedHeight(),n=1;while(Math.max(w,h)/n>most)n++;
        int ow=Math.max(1,w/n),oh=Math.max(1,h/n);int[] out=new int[ow*oh];
        byte[] y=p.getPlaneData(0),u=p.getPlaneData(1),v=p.getPlaneData(2);int yw=p.getPlaneWidth(0),cw=p.getPlaneWidth(1),sx=p.getColor().compWidth[1],sy=p.getColor().compHeight[1];
        for(int j=0;j<oh;j++)for(int i=0;i<ow;i++){
            int px=i*n,py=j*n,l=298*(y[py*yw+px]+112),c=(py>>sy)*cw+(px>>sx),cb=u[c],cr=v[c];
            int r=(l+409*cr+128)>>8,g=(l-100*cb-208*cr+128)>>8,b=(l+516*cb+128)>>8;
            out[j*ow+i]=0xff000000|(r<0?0:Math.min(r,255))<<16|(g<0?0:Math.min(g,255))<<8|(b<0?0:Math.min(b,255));
        }
        return android.graphics.Bitmap.createBitmap(out,ow,oh,android.graphics.Bitmap.Config.ARGB_8888);
    }
}
