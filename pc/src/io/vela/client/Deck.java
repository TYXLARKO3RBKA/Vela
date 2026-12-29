package io.vela.client;

import android.animation.ValueAnimator;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import android.graphics.Path;
import java.nio.file.Files;
import java.util.*;

/** The home screen of a wide window: one panel of three columns. A narrow window keeps the screen of the phone. */
final class Deck implements Host.Panel {
    static final String KEY="pcDeck";
    static final int WIDE=760,HIGH=400;
    private static final int F=-1,W=-2,MOST=790;
    /** A low window, as one half or a quarter of a screen, gets the same panel with smaller parts. */
    static boolean low(){return Resources.CONFIG.screenHeightDp<640;}
    private final boolean low=low();
    private final int GAP=low?8:12,EDGE=low?8:16;
    private int pick(int usual,int small){return low?small:usual;}
    private static final int[] DOTS={4,1,2,7,8,9};
    private final Main m;private final App app;private final Art a;
    private final LinearLayout panel;
    private final long[][] now=new long[2][3];
    private TextView ping,place,note,hours,minutes,date,hello,fetch,song,line;
    private Gauge delay,down,up;private Sign play;

    static boolean on(App app){return app.prefs.getBoolean(KEY,true);}
    static boolean room(){Configuration c=Resources.CONFIG;return c.screenWidthDp>=WIDE&&c.screenHeightDp>=HIGH;}
    static boolean fits(Main m){
        App app=m.app;return room()&&on(app)&&!m.minimal()&&!m.simple()&&!app.locked&&app.data.current()!=null;
    }

    Deck(Main main,LinearLayout body){
        m=main;app=m.app;a=m.a;
        panel=new LinearLayout(m){
            @Override protected void onMeasure(int ws,int hs){
                // The page scrolls, so the free height is taken from the window and not from the parent.
                int free=Resources.CONFIG.screenHeightDp-2*EDGE;super.onMeasure(ws,MeasureSpec.makeMeasureSpec(m.d(Math.min(MOST,free)),MeasureSpec.EXACTLY));
            }
        };
        int tone=Art.mix(a.bg,a.card,.35f);
        GradientDrawable back=a.plain(tone&0xffffff|(a.glass==null?0xd9:0x6b)<<24,34);back.setStroke(Math.max(1,m.d(1)),a.edge&0xffffff|0x80<<24);
        panel.setBackground(back);m.pad(panel,GAP,GAP,GAP,GAP);
        column(left(),1);m.space(panel,GAP);column(middle(),1.08f);m.space(panel,GAP);column(right(),1);
        m.pad(body,EDGE,EDGE,EDGE,EDGE);body.setGravity(Gravity.CENTER);m.fill(body,panel);
    }
    private void column(View v,float weight){m.add(panel,v,0,F,weight);}
    /** The free height comes from the window, so a new height must reach the panel. */
    @Override public void resized(){panel.forceLayout();}
    private LinearLayout card(int l,int t,int r,int b){LinearLayout c=m.col();c.setBackground(a.round(a.card,24));m.pad(c,l,t,r,b);return c;}
    private TextView word(String s,float size,int color,Typeface face){TextView t=m.label(s,size,color,true);t.setTypeface(face);return t;}
    private static TextView middle(TextView t){t.setGravity(Gravity.CENTER);return t;}
    private String tr(String s){return m.tr(s);}
    private boolean english(){return app.prefs.getBoolean("en",false);}

