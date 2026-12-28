package io.vela.client;

import android.content.SharedPreferences;
import android.graphics.*;
import android.view.View;

/** Wallpaper behind the whole interface: slow drops that merge and split, a scene or a photo.
 * It moves only while the screen is visible and in focus. */
final class Backdrop extends View {
    static final String MODE="wall",SPEED="wallSpeed",SHADE="wallShade";
    static final int OFF=0,PIXELS=1,SMOOTH=2,PHOTO=3,MOVIE=4,FIRST=5,DAILY=FIRST+Scenes.NAMES.length;
    static final String[] LABELS=new String[DAILY+1];
    static{
        System.arraycopy(new String[]{"Без обоев","Пиксельные капли","Гладкие капли","Своё фото","Своё видео или GIF"},0,LABELS,0,FIRST);
        System.arraycopy(Scenes.NAMES,0,LABELS,FIRST,Scenes.NAMES.length);LABELS[DAILY]="Каждый день новые";
    }
    static boolean lively(int mode){return mode==PIXELS||mode==SMOOTH||mode>=FIRST;}
    /** The daily choice turns into a real scene. Everything else stays as it is. */
    static int resolve(int mode,long day){return mode==DAILY?FIRST+(int)Math.floorMod(day,(long)Scenes.NAMES.length):mode;}
    private static long today(){return java.time.LocalDate.now().toEpochDay();}
    static final int DROPS=8;
    // Radius, horizontal and vertical angular speed, phases. No common period, so the picture does not repeat.
    private static final float[][] ORBIT={
        {.215f,.071f,.053f,1.10f,5.55f},{.170f,.059f,.083f,2.25f,4.35f},{.145f,.097f,.061f,5.20f,1.00f},{.105f,.083f,.109f,3.60f,.30f},
        {.160f,.047f,.067f,.10f,2.50f},{.090f,.113f,.079f,4.30f,3.30f},{.125f,.067f,.091f,5.90f,.65f},{.078f,.103f,.127f,1.90f,2.05f}};
    private static final int FRAME=42,CELLS=45000,COPY=170;
    private final Paint paint=new Paint(Paint.DITHER_FLAG);
    private final RectF place=new RectF();
    private final float density;
    private int bg,lively,quiet,mode=OFF,shade,columns,rows;
    private float cell,speed=1,depth;
    private boolean calm;
    private int[] base;
    private Bitmap photo,grid;
    private int[] pixels;
    private float[] field;
    private final float[] drops=new float[DROPS*3];
    private final int[] bright=new int[Scenes.HUES],pale=new int[Scenes.HUES];
    private Scenes scene;private int sceneMode=-1;
    private final App app;
    private long counted=-1,countedAt;private float traffic;
    private boolean moving;
    private double clock=8;
    private long last;
    private final Runnable tick=this::invalidate;
    /** Glass cards show a blurred copy of this wallpaper. */
    Glass glass;
    private void fresh(){if(glass!=null)glass.later(0);}
    Backdrop(Art a,SharedPreferences p){
        super(a.ctx);app=(App)a.ctx.getApplicationContext();density=a.ctx.getResources().getDisplayMetrics().density;
        colors(a.bg,a.ink,a.muted,a.primary,accent(a,p));speed(speed(p));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);setVisibility(GONE);
    }
    private static final double[] LIVELY={4.5,3},QUIET={7,4,3};
    /** The home screen gets lively drops. Lists have text right on the wallpaper, so there the drops are pale. */
    void colors(int back,int ink,int muted,int primary,int accent){
        lively=Tint.drop(back,accent,new int[]{ink,muted},LIVELY);
        quiet=Tint.drop(back,accent,new int[]{ink,muted,primary},QUIET);
        if(Tint.contrast(quiet,back)>Tint.contrast(lively,back))quiet=lively;
        // The scenes use several hues. Each one obeys the same contrast limits.
        float[] v=new float[3];Tint.hsv(accent,v);
        base=new int[]{back,ink,muted,primary,accent};
        for(int i=0;i<Scenes.HUES;i++){
            float own=Scenes.hue(mode-FIRST,i,v[0]);
            int c=own<0&&i==0?accent:Tint.hsv(own>=0?own:v[0]+(i==1?48:i==2?-62:150),Math.max(own>=0?.5f:.42f,v[1]),own>=0?Math.max(v[2],.58f):v[2]);
            bright[i]=i==0&&own<0?lively:Tint.drop(back,c,new int[]{ink,muted},LIVELY);
            pale[i]=i==0&&own<0?quiet:Tint.drop(back,c,new int[]{ink,muted,primary},QUIET);
            if(Tint.contrast(pale[i],back)>Tint.contrast(bright[i],back))pale[i]=bright[i];
        }
        bg=back;invalidate();fresh();
    }
    static int accent(Art a,SharedPreferences p){
        return p.getInt("palette",4)==5?p.getInt("tri2",a.primary):Tint.vivid(a.seed,a.dark);
    }
    void quiet(boolean on){
        if(on==calm)return;
        calm=on;if(!moving)depth=on?1:0;
        invalidate();
    }
    static int mode(SharedPreferences p){return Tuning.index(p,MODE,LABELS.length);}
    static boolean on(App app){return !app.lite()&&mode(app.prefs)!=OFF;}
    /** Without wallpaper the speed graph has no background of its own. On wallpaper it needs a card. */
    static int graph(App app){return Rate.percent(app.prefs.getInt(Rate.BACKGROUND,on(app)?0:100));}
    static int speed(SharedPreferences p){return Math.max(20,Math.min(300,p.getInt(SPEED,100)));}
    void speed(int percent){speed=percent/100f;}
    boolean traffic(){return moving&&mode==FIRST+Scenes.TRAFFIC;}
    void show(int choice,boolean animate){
        int next=resolve(choice,today());
        if(next!=mode){
            mode=next;if(mode>=FIRST)colors(base[0],base[1],base[2],base[3],base[4]);setVisibility(mode==OFF||mode==MOVIE?GONE:VISIBLE);
            if(scene!=null&&sceneMode!=mode){scene.drop();scene=null;sceneMode=-1;}
            if(mode!=PIXELS&&mode!=SMOOTH){grid=null;pixels=null;field=null;columns=0;}
            invalidate();fresh();
        }
        boolean run=animate&&lively(mode);
        if(run==moving)return;
        moving=run;last=0;removeCallbacks(tick);
        if(moving)invalidate();
    }
    void photo(Bitmap next,int percent){photo=next;shade=percent;if(mode==PHOTO){invalidate();fresh();}}
    void shade(int percent){shade=percent;if(mode==PHOTO){invalidate();fresh();}}
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){super.onSizeChanged(w,h,ow,oh);fresh();}
    /** The picture of this moment on another canvas. False when there is no wallpaper. */
    boolean copy(Canvas c,int w,int h){
        if(mode==OFF||mode==MOVIE||mode==PHOTO&&photo==null)return false;
        if(mode==PHOTO){still(c,w,h);return true;}
        if(mode>=FIRST){if(scene==null)return false;scene.draw(c,0);return true;}
        if(grid==null)return false;
        place.set(0,0,columns*cell,rows*cell);paint.setFilterBitmap(true);c.drawBitmap(grid,null,place,paint);return true;
    }
    private void still(Canvas c,int w,int h){
        float z=Math.max((float)w/photo.getWidth(),(float)h/photo.getHeight());
        float x=(w-photo.getWidth()*z)/2,y=(h-photo.getHeight()*z)/2;
        place.set(x,y,w-x,h-y);paint.setFilterBitmap(true);c.drawBitmap(photo,null,place,paint);
        c.drawColor(bg&0xffffff|Math.round(shade*2.55f)<<24);
    }
    boolean empty(){return photo==null;}
    /** Fills x, y and squared radius of every drop. Everything follows from the time. */
    static void place(double t,float w,float h,float[] out){
        double unit=Math.sqrt((double)w*h);
        for(int i=0;i<DROPS;i++){
            float[] o=ORBIT[i];
            double r=unit*o[0]*(1+.10*Math.sin(t*.23+i*1.7));
            out[i*3]=(float)(w*(.5+.56*Math.sin(t*o[1]+o[3])));
            out[i*3+1]=(float)(h*(.5+.56*Math.sin(t*o[2]+o[4])));
            out[i*3+2]=(float)(r*r);
        }
    }
    /** One cell is one pixel of the result. The field of a drop falls quickly, so near drops merge and far ones do not. */
    static void paint(int[] out,float[] field,int columns,int rows,float cell,float[] drops,int bg,int fg,boolean smooth){
        for(int y=0,at=0;y<rows;y++){
            float cy=(y+.5f)*cell;
            for(int x=0;x<columns;x++,at++){
                float cx=(x+.5f)*cell,sum=0;
                for(int i=0;i<drops.length;i+=3){
                    float dx=cx-drops[i],dy=cy-drops[i+1],q=drops[i+2]/(dx*dx+dy*dy+1);
                    sum+=q*q;
                }
                field[at]=sum;
            }
        }
        for(int y=0,at=0;y<rows;y++)for(int x=0;x<columns;x++,at++){
            float v=field[at];
            if(!smooth){out[at]=v>=1?fg:bg;continue;}
            if(v>3||v<.3f){out[at]=v>1?fg:bg;continue;}
            // Edge width of one cell, measured across the slope.
            float gx=field[x+1<columns?at+1:at-1]-v,gy=field[y+1<rows?at+columns:at-columns]-v;
            float cover=.5f+(v-1)/(float)Math.sqrt(gx*gx+gy*gy+1e-9f);
            out[at]=cover<=0?bg:cover>=1?fg:Tint.mix(bg,fg,cover);
        }
    }
    @Override protected void onDraw(Canvas c){
        int w=getWidth(),h=getHeight();
        if(mode==OFF||mode==MOVIE||w<8||h<8)return;
        if(mode==PHOTO){
            if(photo!=null)still(c,w,h);
            return;
        }
        float passed=0;
        if(moving){
            long now=android.os.SystemClock.uptimeMillis();
            passed=last==0?0:Math.min(100,now-last)/1000f;
            clock+=passed*speed;depth=calm?Math.min(1,depth+passed*2.2f):Math.max(0,depth-passed*2.2f);
            last=now;
        }
        if(glass!=null)glass.later(COPY);
        if(mode>=FIRST){scene(c,w,h,passed*speed);return;}
        float size=Math.max(3*density,(float)Math.sqrt((double)w*h/CELLS));
        int across=(int)Math.ceil(w/size),down=(int)Math.ceil(h/size);
        if(grid==null||across!=columns||down!=rows||size!=cell){
            columns=across;rows=down;cell=size;
            pixels=new int[across*down];field=new float[across*down];
            grid=Bitmap.createBitmap(across,down,Bitmap.Config.ARGB_8888);
        }
        place(clock,w,h,drops);
        paint(pixels,field,columns,rows,cell,drops,bg,Tint.mix(lively,quiet,depth),mode==SMOOTH);
        grid.setPixels(pixels,0,columns,0,0,columns,rows);
        place.set(0,0,columns*cell,rows*cell);paint.setFilterBitmap(mode==SMOOTH);
        c.drawBitmap(grid,null,place,paint);
        if(moving){removeCallbacks(tick);postDelayed(tick,FRAME);}
    }
    private void scene(Canvas c,int w,int h,float passed){
        if(scene==null){scene=Scenes.make(mode-FIRST,density);sceneMode=mode;if(!moving)scene.demo();}
        scene.bg=bg;for(int i=0;i<Scenes.HUES;i++)scene.hue[i]=Tint.mix(bright[i],pale[i],depth);
        scene.t=clock;if(mode==FIRST+Scenes.TRAFFIC)scene.traffic=measure();
        scene.size(w,h);scene.draw(c,passed);
        if(moving){removeCallbacks(tick);postDelayed(tick,scene.frame());}
    }
    /** 1 KB/s is silence, 20 MB/s is full height. */
    static float loudness(double bytesPerSecond){
        return bytesPerSecond<=1000?0:(float)Math.max(0,Math.min(1,Math.log10(bytesPerSecond/1000)/4.3));
    }
    private float measure(){
        long now=android.os.SystemClock.uptimeMillis(),sum=app.rx+app.tx;
        if(app.state!=App.ON){counted=-1;return traffic=0;}
        if(counted<0||sum<counted){counted=sum;countedAt=now;return traffic;}
        if(now-countedAt>=900){traffic=loudness((sum-counted)*1000d/(now-countedAt));counted=sum;countedAt=now;}
        return traffic;
    }
    @Override protected void onDetachedFromWindow(){if(scene!=null){scene.drop();scene=null;sceneMode=-1;}moving=false;removeCallbacks(tick);super.onDetachedFromWindow();}
}
