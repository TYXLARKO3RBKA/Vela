package io.vela.client;

import android.graphics.*;
import android.media.MediaPlayer;
import android.view.*;
import java.io.*;

/** Silent, cropped local video. A detached banner holds no media resources. */
final class LiveClip extends TextureView implements TextureView.SurfaceTextureListener {
    final Welcome owner;
    MediaPlayer player;
    boolean ready;
    LiveClip(Welcome parent){
        super(parent.getContext());owner=parent;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setSurfaceTextureListener(this);
    }
    void crop(){
        if(player==null||getWidth()==0||getHeight()==0)return;
        int w=player.getVideoWidth(),h=player.getVideoHeight();
        if(w<=0||h<=0)return;
        float z=Math.max(getWidth()/(float)w,getHeight()/(float)h);
        Matrix m=new Matrix();
        m.setScale(z*w/getWidth(),z*h/getHeight(),getWidth()/2f,getHeight()/2f);setTransform(m);
    }
    public void onSurfaceTextureAvailable(SurfaceTexture texture,int width,int height){
        release();
        MediaPlayer p=player=new MediaPlayer();
        Surface surface=new Surface(texture);
        try(FileInputStream in=new FileInputStream(Design.clipFile(getContext()))){
            p.setDataSource(in.getFD());p.setSurface(surface);p.setVolume(0,0);p.setLooping(true);
            p.setOnErrorListener((mp,what,extra)->{fail(mp);return true;});
            p.setOnPreparedListener(mp->{
                if(mp!=player)return;
                try{crop();mp.start();}catch(RuntimeException ex){fail(mp);}
            });
            p.setOnVideoSizeChangedListener((mp,w,h)->{if(mp==player)crop();});
            p.prepareAsync();
        }catch(Exception e){fail(p);}finally{surface.release();}
    }
    void fail(MediaPlayer p){
        if(p!=player)return;
        release();
        App app=(App)getContext().getApplicationContext();
        app.prefs.edit().putInt("scene",0).apply();
        app.message("Не удалось воспроизвести видео");
    }
    void release(){
        MediaPlayer old=player;player=null;
        if(old!=null)old.release();
        ready=false;owner.invalidate();
    }
    public void onSurfaceTextureUpdated(SurfaceTexture t){
        if(player!=null&&!ready){ready=true;owner.invalidate();}
    }
    public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){crop();}
    public boolean onSurfaceTextureDestroyed(SurfaceTexture t){release();return true;}
}