    // ---- Left: the server, the computer and the sailor -------------------------
    private LinearLayout left(){
        LinearLayout c=m.col();

        LinearLayout air=m.row();air.setBackground(a.ripple(a.card,24));m.pad(air,18,0,16,0);
        ping=word("—",28,a.primary,Fonts.heavy);m.fit(ping,17,28);ping.setGravity(Gravity.CENTER_VERTICAL);m.add(air,ping,0,44,1);
        m.space(air,8);m.add(air,a.icon("ping",a.primary,24),26,26);m.space(air,15);
        View rule=new View(m);rule.setBackgroundColor(a.edge);air.addView(rule,new LinearLayout.LayoutParams(Math.max(1,m.d(1)),m.d(pick(46,42))));m.space(air,pick(15,11));
        LinearLayout words=m.col();place=m.label("",15,a.ink,true);m.fill(words,place);m.space(words,3);
        note=m.label("",12.5f,a.muted,false);m.fill(words,note);m.space(words,3);
        Vault.Entry e=app.data.current();Vault.Entry in=m.chained()?app.data.entries.get(app.data.hop):null;
        // The first server of a chain is easy to forget, and everything depends on it.
        m.fill(words,m.label(in==null?e.p.protocol+" · "+e.p.transport:tr("через")+" "+Main.split(in)[1],12.5f,in==null?a.muted:a.primary,false));m.add(air,words,0,W,1.35f);
        m.action(air,"Проверить пинг",()->m.checkOne(app.data.current()));m.add(c,air,F,pick(92,72));m.space(c,GAP);

        LinearLayout box=card(16,pick(13,9),16,pick(14,9)),head=m.row();
        TextView prompt=middle(word(">",14,a.onPrimary,Fonts.heavy));prompt.setBackground(a.round(a.primary,8));m.add(head,prompt,24,24);m.space(head,9);
        m.add(head,m.label("velafetch.sh",13,a.muted,true),W,W);m.fill(box,head);m.space(box,pick(9,3));
        LinearLayout info=m.row();LinearLayout sign=m.col();sign.setGravity(Gravity.CENTER);m.add(sign,a.icon("logo",a.primary,pick(72,54)),pick(78,58),pick(78,58));m.add(info,sign,0,F,.8f);m.space(info,8);
        fetch=m.text("",pick(13,12),a.ink,false);fetch.setLineSpacing(m.d(pick(5,2)),1);fetch.setMaxLines(4);fetch.setEllipsize(android.text.TextUtils.TruncateAt.END);
        m.add(info,fetch,0,W,1.2f);m.add(box,info,F,pick(88,68));m.space(box,pick(9,4));
        LinearLayout dots=m.row();dots.setGravity(Gravity.CENTER);int chosen=app.prefs.getInt("palette",4);
        for(int i:DOTS){
            int tone=new Art(m,app,i).primary;View dot=new View(m);GradientDrawable d=a.plain(tone,30);d.setCornerRadius(m.d(12));if(i==chosen)d.setStroke(m.d(2.5f),a.ink);dot.setBackground(d);
            m.action(dot,App.PALETTES[i],()->{app.prefs.edit().putInt("palette",i).apply();Quick.update(app);m.recreate();});
            m.add(dots,dot,22,22);if(i!=DOTS[DOTS.length-1])m.space(dots,11);
        }
        m.add(box,dots,F,24);m.fill(c,box);m.space(c,GAP);

        // The sailor plays the part of a cover, the buttons below the name change the server.
        FrameLayout tape=new FrameLayout(m);tape.setBackground(a.round(a.card,24));tape.setClipToOutline(true);
        tape.setOutlineProvider(new ViewOutlineProvider(){public void getOutline(View v,Outline o){o.setRoundRect(0,0,v.getWidth(),v.getHeight(),m.d(24*a.curve));}});
        LinearLayout over=m.col();m.pad(over,14,pick(16,9),14,0);
        song=middle(word("",19,a.ink,Fonts.heavy));m.fit(song,13,19);m.add(over,song,F,26);line=middle(m.label("",13,a.muted,false));m.add(over,line,F,pick(20,17));m.space(over,pick(9,4));
        LinearLayout keys=m.row();keys.setGravity(Gravity.CENTER);
        m.add(keys,key("prev","Предыдущий сервер",()->step(-1)),42,42);m.space(keys,10);
        play=new Sign(m,"play",a.onPrimary);play.setBackground(a.ripple(a.primary,22));m.action(play,"Подключить",m::primaryAction);m.add(keys,play,68,44);m.space(keys,10);
        m.add(keys,key("skip","Следующий сервер",()->step(1)),42,42);m.add(over,keys,F,46);
        if(m.mate!=null){
            FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(F,F,Gravity.BOTTOM);p.topMargin=m.d(pick(122,104));m.mate.corner=0;
            // On a high screen he stays small and gets more sky.
            FrameLayout sea=new FrameLayout(m){@Override protected void onMeasure(int ws,int hs){
                int h=MeasureSpec.getSize(hs);((LayoutParams)m.mate.getLayoutParams()).height=Math.min(h,m.d(168));super.onMeasure(ws,hs);
            }};
            sea.addView(m.mate,new FrameLayout.LayoutParams(F,F,Gravity.BOTTOM));tape.addView(sea,p);
        }
        tape.addView(over,new FrameLayout.LayoutParams(F,W,Gravity.TOP));m.add(c,tape,F,0,1);return c;
    }
    private View key(String icon,String name,Runnable job){Sign s=new Sign(m,icon,a.ink);s.setBackground(a.ripple(a.soft,22));m.action(s,name,job);return s;}
    /** The next usable server in the order of the list. */
    private void step(int way){
        List<Vault.Entry> all=new ArrayList<>();for(Vault.Entry e:app.data.entries.values())if(!e.p.blocked)all.add(e);
        if(all.size()<2){app.message("Другого сервера пока нет");return;}
        m.select(all.get(Math.floorMod(all.indexOf(app.data.current())+way,all.size())));
    }

