package io.vela.client;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Snow behind the whole interface. Runs only while the screen is visible and in focus. */
final class Snowfall extends View {
    static final String KEY="snow";
    static final int WINTER=0,OFF=1;
    static final String[] LABELS={"Зимой","Выключен","Лёгкий снег","Снегопад","Метель"};
    private static final int[] COUNT={0,0,70,130,200};
    private static final int FRAME=33;
    private static final float[] SEED=new float[200*5];
    static{
        java.util.Random r=new java.util.Random(24);
        for(int i=0;i<SEED.length;i++)SEED[i]=r.nextFloat();
    }
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] flake=new float[5];
    private final float density;
    private final int color;
    private int level=OFF;
    private boolean moving;
    // Time on screen only. A pause does not make the flakes jump.
    private double clock=20;
    private long last;
    private final Runnable tick=this::invalidate;
    Snowfall(Art a){
        super(a.ctx);density=a.ctx.getResources().getDisplayMetrics().density;
        // White flakes would disappear on a light background.
        color=a.dark?Art.mix(a.ink,Color.WHITE,.7f):Art.mix(a.bg,a.primary,.36f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);setVisibility(GONE);
    }
    /** The month is zero-based, as in Calendar. */
    static int level(int choice,int month){
        if(choice<0||choice>=LABELS.length)choice=WINTER;
        return choice!=WINTER?choice:month==11||month<=1?2:OFF;
    }
    void update(int next,boolean animate){
        if(next!=level){level=next;setVisibility(level==OFF?GONE:VISIBLE);invalidate();}
        boolean run=animate&&level!=OFF;
        if(run==moving)return;
        moving=run;last=0;removeCallbacks(tick);
        if(moving)invalidate();
    }
    /** Fills x, y, radius, opacity and angle. Zero angle means a round distant flake. Everything follows from the index and the time. */
    static void place(int i,int level,double time,float w,float h,float density,float[] out){
        int k=i*5;
        float near=SEED[k+2]*SEED[k+2];
        float radius=(1.2f+2.3f*near)*density,edge=14*density;
        double speed=(17+34*near)*density*(level==4?1.9:level==3?1.25:1);
        double wind=(level==4?46:level==3?9:4)*density*(.6+.4*near);
        double sway=Math.sin(SEED[k+3]*6.283+time*(.35+.5*SEED[k+4]))*(5+9*SEED[k+4])*density;
        double wide=w+2*edge,tall=h+2*edge;
        double x=(SEED[k]*wide+wind*time+sway)%wide;if(x<0)x+=wide;
        out[0]=(float)(x-edge);out[1]=(float)((SEED[k+1]*tall+speed*time)%tall-edge);
        out[2]=near>.4f?radius*1.9f:radius;out[3]=.42f+.5f*near;
        out[4]=near>.4f?(float)(1+(SEED[k+3]*6+time*(.15+.3*SEED[k+4]))%6.283):0;
    }
    @Override protected void onDraw(Canvas c){
        if(level==OFF)return;
        if(moving){
            long now=android.os.SystemClock.uptimeMillis();
            if(last!=0)clock+=Math.min(100,now-last)/1000.0;
            last=now;
        }
        paint.setColor(color);
        for(int i=0;i<COUNT[level];i++){
            place(i,level,clock,getWidth(),getHeight(),density,flake);
            paint.setAlpha(Math.round(255*flake[3]));
            float x=flake[0],y=flake[1],r=flake[2];
            if(flake[4]==0){c.drawCircle(x,y,r,paint);continue;}
            paint.setStrokeWidth(Math.max(density,r*.24f));
            for(int arm=0;arm<3;arm++){
                double angle=flake[4]+arm*Math.PI/3;
                float dx=(float)Math.cos(angle)*r,dy=(float)Math.sin(angle)*r;
                c.drawLine(x-dx,y-dy,x+dx,y+dy,paint);
            }
        }
        if(moving){removeCallbacks(tick);postDelayed(tick,FRAME);}
    }
    @Override protected void onDetachedFromWindow(){moving=false;removeCallbacks(tick);super.onDetachedFromWindow();}
}
