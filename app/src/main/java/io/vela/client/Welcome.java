package io.vela.client;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.animation.PathInterpolator;
import java.text.SimpleDateFormat;
import java.util.*;

/** A local clock, laid out independently from the VPN's elapsed-time counter. */
final class Welcome extends android.widget.FrameLayout {
    private final Art a;
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint letters=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final Path clip=new Path(), stars=new Path(), pencil=new Path();
    private final Path[] hills=new Path[5], numerals=new Path[10];
    private final int[] ridge=new int[5];
    private HomeStyle style;
    private float clockLeft=Float.MAX_VALUE;
    private boolean tapClock;
    private Runnable clockEdit;
    private final SimpleDateFormat dateFormat=new SimpleDateFormat("EEE, d MMMM",Locale.forLanguageTag("ru-RU"));
    private final SimpleDateFormat shortDate=new SimpleDateFormat("dd.MM.yyyy",Locale.ROOT);
    private final Typeface black=Fonts.heavy;
    private LinearGradient sky;
    private String nick="",hello="",date="",time="";
    private int oldMinute=-1,oldDay=-1;
    private float textIn=1;
    private ValueAnimator textAnimator;

    static String greeting(int hour){
        if(hour<5)return "Good night";
        if(hour<12)return "Good morning";
        if(hour<17)return "Good afternoon";
        if(hour<22)return "Good evening";
        return "Good night";
    }
    static String nickname(String raw){
        String s=Profile.clean(raw).replaceAll("[\\p{Z}\\s]+"," ").trim();
        if(s.isEmpty())return "Guest";
        return s.substring(0,s.offsetByCodePoints(0,Math.min(24,s.codePointCount(0,s.length()))));
    }
    Welcome(Art art){this(art,new HomeStyle(art,((App)art.ctx.getApplicationContext()).prefs));}
    Welcome(Art art,HomeStyle style){
        super(art.ctx);
        setOutlineProvider(new android.view.ViewOutlineProvider(){
            public void getOutline(View view,Outline out){out.setRoundRect(0,0,getWidth(),getHeight(),art.dp(31*art.curve));}
        });
        setClipToOutline(true);a=art;this.style=style;
        previewMotion=((App)art.ctx.getApplicationContext()).prefs.getBoolean("skyMotion",true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        for(int i=0;i<10;i++)numerals[i]=number(i);
        int[] tones={0xff69559c,0xff524081,0xff45316d,0xff342350,0xff221836};
        for(int j=0;j<5;j++)ridge[j]=a.peony?tones[j]:Art.mix(tones[j],a.seed,.31f);
        makeMountains();
        stars.moveTo(0,-1);stars.quadTo(.13f,-.15f,1,0);stars.quadTo(.13f,.13f,0,1);
        stars.quadTo(-.12f,.13f,-1,0);stars.quadTo(-.13f,-.13f,0,-1);stars.close();
        pencil.moveTo(1,13);pencil.lineTo(1.7f,9.5f);pencil.lineTo(10,1.3f);
        pencil.lineTo(13,4.3f);pencil.lineTo(4.5f,12.4f);pencil.close();
        pencil.moveTo(8,3.3f);pencil.lineTo(11,6.3f);
    }
    void restyle(HomeStyle next){
        style=next;oldMinute=-1;
        update(Calendar.getInstance(),nickname(next.nickname));
        invalidate();
    }
    void editClock(Runnable edit){clockEdit=edit;}
    @Override public boolean onTouchEvent(android.view.MotionEvent event){
        if(event.getActionMasked()==android.view.MotionEvent.ACTION_DOWN)
            tapClock=event.getX()>=clockLeft&&style.clock!=2;
        if(event.getActionMasked()==android.view.MotionEvent.ACTION_CANCEL)tapClock=false;
        return super.onTouchEvent(event);
    }
    @Override public boolean performClick(){
        boolean edit=tapClock;tapClock=false;
        if(edit&&clockEdit!=null){clockEdit.run();return true;}
        return super.performClick();
    }
    private long clockMinute=-1;
    private String clockName;
    void refreshClock(){
        App app=(App)getContext().getApplicationContext();
        long now=System.currentTimeMillis()/60000;
        String raw=app.prefs.getString("nickname","");
        if(clockMinute==now&&raw.equals(clockName))return;
        clockMinute=now;clockName=raw;
        update(Calendar.getInstance(),nickname(raw));
    }
    void update(Calendar now,String name) {
        int hour=now.get(Calendar.HOUR_OF_DAY),minute=now.get(Calendar.MINUTE),day=now.get(Calendar.DAY_OF_YEAR);
        if(oldDay==day&&oldMinute==hour*60+minute&&nick.equals(name))return;
        String next=style.message(hour);
        boolean animate=!nick.isEmpty()&&(!name.equals(nick)||!next.equals(hello));
        nick=name;hello=next;oldDay=day;oldMinute=hour*60+minute;
        dateFormat.setTimeZone(now.getTimeZone());shortDate.setTimeZone(now.getTimeZone());
        date=style.date==1?shortDate.format(now.getTime()):dateFormat.format(now.getTime()).replace(".","").toLowerCase(Locale.forLanguageTag("ru"));
        date=Character.toUpperCase(date.charAt(0))+date.substring(1);
        time=String.format(Locale.ROOT,"%02d%02d",hour,minute);
        setContentDescription(hello+(style.hideName?"":" "+nick)+(style.clock==2?"":" "+time.substring(0,2)+":"+time.substring(2))+
                (style.date==2?"":" "+date)+(clockEdit==null?"":". Настроить главный экран"));
        if(animate&&ValueAnimator.areAnimatorsEnabled()&&isShown()){
            if(textAnimator!=null)textAnimator.cancel();
            textAnimator=ValueAnimator.ofFloat(0,1);textAnimator.setDuration(a.ms(300));
            textAnimator.setInterpolator(new PathInterpolator(.18f,.76f,.2f,1));
            textAnimator.addUpdateListener(v->{textIn=(float)v.getAnimatedValue();invalidate();});textAnimator.start();
        }
        invalidate();
    }
    private void makeMountains(){
        // Each profile uses a different horizon and a deterministic, uneven crest.
        float[][] maps={{77,83,79,76,80,74,71,79,82,75,72,65,58,66,74,61,64,69,67},
            {86,91,92,98,93,85,79,74,65,70,78,87,83,90,81,75,73,81,89},
            {101,97,103,109,102,95,89,82,87,92,95,101,96,98,93,82,86,80,78},
            {96,102,105,109,114,118,116,107,114,112,107,104,97,104,99,97,96,93,85},
            {108,112,120,118,121,125,124,119,124,128,124,119,121,118,115,107,104,109,103}};
        Random rand=new Random(423);
        for(int j=0;j<5;j++){
            float[] shape=maps[j];Path p=hills[j]=new Path();p.moveTo(0,144);
            for(int i=0;i<shape.length-1;i++){
                for(int k=0;k<8;k++){
                    float f=k/8f;
                    p.lineTo((i+f)*20,shape[i]+f*(shape[i+1]-shape[i])+(rand.nextFloat()-.5f)*(j==4?2.3f:1.55f));
                }
            }
            p.lineTo(360,shape[shape.length-1]);p.lineTo(360,144);p.close();
        }
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        clip.reset();clip.addRoundRect(0,0,w,h,a.dp(31*a.curve),a.dp(31*a.curve),Path.Direction.CW);
        int top=0xff382864,base=0xff8261ae;
        if(!a.peony){top=Art.mix(top,a.seed,.45f);base=Art.mix(base,a.seed,.3f);}
        sky=new LinearGradient(0,0,w*.45f,h,top,base,Shader.TileMode.CLAMP);
    }
    private void name(Canvas c,String s,float x,float y,float max,float desired,Typeface face,int color,boolean edit){
        letters.setTypeface(face);letters.setColor(color);
        letters.setAlpha(Math.round(Color.alpha(color)*textIn));
        letters.setLetterSpacing(edit?-.035f:0);letters.setTextSize(desired);
        float measured=letters.measureText(s);
        if(measured>max)letters.setTextSize(Math.max(desired*.70f,desired*max/measured));
        String visible=TextUtils.ellipsize(s,letters,max,TextUtils.TruncateAt.END).toString();
        c.drawText(visible,x,y,letters);
        if(edit){
            c.save();c.translate(x+letters.measureText(visible)+10,y-15);
            brush.setColor(color);brush.setAlpha(Math.round(225*textIn));
            brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(1.6f);brush.setStrokeJoin(Paint.Join.ROUND);
            c.drawPath(pencil,brush);brush.setStyle(Paint.Style.FILL);c.restore();
        }
    }
    LiveClip movie;
    void play(boolean allowed){
        if(movie!=null){
            movie.release();removeView(movie);movie=null;
        }
        App app=(App)getContext().getApplicationContext();
        if(allowed&&app.prefs.getInt("scene",0)==Daylight.VIDEO){
            movie=new LiveClip(this);addView(movie,-1,-1);
        }
        invalidate();
    }
    private Alpine alpine;
    private final RectF photoBounds=new RectF();
    private final Runnable redraw=this::invalidate;
    private boolean motionAllowed=true;
    void allowMotion(boolean allow){
        if(allow==motionAllowed)return;
        motionAllowed=allow;
        removeCallbacks(redraw);invalidate();
    }
    boolean previewMotion;
    private int previewSky=-1,previewRise,previewSet;
    void preview(int sky,int sunrise,int sunset,int hour){
        previewSky=sky;previewRise=sunrise;previewSet=sunset;
        Calendar now=Calendar.getInstance();now.set(Calendar.HOUR_OF_DAY,hour);now.set(Calendar.MINUTE,0);
        update(now,nickname(style.nickname));invalidate();
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);if(focus)invalidate();else removeCallbacks(redraw);
    }
    private void mountains(Canvas c,float w,float h,App app){
        if(alpine==null)alpine=new Alpine();
        boolean preview=previewSky>=0;
        int sky=preview?previewSky:app.prefs.getInt("sky",Weather.CLOUD);
        int sunrise=preview?previewRise:app.prefs.getInt("sunrise",6);
        int sunset=preview?previewSet:app.prefs.getInt("sunset",19);
        if(sky==Weather.CITY)sky=app.weather.current();
        boolean animate=motionAllowed&&isShown()&&hasWindowFocus()&&getWindowVisibility()==VISIBLE&&
            ValueAnimator.areAnimatorsEnabled()&&(preview?previewMotion:app.prefs.getBoolean("skyMotion",true));
        float t=animate?(android.os.SystemClock.uptimeMillis()%86400000L)/1000f:0;
        c.save();c.scale(w/360f,h/144f);alpine.draw(c,hills,oldMinute,sunrise,sunset,sky,t);c.restore();
        removeCallbacks(redraw);
        if(animate)postDelayed(redraw,sky==Weather.SNOW||sky==Weather.RAIN?42:100);
    }
    @Override protected void dispatchDraw(Canvas c){
        super.dispatchDraw(c);
        if(time.length()!=4)return;
        float w=getWidth(),h=getHeight(),s=h/144f;
        c.save();c.clipPath(clip);brush.setColor(Color.WHITE);
        App app=(App)getContext().getApplicationContext();
        int scene=previewSky>=0?Daylight.CYCLE:app.prefs.getInt("scene",0);
        Bitmap wall=app.wallpaper;
        if(scene==Daylight.VIDEO&&movie!=null&&movie.ready){
            c.drawColor(Color.argb(Math.round(app.prefs.getInt("clipShade",40)*2.55f),7,8,18));
        }else if(scene==Daylight.CYCLE){
            mountains(c,w,h,app);
        }else if(wall!=null){
            float z=Math.max(w/wall.getWidth(),h/wall.getHeight());
            float x=(w-wall.getWidth()*z)/2f,y=(h-wall.getHeight()*z)/2f;
            brush.setFilterBitmap(true);brush.setColor(Color.WHITE);
            photoBounds.set(x,y,w-x,h-y);c.drawBitmap(wall,null,photoBounds,brush);c.drawColor(Color.argb(Math.round(style.shade*2.55f),7,8,18));
        }else{
        brush.setShader(sky);c.drawRect(0,0,w,h,brush);brush.setShader(null);
        c.save();c.scale(w/360f,s);
        brush.setColor(0x67fff1fc);
        for(int j=0;j<30;j++){
            float x=8+(j*73)%346,y=6+(j*17)%64;
            if(x>30&&x<170&&y>20||x>231)continue;
            c.drawCircle(x,y,.4f+j%3*.2f,brush);
        }
        for(int j=0;j<hills.length;j++){brush.setColor(ridge[j]);c.drawPath(hills[j],brush);}
        for(int j=0;j<3;j++){
            c.save();c.translate(j==0?206:j==1?192:222,j==0?31:j==1?44:62);
            float z=j==0?6:j==1?2.6f:3.3f;c.scale(z,z);brush.setColor(0xbafff3ff);c.drawPath(stars,brush);c.restore();
        }
        c.restore();
        }
        float left=Math.min(a.dp(21),w*.064f),scale=Math.min(s,w/334f);
        boolean hasText=!hello.isEmpty()||!style.hideName||style.date!=2;
        boolean inline=style.clock==1;
        float k=inline?Math.min(s*.9f,w*(hasText?.00185f:.0037f)):Math.min(s*.915f,w*.00275f);
        float width=(inline?218:100)*k;
        float right=style.clock==2?w-left:hasText?w-left-width:(w-width)/2f;
        clockLeft=style.clock==2?Float.MAX_VALUE:right-a.dp(5);
        if(style.clock!=2){
        c.save();c.translate(right,(h-(inline?58:118)*k)/2f);c.scale(k,k);
        brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(17);brush.setStrokeCap(Paint.Cap.ROUND);brush.setStrokeJoin(Paint.Join.ROUND);
        for(int i=0;i<4;i++){
            int digit=time.charAt(i)-'0';
            c.save();c.translate(inline?i*50+(i>1?18:0):i%2*50,inline?0:i/2*60);
            brush.setStrokeWidth(digit==8?15f:17f);brush.setColor(style.color(i==0||i==3?HomeStyle.TIME_A:HomeStyle.TIME_B));
            c.drawPath(numerals[digit],brush);c.restore();
        }
        if(inline){brush.setStyle(Paint.Style.FILL);brush.setColor(style.color(HomeStyle.TIME_A));c.drawCircle(108,19,5,brush);c.drawCircle(108,40,5,brush);}
        brush.setStyle(Paint.Style.FILL);c.restore();
        }
        if(!hasText||scale<=0){c.restore();return;}
        c.save();c.translate(left,(h-144*scale)/2+(1-textIn)*6*scale);c.scale(scale,scale);
        float max=Math.max(48,(right-left-(style.clock==2?0:a.dp(10)))/scale);
        boolean greeting=!hello.isEmpty(),who=!style.hideName,day=style.date!=2;
        float total=(greeting?26:0)+(who?43:0)+(day?35:0),y=(144-total)/2;
        if(greeting){name(c,hello,0,y+19,max,17,Fonts.medium,style.color(HomeStyle.HELLO),false);y+=26;}
        if(who){name(c,nick,-1,y+32,max-27,35,black,style.color(HomeStyle.NAME),true);y+=43;}
        if(day){
        letters.setTypeface(Fonts.medium);letters.setTextSize(12.5f);letters.setLetterSpacing(.005f);
        if(letters.measureText(date)>max-22)letters.setTextSize(Math.max(10,12.5f*(max-22)/letters.measureText(date)));
        String label=TextUtils.ellipsize(date,letters,max-22,TextUtils.TruncateAt.END).toString();
        float dw=letters.measureText(label)+22;
        brush.setColor(style.color(HomeStyle.DATE_BG));
        if(style.override[HomeStyle.DATE_BG]==0)brush.setAlpha(146);
        c.drawRoundRect(0,y+6,dw,y+32,15,15,brush);
        letters.setColor(style.color(HomeStyle.DATE));c.drawText(label,11,y+23.5f,letters);
        }
        c.restore();c.restore();
    }
    /** Thick rounded clock numerals, 48 by 58 design units. */
    private static Path number(int n) {
        Path p=new Path();
        switch(n){
            case 0:p.addRoundRect(9.5f,9,38.5f,49,14.5f,16,Path.Direction.CW);break;
            case 1:p.moveTo(13,19);p.lineTo(27,9);p.lineTo(27,49);break;
            case 2:p.moveTo(10,17);p.cubicTo(16,3,39,8,37,21);p.cubicTo(36,30,18,35,10,49);p.lineTo(39,49);break;
            case 3:p.moveTo(12,13);p.cubicTo(22,4,43,9,34,23);p.quadTo(30,28,21,28);p.cubicTo(45,28,44,49,24,49);p.quadTo(15,49,10,44);break;
            case 4:p.moveTo(28,9);p.lineTo(9,35);p.lineTo(40,35);p.moveTo(32,9);p.lineTo(32,49);break;
            case 5:p.moveTo(36,9);p.lineTo(13,9);p.lineTo(11,27);p.cubicTo(47,12,47,51,23,49);p.quadTo(15,49,10,45);break;
            case 6:p.moveTo(30,9);p.quadTo(9,17,10,36);p.cubicTo(10,53,38,54,38,36);p.cubicTo(38,19,10,21,10,36);break;
            case 7:p.moveTo(10,9);p.lineTo(38,9);p.quadTo(19,31,18,49);break;
            case 8:p.addOval(11,9,37,28,Path.Direction.CW);p.addOval(9,28,39,49,Path.Direction.CW);break;
            case 9:p.moveTo(17,49);p.quadTo(38,41,38,22);p.cubicTo(38,5,10,4,10,22);p.cubicTo(10,39,38,37,38,22);break;
        }
        return p;
    }
    @Override protected void onDetachedFromWindow(){
        removeCallbacks(redraw);
        if(textAnimator!=null)textAnimator.cancel();textIn=1;super.onDetachedFromWindow();
    }
}