    // ---- Middle: the clock and the button --------------------------------------
    private LinearLayout middle(){
        LinearLayout c=m.col();c.setGravity(Gravity.CENTER_HORIZONTAL);m.pad(c,6,pick(10,2),6,pick(4,0));
        LinearLayout clock=m.row();clock.setGravity(Gravity.CENTER);
        hours=word("",pick(62,46),a.primary,Fonts.medium);minutes=word("",pick(62,46),m.papered()?a.ink:Art.mix(a.ink,a.primary,.35f),Fonts.medium);
        for(TextView t:new TextView[]{hours,minutes})t.setLetterSpacing(-.02f);
        m.add(clock,hours,W,W);m.space(clock,9);m.add(clock,minutes,W,W);m.add(c,clock,F,pick(70,52));
        date=middle(word("",13,m.papered()?a.ink:a.muted,Fonts.medium));date.setLetterSpacing(.09f);m.add(c,date,F,pick(20,17));m.space(c,pick(6,2));
        if(m.power.flat()){m.spring(c);m.add(c,m.power,F,pick(132,112));m.spring(c);}else{
            FrameLayout seat=new FrameLayout(m){@Override protected void onMeasure(int ws,int hs){
                m.power.getLayoutParams().height=Math.min(MeasureSpec.getSize(hs),m.d(286));super.onMeasure(ws,hs);
            }};
            seat.addView(m.power,new FrameLayout.LayoutParams(F,F,Gravity.CENTER));m.add(c,seat,F,0,1);
        }
        m.space(c,pick(4,0));m.add(c,m.title=m.stateTitle(),F,pick(34,30));if(low)m.fit(m.title,15,21);if(m.power.flat())m.title.setVisibility(View.GONE);
        m.hint=m.text("",13,a.bad,false);m.hint.setGravity(Gravity.CENTER);m.hint.setMaxLines(pick(4,2));m.noteBox();m.fill(c,m.hint);m.space(c,pick(7,4));
        m.add(c,m.chip(),W,pick(40,38));m.space(c,pick(9,5));
        LinearLayout hi=m.row();hi.setBackground(a.ripple(a.card,18));m.pad(hi,14,0,15,0);m.add(hi,a.icon("moon",a.primary,15),16,16);m.space(hi,8);
        hello=m.label("",13,a.ink,true);hello.setGravity(Gravity.CENTER_VERTICAL);m.add(hi,hello,W,pick(34,29));m.action(hi,"Изменить имя",m::editNick);m.add(c,hi,W,pick(34,29));m.space(c,pick(9,3));
        LinearLayout tools=m.row();tools.setGravity(Gravity.CENTER);
        String[] icons={"server","plus","shield","palette","dock","gear"},names={"Серверы","Добавить","Защита при обрыве","Интерфейс","Мини-окно","Настройки"};
        Runnable[] jobs={()->m.page(1),m::addPanel,m::guardPanel,m::stylePanel,()->Desk.mini(true),()->m.page(2)};
        for(int i=0;i<icons.length;i++){if(i>0)m.space(tools,low?3:5);m.add(tools,m.circle(icons[i],names[i],m.papered()?a.ink:a.primary,Color.TRANSPARENT,jobs[i]),42,42);}
        m.add(c,tools,F,pick(44,40));return c;
    }

