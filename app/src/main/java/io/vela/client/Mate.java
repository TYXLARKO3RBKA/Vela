package io.vela.client;

import android.animation.ValueAnimator;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** A small pixel sailor on the home screen. He sleeps while the VPN is off and sails while it works.
 * Everything is drawn here. He moves only while the screen is visible and in focus. */
final class Mate extends View {
    static final String SHOWN="mate",WEAR="mateWear",COAT="mateCoat";
    static final String[] WEARS={"Бескозырка","Капитан","Пират","Новогодняя шапка","Наушники","Без шапки","Цилиндр","Викинг","Корона"},COATS={"Под тему","Терракотовый"};
    /** Height of the picture. The width follows the block. */
    private static final float HIGH=72,CELL=3.1f;
    static final int SLEEP=0,WAIT=1,SAIL=2,SAD=3,REST=4;
    private static final String[] BODY={"..#######..","..#######..","..#######..","###########","###########","..#######..","..#######.."};
    private final Art a;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG),dots=new Paint();
    private final Path path=new Path();
    private final Runnable redraw=this::invalidate;
    private int wear,coat,mood=SLEEP;
    private boolean allowed;
    /** Zero when the sailor stands in a card that is already round. */
    float corner=22;
    private float time,hoist,place=.5f,way=1;
    private long last,petted=-10000;
    Mate(Art art){
        super(art.ctx);a=art;SharedPreferences p=((App)art.ctx.getApplicationContext()).prefs;
        dress(Tuning.index(p,WEAR,WEARS.length),Tuning.index(p,COAT,COATS.length));
        world(Tuning.index(p,Voyage.BOAT,Voyage.BOATS.length),Tuning.index(p,Voyage.PLACE,Voyage.PLACES.length));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    private int boat,place0;
    void world(int ship,int sight){boat=ship;place0=sight;invalidate();}
    void dress(int hat,int color){wear=hat;coat=color;invalidate();}
    static int mood(int state){
        switch(state){
            case App.STARTING:case App.VERIFY:return WAIT;
            case App.ON:return SAIL;
            case App.HOLD:case App.UNREACHABLE:return SAD;
            case App.PAUSED:return REST;
            default:return SLEEP;
        }
    }
    static String words(int mood){
        return mood==SAIL?"Морячок плывёт":mood==WAIT?"Морячок поднимает парус":mood==SAD?"Морячок ждёт связь":mood==REST?"Морячок отдыхает":"Морячок спит";
    }
    int mood(){return mood;}
    void show(int state){
        int next=mood(state);if(next==mood)return;
        mood=next;if(!lively())hoist=mast();
        invalidate();
    }
    void allowMotion(boolean on){
        if(on==allowed)return;
        allowed=on;last=0;removeCallbacks(redraw);invalidate();
    }
    private boolean lively(){return allowed&&isShown()&&hasWindowFocus()&&getWindowVisibility()==VISIBLE&&ValueAnimator.areAnimatorsEnabled();}
    void pet(){
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        petted=SystemClock.uptimeMillis();invalidate();
        // Without animations the hearts still have to go away.
        postDelayed(redraw,1700);
    }
    private boolean glad(){long past=SystemClock.uptimeMillis()-petted;return past>=0&&past<1600;}
    private float mast(){return mood==SAIL?1:mood==WAIT?.55f:0;}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);last=0;if(focus)invalidate();else removeCallbacks(redraw);}
    @Override protected void onDetachedFromWindow(){removeCallbacks(redraw);last=0;super.onDetachedFromWindow();}
    /** Moves everything by the time since the last picture. */
    private void step(float dt,float wide){
        time+=dt;float goal=mast();hoist+=(goal-hoist)*Math.min(1,dt*2.6f);
        if(mood!=SAIL)return;
        float half=Math.min(.5f,44/wide);place+=way*dt*13*hoist/wide;
        if(place>1-half){place=1-half;way=-1;}else if(place<half){place=half;way=1;}
    }
    private float wave(float x,int row){return (float)(Math.sin(x*.052+time*(row==0?1.25:1.7)+row*2)*2.1+Math.sin(x*.021-time*.8+row)*1.4);}
    private void sea(Canvas c,float wide,int row,int color){
        float top=row==0?55:59;path.rewind();path.moveTo(0,HIGH+2);
        for(float x=0;;x+=6){x=Math.min(x,wide);path.lineTo(x,top+wave(x,row));if(x>=wide)break;}
        path.lineTo(wide,HIGH+2);path.close();pen.setStyle(Paint.Style.FILL);pen.setColor(color);c.drawPath(path,pen);
    }
    private void cell(Canvas c,float x,float y,float w,float h,int color){dots.setColor(color);c.drawRect(x*CELL,y*CELL,(x+w)*CELL+.35f,(y+h)*CELL+.35f,dots);}
    @Override protected void onDraw(Canvas c){
        float k=getHeight()/HIGH;if(k<=0||getWidth()==0)return;
        // A narrow block shows a smaller sailor instead of a cut one.
        k=Math.min(k,getWidth()/104f);float wide=getWidth()/k;
        boolean go=lively();long now=SystemClock.uptimeMillis();
        if(go){step(last==0?0:Math.min(.2f,(now-last)/1000f),wide);last=now;}else hoist=mast();
        c.save();c.translate(0,getHeight()-HIGH*k);c.scale(k,k);
        path.rewind();float r=corner*a.curve;path.addRoundRect(0,0,wide,HIGH,r,r,Path.Direction.CW);c.clipPath(path);
        if(place0>0)sight(c,wide);
        sea(c,wide,0,Art.mix(a.bg,a.primary,a.dark?.34f:.24f));
        float x=wide*place,y=56+wave(x,0),lean=(float)Math.toDegrees(Math.atan((wave(x+9,0)-wave(x-9,0))/18))*.8f;
        c.save();c.translate(x,y);c.rotate(lean);c.scale(way,1);boat(c);c.restore();
        signs(c,x,y);
        sea(c,wide,1,Art.mix(a.bg,a.primary,a.dark?.50f:.40f));
        c.restore();
        removeCallbacks(redraw);
        if(go)postDelayed(redraw,mood==SAIL||mood==WAIT||glad()?50:110);
        else if(glad())postDelayed(redraw,200);
    }
    /** The bow looks to the right. Zero is the middle of the water line. */
    private void boat(Canvas c){
        int wood=boat==1?0xffe9e4da:boat==2?0xff34313d:boat==3?0xffd9a62e:0xff8b5a3c,sail=boat==2?0xff57515f:a.dark?0xfff4efe6:0xffffffff,rope=a.dark?0xffc9b8a4:0xff6b4a35;
        pen.setStyle(Paint.Style.STROKE);pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeWidth(2.4f);pen.setColor(rope);c.drawLine(13,-6,13,-51,pen);
        pen.setStyle(Paint.Style.FILL);
        // A rolled sail lies along the mast and opens in the wind.
        float open=Math.max(.12f,hoist),blow=(float)(Math.sin(time*2.3)*1.3*hoist);
        path.rewind();path.moveTo(15,-49);path.quadTo(15+30*open+blow,-34,15+24*open,-13);path.lineTo(15,-13);path.close();
        pen.setColor(sail);c.drawPath(path,pen);
        if(hoist>.3f){c.save();c.clipPath(path);pen.setColor(a.primary);pen.setAlpha(210);c.drawRect(10,-32,50,-25,pen);pen.setAlpha(255);c.restore();}
        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(1);pen.setColor(Art.mix(sail,rope,.45f));c.drawPath(path,pen);pen.setStyle(Paint.Style.FILL);
        path.rewind();float flap=(float)Math.sin(time*5)*1.6f*hoist;path.moveTo(13,-53);path.quadTo(7,-55+flap,2,-51+flap);path.lineTo(13,-47);path.close();pen.setColor(a.primary);c.drawPath(path,pen);
        c.save();c.translate(-13,-9);sailor(c);c.restore();
        path.rewind();path.moveTo(-35,-10);path.lineTo(40,-10);path.quadTo(35,6,24,10);path.lineTo(-24,10);path.quadTo(-33,4,-35,-10);path.close();
        pen.setColor(wood);c.drawPath(path,pen);
        pen.setColor(Art.mix(wood,0xffffffff,.34f));c.drawRoundRect(-37,-12.5f,42,-7.5f,2.5f,2.5f,pen);
        pen.setColor(Art.mix(wood,0xff000000,.28f));for(int i=-1;i<2;i++)c.drawCircle(i*15,-1,2.1f,pen);
    }
    /** What stands behind the water. The boat passes in front of it. */
    private void sight(Canvas c,float wide){
        pen.setStyle(Paint.Style.FILL);float x=wide*.8f;
        if(place0==1){
            pen.setColor(0xffd9b777);c.drawOval(x-30,48,x+30,70,pen);
            pen.setColor(0xff7a5334);path.rewind();path.moveTo(x-3,52);path.quadTo(x-2,34,x+7,22);path.lineTo(x+10,24);path.quadTo(x+3,36,x+3,52);path.close();c.drawPath(path,pen);
            pen.setColor(a.dark?0xff3f9b68:0xff2f8a57);
            for(int i=0;i<5;i++){c.save();c.translate(x+9,22);c.rotate(-165+i*42);path.rewind();path.moveTo(0,0);path.quadTo(9,-6,19,2);path.quadTo(9,0,0,0);path.close();c.drawPath(path,pen);c.restore();}
        }else if(place0==2){
            pen.setColor(0xff6d6877);c.drawOval(x-22,50,x+22,68,pen);
            pen.setColor(0xfff4efe6);path.rewind();path.moveTo(x-7,54);path.lineTo(x-4.5f,18);path.lineTo(x+4.5f,18);path.lineTo(x+7,54);path.close();c.drawPath(path,pen);
            pen.setColor(0xffd8414a);c.drawRect(x-6.2f,40,x+6.2f,46,pen);c.drawRect(x-5.3f,27,x+5.3f,33,pen);c.drawRect(x-5.5f,8,x+5.5f,11,pen);
            boolean lit=mood==SAIL||mood==WAIT;pen.setColor(lit?0xffffd76a:0xff8d8796);c.drawRect(x-4,11,x+4,18,pen);
            if(lit){pen.setAlpha(Math.round(46+34*(float)Math.sin(time*2)));path.rewind();path.moveTo(x-4,14.5f);path.lineTo(x-78,3);path.lineTo(x-78,30);path.close();c.drawPath(path,pen);pen.setAlpha(255);}
        }else{
            pen.setColor(a.dark?0xfff3ecd2:0xffe2cf8d);c.drawCircle(x,20,13,pen);pen.setColor(a.dark?0xffd8cfae:0xffcbb56c);c.drawCircle(x-4,16,2.6f,pen);c.drawCircle(x+4,23,3.4f,pen);c.drawCircle(x+3,13,1.6f,pen);
            pen.setAlpha(70);for(int i=0;i<4;i++)c.drawRoundRect(x-11+i*2.4f,57+i*3.4f,x+11-i*2.4f,58.4f+i*3.4f,1,1,pen);pen.setAlpha(255);
        }
    }
    private void sailor(Canvas c){
        boolean glad=glad();float hop=glad?(float)Math.abs(Math.sin((SystemClock.uptimeMillis()-petted)/150d))*4:mood==WAIT?(float)Math.abs(Math.sin(time*5))*2.2f:mood==SLEEP?(float)Math.sin(time*1.6)*.7f:0;
        int skin=coat==1?0xffd97757:a.primary,eye=coat==1?0xff2b1712:Art.foreground(a.primary);
        c.save();c.translate(-5.5f*CELL,-BODY.length*CELL-hop);
        for(int j=0;j<BODY.length;j++)for(int i=0;i<11;){
            if(BODY[j].charAt(i)!='#'){i++;continue;}
            int from=i;while(i<11&&BODY[j].charAt(i)=='#')i++;
            cell(c,from,j,i-from,1,skin);
        }
        // The stripes of a sailor's shirt.
        for(int j=5;j<7;j++)cell(c,2,j,7,.5f,Art.mix(skin,0xffffffff,.62f));
        boolean blink=mood==SLEEP&&!glad||time%4.3f>4.15f;
        if(glad)for(int x:new int[]{3,7}){cell(c,x-.3f,2,.6f,.5f,eye);cell(c,x+.2f,1.5f,.7f,.5f,eye);cell(c,x+.8f,2,.6f,.5f,eye);}
        else if(blink)for(int x:new int[]{3,7})cell(c,x-.2f,2.3f,1.4f,.45f,eye);
        else for(int x:new int[]{3,7})cell(c,x,mood==SAD?1.9f:1.6f,1,mood==SAD?1:1.4f,eye);
        if(mood==SAD&&!glad){float fall=time%1.6f/1.6f;cell(c,7.2f,3+fall*2.4f,.6f,.8f,0xff6fc3ff);}
        hat(c);c.restore();
    }
    private void hat(Canvas c){
        int navy=a.dark?0xff3a5290:0xff23345c,cloth=a.dark?0xff575068:0xff25222b,white=0xfff8f6f1,gold=0xfff2c14e,red=0xffd8414a;
        switch(wear){
            case 0:cell(c,1.6f,-1.6f,7.8f,1.3f,white);cell(c,2,-.4f,7,.9f,navy);cell(c,1,.3f,1,.6f,navy);cell(c,.4f,.8f,.8f,1.6f,navy);cell(c,5,-.3f,1,.6f,gold);break;
            case 1:cell(c,1.4f,-2.1f,8.2f,1.7f,white);cell(c,2,-.5f,7,.8f,navy);cell(c,4.8f,-1.4f,1.4f,1.2f,gold);cell(c,4,.3f,6.2f,.5f,0xff10182b);break;
            case 2:cell(c,3.2f,-2.4f,4.6f,1,cloth);cell(c,1.8f,-1.4f,7.4f,1,cloth);cell(c,1,-.5f,9,.8f,cloth);cell(c,4.9f,-1.6f,1.2f,.9f,white);cell(c,6.5f,1.3f,2,1.7f,cloth);cell(c,2,.7f,7,.4f,cloth);break;
            case 3:cell(c,1.8f,-.6f,7.4f,1,white);cell(c,2.4f,-1.7f,6,1.2f,red);cell(c,3.2f,-2.7f,4,1.1f,red);cell(c,1.6f,-3.1f,2.6f,1,red);cell(c,.5f,-2.6f,1.4f,1.4f,white);break;
            case 6:cell(c,1,-.8f,9,.9f,cloth);cell(c,2.6f,-4.2f,5.8f,3.5f,cloth);cell(c,2.6f,-1.7f,5.8f,.7f,red);break;
            case 7:cell(c,2,-1.9f,7,1.9f,0xff9aa3b2);cell(c,1.6f,-.3f,7.8f,.7f,gold);cell(c,.6f,-1.6f,1.2f,1.4f,0xffe9dcbf);cell(c,.1f,-3,1,1.6f,0xffe9dcbf);cell(c,9.2f,-1.6f,1.2f,1.4f,0xffe9dcbf);cell(c,9.9f,-3,1,1.6f,0xffe9dcbf);break;
            case 8:cell(c,1.9f,-1.3f,7.2f,1.3f,gold);for(int i=0;i<3;i++)cell(c,1.9f+i*2.9f,-2.8f,1.4f,1.6f,gold);cell(c,5,-1,1,.7f,red);cell(c,2.7f,-.9f,.7f,.6f,0xff4f86d9);cell(c,7.6f,-.9f,.7f,.6f,0xff4f86d9);break;
            case 4:cell(c,1.6f,-.8f,7.8f,.8f,0xff3a3f4d);cell(c,1,-.2f,.9f,1.4f,0xff3a3f4d);cell(c,9.1f,-.2f,.9f,1.4f,0xff3a3f4d);cell(c,.5f,1,1.5f,2.1f,red);cell(c,9,1,1.5f,2.1f,red);break;
        }
    }
    private void signs(Canvas c,float x,float y){
        if(glad()){
            float t=(SystemClock.uptimeMillis()-petted)/1600f;
            for(int i=0;i<3;i++){
                float up=t*1.25f-i*.16f;if(up<0||up>1)continue;
                float hx=x-way*9+(i-1)*13+(float)Math.sin(up*6+i)*2,hy=y-36-up*20;
                pen.setColor(0xffff5d7d);pen.setAlpha(Math.round(255*(1-up)));
                path.rewind();path.moveTo(hx,hy+4.5f);path.cubicTo(hx-8,hy-1,hx-4,hy-6,hx,hy-2);path.cubicTo(hx+4,hy-6,hx+8,hy-1,hx,hy+4.5f);path.close();c.drawPath(path,pen);
            }
            pen.setAlpha(255);
        }else if(mood==SLEEP){
            pen.setStyle(Paint.Style.STROKE);pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeJoin(Paint.Join.ROUND);pen.setColor(a.primary);
            for(int i=0;i<2;i++){
                float up=(time*.28f+.35f+i*.5f)%1,s=2+up*2.6f,zx=x-way*26-up*7*way,zy=y-24-up*20;
                pen.setAlpha(Math.round(230*(float)Math.sin(Math.PI*Math.min(1,up*1.05f+.05f))));pen.setStrokeWidth(1.7f);
                path.rewind();path.moveTo(zx-s,zy-s);path.lineTo(zx+s,zy-s);path.lineTo(zx-s,zy+s);path.lineTo(zx+s,zy+s);c.drawPath(path,pen);
            }
            pen.setAlpha(255);pen.setStyle(Paint.Style.FILL);
        }
    }
}
