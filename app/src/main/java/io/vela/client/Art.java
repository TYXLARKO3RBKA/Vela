package io.vela.client;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.graphics.drawable.shapes.*;
import android.view.View;
import android.os.Build;
import static android.graphics.Color.*;

final class Art {
    final int bg,card,ink,muted,primary,onPrimary,soft,tint,edge,good,bad,seed;
    final boolean dark,peony;
    final float speed;
    static final String CORNERS="corners";
    static final String[] EDGES={"Чёткие","Мягкие","Круглые"};
    private static final float[] CURVES={.38f,1,1.5f};
    /** Every corner radius of the interface is multiplied by it. */
    final float curve;
    static int edges(App app){int n=app.prefs.getInt(CORNERS,1);return n>=0&&n<CURVES.length?n:1;}
    /** The palette made of the wallpaper, and its only colour. */
    static final int PAPER=12;
    static final String SEED="paperSeed";
    long ms(long raw){return Math.max(1,Math.round(raw/speed));}
    static int foreground(int bg){return Color.luminance(bg)>.179f?BLACK:WHITE;}
    final Context ctx;
    Art(Context c,App app){this(c,app,app.prefs.getInt("palette",4));}
    Art(Context c,App app,int type){this(c,app,type,app.prefs.getInt("mode",0),type==5?inks(app.prefs):null);}
    private static int[] inks(android.content.SharedPreferences p){
        int[] c={0xff101724,0xff1d283c,0xffa4caff,0xffedf5ff,0xff87eccf,0xffffa7a5};
        for(int i=0;i<6;i++)c[i]=p.getInt("ink"+i,c[i]);return c;
    }
    /** Colours of a style that is not in the settings yet. {@code inks} belong to palette 5. */
    Art(Context c,App app,int type,int mode,int[] inks){
        curve=CURVES[edges(app)];
        ctx=c;speed=Math.max(.1f,Math.min(5f,app.prefs.getInt("motion",10)/10f));
        boolean night=mode==2 || mode==0 && (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        // Custom colours do not depend on the light or dark mode. System bar icons and snow follow the real background.
        dark=type==5?Tint.light(inks[0])<.179:night;

        peony=type==4;
        int color=type==1?0xff006d65:type==2?0xff6650a4:0xff185daa;
        if(Build.VERSION.SDK_INT>=31 && type==3)color=c.getColor(android.R.color.system_accent1_600);
        switch(type){
            case 6:color=0xff356733;break;
            case 7:color=0xff815500;break;
            case 8:color=0xff00647a;break;
            case 9:color=0xffa23840;break;
            case 10:color=0xff4b545d;break;
            case 11:color=0xff4249ad;break;
            case PAPER:color=Tint.anchor(inks!=null&&inks[0]!=0?inks[0]:app.prefs.getInt(SEED,color));break;
        }
        if(type==5){
            bg=inks[0];card=inks[1];primary=inks[2];ink=inks[3];good=inks[4];bad=inks[5];
            seed=primary;onPrimary=foreground(primary);muted=mix(ink,card,.18f);
            soft=mix(card,primary,.20f);tint=mix(card,primary,.11f);edge=mix(card,ink,.18f);
            return;
        }
        if(peony) {
            seed=dark?0xffab8adc:0xff7c3654;
            bg=dark?0xff171122:0xffffe2ec;
            card=dark?0xff282039:0xfffff7fa;
            ink=dark?0xfff6eaff:0xff391625;
            muted=dark?0xffd0bedc:0xff775460;
            primary=dark?0xffd7b8ff:0xff703049;
            onPrimary=dark?0xff351f50:0xffffedf4;
            soft=dark?0xff483659:0xfff6c4d6;
            tint=dark?0xff362a46:0xffffdae7;
            edge=dark?0xff584765:0xffedc4d2;
            good=dark?0xff83e7c6:0xff126249;bad=dark?0xffffafa5:0xffad2949;
            return;
        }
        seed=color;
        bg=dark?mix(0xff0f1115,color,.075f):mix(WHITE,color,.048f);
        card=dark?mix(0xff1a1c20,color,.10f):WHITE;
        ink=dark?mix(0xfff1f3f8,color,.05f):mix(0xff15191d,color,.17f);
        muted=dark?mix(0xffc7c9d0,color,.09f):mix(0xff565c62,color,.18f);
        primary=dark?mix(WHITE,color,.37f):color;
        onPrimary=dark?mix(0xff05121f,color,.33f):WHITE;
        soft=dark?mix(0xff17191f,color,.40f):mix(WHITE,color,.135f);
        tint=dark?mix(card,color,.23f):mix(WHITE,color,.088f);
        edge=dark?mix(card,WHITE,.14f):mix(WHITE,color,.17f);
        good=dark?0xff80dfbb:0xff087651;bad=dark?0xffffb4ae:0xffb83732;
    }
    static int mix(int a,int b,float f){
        return rgb(Math.round(red(a)*(1-f)+red(b)*f),Math.round(green(a)*(1-f)+green(b)*f),Math.round(blue(a)*(1-f)+blue(b)*f));
    }
    int dp(float d){return Math.round(d*ctx.getResources().getDisplayMetrics().density);}
    /** Set when the interface is made of glass. Cards, soft buttons and accents then get another surface. */
    Glass glass;
    GradientDrawable plain(int color,float radius){return shaped(color,radius*curve);}
    private GradientDrawable shaped(int color,float radius){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;
    }
    Drawable round(int color,float radius){return round(color,radius,radius);}
    /** Upper and lower corners differ in a group of rows. */
    Drawable round(int color,float top,float bottom){
        top*=curve;bottom*=curve;
        if(glass!=null&&Color.alpha(color)==255){
            if(color==card)return glass.pane(Glass.CARD,color,top,bottom);
            if(color==soft)return glass.pane(Glass.SOFT,color,top,bottom);
            if(color==tint)return glass.pane(Glass.TINT,color,top,bottom);
            if(color==primary)return glass.pane(Glass.SOLID,color,top,bottom);
        }
        GradientDrawable g=shaped(color,top);
        if(top!=bottom){float t=dp(top),b=dp(bottom);g.setCornerRadii(new float[]{t,t,t,t,b,b,b,b});}
        return g;
    }
    Drawable ripple(int color,int radius){return ripple(color,radius,radius);}
    Drawable ripple(int color,float top,float bottom){
        GradientDrawable mask=plain(WHITE,top);float t=dp(top*curve),b=dp(bottom*curve);if(top!=bottom)mask.setCornerRadii(new float[]{t,t,t,t,b,b,b,b});
        return new RippleDrawable(android.content.res.ColorStateList.valueOf((primary&0x00ffffff)|0x2a000000),round(color,top,bottom),mask);
    }
    View icon(String kind,int color,int size){return new Mark(ctx,kind,color,dp(size));}
    static final class Mark extends View {
        final String key;final int fg,dimension;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path=new Path();
        Mark(Context c,String key,int fg,int size){
            super(c);this.key=key;this.fg=fg;dimension=size;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
        }
        void line(Canvas c,float... xy){
            path.reset();path.moveTo(xy[0],xy[1]);
            for(int i=2;i<xy.length;i+=2)path.lineTo(xy[i],xy[i+1]);
            c.drawPath(path,paint);
        }
        void box(Canvas c,float a,float b,float w,float h,float r){c.drawRoundRect(a,b,a+w,b+h,r,r,paint);}
        @Override protected void onDraw(Canvas c) {
            float s=Math.min(dimension,Math.min(getWidth(),getHeight()))/24f;
            c.translate((getWidth()-s*24)/2,(getHeight()-s*24)/2);c.scale(s,s);
            paint.setColor(fg);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.9f);
            switch(key){
                case "logo":
                    paint.setStyle(Paint.Style.FILL);path.reset();path.moveTo(12,1);path.quadTo(5,6,3,16);path.lineTo(12,16);path.close();c.drawPath(path,paint);
                    line(c,1,18,23,18,19.5f,22,5,22,1,18);
                    paint.setColor(mix(fg,0xffff9bc9,.68f));line(c,14,5,14,16,21,16,14,5);break;
                case "gear":
                    c.drawCircle(12,12,3,paint);path.reset();
                    for(int i=0;i<8;i++){
                        for(int j=0;j<4;j++){
                            double a=i*Math.PI/4+(j==0?-.26:j==1?-.15:j==2?.15:.26);
                            float r=j==1||j==2?10:7.9f;
                            float x=12+(float)Math.cos(a)*r,y=12+(float)Math.sin(a)*r;
                            if(i+j==0)path.moveTo(x,y);else path.lineTo(x,y);
                        }
                    }
                    path.close();c.drawPath(path,paint);break;
                case "power":paint.setStrokeWidth(2.2f);c.drawArc(3,3,21,21,-51,282,false,paint);line(c,12,2,12,12);break;
                case "plus":line(c,4.5f,12,19.5f,12);line(c,12,4.5f,12,19.5f);break;
                case "close":line(c,6,6,18,18);line(c,6,18,18,6);break;
                case "search":c.drawCircle(10.5f,10.5f,6.8f,paint);line(c,15.6f,15.6f,21,21);break;
                case "copy":box(c,8,8,13,13,2.6f);line(c,4.6f,15.6f,3.4f,14.6f,3.4f,5,5,3.4f,14.6f,3.4f,15.6f,4.6f);break;
                case "server":
                    box(c,2,3,20,7,2);box(c,2,14,20,7,2);line(c,6,6.5f,7,6.5f);line(c,6,17.5f,7,17.5f);break;
                case "globe":
                    c.drawCircle(12,12,9.3f,paint);c.drawOval(8.1f,2.7f,15.9f,21.3f,paint);line(c,3,12,21,12);break;
                case "check":paint.setStrokeWidth(2.4f);line(c,4,12,9.5f,17.5f,20.5f,6.5f);break;
                case "more":paint.setStyle(Paint.Style.FILL);for(int i=0;i<3;i++)c.drawCircle(12,5.5f+i*6.5f,1.8f,paint);break;
                case "ping":line(c,2,13,6.5f,13,10,4,14,20,17.5f,11,22,11);break;
                case "up":case "down":
                    if(key.equals("up"))c.rotate(180,12,12);line(c,12,3,12,20);line(c,5,13,12,20,19,13);break;
                case "next":line(c,9,6,15,12,9,18);break;
                case "paste":
                    box(c,4,4.5f,16,17,3);paint.setStyle(Paint.Style.FILL);box(c,8,2,8,5,1.6f);paint.setStyle(Paint.Style.STROKE);
                    line(c,8,12,16,12);line(c,8,16,13,16);break;
                case "qr":
                    box(c,3,3,6,6,1);box(c,15,3,6,6,1);box(c,3,15,6,6,1);line(c,15,16,15,14,18,14);line(c,21,15,21,19,18,19,18,21);line(c,14,20,14,21);break;
                case "file":line(c,5,2.5f,14,2.5f,19,7.5f,19,21.5f,5,21.5f,5,2.5f);line(c,13,3,13,9,19,9);line(c,9,13,15,13);line(c,9,17,13,17);break;
                case "refresh":c.drawArc(3,3,21,21,5,298,false,paint);line(c,19,3,19,7,14,7);break;
                case "trash":line(c,3,6,21,6);box(c,9,2,6,4,1.6f);line(c,6,6,7,21,17,21,18,6);line(c,10,10,10,16);line(c,14,10,14,16);break;
                case "edit":line(c,3,21,4,16,17,3,21,7,8,20,3,21);line(c,14,6,18,10);break;
                case "moon":path.reset();path.moveTo(11,2.8f);path.cubicTo(-1,4,1,22,13,21);path.quadTo(19,20,21,13);path.cubicTo(14,17,7,9,11,2.8f);c.drawPath(path,paint);break;
                case "palette":
                    c.drawCircle(10,9,6.6f,paint);c.drawCircle(15,14,6.6f,paint);break;
                case "apps":for(int i=0;i<4;i++)box(c,3+10*(i%2),3+10*(i/2),7.6f,7.6f,1.8f);break;
                case "shield":
                    path.reset();path.moveTo(12,2);path.lineTo(21,5.5f);path.lineTo(21,10);
                    path.quadTo(21,18,12,22);path.quadTo(3,18,3,10);path.lineTo(3,5.5f);
                    path.close();c.drawPath(path,paint);line(c,8,11.8f,10.8f,14.4f,16.3f,9);break;
                case "bolt":line(c,14,2,4,14,11,14,10,22,20,10,13,10,14,2);break;
                case "person":c.drawCircle(12,7.5f,4,paint);path.reset();path.moveTo(4,21);path.cubicTo(4,12,20,12,20,21);c.drawPath(path,paint);break;
                case "drop":path.reset();path.moveTo(12,2.4f);path.cubicTo(16.5f,8,19,11,19,14.8f);path.cubicTo(19,19,16,21.8f,12,21.8f);path.cubicTo(8,21.8f,5,19,5,14.8f);path.cubicTo(5,11,7.5f,8,12,2.4f);path.close();c.drawPath(path,paint);
                    c.drawArc(8.2f,11,15.8f,18.6f,25,65,false,paint);break;
                case "dock":box(c,2,8,20,9,4.5f);paint.setStyle(Paint.Style.FILL);box(c,4.6f,10.6f,7.6f,3.8f,1.9f);c.drawCircle(15.6f,12.5f,1.2f,paint);c.drawCircle(19,12.5f,1.2f,paint);break;
                case "haze":c.drawCircle(12,12,3.1f,paint);paint.setStyle(Paint.Style.FILL);for(int i=0;i<10;i++){double z=i*Math.PI/5;c.drawCircle(12+7*(float)Math.cos(z),12+7*(float)Math.sin(z),1.35f,paint);c.drawCircle(12+10.2f*(float)Math.cos(z+.31),12+10.2f*(float)Math.sin(z+.31),.75f,paint);}break;
                case "tiles":box(c,2.6f,3,11,8,2);box(c,16.4f,3,5,8,2);box(c,2.6f,14,5,7.4f,2);box(c,10.4f,14,11,7.4f,2);break;
                case "info":c.drawCircle(12,12,9,paint);line(c,12,11,12,16.5f);c.drawPoint(12,7.5f,paint);break;
                case "link":c.rotate(-45,12,12);c.drawArc(1,7,12,17,68,224,false,paint);c.drawArc(12,7,23,17,248,224,false,paint);line(c,8,12,16,12);break;
            }
        }
    }

}