    // ---- Right: numbers, servers and the graph ---------------------------------
    private LinearLayout right(){
        LinearLayout c=m.col();
        LinearLayout three=m.row();three.setBackground(a.round(a.card,24));m.pad(three,10,pick(10,7),10,pick(10,7));
        int rose=a.dark?0xffff6fa5:0xffd0326f,grey=a.muted;
        delay=new Gauge(5,"ping",a.primary);down=new Gauge(4,"down",Art.mix(a.primary,rose,.7f));up=new Gauge(6,"up",Art.mix(a.primary,grey,.75f));
        m.action(delay,"Проверить пинг",()->m.measureAll());m.action(down,"Скорость приёма",m::sessionPanel);m.action(up,"Скорость отдачи",m::sessionPanel);
        for(Gauge g:new Gauge[]{delay,down,up})m.add(three,g,0,F,1);
        m.add(c,three,F,pick(112,92));
        m.news=m.col();m.fill(c,m.news);m.space(c,GAP);
        m.add(c,m.listBox(m.shortcutCard()),F,0,1);
        if(!app.lite()){
            m.graph=new Charts.Speed(m);m.action(m.graph,"Тест скорости",m::speedMenu);m.graph.keep(true);m.space(c,GAP);m.add(c,m.graph,F,pick(96,76));
        }
        m.news();return c;
    }

    // ---- What changes while the window is open ---------------------------------
    private static void put(TextView t,String s){if(!s.contentEquals(t.getText()))t.setText(s);}
    @Override public void tick(){
        Vault.Entry e=app.data.current();if(e==null)return;
        boolean running=app.started!=0,en=english();Calendar t=Calendar.getInstance();Locale l=en?Locale.ENGLISH:Locale.forLanguageTag("ru");
        String wait=app.state==App.VERIFY?"…":tr(app.delay(e.id));Long ms=app.ping.get(e.id);
        put(ping,wait);place.setTextColor(a.ink);put(place,Main.split(e)[1]);put(note,m.title.getText().toString());
        put(hours,String.format(Locale.ROOT,"%02d",t.get(Calendar.HOUR_OF_DAY)));put(minutes,String.format(Locale.ROOT,"%02d",t.get(Calendar.MINUTE)));
        put(date,(t.getDisplayName(Calendar.DAY_OF_WEEK,Calendar.LONG,l)+" • "+new java.text.SimpleDateFormat("d MMMM",l).format(t.getTime())).toUpperCase(l));
        HomeStyle style=new HomeStyle(a,app.prefs);String hi=style.message(t.get(Calendar.HOUR_OF_DAY)),who=style.hideName?"":m.nick();
        put(hello,hi.isEmpty()&&who.isEmpty()?"Vela":(hi+" "+who).trim());
        put(fetch,"OS : "+SYSTEM+"\nWM : "+SHELL+"\nUSER : "+(who.isEmpty()?"—":who)+"\nVPN : "+(running?app.elapsed():tr("выключен")));
        put(song,Main.split(e)[1]);put(line,running?app.elapsed():tr(near(e)));
        play.show(app.state==App.OFF||app.state==App.PAUSED?"play":"pause");play.setContentDescription(m.power.getContentDescription());
        now[0][1]=now[1][1]=0;if(running)app.flow.fill(now,android.os.SystemClock.elapsedRealtime());
        boolean bits=app.prefs.getBoolean(Rate.BITS,true);
        delay.show(ms==null||ms<0?"—":wait,ms==null||ms<0?.06f:Math.max(.12f,1-ms/420f));
        long in=running?now[0][2]:0,out=running?now[1][2]:0;
        down.show(Rate.label(in,bits,en),fill(in));up.show(Rate.label(out,bits,en),fill(out));
    }
    private String near(Vault.Entry e){return e.source.isEmpty()?"Свой сервер":app.data.feedNames.getOrDefault(e.source,"Подписка");}
    /** A few kilobytes are seen at the bottom, 100 Mbit/s fills the shape. */
    static float fill(long speed){return speed<=0?.06f:Math.min(1,.1f+.9f*(float)(Math.log1p(speed/2048d)/Math.log1p(12.5e6/2048)));}

