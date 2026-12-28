package io.vela.client;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.MediaPlayer;
import android.view.*;
import android.widget.*;
import java.io.*;

/** The user's own live wallpaper: a silent video or an animated GIF or WebP. The copy stays inside Vela. */
final class LivePaper extends FrameLayout implements TextureView.SurfaceTextureListener {
    static final String SHADE="wallLiveShade";
    static final int NONE=0,HOLD=1,RUN=2;
    static File video(Context c){return new File(c.getNoBackupFilesDir(),"backdrop.mp4");}
    static File image(Context c){return new File(c.getNoBackupFilesDir(),"backdrop.anim");}
    static boolean ready(Context c){return video(c).isFile()||image(c).isFile();}
    /** Judged by the first bytes, not by the name. */
    static boolean animation(byte[] head){
        return head.length>=12&&(head[0]=='G'&&head[1]=='I'&&head[2]=='F'&&head[3]=='8'
                ||head[0]=='R'&&head[1]=='I'&&head[2]=='F'&&head[3]=='F'&&head[8]=='W'&&head[9]=='E'&&head[10]=='B'&&head[11]=='P');
    }
    /** Null when the file is a still picture or cannot be read. Call outside the main thread. */
    static AnimatedImageDrawable decode(File file)throws IOException{
        Drawable d=ImageDecoder.decodeDrawable(ImageDecoder.createSource(file),(decoder,info,source)->{
            int w=info.getSize().getWidth(),h=info.getSize().getHeight(),n=1;
            while(Math.max(w,h)/n>1440)n*=2;
            decoder.setTargetSampleSize(n);
        });
        return d instanceof AnimatedImageDrawable?(AnimatedImageDrawable)d:null;
    }
    private final App app;
    private final int back;
    private int state=NONE,shade=45,ticket;
    private TextureView screen;private MediaPlayer player;private boolean prepared;
    private AnimatedImageDrawable loop;
    private Runnable failed;
    LivePaper(Context c,int bg,Runnable onFail){
        super(c);app=(App)c.getApplicationContext();back=bg&0xffffff;failed=onFail;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);setVisibility(GONE);
    }
    static int shade(android.content.SharedPreferences p){return Math.max(0,Math.min(90,p.getInt(SHADE,45)));}
    void shade(int percent){shade=percent;invalidate();if(glass!=null)glass.later(0);}
    /** Glass cards show a blurred copy of the picture. It is made a few times a second. */
    Glass glass;
    private static final int COPY=420;
    private final Runnable again=new Runnable(){public void run(){if(glass!=null&&loop!=null&&state==RUN){glass.later(0);postDelayed(this,COPY);}}};
    boolean copy(Canvas c,int w,int h){
        if(state==NONE||getChildCount()==0)return false;
        if(screen!=null){
            Bitmap small=prepared&&screen.isAvailable()?screen.getBitmap(72,Math.max(1,72*h/w)):null;
            if(small==null)return false;
            c.drawBitmap(small,null,new RectF(0,0,w,h),new Paint(Paint.FILTER_BITMAP_FLAG));
        }else getChildAt(0).draw(c);
        c.drawColor(back|Math.round(shade*2.55f)<<24);return true;
    }
    void update(int next){
        if(next==state)return;
        int old=state;state=next;
        if(next==NONE){release();setVisibility(GONE);return;}
        setVisibility(VISIBLE);
        if(old==NONE){load();return;}
        play();
    }
    private void play(){
        boolean run=state==RUN;
        if(loop!=null){if(run)loop.start();else loop.stop();removeCallbacks(again);if(glass!=null)postDelayed(again,60);}
        if(player!=null&&prepared)try{if(run)player.start();else if(player.isPlaying())player.pause();}catch(IllegalStateException e){fail(player);}
    }
    private void load(){
        int mine=++ticket;Context c=getContext();
        if(video(c).isFile()){
            screen=new TextureView(c);screen.setSurfaceTextureListener(this);addView(screen,-1,-1);return;
        }
        File file=image(c);
        app.io.execute(()->{
            AnimatedImageDrawable d=null;
            try{d=decode(file);}catch(IOException|RuntimeException ignored){}
            AnimatedImageDrawable got=d;
            app.ui.post(()->{
                if(mine!=ticket||state==NONE)return;
                if(got==null){broken();return;}
                loop=got;loop.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
                ImageView v=new ImageView(getContext());v.setScaleType(ImageView.ScaleType.CENTER_CROP);v.setImageDrawable(loop);
                addView(v,-1,-1);play();
            });
        });
    }
    private void broken(){state=NONE;release();setVisibility(GONE);if(failed!=null)failed.run();}
    private void crop(){
        if(player==null||screen==null||screen.getWidth()==0||screen.getHeight()==0)return;
        int w=player.getVideoWidth(),h=player.getVideoHeight();if(w<=0||h<=0)return;
        float sw=screen.getWidth(),sh=screen.getHeight(),z=Math.max(sw/w,sh/h);
        Matrix m=new Matrix();m.setScale(z*w/sw,z*h/sh,sw/2,sh/2);screen.setTransform(m);
    }
    public void onSurfaceTextureAvailable(SurfaceTexture texture,int width,int height){
        stop();
        MediaPlayer p=player=new MediaPlayer();Surface surface=new Surface(texture);
        try(FileInputStream in=new FileInputStream(video(getContext()))){
            p.setDataSource(in.getFD());p.setSurface(surface);p.setVolume(0,0);p.setLooping(true);
            p.setOnErrorListener((mp,what,extra)->{fail(mp);return true;});
            p.setOnPreparedListener(mp->{
                if(mp!=player)return;
                prepared=true;crop();
                // One frame is shown even while the wallpaper is held.
                try{mp.start();if(state!=RUN)mp.pause();}catch(IllegalStateException e){fail(mp);}
            });
            p.setOnVideoSizeChangedListener((mp,w,h)->{if(mp==player)crop();});
            p.prepareAsync();
        }catch(Exception e){fail(p);}finally{surface.release();}
    }
    private void fail(MediaPlayer p){if(p==player)broken();}
    private void stop(){MediaPlayer old=player;player=null;prepared=false;if(old!=null)old.release();}
    private void release(){
        removeCallbacks(again);ticket++;stop();if(loop!=null)loop.stop();loop=null;screen=null;removeAllViews();
    }
    public void onSurfaceTextureUpdated(SurfaceTexture t){if(glass!=null)glass.later(COPY);}
    public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){crop();}
    public boolean onSurfaceTextureDestroyed(SurfaceTexture t){stop();return true;}
    @Override protected void dispatchDraw(Canvas c){
        super.dispatchDraw(c);
        // The same veil as over a photo, so that text stays readable.
        if(getChildCount()>0)c.drawColor(back|Math.round(shade*2.55f)<<24);
    }
    @Override protected void onDetachedFromWindow(){state=NONE;release();super.onDetachedFromWindow();}
}
