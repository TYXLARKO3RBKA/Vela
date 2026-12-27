package io.vela.client;

import android.content.SharedPreferences;
import android.graphics.*;
import android.view.View;

/** Wallpaper behind the whole interface: slow drops that merge and split, or a photo.
 * Drops move only while the screen is visible and in focus. */
final class Backdrop extends View {
    static final String MODE="wall",SPEED="wallSpeed",SHADE="wallShade";
    static final int OFF=0,PIXELS=1,SMOOTH=2,PHOTO=3;
    static final String[] LABELS={"Без обоев","Пиксельные капли","Гладкие капли","Своё фото"};
    static final int DROPS=8;
    // Radius, horizontal and vertical angular speed, phases. No common period, so the picture does not repeat.
    private static final float[][] ORBIT={
        {.215f,.071f,.053f,1.10f,5.55f},{.170f,.059f,.083f,2.25f,4.35f},{.145f,.097f,.061f,5.20f,1.00f},{.105f,.083f,.109f,3.60f,.30f},
        {.160f,.047f,.067f,.10f,2.50f},{.090f,.113f,.079f,4.30f,3.30f},{.125f,.067f,.091f,5.90f,.65f},{.078f,.103f,.127f,1.90f,2.05f}};
    private static final int FRAME=42,CELLS=45000;
    private final Paint paint=new Paint(Paint.DITHER_FLAG);
    private final RectF place=new RectF();
    private final float density;
    private int bg,lively,quiet,mode=OFF,shade,columns,rows;
    private float cell,speed=1,depth;
    private boolean calm;
    private Bitmap photo,grid;
    private int[] pixels;
    private float[] field;
    private final float[] drops=new float[DROPS*3];
    private boolean moving;
    private double clock=8;
    private long last;
    private final Runnable tick=this::invalidate;
    Backdrop(Art a,SharedPreferences p){
        super(a.ctx);density=a.ctx.getResources().getDisplayMetrics().density;
        colors(a.bg,a.ink,a.muted,a.primary,accent(a,p));speed(speed(p));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);setVisibility(GONE);
    }
    private static final double[] LIVELY={4.5,3},QUIET={7,4,3};
    /** The home screen gets lively drops. Lists have text right on the wallpaper, so there the drops are pale. */
    void colors(int back,int ink,int muted,int primary,int accent){
        lively=Tint.drop(back,accent,new int[]{ink,muted},LIVELY);
        quiet=Tint.drop(back,accent,new int[]{ink,muted,primary},QUIET);
        if(Tint.contrast(quiet,back)>Tint.contrast(lively,back))quiet=lively;
        bg=back;invalidate();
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
    void show(int next,boolean animate){
        if(next!=mode){
            mode=next;setVisibility(mode==OFF?GONE:VISIBLE);
            if(mode!=PIXELS&&mode!=SMOOTH){grid=null;pixels=null;field=null;columns=0;}
            invalidate();
        }
        boolean run=animate&&(mode==PIXELS||mode==SMOOTH);
        if(run==moving)return;
        moving=run;last=0;removeCallbacks(tick);
        if(moving)invalidate();
    }
    void photo(Bitmap next,int percent){photo=next;shade=percent;if(mode==PHOTO)invalidate();}
    void shade(int percent){shade=percent;if(mode==PHOTO)invalidate();}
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
        if(mode==OFF||w<8||h<8)return;
        if(mode==PHOTO){
            if(photo==null)return;
            float z=Math.max((float)w/photo.getWidth(),(float)h/photo.getHeight());
            float x=(w-photo.getWidth()*z)/2,y=(h-photo.getHeight()*z)/2;
            place.set(x,y,w-x,h-y);paint.setFilterBitmap(true);c.drawBitmap(photo,null,place,paint);
            c.drawColor(bg&0xffffff|Math.round(shade*2.55f)<<24);
            return;
        }
        if(moving){
            long now=android.os.SystemClock.uptimeMillis();
            float passed=last==0?0:Math.min(100,now-last)/1000f;
            clock+=passed*speed;depth=calm?Math.min(1,depth+passed*2.2f):Math.max(0,depth-passed*2.2f);
            last=now;
        }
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
    @Override protected void onDetachedFromWindow(){moving=false;removeCallbacks(tick);super.onDetachedFromWindow();}
}