    private static final String SYSTEM=system(),SHELL=shell();
    private static String system(){
        if(!Session.WINDOWS)try{
            for(String s:Files.readAllLines(java.nio.file.Path.of("/etc/os-release")))if(s.startsWith("NAME="))return clean(s.substring(5).replace("\"",""));
        }catch(java.io.IOException|RuntimeException none){}
        return clean(System.getProperty("os.name","—"));
    }
    private static String shell(){
        if(Session.WINDOWS)return "Explorer";
        String s=System.getenv("XDG_CURRENT_DESKTOP");return s==null||s.isBlank()?"—":clean(s.substring(s.lastIndexOf(':')+1));
    }
    private static String clean(String s){s=s.replaceAll("\\p{Cntrl}","").trim();return s.isEmpty()?"—":s.length()>22?s.substring(0,22):s;}

    /** The signs of a player. */
    static final class Sign extends View {
        private String kind;private final int color;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final Path path=new Path();
        Sign(Main m,String kind,int color){super(m);this.kind=kind;this.color=color;}
        void show(String k){if(!k.equals(kind)){kind=k;invalidate();}}
        private void arrow(Canvas c,float x,float y,float r){path.rewind();path.moveTo(x-r*.62f,y-r);path.lineTo(x+r*.95f,y);path.lineTo(x-r*.62f,y+r);path.close();c.drawPath(path,p);}
        @Override protected void onDraw(Canvas c){
            float d=dp(1),x=getWidth()/2f,y=getHeight()/2f;p.setColor(color);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(2*d);p.setStyle(Paint.Style.FILL);
            if(kind.equals("play"))arrow(c,x,y,7*d);
            else if(kind.equals("pause")){c.drawRoundRect(x-6*d,y-7*d,x-1.8f*d,y+7*d,1.6f*d,1.6f*d,p);c.drawRoundRect(x+1.8f*d,y-7*d,x+6*d,y+7*d,1.6f*d,1.6f*d,p);}
            else{c.save();if(kind.equals("prev"))c.scale(-1,1,x,y);arrow(c,x-1.5f*d,y,5.4f*d);c.drawRoundRect(x+4.2f*d,y-5.6f*d,x+6.4f*d,y+5.6f*d,1*d,1*d,p);c.restore();}
        }
    }

