package io.vela.client;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.view.*;
import android.view.animation.*;
import java.util.*;

/** One-shot animations above the interface and the ways pages appear. The layer never takes touches. */
final class Effects extends View {
    static final String CONNECT="fxConnect",PAGES="fxPages",TOUCH="fxTouch";
    static final int WAVE=1,CONFETTI=2,SAIL=3,PIXELS=4,FIREWORKS=5,RANDOM=6;
    static final String[] CONNECTS={"Без эффекта","Волна","Салют","Парус","Пиксели","Фейерверк","Случайный"};
    static final String[] PAGE={"Сдвиг","Растворение","Пружина","Переворот","Круг","Без анимации"};
    static final String[] TOUCHES={"Без эффекта","Круги","Искры","Пузыри"};
    private static final int RING=101,SPARKS=102,BUBBLES=103;
    private static final class Shot{int kind,ms,seed;float x,y;long start;}
    private final List<Shot> shots=new ArrayList<>();
    private final Art a;
    private final int[] tone,party;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path cookie=new Path(),clover=new Path(),path=new Path(),sail=new Path(),jib=new Path(),hull=new Path();
    private int seeds=1;
    Effects(Art art){
        super(art.ctx);a=art;
        int spark=a.peony?(a.dark?0xffffc3db:0xffa52560):Art.mix(a.primary,a.good,.5f);
        tone=new int[]{a.primary,spark,a.good,a.soft,Art.mix(spark,a.dark?Color.WHITE:a.primary,.35f)};
        party=party(a);
        for(int i=0;i<120;i++){
            double z=i*Math.PI/60,r=1+.075*Math.cos(z*12);float x=(float)(r*Math.cos(z)),y=(float)(r*Math.sin(z));
            if(i==0)cookie.moveTo(x,y);else cookie.lineTo(x,y);
        }
        cookie.close();
        for(int k=0;k<4;k++)clover.addCircle(.44f*(float)Math.cos(Math.PI*k/2),.44f*(float)Math.sin(Math.PI*k/2),.56f,Path.Direction.CW);
        sail.moveTo(-1,-13);sail.quadTo(-9,-7,-11,3);sail.lineTo(-1,3);sail.close();
        jib.moveTo(2,-9);jib.lineTo(2,3);jib.lineTo(9,3);jib.close();
        hull.moveTo(-13,5);hull.lineTo(12,5);hull.quadTo(9,10,4,10);hull.lineTo(-7,10);hull.quadTo(-11,9,-13,5);hull.close();
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);setClickable(false);setFocusable(false);
    }
    /** Festive colours around the colour of the theme. A grey theme stays grey. */
    private static int[] party(Art a){
        float[] v=new float[3];Tint.hsv(a.primary,v);boolean grey=v[1]<.12f;
        int[] turn={0,52,-62,150,100},out=new int[turn.length+1];
        for(int i=0;i<turn.length;i++)out[i]=grey?Art.mix(a.primary,a.dark?Color.BLACK:Color.WHITE,i*.13f):Tint.hsv(v[0]+turn[i],a.dark?.52f:.66f,a.dark?1:.93f);
        out[turn.length]=a.primary;return out;
    }
    static int choice(android.content.SharedPreferences p,String key){
        String[] names=key.equals(CONNECT)?CONNECTS:key.equals(PAGES)?PAGE:TOUCHES;
        int n=p.getInt(key,key.equals(CONNECT)?WAVE:0);return n>=0&&n<names.length?n:0;
    }
    private void add(int kind,float x,float y,int ms){
        if(!ValueAnimator.areAnimatorsEnabled()||kind==0)return;
        if(shots.size()>7)shots.remove(0);
        Shot s=new Shot();s.kind=kind;s.x=x;s.y=y;s.ms=(int)a.ms(ms);s.seed=seeds++;s.start=android.os.SystemClock.uptimeMillis();
        shots.add(s);postInvalidateOnAnimation();
    }
    /** From the centre of the power button, in the coordinates of this layer. */
    void connected(int kind,float x,float y){
        if(kind==RANDOM)kind=1+(int)(Scenes.hash(seeds,(int)(android.os.SystemClock.uptimeMillis()&0xffff))*(RANDOM-1));
        add(kind,x,y,kind==SAIL?2300:kind==FIREWORKS?2100:kind==CONFETTI?1900:1150);
    }
    void touched(int kind,float x,float y){if(kind>0)add(100+kind,x,y,kind==1?430:kind==2?380:900);}
    void clear(){if(!shots.isEmpty()){shots.clear();invalidate();}}
    private static float out(double t){t=t<0?0:t>1?1:t;return (float)(1-Math.pow(1-t,4));}
    private static double rnd(int i,int seed){return Scenes.hash(i+3,seed*31+7);}
    private void fill(int color,double alpha){pen.setStyle(Paint.Style.FILL);pen.setColor(color);pen.setAlpha((int)Math.round(255*Math.max(0,Math.min(1,alpha))));}
    private void shape(Canvas c,Path p,float x,float y,float r,float angle){c.save();c.translate(x,y);c.rotate(angle);c.scale(r,r);c.drawPath(p,pen);c.restore();}
    @Override protected void onDraw(Canvas c){
        long now=android.os.SystemClock.uptimeMillis();
        for(Iterator<Shot> i=shots.iterator();i.hasNext();){
            Shot s=i.next();double t=(now-s.start)/(double)s.ms;
            if(t>=1){i.remove();continue;}
            paint(c,s.kind,Math.max(0,t),s.x,s.y,s.seed);
        }
        if(!shots.isEmpty())postInvalidateOnAnimation();
    }
    @Override protected void onDetachedFromWindow(){shots.clear();super.onDetachedFromWindow();}
    /** Everything follows from the progress, so any moment can be drawn separately. */
    void paint(Canvas c,int kind,double t,float x,float y,int seed){
        float w=getWidth(),h=getHeight(),d=a.dp(100)/100f;
        switch(kind){
            case WAVE:
                float far=(float)Math.hypot(Math.max(x,w-x),Math.max(y,h-y));
                fill(tone[0],.20*(1-t)*(1-t));shape(c,cookie,x,y,60*d+far*1.05f*out(t),(float)t*70);
                pen.setStyle(Paint.Style.STROKE);
                for(int i=0;i<3;i++){
                    double q=(t-i*.11)/(1-.22);if(q<=0||q>=1)continue;
                    float r=70*d+(far*.95f-70*d)*out(q);
                    // The path is scaled, so the stroke is divided by the scale.
                    pen.setColor(tone[i]);pen.setAlpha((int)(230*(1-q)*(1-q)));pen.setStrokeWidth((float)(13*(1-q)+2)*d/r);
                    shape(c,cookie,x,y,r,(float)(t*(i%2==0?90:-90)));
                }
                break;
            case CONFETTI:
                double sec=t*1.9;
                for(int i=0;i<96;i++){
                    double angle=-Math.PI/2+(rnd(i,seed)-.5)*2.7,v=(330+520*rnd(i,seed+1))*d,drag=(1-Math.exp(-1.9*sec))/1.9;
                    float px=(float)(x+Math.cos(angle)*v*drag+Math.sin(sec*5+i)*7*d),py=(float)(y+Math.sin(angle)*v*drag*1.25+370*d*sec*sec*.52);
                    float r=(float)(4.5+5.5*rnd(i,seed+2))*d*out(sec*6);
                    fill(party[i%party.length],t<.7?1:(1-t)/.3);
                    c.save();c.translate(px,py);c.rotate((float)(sec*(160+320*rnd(i,seed+3))*(i%2==0?1:-1)));
                    if(i%3==0)shape(c,clover,0,0,r,0);
                    else if(i%3==1){c.scale(1,(float)Math.abs(Math.cos(sec*7+i)));c.drawRoundRect(-r,-r*.55f,r,r*.55f,r*.3f,r*.3f,pen);}
                    else c.drawCircle(0,0,r*.75f,pen);
                    c.restore();
                }
                break;
            case SAIL:
                double k=t<.5?4*t*t*t:1-Math.pow(-2*t+2,3)/2;float z=6.2f*d,bx=(float)(-90*d+(w+180*d)*k),level=h*.66f;
                double show=Math.min(1,Math.min(t/.14,(1-t)/.18));
                for(int layer=0;layer<3;layer++){
                    if(layer==1){
                        float by=level+(float)Math.sin(bx/(70*d)+t*9)*7*d;
                        c.save();c.translate(bx,by-6.5f*z);c.rotate((float)Math.sin(t*15)*4+7);c.scale(z,z);
                        fill(tone[1],show);c.drawPath(sail,pen);fill(tone[4],show);c.drawPath(jib,pen);fill(tone[0],show);c.drawPath(hull,pen);c.restore();
                    }
                    path.reset();float base=level+layer*24*d+(float)(1-show)*90*d;path.moveTo(-d,h);
                    for(float px=-d;px<=w+10*d;px+=10*d)path.lineTo(px,base+(float)(Math.sin(px/((58+16*layer)*d)+t*(layer%2==0?9:-8)+layer)*8*d));
                    path.lineTo(w+10*d,h);path.close();fill(tone[layer==1?3:0],(.15+.08*layer)*show);c.drawPath(path,pen);
                }
                break;
            case PIXELS:
                float cell=Math.max(20*d,w/20);int cols=(int)Math.ceil(w/cell),rows=(int)Math.ceil(h/cell);double reach=Math.hypot(w,h)*.78;
                for(int row=0;row<rows;row++)for(int col=0;col<cols;col++){
                    float cx=(col+.5f)*cell,cy=(row+.5f)*cell;double far2=Math.hypot(cx-x,cy-y)/reach,q=(t*1.55-far2-.16*rnd(row*41+col,seed))/.42;
                    if(q<=0||q>=1)continue;
                    float r=(float)(cell*.5*Math.sin(q*Math.PI));fill(party[(int)(rnd(row*41+col,seed+1)*party.length)%party.length],.86*(1-q*.6));
                    c.drawRect(cx-r,cy-r,cx+r,cy+r,pen);
                }
                break;
            case FIREWORKS:
                pen.setStrokeCap(Paint.Cap.ROUND);
                for(int b=0;b<5;b++){
                    double q=(t-b*.13)/.48;if(q<=0||q>=1)continue;
                    float ox=b==0?x:(float)(w*(.16+.68*rnd(b,seed))),oy=b==0?y:(float)(h*(.12+.46*rnd(b,seed+1)));
                    for(int i=0;i<26;i++){
                        double angle=i*Math.PI/13+b,len=(95+70*rnd(i+b*30,seed+2))*d,at=out(q),before=out(q-.10);
                        float drop=(float)(46*d*q*q);
                        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth((float)(4.2*(1-q)+.8)*d);pen.setColor(party[(b+i%2)%party.length]);pen.setAlpha((int)(255*Math.min(1,(1-q)*1.7)));
                        c.drawLine(ox+(float)(Math.cos(angle)*len*before),oy+(float)(Math.sin(angle)*len*before)+drop,ox+(float)(Math.cos(angle)*len*at),oy+(float)(Math.sin(angle)*len*at)+drop,pen);
                    }
                }
                break;
            case RING:
                pen.setStyle(Paint.Style.STROKE);float r=8*d+38*d*out(t);pen.setColor(tone[0]);pen.setAlpha((int)(210*(1-t)));pen.setStrokeWidth((float)(5*(1-t)+1)*d/r);shape(c,cookie,x,y,r,(float)t*80);break;
            case SPARKS:
                pen.setStyle(Paint.Style.STROKE);pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeWidth((float)(4*(1-t)+1)*d);
                for(int i=0;i<9;i++){
                    double angle=i*Math.PI*2/9+rnd(i,seed)*.5,to=(18+30*rnd(i,seed+1))*d;pen.setColor(party[i%party.length]);pen.setAlpha((int)(255*(1-t)));
                    float in=(float)(to*out(t-.22)),end=(float)(to*out(t))+4*d;
                    c.drawLine(x+(float)Math.cos(angle)*in,y+(float)Math.sin(angle)*in,x+(float)Math.cos(angle)*end,y+(float)Math.sin(angle)*end,pen);
                }
                break;
            case BUBBLES:
                for(int i=0;i<7;i++){
                    double q=(t-i*.05)/.7;if(q<=0||q>=1)continue;
                    float px=(float)(x+(rnd(i,seed)-.5)*56*d+Math.sin(q*8+i)*5*d),py=(float)(y-(34+72*rnd(i,seed+1))*d*q),rr=(float)(3+7*rnd(i,seed+2))*d*out(q*4);
                    fill(party[i%party.length],.35*(1-q));c.drawCircle(px,py,rr,pen);
                    pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(1.6f*d);pen.setAlpha((int)(230*(1-q)));c.drawCircle(px,py,rr,pen);
                }
                break;
        }
        pen.setAlpha(255);
    }
    /** Shows a page. Direction is 1 when it lies to the right of the previous one. */
    static void enter(Art a,View v,int kind,int direction,float fromX,float fromY){
        v.animate().cancel();v.setAlpha(1f);v.setTranslationX(0);v.setTranslationY(0);v.setScaleX(1);v.setScaleY(1);v.setRotationY(0);
        if(kind==5||!ValueAnimator.areAnimatorsEnabled())return;
        ViewPropertyAnimator go=v.animate().setStartDelay(0);
        android.view.animation.Interpolator soft=new PathInterpolator(.15f,.8f,.17f,1);
        switch(kind){
            case 1:v.setAlpha(0f);v.setScaleX(.94f);v.setScaleY(.94f);go.alpha(1).scaleX(1).scaleY(1).setDuration(a.ms(330)).setInterpolator(soft).start();break;
            case 2:v.setAlpha(.2f);v.setTranslationY(a.dp(90));go.alpha(1).translationY(0).setDuration(a.ms(520)).setInterpolator(new OvershootInterpolator(1.5f)).start();break;
            case 3:
                v.setCameraDistance(9000*a.dp(100)/100f);v.setAlpha(.1f);v.setRotationY(direction*64);v.setTranslationX(direction*a.dp(60));
                go.alpha(1).rotationY(0).translationX(0).setDuration(a.ms(460)).setInterpolator(soft).start();break;
            case 4:
                if(v.isAttachedToWindow()&&v.getWidth()>0&&v.getHeight()>0){
                    android.animation.Animator ring=ViewAnimationUtils.createCircularReveal(v,Math.round(fromX),Math.round(fromY),0,(float)Math.hypot(v.getWidth(),v.getHeight()));
                    ring.setDuration(a.ms(430));ring.setInterpolator(new PathInterpolator(.3f,.1f,.25f,1));ring.start();
                }
                break;
            default:v.setAlpha(.2f);v.setTranslationX(a.dp(direction*36));go.translationX(0).alpha(1).setDuration(a.ms(300)).setInterpolator(soft).start();
        }
    }
    /** A short shake when the connection is lost. */
    static void shake(Art a,View v){
        if(!ValueAnimator.areAnimatorsEnabled())return;
        ValueAnimator s=ValueAnimator.ofFloat(0,1);s.setDuration(a.ms(460));
        s.addUpdateListener(n->{float t=(float)n.getAnimatedValue();v.setTranslationX((float)(Math.sin(t*Math.PI*7)*(1-t)*a.dp(9)));});s.start();
    }
}
