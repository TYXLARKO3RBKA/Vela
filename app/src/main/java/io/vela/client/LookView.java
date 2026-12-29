package io.vela.client;

import android.graphics.*;
import android.view.View;
import java.util.*;

/** A small drawing of the home screen in a given style. It shows places and colours, not real data. */
final class LookView extends View {
    static final int WIDE=412,HIGH=880;
    private final Art a;private final Map<String,Board.Spot> spots;private final int shape,clock,badge;private final boolean papered,ice,dock;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);private final Path path=new Path();
    LookView(Art art,Map<String,Object> look){
        super(art.ctx);a=art;Object board=look.get(Looks.BOARD);
        Map<String,Board.Spot> own=board==null?null:Board.read((String)board);spots=own==null?usual():own;
        shape=number(look,"full.shape");clock=number(look,"home.clock");badge=number(look,"home.badge");papered=number(look,Backdrop.MODE)!=Backdrop.OFF;
        ice=number(look,Glass.ON)==1;dock=number(look,Glass.DOCK)==1;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    static int number(Map<String,Object> m,String key){Object v=m.get(key);return v instanceof Integer?(Integer)v:0;}
    /** The usual order of the full mode. */
    private static Map<String,Board.Spot> usual(){
        int[][] at={{500,0},{500,0},{500,637},{500,460},{500,555},{500,358},{500,401},{93,207},{907,207},{500,147}};
        Map<String,Board.Spot> m=new LinkedHashMap<>();
        for(int i=0;i<Board.KEYS.length;i++)m.put(Board.KEYS[i],new Board.Spot(at[i][0],at[i][1],100,!Board.KEYS[i].equals("graph")&&!Board.KEYS[i].equals("mate")));
        return m;
    }
    private float d(float n){return a.dp(100)/100f*n;}
    private void fill(int color){pen.setShader(null);pen.setStyle(Paint.Style.FILL);pen.setColor(color);}
    private void box(Canvas c,float x,float y,float w,float h,float r,int color){fill(color);c.drawRoundRect(d(x),d(y),d(x+w),d(y+h),d(r),d(r),pen);}
    /** A card. With glass the wallpaper shines through and the edge is bright. */
    private void card(Canvas c,float x,float y,float w,float h,float r,int color){
        if(!ice){box(c,x,y,w,h,r,color);return;}
        fill(color);pen.setAlpha(a.dark?150:165);c.drawRoundRect(d(x),d(y),d(x+w),d(y+h),d(r),d(r),pen);
        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(d(2));pen.setColor(0xffffffff);pen.setAlpha(a.dark?95:235);c.drawRoundRect(d(x+1),d(y+1),d(x+w-1),d(y+h-1),d(r),d(r),pen);
    }
    private void key(Canvas c,float x,float y,float size,int color,boolean refresh){
        pen.setShader(null);pen.setStyle(Paint.Style.STROKE);pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeWidth(d(size*.13f));pen.setColor(color);float r=size*.42f;
        if(refresh)c.drawArc(d(x-r),d(y-r),d(x+r),d(y+r),10,290,false,pen);
        else{path.reset();path.moveTo(d(x-r*1.2f),d(y));path.lineTo(d(x-r*.5f),d(y));path.lineTo(d(x-r*.1f),d(y-r));path.lineTo(d(x+r*.4f),d(y+r));path.lineTo(d(x+r*.7f),d(y));path.lineTo(d(x+r*1.2f),d(y));c.drawPath(path,pen);}
    }
    private void sign(Canvas c,float x,float y,float r,int back,int front){
        dot(c,x,y,r,back);pen.setStyle(Paint.Style.STROKE);pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeWidth(d(r*.15f));pen.setColor(front);float g=r*.42f;
        c.drawArc(d(x-g),d(y-g*.9f),d(x+g),d(y+g*1.1f),-50,280,false,pen);c.drawLine(d(x),d(y-g*1.1f),d(x),d(y-g*.1f),pen);
    }
    /** A stretched block. The numbers are thousandths of the width and dp, as on the real screen. */
    private void tile(Canvas c,String key,float l,float y,float w,float h){
        switch(key){
            case "refresh":case "ping":card(c,l,y,w,h,26,a.card);key(c,l+w/2,y+h/2,30,a.primary,key.equals("refresh"));break;
            case "stats":{
                card(c,l,y,w,h,24,a.card);boolean tall=h>w*.8f;
                for(int i=0;i<3;i++){float x=tall?l+w/2:l+w*(i+.5f)/3,m=tall?y+h*(i+.5f)/3:y+h/2;box(c,x-22,m-18,44,8,4,a.muted);box(c,x-27,m+2,54,15,6,a.ink);if(tall&&i>0)box(c,l+18,y+h*i/3,w-36,1.5f,0,a.edge);}
                break;
            }
            case "list":{
                card(c,l,y,w,h,26,a.card);int n=h<118?1:Math.max(1,(int)((h-52)/54));
                for(int i=0;i<n;i++){float m=y+(h<118?h/2:34+i*54);if(i==0&&h>=118)box(c,l+6,m-26,w-12,52,20,Art.mix(a.card,a.primary,.3f));dot(c,l+34,m,18,i==0?a.primary:a.tint);box(c,l+64,m-12,Math.min(110,w-90)-i%2*22,11,5,a.ink);box(c,l+64,m+6,Math.min(64,w-100),8,4,a.muted);}
                if(h>=118)box(c,l+w/2-44,y+h-26,88,10,5,a.primary);
                break;
            }
            case "graph":{
                card(c,l,y,w,h,20,a.card);
                for(int line=0;line<2;line++){path.reset();for(int i=0;i<=20;i++){float x=l+16+(w-32)*i/20,m=y+h-14-(float)Math.abs(Math.sin(i*.7+line*2)*Math.sin(i*.23+line))*(h-44)*(line==0?1:.5f);if(i==0)path.moveTo(d(x),d(m));else path.lineTo(d(x),d(m));}pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(d(3));pen.setColor(line==0?a.primary:a.good);c.drawPath(path,pen);}
                break;
            }
            case "power":{
                box(c,l,y,w,h,27,a.primary);float r=Math.min(31,Math.min(w,h)*.21f);
                if(h>=112){sign(c,l+16+r,y+16+r,r,a.onPrimary,a.primary);words(c,tr(),l+18,y+h-38,21,a.onPrimary,false);box(c,l+18,y+h-26,w*.5f,9,4,Art.mix(a.onPrimary,a.primary,.25f));}
                else sign(c,l+w/2,y+h/2,Math.min(w,h)*.36f,a.onPrimary,a.primary);
                break;
            }
        }
    }
    private void dot(Canvas c,float x,float y,float r,int color){fill(color);c.drawCircle(d(x),d(y),d(r),pen);}
    private void words(Canvas c,String s,float x,float y,float size,int color,boolean middle){
        fill(color);pen.setTypeface(Fonts.medium);pen.setTextSize(d(size));pen.setTextAlign(middle?Paint.Align.CENTER:Paint.Align.LEFT);c.drawText(s,d(x),d(y),pen);
    }
    private void flower(Canvas c,float x,float y,float r,int kind,int color){
        fill(color);
        if(kind==1){c.drawCircle(d(x),d(y),d(r),pen);return;}
        if(kind==2){c.drawRoundRect(d(x-r*.9f),d(y-r*.9f),d(x+r*.9f),d(y+r*.9f),d(r*.5f),d(r*.5f),pen);return;}
        path.reset();
        if(kind>Power.TILE){Power.outline(path,kind);c.save();c.translate(d(x),d(y));c.scale(d(r/79),d(r/79));c.drawPath(path,pen);c.restore();return;}
        for(int i=0;i<=120;i++){double z=i*Math.PI/60,q=r*(1+.06*Math.cos(z*12));float px=d((float)(x+q*Math.cos(z))),py=d((float)(y+q*Math.sin(z)));if(i==0)path.moveTo(px,py);else path.lineTo(px,py);}
        path.close();c.drawPath(path,pen);
    }
    @Override protected void onMeasure(int ws,int hs){setMeasuredDimension(a.dp(WIDE),a.dp(HIGH));}
    @Override protected void onDraw(Canvas c){
        words(c,"Vela",62,46,27,a.ink,false);dot(c,38,37,13,a.primary);
        for(int i=0;i<3;i++){if(i==2)dot(c,374,37,22,a.primary);else card(c,252+i*50,15,44,44,22,a.card);}
        float left=16,width=WIDE-32,top=69;int word=papered?a.ink:a.primary;
        for(String key:Board.KEYS){
            Board.Spot p=spots.get(key);if(!p.shown||key.equals("graph")&&!p.tile())continue;
            float x=left+width*p.x/1000f,y=top+p.y,k=p.size/100f;
            if(p.tile()&&!key.equals("mate")&&!key.equals("landscape")&&!key.equals("status")&&!key.equals("server")){float w=width*p.w/1000;tile(c,key,x-w/2,y,w,p.h);continue;}
            switch(key){
                case "landscape":{
                    float w=width*k,l=x-w/2;box(c,l,y,w,147,28,Art.mix(a.seed,0xff14101f,.45f));
                    c.save();path.reset();path.addRoundRect(d(l),d(y),d(l+w),d(y+147),d(28),d(28),Path.Direction.CW);c.clipPath(path);
                    for(int i=0;i<2;i++){
                        path.reset();path.moveTo(d(l),d(y+147));
                        for(int j=0;j<=12;j++)path.lineTo(d(l+w*j/12),d((float)(y+88+i*26+14*Math.sin(j*1.3+i*2)+7*Math.sin(j*2.9+i))));
                        path.lineTo(d(l+w),d(y+147));path.close();fill(Art.mix(a.seed,0xff0c0a14,.62f+.16f*i));c.drawPath(path,pen);
                    }
                    c.restore();int light=Art.mix(a.primary,Color.WHITE,.85f);
                    box(c,l+22,y+30,96,10,5,Art.mix(light,a.seed,.25f));box(c,l+22,y+54,70,20,8,light);
                    if(clock==1)words(c,"14:26",l+w-122,y+88,38,light,false);
                    else if(clock==0){words(c,"14",l+w-86,y+66,54,light,false);words(c,"26",l+w-86,y+120,54,Art.mix(light,a.seed,.35f),false);}
                    break;
                }
                case "mate":{
                    box(c,x-width*k/2,y+54,width*k,18,8,Art.mix(a.bg,a.primary,.4f));box(c,x-34,y+44,70,16,8,0xff8b5a3c);box(c,x-20,y+22,22,22,3,a.primary);
                    path.reset();path.moveTo(d(x+12),d(y+4));path.lineTo(d(x+36),d(y+42));path.lineTo(d(x+12),d(y+42));path.close();fill(Color.WHITE);c.drawPath(path,pen);break;
                }
                case "stats":{
                    float w=width*k,l=x-w/2;card(c,l,y,w,78,24,a.card);
                    for(int i=0;i<3;i++){float m=l+w*(i+.5f)/3;box(c,m-22,y+19,44,8,4,a.muted);box(c,m-27,y+41,54,15,6,a.ink);}
                    break;
                }
                case "list":{
                    float w=width*k,l=x-w/2;card(c,l,y,w,70,24,a.card);dot(c,l+38,y+35,20,a.tint);box(c,l+72,y+20,120,12,5,a.ink);box(c,l+72,y+41,92,8,4,a.muted);break;
                }
                case "status":words(c,tr(),x,y+27,Math.min(27,27*(float)Math.sqrt(k)*1.05f),a.ink,true);break;
                case "server":box(c,x-86*k,y,172*k,40*k,20*k,a.soft);box(c,x-58*k,y+14*k,104*k,12*k,5*k,a.primary);break;
                case "refresh":case "ping":dot(c,x,y+36*k,31*k,a.soft);dot(c,x,y+36*k,11*k,a.primary);box(c,x-24*k,y+76*k,48*k,8*k,4*k,word);break;
                default:{
                    float r=79*k,m=y+106*k;flower(c,x,m,r,shape,a.primary);
                    pen.setStyle(Paint.Style.STROKE);pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeWidth(d(10*k));pen.setColor(a.onPrimary);
                    c.drawArc(d(x-29*k),d(m-29*k),d(x+29*k),d(m+29*k),-50,280,false,pen);c.drawLine(d(x),d(m-37*k),d(x),d(m-6*k),pen);
                    if(badge!=2)box(c,x+48*k,m-88*k,52*k,28*k,14*k,Art.mix(a.good,0xff080e17,.62f));
                }
            }
        }
        if(dock){
            card(c,82,HIGH-72,248,60,30,a.card);fill(a.primary);pen.setAlpha(70);c.drawRoundRect(d(88),d(HIGH-66),d(216),d(HIGH-18),d(24),d(24),pen);
            dot(c,112,HIGH-42,10,a.primary);box(c,130,HIGH-47,70,10,5,a.primary);dot(c,246,HIGH-42,9,a.muted);dot(c,298,HIGH-42,9,a.muted);return;
        }
        box(c,0,HIGH-72,WIDE,90,28,a.card);
        for(int i=0;i<3;i++){float m=WIDE*(i+.5f)/3;if(i==0)box(c,m-32,HIGH-62,64,32,16,a.soft);dot(c,m,HIGH-46,9,i==0?a.primary:a.muted);box(c,m-26,HIGH-24,52,8,4,i==0?a.primary:a.muted);}
    }
    private String tr(){return ((App)a.ctx.getApplicationContext()).prefs.getBoolean("en",false)?Lang.english("Подключено"):"Подключено";}
}