    /** A shape that fills with a liquid. The surface moves only while the level changes. */
    final class Gauge extends View {
        private final int sides,color;private final String icon;private final View mark;
        private final Path shape=new Path(),wave=new Path();private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private String text="";private float level=.06f,from,goal=.06f,phase;private ValueAnimator flow;
        Gauge(int sides,String icon,int color){super(m);this.sides=sides;this.icon=icon;this.color=color;mark=a.icon(icon,a.ink,20);}
        void show(String s,float to){
            if(!s.equals(text)){text=s;invalidate();}
            if(Math.abs(to-goal)<.004f)return;
            goal=to;if(flow!=null)flow.cancel();
            if(app.lite()||!ValueAnimator.areAnimatorsEnabled()||!isShown()){level=to;invalidate();return;}
            from=level;float start=phase;flow=ValueAnimator.ofFloat(0,1);flow.setDuration(a.ms(900));
            flow.addUpdateListener(v->{float t=(float)v.getAnimatedValue();level=from+(goal-from)*t;phase=start+t*4;invalidate();});flow.start();
        }
        @Override protected void onDetachedFromWindow(){if(flow!=null)flow.cancel();level=goal;super.onDetachedFromWindow();}
        /** Corners are cut and rounded, so the shape looks soft. */
        private void outline(float x,float y,float r){
            shape.rewind();
            if(sides==4){float q=r*.88f;shape.addRoundRect(x-q,y-q,x+q,y+q,q*.42f,q*.42f,Path.Direction.CW);return;}
            float[] px=new float[sides],py=new float[sides];
            for(int i=0;i<sides;i++){double z=-Math.PI/2+i*2*Math.PI/sides;px[i]=x+r*(float)Math.cos(z);py[i]=y+r*(float)Math.sin(z);}
            float cut=.27f;
            for(int i=0;i<sides;i++){
                int b=(i+sides-1)%sides,n=(i+1)%sides;
                float ax=px[i]+(px[b]-px[i])*cut,ay=py[i]+(py[b]-py[i])*cut,bx=px[i]+(px[n]-px[i])*cut,by=py[i]+(py[n]-py[i])*cut;
                if(i==0)shape.moveTo(ax,ay);else shape.lineTo(ax,ay);
                shape.quadTo(px[i],py[i],bx,by);
            }
            shape.close();
        }
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),d=dp(1),r=Math.min(w/2-3*d,h/2)*1.04f,x=w/2,y=h/2+(sides==5?r*.06f:0);if(r<8)return;
            if(r>h/2)r=h/2;
            outline(x,y,r);p.setStyle(Paint.Style.FILL);p.setColor(Art.mix(a.card,color,.26f));c.drawPath(shape,p);
            c.save();c.clipPath(shape);float top=y+r-2*r*level;wave.rewind();wave.moveTo(x-r,y+r);
            for(float i=-r;i<=r;i+=3*d)wave.lineTo(x+i,top+(float)Math.sin(i/r*4.2+phase)*2.2f*d);
            wave.lineTo(x+r,y+r);wave.close();p.setColor(Art.mix(a.card,color,a.dark?.52f:.44f));c.drawPath(wave,p);c.restore();
            float k=Math.min(1,r/(41*d)),sign=20*d*k;
            c.save();c.translate(x-sign/2,y-r*.62f);mark.layout(0,0,(int)sign,(int)sign);mark.draw(c);c.restore();
            int cut=text.lastIndexOf(' ');String big=cut<0?text:text.substring(0,cut),small=cut<0?"":text.substring(cut+1);
            p.setTextAlign(Paint.Align.CENTER);p.setColor(a.ink);p.setTypeface(Fonts.heavy);p.setTextSize(18*d*k*Fonts.scale);
            float need=p.measureText(big);if(need>r*1.45f)p.setTextSize(p.getTextSize()*r*1.45f/need);
            c.drawText(big,x,y+r*.31f,p);p.setTypeface(Fonts.medium);p.setTextSize(Math.max(9.5f,10.5f*k)*d*Fonts.scale);c.drawText(small,x,y+r*.63f,p);p.setTextAlign(Paint.Align.LEFT);
        }
    }
}
