package android.media;

import android.os.*;
import android.view.Surface;
import java.io.*;

public class MediaPlayer {
    public interface OnErrorListener {boolean onError(MediaPlayer p,int what,int extra);}
    public interface OnPreparedListener {void onPrepared(MediaPlayer p);}
    public interface OnVideoSizeChangedListener {void onVideoSizeChanged(MediaPlayer p,int w,int h);}
    public interface OnCompletionListener {void onCompletion(MediaPlayer p);}
    private byte[] raw;private Surface surface;private Film film;
    private OnErrorListener error;private OnPreparedListener ready;private OnVideoSizeChangedListener size;
    private volatile boolean closed,run;private final Object gate=new Object();
    private final Handler main=new Handler(Looper.getMainLooper());
    public void setDataSource(FileDescriptor fd)throws IOException{raw=Film.bytes(fd);}
    public void setSurface(Surface s){surface=s;}
    public void setVolume(float l,float r){}
    public void setLooping(boolean on){}
    public void setOnErrorListener(OnErrorListener l){error=l;}
    public void setOnPreparedListener(OnPreparedListener l){ready=l;}
    public void setOnVideoSizeChangedListener(OnVideoSizeChangedListener l){size=l;}
    public int getVideoWidth(){return film==null?0:film.width;}
    public int getVideoHeight(){return film==null?0:film.height;}
    public boolean isPlaying(){return run;}
    public void prepareAsync(){Thread t=new Thread(this::work,"vela-film");t.setDaemon(true);t.setPriority(Thread.MIN_PRIORITY);t.start();}
    public void start(){if(closed)throw new IllegalStateException();run=true;synchronized(gate){gate.notifyAll();}}
    public void pause(){run=false;}
    public void release(){closed=true;run=false;synchronized(gate){gate.notifyAll();}}
    private void work(){
        try{
            film=new Film(raw);
            main.post(()->{if(closed)return;if(size!=null)size.onVideoSizeChanged(this,film.width,film.height);if(ready!=null)ready.onPrepared(this);});
            boolean first=true;long begin=System.nanoTime();int shown=0;
            while(!closed){
                synchronized(gate){while(!closed&&!run&&!first){gate.wait();begin=-1;}}
                Film.Shot s=film.next(960);
                if(s==null){if(shown<2)return;film.seek(0);begin=-1;shown=0;continue;}
                if(begin<0)begin=System.nanoTime()-(long)(s.at*1e9);
                long wait=begin+(long)(s.at*1e9)-System.nanoTime();
                // A slow computer shows the film slower instead of skipping.
                if(wait>0)Thread.sleep(wait/1000000,(int)(wait%1000000));else if(wait<-200000000L)begin=System.nanoTime()-(long)(s.at*1e9);
                first=false;shown++;if(closed)return;
                main.post(()->{if(!closed){surface.texture.frame=s.picture;surface.texture.update.run();}});
            }
        }catch(InterruptedException e){}
        catch(IOException|RuntimeException|OutOfMemoryError e){main.post(()->{if(!closed&&error!=null)error.onError(this,1,0);});}
    }
}
