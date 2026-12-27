package io.vela.client;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.view.*;
import java.util.function.IntConsumer;

/** Every protection is a ring around the shield. An enabled one closes and turns, a disabled one stays open. */
final class ShieldMap extends View {
    private static final int FRAME=33;
    private final Art a;
    private final String[] names;
    private final boolean[] on;
    private final float[] now;
    private final boolean small;
    private final int good;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final Path path=new Path();
    private static final Typeface HEAVY=Typeface.create(Typeface.DEFAULT,900,false);
    private int picked=-1;
    private float shown;
    private double clock;
    private long last,pickedAt;
    private boolean visible;
    /** Light mode and battery saver show the rings without motion. */
    private final boolean still;
    private final Runnable tick=this::invalidate;
    private IntConsumer choose;
    String yes="Включено",no="Выключено",of="из";
    /** Rings that were already closed the last time do not close again. */
    ShieldMap(Art art,String[] labels,boolean[] done,boolean[] before,boolean compact){
        super(art.ctx);a=art;names=labels;on=done;small=compact;now=new float[done.length];
        android.os.PowerManager power=art.ctx.getSystemService(android.os.PowerManager.class);
        still=!ValueAnimator.areAnimatorsEnabled()||((App)art.ctx.getApplicationContext()).lite()||power!=null&&power.isPowerSaveMode();
        for(int i=0;i<now.length;i++)now[i]=still?on[i]?1:0:before!=null&&before.length==now.length&&before[i]?1:0;
        good=a.peony?(a.dark?0xffffc3db:0xffa52560):Art.mix(a.primary,a.good,.45f);
        int n=0;for(boolean x:done)if(x)n++;
        shown=0;for(float x:now)shown+=x;
        setContentDescription(n+" / "+done.length);
        setImportantForAccessibility(compact?IMPORTANT_FOR_ACCESSIBILITY_NO:IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    void onChoose(IntConsumer job){choose=job;setClickable(true);}
    private boolean moving(){return visible&&!still;}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();visible=true;last=0;invalidate();}
    @Override public void onVisibilityAggregated(boolean v){super.onVisibilityAggregated(v);visible=v;last=0;if(v)invalidate();}
    @Override protected void onDetachedFromWindow(){visible=false;removeCallbacks(tick);super.onDetachedFromWindow();}
    private float unit(){return Math.min(getWidth(),small?getHeight():getHeight()-a.dp(46))/2f;}
    private float radius(int i){float r=unit();return r*(.40f+.565f*i/(on.length-1));}
    private float middle(){return small?getHeight()/2f:(getHeight()-a.dp(46))/2f;}
    @Override public boolean onTouchEvent(MotionEvent e){
        if(small||choose==null)return super.onTouchEvent(e);
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN)return true;
        if(e.getActionMasked()==MotionEvent.ACTION_UP){
            double r=Math.hypot(e.getX()-getWidth()/2f,e.getY()-middle());int near=-1;double best=a.dp(14);
            for(int i=0;i<on.length;i++){double q=Math.abs(r-radius(i));if(q<best){best=q;near=i;}}
            if(e.getY()>getHeight()-a.dp(48)&&picked>=0){choose.accept(picked);return true;}
            if(near>=0){picked=near;pickedAt=android.os.SystemClock.uptimeMillis()+5000;performClick();invalidate();}
            return true;
        }
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    /** Advances the animation. Rings close one after another. */
    void step(float passed){
        clock+=passed;boolean ready=true;
        for(int i=0;i<now.length;i++){
            float aim=on[i]?1:0;
            if(now[i]!=aim){
                if(aim>now[i]?ready:true)now[i]=aim>now[i]?Math.min(1,now[i]+passed*3.4f):Math.max(0,now[i]-passed*3f);
                if(aim>now[i]&&now[i]<.35f)ready=false;
            }
        }
        float sum=0;for(float x:now)sum+=x;shown+=(sum-shown)*Math.min(1,passed*9);if(Math.abs(sum-shown)<.02f)shown=sum;
    }
    private static float ease(float t){return t*t*(3-2*t);}
    @Override protected void onDraw(Canvas c){
        long time=android.os.SystemClock.uptimeMillis();
        if(moving()){step(last==0?0:Math.min(100,time-last)/1000f);last=time;}
        else{for(int i=0;i<now.length;i++)now[i]=on[i]?1:0;shown=0;for(float x:now)shown+=x;}
        if(!small&&time>pickedAt){int next=(int)(clock/2.4)%on.length;if(moving()||picked<0)picked=next;}
        float cx=getWidth()/2f,cy=middle(),full=shown/on.length,line=small?Math.max(1.5f,unit()*.045f):a.dp(4.2f);
        pen.setStrokeCap(Paint.Cap.ROUND);
        for(int i=0;i<on.length;i++){
            float r=radius(i),k=ease(now[i]);boolean hot=i==picked&&!small;
            double turn=clock*(i%2==0?.34:-.27)*(1.3-.09*i)+i*1.1;int petals=8+i;
            float bump=(small?.6f:1.7f)*a.dp(1)*k+(hot?a.dp(.8f):0);
            // The open part of a ring.
            pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(line*.55f);pen.setColor(hot?a.ink:a.muted);pen.setAlpha((int)((hot?210:95)*(1-k)));
            if(k<1){int n=18+i*4;for(int j=0;j<n;j++){double z=turn*.25+j*2*Math.PI/n;path.reset();
                path.moveTo(cx+r*(float)Math.cos(z),cy+r*(float)Math.sin(z));path.lineTo(cx+r*(float)Math.cos(z+2.2/n),cy+r*(float)Math.sin(z+2.2/n));c.drawPath(path,pen);}}
            pen.setAlpha(255);if(k<=0)continue;
            path.reset();int steps=Math.max(3,(int)(110*k));
            for(int j=0;j<=steps;j++){
                double z=turn+j*2*Math.PI*k/steps;float q=r+bump*(float)Math.sin(z*petals-turn*petals+clock*1.6);
                float x=cx+q*(float)Math.cos(z),y=cy+q*(float)Math.sin(z);if(j==0)path.moveTo(x,y);else path.lineTo(x,y);
            }
            if(k>=1)path.close();
            int color=Art.mix(a.primary,good,i/(float)(on.length-1));
            if(hot){pen.setStrokeWidth(line*2.5f);pen.setColor(color);pen.setAlpha(60);c.drawPath(path,pen);pen.setAlpha(255);}
            pen.setStrokeWidth(line*(hot?1.25f:1));pen.setColor(color);c.drawPath(path,pen);
            // A guard runs along every closed ring.
            double g=-turn*1.7+clock*(.9-.05*i)+i;pen.setStyle(Paint.Style.FILL);pen.setColor(a.card);c.drawCircle(cx+r*(float)Math.cos(g),cy+r*(float)Math.sin(g),line*1.35f,pen);
            pen.setColor(color);c.drawCircle(cx+r*(float)Math.cos(g),cy+r*(float)Math.sin(g),line*.95f,pen);
        }
        float core=unit()*.31f*(1+.035f*(float)Math.sin(clock*2)*full);path.reset();
        for(int i=0;i<=120;i++){double z=i*Math.PI/60+clock*.25;float q=core*(1+.05f*(float)Math.cos((z-clock*.25)*9));float x=cx+q*(float)Math.cos(z),y=cy+q*(float)Math.sin(z);if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}
        path.close();pen.setStyle(Paint.Style.FILL);int face=Art.mix(a.tint,a.primary,full);pen.setColor(face);c.drawPath(path,pen);
        int ink=Art.foreground(face);pen.setColor(ink);pen.setTypeface(HEAVY);pen.setTextAlign(Paint.Align.CENTER);
        pen.setTextSize(core*(small?1.15f:.95f));c.drawText(String.valueOf(Math.round(shown)),cx,cy+core*(small?.40f:.22f),pen);
        if(small){if(moving()){removeCallbacks(tick);postDelayed(tick,FRAME*2);}return;}
        pen.setTypeface(Ui.MEDIUM);pen.setTextSize(core*.32f);c.drawText(of+" "+on.length,cx,cy+core*.60f,pen);
        if(picked>=0){
            float y=getHeight()-a.dp(25);pen.setTypeface(Ui.MEDIUM);pen.setTextSize(a.dp(16));pen.setColor(a.ink);
            float wide=pen.measureText(names[picked]);if(wide>getWidth()-a.dp(16))pen.setTextSize(a.dp(16)*(getWidth()-a.dp(16))/wide);
            c.drawText(names[picked],cx,y,pen);pen.setTextSize(a.dp(13.5f));pen.setColor(on[picked]?a.good:a.muted);
            c.drawText((on[picked]?yes:no),cx,y+a.dp(18),pen);
        }
        if(moving()){removeCallbacks(tick);postDelayed(tick,FRAME);}
    }
}
