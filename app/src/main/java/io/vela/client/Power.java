package io.vela.client;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.view.*;
import android.view.animation.*;
import android.widget.Button;
import static android.graphics.Color.*;

/** A rotating, scalloped surface. The glyph is a separate layer and remains upright. */
final class Power extends View {
    private final Art a;
    private final String kind;
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final Path flower=new Path(),spark=new Path(),petals=new Path();
    private final RadialGradient shadow;
    private LinearGradient shineOn;
    private final int idle,active,powerInk;
    private int state=App.OFF;
    private boolean attached,visible;
    private float turn,progress,press;
    private ValueAnimator loop,fade,pressAnim,release;
    private static final android.view.animation.Interpolator EASE=new PathInterpolator(.22f,.75f,.18f,1);
    private HomeStyle style;
    private Runnable badgeEdit;
    private boolean badgePress;
    static final String[] MOTIONS={"Вращение","Волны","Орбита","Дыхание","Без анимации"};
    final int motion;
    private final float tempo;
    private final boolean minimal;
    private long duration(int ms){return Math.max(1,Math.round(a.ms(ms)/tempo));}
    void restyle(HomeStyle next){style=next;invalidate();}
    void editBadge(Runnable run){badgeEdit=run;}

    Power(Art art){this(art,"main");}
    Power(Art art,String kind){
        this(art,kind,((App)art.ctx.getApplicationContext()).prefs.getInt("powerMotion",0),
            ((App)art.ctx.getApplicationContext()).prefs.getInt("powerTempo",100));
    }
    Power(Art art,String kind,int effect,int rate){
        
        super(art.ctx);a=art;this.kind=kind;
        motion=effect;tempo=Math.max(.5f,Math.min(2f,rate/100f));
        minimal="main".equals(kind)&&((App)art.ctx.getApplicationContext()).prefs.getBoolean("minimal",false);
        if("main".equals(kind))style=new HomeStyle(a,((App)getContext().getApplicationContext()).prefs);
        idle=a.peony?(a.dark?0xffd5b6fb:0xff623847):a.primary;
        active=a.peony?(a.dark?0xffffc3db:0xffa52560):Art.mix(a.primary,a.dark?WHITE:BLACK,.29f);
        powerInk=a.peony?(a.dark?0xff3d255c:0xffffd6e5):a.onPrimary;
        shadow=new RadialGradient(0,0,108,new int[]{0x58501d3a,0x40501d3a,0x14501d3a,0x00501d3a},
                new float[]{0,.53f,.78f,1},Shader.TileMode.CLAMP);
        android.content.SharedPreferences prefs=((App)getContext().getApplicationContext()).prefs;
        shape(!"main".equals(kind)?0:minimal?1:prefs.getInt(prefs.getBoolean("simple",false)?"easy.shape":"full.shape",0));
        spark.moveTo(0,-1);spark.quadTo(.18f,-.2f,1,0);spark.quadTo(.22f,.18f,0,1);
        spark.quadTo(-.20f,.2f,-1,0);spark.quadTo(-.2f,-.12f,0,-1);spark.close();
        for(int k=0;k<4;k++){
            double z=Math.PI*k/2;
            petals.addCircle(.44f*(float)Math.cos(z),.44f*(float)Math.sin(z),.56f,Path.Direction.CW);
        }
        setClickable(true);setFocusable(true);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    static final String[] SHAPES={"Цветок","Круг","Квадрат","Плитка","Штурвал","Капля","Сердце","Звезда"};
    static final int TILE=3,HELM=4,DROP=5,HEART=6,STAR=7;
    private int form;
    /** These shapes have a top, so they sway instead of turning around. */
    private boolean upright(){return form>=DROP&&form<=STAR;}
    private boolean flat;
    boolean flat(){return flat;}
    /** A flat key fills its whole rectangle, whatever its sides are. */
    void flat(boolean on){if(flat!=on){flat=on;invalidate();}}
    void shape(int n){
        flower.reset();outline(flower,n);
        form=n;flat=n==TILE;invalidate();
    }
    /** The contour of a button around zero, about 79 in radius. */
    static void outline(Path flower,int n){
        if(n==1)flower.addCircle(0,0,79,Path.Direction.CW);
        else if(n==2)flower.addRoundRect(-71,-71,71,71,39,39,Path.Direction.CW);
        else if(n==DROP){
            flower.moveTo(0,-91);flower.cubicTo(9,-88,67,-24,67,19);flower.cubicTo(67,57,37,84,0,84);flower.cubicTo(-37,84,-67,57,-67,19);flower.cubicTo(-67,-24,-9,-88,0,-91);flower.close();
        }else if(n==HEART){
            flower.moveTo(0,-54);flower.cubicTo(14,-74,33,-80,48,-78);flower.cubicTo(75,-74,89,-51,86,-25);flower.cubicTo(82,14,34,56,8,78);flower.quadTo(0,84,-8,78);
            flower.cubicTo(-34,56,-82,14,-86,-25);flower.cubicTo(-89,-51,-75,-74,-48,-78);flower.cubicTo(-33,-80,-14,-74,0,-54);flower.close();
        }else{
            for(int i=0;i<360;i++){
                double theta=i*Math.PI/180.0,r=n==HELM?66+17*Math.pow((1+Math.cos(theta*8))/2,3):n==STAR?71+14*Math.cos(5*(theta+Math.PI/2)):78+4.7*Math.cos(theta*12+.5);
                float x=(float)(r*Math.cos(theta)),y=(float)(r*Math.sin(theta));
                if(i==0)flower.moveTo(x,y);else flower.lineTo(x,y);
            }
            flower.close();
        }
    }
    /** How far an upright shape leans now. The swing fades when the engine stops. */
    private float sway(){
        float part=moving()?1:release!=null&&release.isRunning()?1-release.getAnimatedFraction():0;
        return (float)Math.sin(turn*Math.PI/180)*9*part;
    }
    private String name="",detail="";
    /** Words on the flat key: the state and the server, or the name of a small key. */
    void caption(String title,String line){
        if(name.equals(title)&&detail.equals(line))return;
        name=title;detail=line;if(flat)invalidate();
    }
    private android.graphics.drawable.Drawable face;
    @Override protected boolean verifyDrawable(android.graphics.drawable.Drawable d){return d==face||super.verifyDrawable(d);}
    private final Path plate=new Path(),seal=new Path();
    private final RectF area=new RectF();
    private SweepGradient beam;private int beamWide;
    private static void bloom(Path p,float r,float wave){
        p.rewind();
        for(int i=0;i<96;i++){double z=i*Math.PI/48,q=r*(1+wave*Math.cos(z*12));float x=(float)(q*Math.cos(z)),y=(float)(q*Math.sin(z));if(i==0)p.moveTo(x,y);else p.lineTo(x,y);}
        p.close();
    }
    private void words(Canvas c,String s,float x,float y,float wide,float size,Typeface face,int color,Paint.Align align){
        if(s.isEmpty()||wide<=0)return;
        brush.setStyle(Paint.Style.FILL);brush.setTypeface(face);brush.setTextSize(size);brush.setTextAlign(align);brush.setColor(color);
        float need=brush.measureText(s);
        if(need>wide)brush.setTextSize(Math.max(size*.72f,size*wide/need*.985f));
        String shown=brush.measureText(s)>wide?android.text.TextUtils.ellipsize(s,new android.text.TextPaint(brush),wide,android.text.TextUtils.TruncateAt.END).toString():s;
        c.drawText(shown,x,y,brush);
    }
    /** The rectangular key. Off, it is a card with a round sign. On, the accent flows out of the sign over the whole tile. */
    private void tile(Canvas c){
        float u=a.dp(100)/100f,w=getWidth(),h=getHeight(),W=w/u,H=h/u;if(w<8||h<8)return;
        boolean main="main".equals(kind);float round=Math.min(27*a.curve*u,Math.min(w,h)/2),k=1-press*.045f;
        float text=u*Math.min(1.2f,Math.max(.85f,getResources().getConfiguration().fontScale));
        c.save();c.scale(k,k,w/2,h/2);
        if(face==null){face=a.round(main?a.soft:a.card,27);face.setCallback(this);}
        face.setBounds(0,0,(int)w,(int)h);face.draw(c);
        boolean card=main&&H>=112&&W>=124,line=!card&&W>=(main?148:112);
        if(!main&&line){brush.setTypeface(Fonts.medium);brush.setTextSize(14.5f*text*.8f);line=brush.measureText(name)<=w-(Math.min(27,Math.min(W,H)*.42f)+34)*u;}
        boolean stack=!card&&!line&&!main&&H>=84;
        float disk=main?(card?Math.min(62,H*.39f):Math.min(56,Math.min(W,H)-16)):0,x,y;
        if(card){x=16+disk/2;y=16+disk/2;}else if(line&&main){x=12+disk/2;y=H/2;}else{x=W/2;y=H/2;}
        if(main){
            if(progress>0){
                // The accent spreads as a drop that starts at the sign.
                double far=Math.hypot(Math.max(x,W-x),Math.max(y,H-y))*u;
                plate.rewind();area.set(0,0,w,h);plate.addRoundRect(area,round,round,Path.Direction.CW);
                c.save();c.clipPath(plate);brush.setStyle(Paint.Style.FILL);brush.setColor(a.primary);if(a.glass!=null)brush.setAlpha(Math.round(255*a.glass.veil(a.primary,a.onPrimary,true)));
                if(progress>=1)c.drawRect(0,0,w,h,brush);
                else{c.save();c.translate(x*u,y*u);c.rotate(progress*70);bloom(seal,(float)(far*1.09*progress),.08f*(1-progress));c.drawPath(seal,brush);c.restore();}
                c.restore();
                if(a.glass!=null&&!a.glass.matte){brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(1.2f*u);brush.setColor(0xffffffff);brush.setAlpha((int)(90*Math.min(1,progress)));c.drawRoundRect(.6f*u,.6f*u,w-.6f*u,h-.6f*u,round,round,brush);brush.setAlpha(255);}
            }
            if(moving()&&motion!=4){
                // A light runs around the edge while the engine works.
                if(beam==null||beamWide!=getWidth()){beamWide=getWidth();int p=a.primary&0xffffff;beam=new SweepGradient(w/2,h/2,new int[]{p,p,p|0xff000000,p},new float[]{0,.55f,.93f,1});}
                Matrix m=new Matrix();m.setRotate(turn,w/2,h/2);beam.setLocalMatrix(m);
                brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(3*u);brush.setColor(0xffffffff);brush.setShader(beam);
                c.drawRoundRect(1.5f*u,1.5f*u,w-1.5f*u,h-1.5f*u,round,round,brush);brush.setShader(null);
            }
            float on=Math.max(0,Math.min(1,(progress-.25f)/.5f));
            boolean trouble=state==App.HOLD||state==App.UNREACHABLE;
            int plateInk=Art.mix(a.ink,a.onPrimary,on),soft=Art.mix(a.muted,Art.mix(a.onPrimary,a.primary,.2f),on),sign=trouble?a.bad:Art.mix(a.primary,a.onPrimary,on),glyph=trouble?Art.foreground(a.bad):Art.mix(a.onPrimary,a.primary,on);
            c.save();c.translate(x*u,y*u);c.save();c.rotate(moving()&&motion==0?turn:progress*60);
            bloom(seal,disk/2*u,.012f+.05f*progress);brush.setStyle(Paint.Style.FILL);brush.setColor(isEnabled()||moving()?sign:Art.mix(sign,a.card,.3f));c.drawPath(seal,brush);c.restore();
            float g=disk*.2f*u;brush.setStyle(Paint.Style.STROKE);brush.setStrokeCap(Paint.Cap.ROUND);brush.setStrokeWidth(disk*.07f*u);brush.setColor(glyph);
            c.drawArc(-g,-g*.9f,g,g*1.1f,-46,272,false,brush);c.drawLine(0,-g*1.12f,0,-g*.05f,brush);c.restore();
            if(card){
                float left=17*u,wide=w-32*u,low=h-17*u;boolean two=!detail.isEmpty()&&H-disk-32>=37;
                words(c,name,left,two?low-21*text:low-2*u,wide,(W>=190?21:18)*text,Fonts.heavy,plateInk,Paint.Align.LEFT);
                if(two)words(c,detail,left,low-1*u,wide,13.5f*text,Fonts.medium,soft,Paint.Align.LEFT);
                if(style!=null&&style.badge!=2&&W-disk>=92){c.save();c.translate(w-40*u,16*u+disk*.28f*u);c.scale(u*.95f,u*.95f);drawBadge(c,brush,style,state);c.restore();}
            }else if(line){
                float left=(24+disk)*u,wide=w-left-14*u;boolean two=!detail.isEmpty()&&H>=54;
                words(c,name,left,y*u+(two?-3*u:6*text),wide,17.5f*text,Fonts.heavy,plateInk,Paint.Align.LEFT);
                if(two)words(c,detail,left,y*u+15*text,wide,13*text,Fonts.medium,soft,Paint.Align.LEFT);
            }
        }else{
            float icon=Math.min(27,Math.min(W,H)*.42f),need=0;brush.setTypeface(Fonts.medium);brush.setTextSize(14.5f*text);
            if(line){need=Math.min(brush.measureText(name),w-(icon+34)*u);x=(w-need)/2/u-5;}
            if(stack)y=H/2-11;
            c.save();c.translate(x*u,y*u);float z=icon*u/90;c.scale(z,z);if(moving()&&motion!=4&&"refresh".equals(kind))c.rotate(turn);
            brush.setStyle(Paint.Style.STROKE);brush.setStrokeCap(Paint.Cap.ROUND);brush.setStrokeJoin(Paint.Join.ROUND);brush.setStrokeWidth(9.5f);brush.setColor(a.primary);glyph(c);c.restore();
            if(line)words(c,name,x*u+(icon/2+8)*u,y*u+5.2f*text,need+2,14.5f*text,Fonts.medium,a.ink,Paint.Align.LEFT);
            else if(stack)words(c,name,w/2,y*u+(icon/2+20)*u,w-14*u,13*text,Fonts.medium,a.ink,Paint.Align.CENTER);
        }
        brush.setTextAlign(Paint.Align.LEFT);c.restore();
    }
    private void glyph(Canvas c){
        if("refresh".equals(kind)){
            c.drawArc(-31,-31,31,31,6,298,false,brush);c.drawLine(1,-19,30,-19,brush);c.drawLine(30,-19,30,-45,brush);
        }else{
            Path p=new Path();p.moveTo(-44,4);p.lineTo(-24,4);p.lineTo(-10,-32);p.lineTo(9,33);p.lineTo(21,4);p.lineTo(43,4);c.drawPath(p,brush);
        }
    }
    @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
    private static void cancel(ValueAnimator v){if(v!=null)v.cancel();}
    private boolean moving(){return state==App.STARTING||state==App.VERIFY||state==App.STOPPING;}
    private boolean animateNow(){return motion!=4&&attached&&visible&&ValueAnimator.areAnimatorsEnabled();}
    private void updateSpin(){
        if(!animateNow()){
            cancel(loop);loop=null;cancel(release);turn=0;invalidate();return;
        }
        if(moving()){
            if(loop!=null&&loop.isRunning())return;
            cancel(release);
            final float start=turn%360f;
            loop=ValueAnimator.ofFloat(0,1);
            loop.setDuration(duration(motion==3?1940:1440));loop.setRepeatCount(ValueAnimator.INFINITE);loop.setInterpolator(new LinearInterpolator());
            loop.addUpdateListener(v->{turn=start+(float)v.getAnimatedValue()*360;invalidate();});loop.start();
        }else if(loop!=null){
            cancel(loop);loop=null;settle(55,480);
        }
    }
    private void settle(float distance,long duration){
        cancel(release);
        release=ValueAnimator.ofFloat(turn,turn+distance);release.setDuration(duration((int)duration));release.setInterpolator(EASE);
        release.addUpdateListener(v->{turn=(float)v.getAnimatedValue();invalidate();});release.start();
    }
    @Override public boolean performClick(){
        if(!isEnabled())return false;
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if(animateNow()&&!moving()){if(upright())turn=0;settle(upright()?180:69,480);}
        return super.performClick();
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        if(flat)return super.onTouchEvent(event);
        float s=size();
        boolean inBadge=s>0&&badgeEdit!=null&&isEnabled()&&style!=null&&style.badge!=2&&
                Math.abs((event.getX()-getWidth()*.5f)/s-76)<32&&
                Math.abs((event.getY()-getHeight()*.52f)/s+73)<23;
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
            badgePress=inBadge;
            if(inBadge)return true;
            if(s==0||Math.hypot(event.getX()-getWidth()*.5f,event.getY()-getHeight()*.5f)>112*s)return false;
        }
        // A gesture begun on the tag must never activate the power button.
        if(badgePress){
            if(event.getActionMasked()==MotionEvent.ACTION_CANCEL)badgePress=false;
            if(event.getActionMasked()==MotionEvent.ACTION_UP){
                badgePress=false;if(inBadge)badgeEdit.run();
            }
            return true;
        }
        return super.onTouchEvent(event);
    }
    @Override public void setPressed(boolean down){
        if(isPressed()==down)return;
        super.setPressed(down);
        cancel(pressAnim);
        if(!animateNow()){press=0;return;}
        pressAnim=ValueAnimator.ofFloat(press,down?1:0);pressAnim.setDuration(duration(down?105:340));
        pressAnim.setInterpolator(down?EASE:new OvershootInterpolator(1.7f));
        pressAnim.addUpdateListener(v->{press=(float)v.getAnimatedValue();invalidate();});pressAnim.start();
    }
    void show(int status,String action,boolean enabled){
        if(status==state&&isEnabled()==enabled&&android.text.TextUtils.equals(getContentDescription(),action))return;
        setEnabled(enabled);setContentDescription(action);
        int prev=state;state=status;
        if(status!=prev){
            float target=state==App.ON?1:0;
            cancel(fade);
            if(!animateNow())progress=target;
            else{
                fade=ValueAnimator.ofFloat(progress,target);fade.setDuration(duration(410));fade.setInterpolator(EASE);
                fade.addUpdateListener(v->{progress=(float)v.getAnimatedValue();invalidate();});fade.start();
            }
            updateSpin();
        }
        invalidate();
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();attached=true;visible=isShown();updateSpin();
    }
    @Override public void onVisibilityAggregated(boolean v){
        super.onVisibilityAggregated(v);visible=v;updateSpin();
    }
    @Override protected void onDetachedFromWindow(){
        attached=false;updateSpin();cancel(fade);cancel(pressAnim);press=0;
        progress=state==App.ON?1:0;super.onDetachedFromWindow();
    }
    private float size(){return Math.min(getWidth()/("main".equals(kind)?209f:188f),getHeight()/("main".equals(kind)?212f:188f));}
    private void charm(Canvas c,Path p,float x,float y,float scale,float angle,int color){
        c.save();c.translate(x,y);c.rotate(angle);c.scale(scale,scale);brush.setColor(color);c.drawPath(p,brush);c.restore();
    }
    @Override protected void onDraw(Canvas c){
        if(flat){tile(c);return;}
        float s=size();if(s<=0)return;
        float half=Math.min(getWidth()/s/2,207);
        float wave=(float)Math.sin(turn*Math.PI/180),y=wave*3;
        c.save();c.translate(getWidth()*.5f,getHeight()*.52f);c.scale(s,s);
        brush.setStyle(Paint.Style.FILL);
        boolean main="main".equals(kind),small=!"float".equals(kind)&&!main;
        int pastel=Art.mix(a.bg,a.primary,.23f);
        if(main&&!minimal&&half>147){
        charm(c,spark,-half*.73f,-53+y,18,18+wave*11,a.primary);
        charm(c,petals,half*.74f,-19-y,17,turn*.25f,pastel);
        charm(c,spark,half*.65f,48+y,14,-11-wave*9,a.dark?0xffae93d1:0xffffffff);
        c.save();c.translate(-half*.72f,51-y);c.rotate(-19+wave*7);
        brush.setColor(pastel);c.drawRoundRect(-21,-10,21,10,10,10,brush);c.restore();
        }
        c.save();c.translate(0,9);brush.setShader(shadow);
        // The shadow would darken a see-through button from inside.
        brush.setAlpha(main&&a.glass!=null&&a.glass.sheer()?70:255);c.drawCircle(0,0,108,brush);brush.setShader(null);brush.setAlpha(255);c.restore();
        float k=1-press*.077f+progress*.023f;
        float phase=(turn%360f)/360f;
        boolean movingEffect=moving()&&motion!=4;
        if(movingEffect&&motion==1){
            brush.setStyle(Paint.Style.STROKE);
            for(int i=0;i<2;i++){
                float f=(phase+.5f*i)%1;
                brush.setColor(a.primary);brush.setAlpha((int)(176*(1-f)));brush.setStrokeWidth(3.2f-2*f);
                c.drawCircle(0,0,81+19*f,brush);
            }
            brush.setStyle(Paint.Style.FILL);
        }
        if(movingEffect&&motion==2){
            c.save();c.rotate(turn);
            brush.setColor(a.primary);brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(1.3f);brush.setAlpha(70);
            c.drawCircle(0,0,91,brush);brush.setStyle(Paint.Style.FILL);
            for(int i=0;i<12;i++){
                brush.setColor(a.primary);brush.setAlpha(255-i*19);
                c.drawCircle(91,0,6-i*.43f,brush);c.rotate(-7f);
            }
            c.restore();
        }
        if(movingEffect&&motion==3)k*=.96f+.065f*wave;
        c.save();c.scale(k,k);if(upright()){if(motion!=4)c.rotate(sway());}else if(motion==0)c.rotate(turn);
        int base=small?Art.mix(a.soft,a.card,.17f):Art.mix(idle,active,progress);
        int mark=a.peony?Art.mix(powerInk,a.dark?0xff3e1a36:WHITE,progress):Art.foreground(base);
        brush.setColor(isEnabled()||moving()?base:Art.mix(base,a.bg,.28f));if(small&&a.glass!=null)brush.setAlpha(a.dark?178:205);
        else if(a.glass!=null)brush.setAlpha(Math.round(255*a.glass.veil(brush.getColor(),mark,false)));c.drawPath(flower,brush);
        if(a.glass!=null&&!a.glass.matte){
            // A bright edge above and a faint one below, as on the cards.
            if(shineOn==null)shineOn=new LinearGradient(-50,-79,50,79,new int[]{0x96ffffff,0x18ffffff,0x18ffffff,0x52ffffff},new float[]{0,.4f,.68f,1},Shader.TileMode.CLAMP);
            brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(small?2.4f:1.7f);brush.setColor(0xffffffff);brush.setShader(shineOn);c.drawPath(flower,brush);brush.setShader(null);brush.setStyle(Paint.Style.FILL);
        }
        if(form==HELM){
            brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(3.4f);brush.setColor(mark);brush.setAlpha(80);c.drawCircle(0,0,55,brush);brush.setAlpha(255);brush.setStyle(Paint.Style.FILL);
        }
        // This short arc follows the lobes while the engine is working.
        if(moving()&&(motion==0||motion==4)){
            brush.setColor(Art.mix(base,powerInk,.73f));brush.setStyle(Paint.Style.STROKE);
            brush.setStrokeWidth(3.2f);brush.setStrokeCap(Paint.Cap.ROUND);
            float arc=form>=HELM?48:63;c.drawArc(-arc,-arc,arc,arc,-100,87,false,brush);
        }
        c.restore();
        c.save();c.scale(k,k);if(form==DROP)c.translate(0,14);else if(form==HEART)c.translate(0,-7);
        brush.setColor(mark);
        if(small){
            brush.setColor(a.primary);brush.setStyle(Paint.Style.STROKE);brush.setStrokeCap(Paint.Cap.ROUND);brush.setStrokeJoin(Paint.Join.ROUND);brush.setStrokeWidth(10);
            glyph(c);
            c.restore();c.restore();return;
        }
        brush.setStyle(Paint.Style.STROKE);brush.setStrokeCap(Paint.Cap.ROUND);brush.setStrokeWidth(10.4f);
        c.drawArc(-29,-26,29,32,-46,272,false,brush);c.drawLine(0,-32,0,-2,brush);
        c.restore();
        if(!main||minimal||style.badge==2){c.restore();return;}
        c.save();c.translate(76, -73+y*.5f);c.rotate(13+wave*3);
        drawBadge(c,brush,style,state);c.restore();c.restore();
    }
    static void drawBadge(Canvas c,Paint brush,HomeStyle style,int state){
        boolean on=state==App.ON,warning=state==App.HOLD||state==App.UNREACHABLE;
        int bg=warning?style.a.bad:style.color(on?HomeStyle.ON_BG:HomeStyle.OFF_BG);
        brush.setStyle(Paint.Style.FILL);brush.setColor(bg);
        c.drawRoundRect(-26,-13,26,13,16,16,brush);
        brush.setColor(warning?Art.foreground(bg):style.color(on?HomeStyle.ON_INK:HomeStyle.OFF_INK));
        brush.setTextAlign(Paint.Align.CENTER);brush.setTypeface(Fonts.heavy);brush.setTextSize(13.5f);
        String badge=style.status(state);
        float width=brush.measureText(badge);if(width>42)brush.setTextSize(13.5f*42/width);
        c.drawText(badge,0,-.5f*(brush.ascent()+brush.descent()),brush);
    }
}
