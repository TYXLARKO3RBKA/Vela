package io.vela.client;

import java.io.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.Timer;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.awt.datatransfer.DataFlavor;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.List;
import java.util.prefs.Preferences;
import javax.imageio.ImageIO;
import static io.vela.client.Material.*;
import static io.vela.client.Desktop.tr;

/** Tablet layout, with live Swing controls and vector artwork at any desktop scale. */
final class Tablet extends JPanel {
    final Desktop d;
    final Preferences prefs;
    Material m;
    SpeedGraph graph;
    final Page page=new Page();
    final JScrollPane scroll=scroller(page);
    final JPanel header=new JPanel(null),nav=new JPanel(null){
        protected void paintComponent(Graphics raw){
            Graphics2D g=graphics(raw);box(g,m.card,0,0,getWidth(),getHeight(),32);
            double cell=getWidth()/3.;
            box(g,m.soft,(indicator+.5)*cell-38,8,76,36,19);g.dispose();
        }
    };
    final Timer tick;
    int tab,lastW,lastH,offset,content,slide,oldTab;
    boolean wide,sortPing,pending,probeBusy,dirty,queued,loading;
    final Map<String,Long> ping=new HashMap<>();
    final Map<String,String> aliases=new HashMap<>();
    String filter="",toast="";
    boolean onlyFavorites;
    long toastUntil,started,rx,tx,stamp,baseRx,baseTx,lastSample;
    volatile long probeId;
    long[] down=new long[44],up=new long[44];
    double time,indicator,navFrom,navStart=-1000,spin,progress,extraTurn,stepEnd=-1000;
    int state; // 0 off, 1 starting, 2 active, 3 hold, 4 stopping
    BufferedImage wall;
    Sheet sheet;
    BufferedImage previousStyle;
    double styleStart,closeStart;
    Control mainKey,banner;
    String ru(String r,String en){return Desktop.english?en:r;}
    static Graphics2D graphics(Graphics raw){Graphics2D g=(Graphics2D)raw.create();smooth(g);return g;}
    Tablet(Desktop desktop){
        d=desktop;prefs=d.store.node("tablet");graph=new SpeedGraph(d.store);
        resetTheme();setLayout(null);setOpaque(true);
        header.setOpaque(false);nav.setOpaque(false);
        add(header);add(scroll);add(nav);
        for(int i=0;i<3;i++){
            int n=i;String name=new String[]{"Подключение","Серверы","Настройки"}[i];
            String icon=new String[]{"power","server","gear"}[i];
            nav.add(new Control("tab"+n,()->go(n),(g,w,h)->{
                Color col=n==tab?m.primary:m.muted;
                icon(g,icon,col,w/2.,26,27);
                text(g,tr(name),w/2.,58,n==tab?medium:normal,14,col,true,w-4);
            }));
            nav.getComponent(i).getAccessibleContext().setAccessibleName(tr(name));
        }
        header.add(new Control("Vela",()->go(0),(g,w,h)->{
            icon(g,"logo",m.primary,18,h/2.,35);text(g,"Vela",47,h/2.-1,heavy,34,m.ink,false,w-49);
        }));
        header.add(circle("palette",tr("Режим Vela"),this::modePanel,false));
        header.add(circle("shield",tr("Защита при обрыве"),this::guard,false));
        header.add(circle("plus",tr("Добавить сервер"),()->editSource(false),true));
        d.servers.addActionListener(e->requestRebuild());

        d.load.addPropertyChangeListener("enabled",e->requestRebuild());
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("ESCAPE"),"escape");
        getActionMap().put("escape",new AbstractAction(){public void actionPerformed(ActionEvent e){if(sheet!=null)dismiss();else go(0);}});
        for(int i=0;i<3;i++){
            int n=i;String id="tab"+i;
            getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("ctrl "+(i+1)),id);
            getActionMap().put(id,new AbstractAction(){public void actionPerformed(ActionEvent e){if(sheet==null)go(n);}});
        }
        String wallpaper=prefs.get("wall","");
        if(!wallpaper.isBlank())readImage(Path.of(wallpaper),false,false);
        tick=new Timer(16,e->advance());tick.setCoalesce(true);
        d.setIconImage(logo());
    }
    BufferedImage logo(){
        BufferedImage im=new BufferedImage(96,96,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=graphics(im.getGraphics());dot(g,m.soft,48,48,47);icon(g,"logo",m.primary,48,48,66);g.dispose();return im;
    }
    boolean systemDark(){
        String theme=System.getenv("GTK_THEME");
        if(theme!=null)return theme.toLowerCase(Locale.ROOT).contains("dark");
        Color bg=UIManager.getColor("Panel.background");return bg!=null&&contrast(bg)==white;
    }
    void resetTheme(){
        int mode=prefs.getInt("mode",0);
        m=new Material(mode==0?systemDark():mode==2,prefs.getInt("palette",4),prefs.getInt("custom",0x4562ad));
        m.buttonShape=prefs.getInt(layoutPrefix()+"shape",0);setBackground(m.bg);
    }
    @Override public void addNotify(){super.addNotify();stamp=System.nanoTime();tick.start();}
    @Override public void removeNotify(){tick.stop();player.stop();probeId++;super.removeNotify();}
    double rate(){return prefs.getInt("motion",10)/10.;}
    static double ease(double x){return 1-Math.pow(1-Math.min(1,Math.max(0,x)),3);}
    long lastSecond;
    void advance(){
        long now=System.nanoTime();double dt=Math.min(65,(now-stamp)/1e6);stamp=now;
        if(!isShowing()||(d.getExtendedState()&Frame.ICONIFIED)!=0){player.stop();return;}
        player.advance(tab==0&&banner!=null&&prefs.getInt("scene",0)==2&&!banner.getVisibleRect().isEmpty());
        double rate=rate();time+=dt*(rate==0?100:rate);
        double k=ease((time-navStart)/340);
        if(k<1||indicator!=tab||slide!=0){
            indicator=navFrom+(tab-navFrom)*k;slide=(int)((tab-oldTab)*22*(1-k));
            nav.repaint();page.repaint();
        }
        if(sheet!=null)sheet.animate();
        if(previousStyle!=null){
            if(time-styleStart>310)previousStyle=null;
            repaint();
        }
        boolean rotating=state==1||state==3||state==4;
        double target=state==2?1:0;
        if(rate!=0&&(rotating||probeBusy||loading))spin=(spin+dt*rate/4)%360;
        if(Math.abs(target-progress)>.001||rotating||probeBusy||loading||stepEnd>time-80){
            progress=rate==0?target:progress+(target-progress)*Math.min(1,dt*rate/95);
            if(Math.abs(target-progress)<.002)progress=target;
            if(mainKey!=null)mainKey.repaint();
            for(Component c:page.getComponents())if("side".equals(c.getName()))c.repaint();
        }
        if(now/1000000000L!=lastSecond){
            lastSecond=now/1000000000L;
            if(state==2)sample();
            if(state==2||LocalTime.now().getSecond()<2)page.repaint();
        }
        if(!toast.isEmpty()&&now>toastUntil){toast="";repaint();}
    }
    void message(String msg){toast=tr(msg);toastUntil=System.nanoTime()+4100000000L;repaint();}
    @Override protected void paintChildren(Graphics raw){
        super.paintChildren(raw);
        if(previousStyle!=null){
            Graphics2D layer=graphics(raw);
            layer.setComposite(AlphaComposite.SrcOver.derive((float)(1-ease((time-styleStart)/310))));
            layer.drawImage(previousStyle,0,0,null);layer.dispose();
        }
        if(toast.isEmpty())return;
        Graphics2D g=graphics(raw);int w=Math.min(getWidth()-32,width(g,toast,medium,15)+52);
        int x=(getWidth()-w)/2;box(g,m.ink,x,16,w,50,25);text(g,toast,getWidth()/2.,41,medium,15,m.bg,true,w-27);g.dispose();
    }
    void updateState(){
        int before=state;
        state=!d.working?0:d.stopping?4:d.benchmark!=null?2:d.status.getForeground().equals(Desktop.WARN)?3:1;
        if(before!=state){
            if(before==0&&state!=0){started=0;rx=tx=0;Arrays.fill(down,0);Arrays.fill(up,0);}
            if(state==2&&started==0){started=System.nanoTime();if(!Session.WINDOWS){baseRx=readStat("rx");baseTx=readStat("tx");}lastSample=started;}
            if(state==0)started=0;
            extraTurn=spin;stepEnd=time+480;
        }
        requestRebuild();
    }
    long readStat(String dir){
        try{return Long.parseLong(Files.readString(Path.of("/sys/class/net/vela0/statistics/"+dir+"_bytes")).trim());}
        catch(Exception unavailable){return -1;}
    }
    void sample(){
        if(Session.WINDOWS)return;
        long in=readStat("rx"),out=readStat("tx"),now=System.nanoTime();
        if(in<0||out<0){down[43]=up[43]=-1;return;}
        if(baseRx<0||baseTx<0){baseRx=in;baseTx=out;lastSample=now;return;}
        long millis=(now-lastSample)/1000000;if(millis<=0)return;lastSample=now;
        System.arraycopy(down,1,down,0,43);System.arraycopy(up,1,up,0,43);
        down[43]=Rate.perSecond(in-baseRx-rx,millis);up[43]=Rate.perSecond(out-baseTx-tx,millis);
        rx=Math.max(rx,in-baseRx);tx=Math.max(tx,out-baseTx);
    }
    interface Paint {void draw(Graphics2D g,int w,int h);}
    final class Control extends JButton{
        final Paint paint;
        double pressure,hover;
        Timer animation;
        Control(String id,Runnable action,Paint painter){
            paint=painter;setName(id);setOpaque(false);setContentAreaFilled(false);setBorder(null);setFocusPainted(false);
            setRolloverEnabled(true);setFocusable(action!=null);getAccessibleContext().setAccessibleName(id);
            if(action!=null){
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                addActionListener(e->{if(sheet==null||!sheet.closing&&SwingUtilities.isDescendingFrom(this,sheet))action.run();});
                getModel().addChangeListener(e->transition());
                getInputMap().put(KeyStroke.getKeyStroke("ENTER"),"pressed");
                getInputMap().put(KeyStroke.getKeyStroke("released ENTER"),"released");
                addFocusListener(new FocusAdapter(){public void focusGained(FocusEvent e){
                    focusKeyboard=e.getCause()==FocusEvent.Cause.TRAVERSAL_FORWARD||e.getCause()==FocusEvent.Cause.TRAVERSAL_BACKWARD;repaint();
                    if(!getModel().isPressed())scrollRectToVisible(new Rectangle(0,0,getWidth(),getHeight()));
                }});
            }
        }
        void transition(){
            if(!isShowing())return;
            if(animation==null)animation=new Timer(16,e->{
                double a=getModel().isPressed()?1:0,b=getModel().isRollover()?1:0;
                double v=rate()==0?1:Math.min(1,.26*rate());
                pressure+=(a-pressure)*v;hover+=(b-hover)*v;
                if(!isShowing()||Math.abs(pressure-a)+Math.abs(hover-b)<.016){pressure=a;hover=b;animation.stop();}
                repaint();
            });
            animation.start();
        }
        protected void paintComponent(Graphics raw){
            Graphics2D g=graphics(raw);int w=getWidth(),h=getHeight();double q=pressure*(w>350?.018:.064);
            g.translate(w*q/2,h*q/2);g.scale(1-q,1-q);paint.draw(g,w,h);
            if(hover>.01&&!getName().equals("graph")&&!getName().equals("power")&&!getName().equals("side")&&!getName().equals("badge"))
                box(g,opacity(m.primary,(int)(hover*16)),0,0,w,h,Math.min(27,h/2));
            if(isFocusOwner()&&focusKeyboard){
                stroke(g,2);g.setColor(m.primary);g.drawRoundRect(2,2,w-5,h-5,28,28);
            }
            g.dispose();
        }
    }
    boolean focusKeyboard;
    Control circle(String icon,String name,Runnable action,boolean filled){
        return new Control(name,action,(g,w,h)->{
            dot(g,filled?m.primary:m.card,w/2.,h/2.,w/2.-1);
            icon(g,icon,filled?m.on:m.primary,w/2.,h/2.,26);
        });
    }
    static JScrollPane scroller(Component child){
        JScrollPane s=new JScrollPane(child,JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        s.setBorder(null);s.setOpaque(false);s.getViewport().setOpaque(false);
        s.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
        JScrollBar v=s.getVerticalScrollBar();v.setUnitIncrement(32);v.setPreferredSize(new Dimension(7,0));v.setOpaque(false);
        v.setUI(new javax.swing.plaf.basic.BasicScrollBarUI(){
            protected JButton createDecreaseButton(int o){JButton b=new JButton();b.setPreferredSize(new Dimension());return b;}
            protected JButton createIncreaseButton(int o){return createDecreaseButton(o);}
            protected void paintTrack(Graphics g,JComponent c,Rectangle r){}
            protected void paintThumb(Graphics g,JComponent c,Rectangle r){g.setColor(new Color(0x69757c93,true));g.fillRoundRect(1,r.y,5,r.height,6,6);}
        });return s;
    }
    static class Flow extends JPanel implements Scrollable{
        Flow(){super(null);setOpaque(false);}
        public Dimension getPreferredScrollableViewportSize(){return getPreferredSize();}
        public int getScrollableUnitIncrement(Rectangle r,int o,int d){return 28;}
        public int getScrollableBlockIncrement(Rectangle r,int o,int d){return r.height-40;}
        public boolean getScrollableTracksViewportWidth(){return true;}
        public boolean getScrollableTracksViewportHeight(){return false;}
    }
    final class Page extends Flow{
        protected void paintChildren(Graphics raw){
            Graphics2D g=graphics(raw);g.translate(slide,0);
            g.setComposite(AlphaComposite.SrcOver.derive((float)(.45+.55*ease((time-navStart)/340))));
            super.paintChildren(g);g.dispose();
        }
    }
    public void doLayout(){
        int w=getWidth(),h=getHeight();
        if(w<100||h<200)return;
        int pad=w>=830?Math.max(32,(w-1160)/2):Math.max(16,(w-680)/2);
        int bar=h<700?65:80,bottom=h<700?77:92;
        header.setBounds(pad,0,w-2*pad,bar);int hw=header.getWidth();
        header.getComponent(0).setBounds(0,2,142,bar-4);
        for(int i=1;i<4;i++)header.getComponent(i).setBounds(hw-48-(3-i)*58,(bar-48)/2,48,48);
        nav.setBounds(pad,h-bottom+4,hw,bottom-10);
        for(int i=0;i<3;i++)nav.getComponent(i).setBounds(i*hw/3,0,hw/3,nav.getHeight());
        scroll.setBounds(pad,bar,hw+7,h-bottom-bar-5);
        if(w!=lastW||h!=lastH){lastW=w;lastH=h;rebuild();}
        if(sheet!=null){sheet.setBounds(0,0,w,h);sheet.doLayout();}
    }
    void go(int n){
        if(sheet!=null)closeSheet();
        if(n==tab){scroll.getVerticalScrollBar().setValue(0);return;}
        navStart=time;navFrom=indicator;oldTab=tab;tab=n;filter="";
        rebuild();scroll.getVerticalScrollBar().setValue(0);
    }
    void requestRebuild(){
        if(queued)return;
        queued=true;SwingUtilities.invokeLater(()->{queued=false;rebuild();});
    }
    void rebuild(){
        if(header.getWidth()==0)return;
        int w=header.getWidth(),h=scroll.getHeight();wide=getWidth()>=830;
        page.removeAll();mainKey=banner=null;
        content=0;
        if(tab==0)home(w,h);
        else if(tab==1)servers(w,h);
        else settings(w,h);
        page.setPreferredSize(new Dimension(w,Math.max(content,h)));page.revalidate();page.repaint();repaint();
    }
    Control put(int x,int y,int w,int h,String id,Runnable job,Paint paint){
        Control c=new Control(id,job,paint);c.setBounds(x,y,w,h);page.add(c);content=Math.max(content,y+h);return c;
    }
    Profile selected(){
        int i=d.servers.getSelectedIndex();return i<0||i>=d.items.size()?null:d.items.get(i);
    }
    String serverName(Profile p){return aliases.getOrDefault(p.id,p.label).replaceAll("[\\x{1f1e6}-\\x{1f1ff}]","").trim();}
    String name(Profile p){String n=serverName(p);return n.isEmpty()?p.host:n;}
    String delay(Profile p){Long ms=ping.get(p.id);return ms==null?"—":ms<0?ru("Нет ответа","Timeout"):ms+ru(" мс"," ms");}
    String bytes(long n){
        if(n<1024)return n+ru(" Б"," B");
        int i=0;double v=n;while(v>=1024&&i<3){v/=1024;i++;}
        return String.format(Locale.ROOT,"%.1f %s",v,(Desktop.english?new String[]{"B","KiB","MiB","GiB"}:new String[]{"Б","КБ","МБ","ГБ"})[i]);
    }
    void primary(){
        if(!d.connect.isEnabled()||!d.working&&(loading||d.refreshing))return;
        if(!d.working&&selected()==null){if(d.items.isEmpty())editSource(false);else go(1);return;}
        cancelProbe();extraTurn=spin;stepEnd=time+480;
        d.connect.doClick(0);updateState();
    }
    boolean simple(){return prefs.getBoolean("simple",false);}
    String layoutPrefix(){return simple()?"easy.":"full.";}
    boolean element(String key){return prefs.getBoolean(layoutPrefix()+key,key.equals("landscape")||!simple());}
    void applyLayout(){
        m.buttonShape=prefs.getInt(layoutPrefix()+"shape",0);
        go(0);rebuild();scroll.getVerticalScrollBar().setValue(0);
    }
    void modePanel(){
        Sheet s=show("Режим Vela");
        s.note(ru("У каждого режима своя компоновка. Маршруты, DNS и защита сохраняются.","Layouts are saved separately. Routing, DNS and protection stay unchanged."));
        s.item(simple()?"check":"power","Простой","Одна кнопка и выбранный сервер",()->{prefs.putBoolean("simple",true);applyLayout();});
        s.item(!simple()?"check":"apps","Полный","Статистика, пинг и быстрые действия",()->{prefs.putBoolean("simple",false);applyLayout();});
        s.item("moon","Живой фон","Горы по времени · видео",this::scenePanel);
        s.item("edit","Настроить экран",simple()?"Простой":"Полный",this::layoutPanel);
        s.item("palette","Интерфейс","Тема, обои, часы и кнопки",this::appearance);
        s.item("refresh","Восстановление связи","Резервный сервер",this::fallback);
        s.item("file","Восстановить копию",".vela",()->{if(editable()){d.saveCopy(false);applyLayout();}});
    }
    void layoutPanel(){
        Sheet s=show("Настроить экран");String prefix=layoutPrefix();
        String[] keys={"landscape","actions","stats","graph"};
        String[] labels={"Горы и часы","Обновить и проверить пинг","Пинг и трафик","График скорости"};
        boolean[] current=new boolean[keys.length];
        for(int i=0;i<keys.length;i++){
            int k=i;current[i]=element(keys[i]);
            s.addLine(new Control(labels[i],()->{current[k]=!current[k];s.repaint();},(g,w,h)->{
                text(g,tr(labels[k]),10,h/2.,medium,16,m.ink,false,w-84);
                box(g,current[k]?m.primary:m.edge,w-61,10,52,30,15);
                dot(g,current[k]?m.on:m.muted,w-(current[k]?24:46),25,11);
                if(current[k])icon(g,"check",m.primary,w-24,25,15);
            }),50);
        }
        int[] shape={prefs.getInt(prefix+"shape",0)};
        s.note("Форма кнопки");
        s.segment(new String[]{"Цветок","Круг","Квадрат"},shape[0],k->shape[0]=k);
        s.submit("Сохранить",()->{
            prefs.putInt(prefix+"shape",shape[0]);
            for(int i=0;i<keys.length;i++)prefs.putBoolean(prefix+keys[i],current[i]);
            applyLayout();
        });
        s.item("refresh","Вернуть исходный вид",simple()?"Простой":"Полный",()->{
            for(String key:keys)prefs.remove(prefix+key);
            prefs.remove(prefix+"shape");applyLayout();
        });
    }
    void home(int w,int h){
        int bh=wide?Math.max(125,Math.min(h-322,Math.min(213,(int)(h*.31)))):Math.max(133,Math.min(219,(int)(w*.40)));
        if(!element("landscape"))bh=0;
        if(bh>0)banner=put(0,0,w,bh,"welcome",this::personalize,(g,a,b)->m.banner(g,a,b,prefs,player.frame!=null?player.frame:wall,LocalDateTime.now(),Desktop.english));
        boolean solo=simple()&&!d.items.isEmpty()&&!element("stats")&&!(state==2&&element("graph")&&graph.content<100);
        int left=wide&&!solo?(int)(w*.515):w,right=wide?w-left-30:w;
        int area=wide?Math.max(310,h-bh):Math.min(409,Math.max(320,w*85/100));
        int size=Math.min(Math.min((int)(left*(element("actions")?.415:.63)),solo?286:240),(int)((area-107)*.83));
        int cy=bh+(area-99)/2+4,cx=left/2;
        int sub=Math.min(87,Math.min((int)(size*.395),left/5)),key=(int)(size*1.25);
        int xBadge=cx+(int)(size*.455),yBadge=cy-(int)(size*.44);
        if(prefs.getInt("badge",0)!=2)put(xBadge-34,yBadge-21,68,42,"badge",this::personalize,(g,a,b)->{});
        mainKey=put(cx-key/2,cy-key/2,key,key,"power",this::primary,(g,a,b)->{
            int type=prefs.getInt("badge",0);
            String badge=type==2?"":state==0?(type==1?"ВЫКЛ":"OFF"):state==2?(type==1?"ВКЛ":"ON"):state==3?"!":"•••";
            boolean moving=state==1||state>=3;
            double turn=moving?spin:extraTurn+55*ease((time-stepEnd+480)/480);
            m.power(g,a/2.,b/2.,size*(1+.023*progress),"power",turn,progress,moving,badge);
        });mainKey.getAccessibleContext().setAccessibleName(tr(state==0?"Подключить":"Отключить"));
        if(element("actions"))for(int i=0;i<2;i++){
            boolean check=i==1;int center=check?left-(int)(left*.125):(int)(left*.125);
            int sw=Math.min(left/4,132),sh=sub+40;
            String label=tr(check?"Пинг":"Обновить");
            put(center-sw/2,cy-sh/2,sw,sh,"side",check?()->probe(false,false):this::refresh,(g,a,b)->{
                boolean busy=check?probeBusy:loading;
                m.power(g,a/2.,b/2.-12,sub,check?"ping":"refresh",busy?spin:0,0,busy,"");
                text(g,label,a/2.,b-10,medium,15,m.primary,true,a);
            }).getAccessibleContext().setAccessibleName(label);
        }
        int sy=cy+size/2+34;
        put(0,sy-19,left,41,"state",null,(g,a,b)->{
            String label=loading?"Загрузка…":new String[]{"Не подключено","Подключение…","Туннель активен","Трафик приостановлен","Отключение…"}[state];
            if(state==2&&selected()!=null&&selected().plain)label="VLESS без защиты";
            if(Desktop.english&&state==2)label=selected()!=null&&selected().plain?"Unprotected VLESS":"Tunnel active";
            text(g,tr(label),a/2.,b/2.,heavy,wide?30:26,state==3||state==2&&selected()!=null&&selected().plain?m.bad:m.ink,true,a-8);
        });
        Profile p=selected();
        int cw=Math.min(left-32,p==null?236:Math.max(195,Math.min(320,86+name(p).length()*11)));
        put(cx-cw/2,sy+31,cw,46,"serverChip",()->{if(d.items.isEmpty())editSource(false);else go(1);},(g,a,b)->{
            box(g,m.soft,0,0,a,b,24);
            String s=p==null?tr(d.items.isEmpty()?"Добавить сервер":"Выбрать сервер"):name(p);
            text(g,s,a/2.-11,23,medium,17,m.primary,true,a-56);
            icon(g,d.items.isEmpty()?"plus":"next",m.primary,a-25,23,22);
        });
        if(solo)return;
        int x=wide?w-right:0,y=wide?bh+Math.max(14,(area-(p==null?296:306))/2):sy+103;
        if(d.items.isEmpty())quick(x,y,right);
        else if(p==null)row(x,y,right,77,"server","Выбрать сервер","Серверы и подписки",()->go(1));
        else details(x,y,right,p);
    }
    void quick(int x,int y,int w){
        heading(x,y,w,"Быстрый импорт");
        int tile=(w-24)/3;
        for(int i=0;i<3;i++){
            String icon=new String[]{"paste","qr","file"}[i],title=tr(new String[]{"Из буфера","QR-код","Файл"}[i]);
            put(x+i*(tile+12),y+53,tile,116,title,i==0?this::paste:i==1?()->pickImage(true):this::pick,(g,a,b)->{
                box(g,m.card,0,0,a,b,25);dot(g,m.tint,a/2.,39,24);icon(g,icon,m.primary,a/2.,39,26);
                text(g,title,a/2.,87,medium,16,m.ink,true,a-8);
            });
        }
        put(x,y+187,w,116,"guide",()->editSource(false),(g,a,b)->{
            box(g,m.tint,0,0,a,b,26);
            icon(g,"link",m.primary,33,30,27);text(g,tr("Где взять ключ?"),56,30,medium,19,m.ink,false,a-64);
            wrap(g,tr("Скопируй ссылку на сервер или подписку у своего провайдера и нажми «Из буфера»."),22,64,a-44,15,m.muted);
        });
    }
    static void wrap(Graphics2D g,String value,int x,int y,int w,int size,Color color){
        String line="";
        for(String word:value.split(" ")){
            String candidate=line.isEmpty()?word:line+" "+word;
            if(width(g,candidate,normal,size)>w&&!line.isEmpty()){
                text(g,line,x,y,normal,size,color,false,w);y+=size+5;line=word;
            }else line=candidate;
        }
        text(g,line,x,y,normal,size,color,false,w);
    }
    void heading(int x,int y,int w,String value){
        put(x,y,w,42,value,null,(g,a,b)->text(g,tr(value),6,20,heavy,23,m.ink,false,a-10));
    }
    void details(int x,int y,int w,Profile p){
        if(element("stats"))put(x,y,w,93,"metrics",()->{if(state==2)d.runSpeed();else probe(false,false);},(g,a,b)->{
            box(g,m.card,0,0,a,b,26);
            String[] tags={"Пинг","Принято","Отдано"};
            String[] vals={probeBusy?"…":delay(p),bytes(rx),bytes(tx)};
            for(int i=0;i<3;i++){
                int center=(2*i+1)*a/6;
                String label=tr(tags[i]);int tw=width(g,label,normal,15);
                if(i!=0)box(g,m.edge,i*a/3,25,1.4,43,1);
                icon(g,new String[]{"ping","down","up"}[i],m.primary,center-tw/2.-4,29,21);
                text(g,label,center+11,29,normal,15,m.muted,true,a/3-26);
                text(g,vals[i],center,62,medium,20,m.ink,true,a/3-10);
            }
        });
        int shift=element("stats")?0:54;
        row(x,y+109-shift,w,78,"server","Сменить сервер",p.protocol+"  ·  "+p.transport,()->go(1));
        if(state==2){
            if(element("graph")&&graph.content<100)put(x,y+203-shift,w,100,"graph",d::runSpeed,(g,a,b)->
                graph.paint(g,m,a,b,down,up,(System.nanoTime()-started)/1000000000L))
                .getAccessibleContext().setAccessibleName(tr("График скорости"));
        }else row(x,y+203-shift,w,78,"shield","Защита при обрыве",d.strict?ru("Брандмауэр Linux","Linux firewall"):ru("Удержание туннеля","Hold the tunnel"),this::guard);
    }
    void row(int x,int y,int w,int h,String icon,String title,String desc,Runnable job){
        put(x,y,w,h,title,job,(g,a,b)->drawRow(g,a,b,icon,tr(title),tr(desc),m.card,"next"));
    }
    void drawRow(Graphics2D g,int a,int b,String image,String name,String hint,Color background,String end){
        box(g,background,0,0,a,b,24);dot(g,m.tint,38,b/2.,23);
        icon(g,image,m.primary,38,b/2.,24);
        text(g,name,75,b/2.-(hint.isEmpty()?0:11),medium,17,m.ink,false,a-126);
        if(!hint.isEmpty())text(g,hint,75,b/2.+13,normal,14,m.muted,false,a-122);
        icon(g,end,m.primary,a-28,b/2.,22);
    }
    void settings(int w,int h){
        int col=wide?(w-26)/2:w;
        heading(0,0,col,"Настройки");
        int x=0,y=54;
        row(x,y,col,72,"palette","Режим Vela",simple()?"Простой":"Полный",this::modePanel);y+=80;
        row(x,y,col,72,"person","Ник",prefs.get("nick","Guest"),this::personalize);y+=80;
        row(x,y,col,72,"link","Подписки",d.items.isEmpty()?"Импорт, обновление и отчёты":d.quota.getText(),this::subscriptions);y+=80;
        row(x,y,col,72,"shield","Обход блокировок",d.access.isSelected()?ru("Включён","Enabled"):"Россия и другие страны",this::access);y+=80;
        row(x,y,col,72,"globe","Правила маршрутов",d.policy.getText().isBlank()?"Всё через VPN":"Свои правила",this::routes);y+=80;
        row(x,y,col,72,"shield","Kill switch · Защита при обрыве",d.strict?"Linux · iptables-nft":ru("Удержание туннеля","Hold the tunnel"),this::guard);y+=80;
        row(x,y,col,72,"globe","Защищённый DNS",d.resolver,this::dns);y+=80;
        row(x,y,col,72,"apps","Приложения",d.appName.isBlank()?"Все через VPN":d.appName.equals("@manual")?"SOCKS5":d.appName,this::application);y+=80;
        if(wide){x=col+26;y=54;heading(x,0,col,"Другое");}
        row(x,y,col,72,"refresh","Восстановление связи","Переподключение и резервный сервер",this::fallback);y+=80;
        row(x,y,col,72,"link","Автообновление подписок",d.refreshHours==0?"Выкл.":d.refreshHours+ru(" ч"," h"),this::schedule);y+=80;
        row(x,y,col,72,"ping","Тест скорости","Cloudflare · 5 MiB",()->{if(d.speed.isEnabled())d.runSpeed();});y+=80;
        row(x,y,col,72,"shield","Конфиденциальность",ru("Копии и журнал событий","Backups and event log"),this::privacy);y+=80;
        row(x,y,col,72,"palette","Интерфейс","Тема, обои, часы и кнопки",this::appearance);y+=80;
        row(x,y,col,72,"globe","Язык · Language",Desktop.english?"English":"Русский",this::language);y+=80;
        row(x,y,col,72,"info","О приложении","Vela 3.10 · "+(Session.WINDOWS?"Windows":"Linux")+"",this::about);
        content+=14;
    }
    void servers(int w,int h){
        heading(0,0,w-218,"Серверы");
        if(d.items.isEmpty()){int a=Math.min(w,560);quick((w-a)/2,66,a);return;}
        put(w-202,0,46,44,"map",this::atlas,(g,a,b)->{dot(g,m.soft,a/2.,22,21);icon(g,"globe",m.primary,a/2.,22,24);});
        put(w-148,0,148,44,"testAll",()->probe(true,false),(g,a,b)->{
            box(g,m.soft,0,0,a,b,24);text(g,tr(probeBusy?"Остановить":"Проверить все"),a/2.,b/2.,medium,16,m.primary,true,a-8);
        });
        int half=wide?(w-18)/2:w;
        row(0,57,half,68,"bolt","Автовыбор",ru("По стабильности и задержке","Lowest latency among protected servers"),()->probe(true,true));
        row(wide?half+18:0,wide?57:134,half,68,"search",ru("Поиск и фильтры","Search and filters"),filter.isEmpty()?d.quota.getText():filter,this::search);
        int y=wide?148:224;
        List<Integer> ids=new ArrayList<>();
        for(int i=0;i<d.items.size();i++){
            Profile p=d.items.get(i);
            if(onlyFavorites&&!d.favorites.contains(p.id))continue;
            if((name(p)+" "+p.host+" "+p.protocol).toLowerCase(Locale.ROOT).contains(filter.toLowerCase(Locale.ROOT)))ids.add(i);
        }
        ids.sort(Comparator.comparingLong(i->{
            Profile p=d.items.get(i);long n=ping.getOrDefault(p.id,-1L);
            return (d.favorites.contains(p.id)?0L:100000L)+(sortPing?(n<0?90000:n):0);
        }));
        if(ids.isEmpty())row(0,y,half,71,"search",ru("Сбросить фильтр","Clear filter"),ru("Совпадений нет","No matches"),()->{filter="";onlyFavorites=false;rebuild();});
        int pos=0;
        for(int index:ids){
            Profile p=d.items.get(index);boolean on=index==d.servers.getSelectedIndex();
            int x=wide?pos%2*(half+18):0,top=y+pos/(wide?2:1)*86;pos++;
            put(x+half-47,top+14,44,48,"more"+index,()->serverMenu(index),(g,a,b)->icon(g,"more",m.muted,22,24,24));
            put(x,top,half,76,"profile"+index,()->select(index),(g,a,b)->{
                box(g,on?m.soft:m.card,0,0,a,b,26);
                dot(g,on?m.card:m.tint,38,38,23);String code=country(p.label);
                if(code.isEmpty())icon(g,d.favorites.contains(p.id)?"star":"globe",m.primary,38,38,25);
                else text(g,code,38,38,heavy,15,m.primary,true,42);
                int n=text(g,name(p),74,26,medium,18,m.ink,false,a-235);
                if(on)icon(g,"check",m.primary,88+n,26,18);
                if(d.favorites.contains(p.id))icon(g,"star",m.primary,110+n,26,15);
                text(g,p.plain?tr("VLESS без защиты"):p.protocol+" · "+p.transport,74,51,normal,14,p.plain?m.bad:m.muted,false,a-200);
                text(g,delay(p),a-91,38,medium,15,ping.getOrDefault(p.id,-1L)>=0?m.good:m.muted,true,87);
            }).getAccessibleContext().setAccessibleName(name(p));
        }
        int bottom=y+((pos+(wide?1:0))/(wide?2:1))*86+5;
        put(0,bottom,w-(prefs.getBoolean("floating",true)?92:0),68,"subscription",this::subscriptions,
            (g,a,b)->drawRow(g,a,b,"link",tr("Подписки"),d.quota.getText(),m.tint,"next"));
        if(prefs.getBoolean("floating",true))put(w-82,bottom-5,82,82,"serverPower",this::primary,
                (g,a,b)->m.power(g,41,41,66,"power",spin,progress,state==1||state>2,""));
        content+=16;
    }
    void select(int i){
        if(!editable())return;
        cancelProbe();d.servers.setSelectedIndex(i);go(0);
    }
    final Options.Quality quality=new Options.Quality();
    void serverMenu(int index){
        if(!editable())return;
        Profile p=d.items.get(index);
        Sheet s=show(name(p));s.note(p.protocol+"  ·  "+p.transport+"\n"+p.host+"   ·   "+p.port);
        if(!quality.report(p.id).isEmpty())s.note(quality.report(p.id));
        s.item("power","Выбрать сервер","",()->select(index));
        s.item("star",d.favorites.contains(p.id)?"Убрать из избранного":"В избранное","",()->{
            if(!d.favorites.add(p.id))d.favorites.remove(p.id);rebuild();
        });
        s.item("edit","Переименовать","",()->{
            Sheet a=show("Переименовать");JTextField input=a.input(name(p));a.submit("Сохранить",()->{
                aliases.put(p.id,clean(input.getText(),42));rebuild();
            });
        });
        s.item("ping","Проверить пинг",delay(p),()->measure(Collections.singletonList(p),false));
        s.item("trash","Удалить сервер",ru("Из текущего списка","From the current list"),()->{
            Sheet a=show("Удалить сервер");a.note(name(p));a.submit("Удалить",()->{
                cancelProbe();
                int current=d.servers.getSelectedIndex();
                d.items.remove(index);d.servers.removeItemAt(index);
                d.servers.setSelectedIndex(current==index?-1:current>index?current-1:current);
                if(p.link.equals(d.backup))d.backup="";
                if(p.link.equals(d.target))d.target=d.appName="";
                rebuild();
            });
        });
    }
    static String country(String name){
        int[] codes=name.codePoints().toArray();
        for(int i=1;i<codes.length;i++){
            int a=codes[i-1]-0x1f1e6,b=codes[i]-0x1f1e6;
            if(a>=0&&a<26&&b>=0&&b<26)return ""+(char)('A'+a)+(char)('A'+b);
        }
        if(name.matches("^[A-Z]{2}([ #·_-].*)?$"))return name.substring(0,2);
        return "";
    }
    void atlas(){
        Sheet s=show("Карта серверов");
        Map<String,List<Integer>> groups=new TreeMap<>();
        for(int i=0;i<d.items.size();i++)groups.computeIfAbsent(country(d.items.get(i).label),k->new ArrayList<>()).add(i);
        Path2D land=new Path2D.Double(),highlight=new Path2D.Double();Map<String,Point2D.Float> dots=new HashMap<>();
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(Tablet.class.getResourceAsStream("/world.bin")))){
            while(in.available()>0){
                String code=""+(char)in.readUnsignedByte()+(char)in.readUnsignedByte();
                Point2D.Float pt=new Point2D.Float(180+in.readShort()/100f,90-in.readShort()/100f);
                boolean hit=groups.containsKey(code);if(hit)dots.put(code,pt);Path2D path=hit?highlight:land;
                int n=in.readUnsignedShort();
                for(int i=0;i<n;i++){double x=180+in.readShort()/100.,y=90-in.readShort()/100.;if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}
                path.closePath();
            }
        }catch(IOException ignored){}
        s.addLine(new Control("atlas",null,(g,w,h)->{
            box(g,m.tint,0,0,w,h,20);double z=Math.min(w/375.,h/165.);
            g.translate(w/2.-180*z,h/2.-76*z);g.scale(z,z);g.setColor(m.edge);g.fill(land);g.setColor(m.primary);g.fill(highlight);
            for(Point2D.Float p:dots.values()){dot(g,m.card,p.x,p.y,4);dot(g,m.primary,p.x,p.y,2.7);}
        }),205);
        s.note(ru("Страна определяется по флагу или коду в названии.","Countries come from flags or codes in profile names."));
        for(String code:groups.keySet())s.item("globe",code.isEmpty()?tr("Без страны"):new Locale("",code).getDisplayCountry(Desktop.english?Locale.ENGLISH:new Locale("ru")),
            String.valueOf(groups.get(code).size()),()->{
                Sheet sub=show("Серверы");
                for(int i:groups.get(code)){Profile p=d.items.get(i);sub.item("server",name(p),p.protocol,()->select(i));}
            });
    }
    // Keep dialogs inside the window so compositor support is not required.
    final class Sheet extends JPanel{
        final JPanel panel=new JPanel(null){
            protected void paintComponent(Graphics raw){
                Graphics2D g=graphics(raw);box(g,m.card,0,0,getWidth(),getHeight(),30);
                box(g,m.edge,getWidth()/2.-22,10,44,5,3);
                text(g,title,25,48,heavy,24,m.ink,false,getWidth()-90);g.dispose();
            }
        };
        final Flow body=new Flow();
        final JScrollPane list=scroller(body);
        final String title;
        double start=time,last;
        int height;
        boolean closing;
        Sheet(String caption){
            title=tr(caption);setName(caption);setLayout(null);setOpaque(false);setFocusCycleRoot(true);setFocusable(true);
            add(panel);panel.setOpaque(false);panel.add(circle("close",tr("Закрыть"),Tablet.this::dismiss,false));
            panel.add(list);body.setLayout(new BoxLayout(body,BoxLayout.Y_AXIS));
            addMouseListener(new MouseAdapter(){public void mousePressed(MouseEvent e){if(!panel.getBounds().contains(e.getPoint()))dismiss();}});
            addMouseWheelListener(e->e.consume());
        }
        void animate(){
            double value=closing?1-ease((time-closeStart)/175):rate()==0?1:ease((time-start)/310);
            if(closing&&value<=0){closeSheet();return;}
            if(value!=last){last=value;doLayout();repaint();}
        }
        public void doLayout(){
            int w=Math.min(560,getWidth()-28),h=Math.min(getHeight()-28,104+height);
            panel.setBounds((getWidth()-w)/2,getHeight()-h-12+(int)((1-last)*96),w,h);
            panel.getComponent(0).setBounds(w-60,25,42,42);
            list.setBounds(18,76,w-36,h-93);
        }
        protected void paintComponent(Graphics raw){
            raw.setColor(new Color(10,6,20,(int)(110*last)));raw.fillRect(0,0,getWidth(),getHeight());
        }
        protected void paintChildren(Graphics raw){
            Graphics2D g=graphics(raw);g.setComposite(AlphaComposite.SrcOver.derive((float)last));super.paintChildren(g);g.dispose();
        }
        void addLine(JComponent c,int h){
            c.setPreferredSize(new Dimension(100,h));c.setMinimumSize(new Dimension(0,h));c.setMaximumSize(new Dimension(10000,h));
            c.setAlignmentX(LEFT_ALIGNMENT);body.add(c);body.add(Box.createVerticalStrut(7));height+=h+7;
            doLayout();revalidate();
        }
        void note(String value){
            String str=tr(value);
            JTextArea t=new JTextArea(str);t.setLineWrap(true);t.setWrapStyleWord(true);t.setFont(normal.deriveFont(15f));
            t.setEditable(false);t.setFocusable(false);t.setBorder(new EmptyBorder(4,8,6,8));t.setForeground(m.muted);t.setOpaque(false);
            t.setSize(Math.max(260,Math.min(560,Tablet.this.getWidth()-28)-55),10000);
            addLine(t,t.getPreferredSize().height+2);
        }
        void item(String icon,String name,String desc,Runnable job){
            addLine(new Control(name,()->{closeSheet();job.run();},(g,w,h)->drawRow(g,w,h,icon,tr(name),tr(desc),m.card,"next")),65);
        }
        void submit(String label,Runnable job){
            addLine(new Control(label,()->{closeSheet();job.run();},(g,w,h)->{
                box(g,m.primary,0,0,w,h,h/2.);text(g,tr(label),w/2.,h/2.,medium,17,m.on,true,w-10);
            }),52);
        }
        void segment(String[] labels,int active,java.util.function.IntConsumer listener){
            JPanel r=new JPanel(new GridLayout(1,labels.length,4,0));r.setOpaque(false);
            int[] current={active};
            for(int i=0;i<labels.length;i++){
                int k=i;String label=labels[i];
                r.add(new Control(label,()->{current[0]=k;r.repaint();listener.accept(k);},(g,w,h)->{
                    box(g,k==current[0]?m.primary:m.tint,0,0,w,h,24);
                    text(g,tr(label),w/2.,h/2.,medium,15,k==current[0]?m.on:m.ink,true,w-8);
                }));
            }addLine(r,44);
        }
        JTextField input(String initial){
            JTextField t=new JTextField(initial){
                protected void paintComponent(Graphics raw){
                    inputBackground(raw,this);super.paintComponent(raw);
                }
            };field(t);addLine(t,50);return t;
        }
        void inputBackground(Graphics raw,JComponent input){
            Graphics2D g=graphics(raw);
            box(g,m.tint,0,0,input.getWidth(),input.getHeight(),16);
            g.dispose();
        }
        void field(javax.swing.text.JTextComponent t){
            t.setOpaque(false);
            t.setFont(normal.deriveFont(16f));t.setBackground(m.tint);t.setCaretColor(m.primary);
            t.setForeground(m.ink);t.setBorder(new EmptyBorder(12,15,12,15));t.setSelectionColor(m.primary);t.setSelectedTextColor(m.on);
        }
        JTextArea multi(String initial){
            JTextArea t=new JTextArea(initial);t.setLineWrap(true);t.setWrapStyleWord(true);field(t);
            JPanel frame=new JPanel(new BorderLayout()){
                protected void paintComponent(Graphics raw){inputBackground(raw,this);}
            };
            frame.setOpaque(false);frame.add(scroller(t));addLine(frame,158);return t;
        }
    }
    Sheet show(String name){
        if(sheet!=null)closeSheet();
        toast="";sheet=new Sheet(name);add(sheet,0);sheet.setBounds(0,0,getWidth(),getHeight());
        sheet.requestFocusInWindow();sheet.animate();revalidate();repaint();return sheet;
    }
    void dismiss(){
        if(sheet==null||sheet.closing)return;
        if(rate()==0||sheet.last<.7){closeSheet();return;}
        sheet.closing=true;closeStart=time;
    }
    void closeSheet(){
        if(sheet!=null){
            previousStyle=null;
            remove(sheet);sheet=null;revalidate();repaint();
        }
    }
    boolean editable(){
        if(d.working||loading||d.refreshing){message(d.working?"Сначала отключи VPN":ru("Дождись загрузки","Wait for the download"));return false;}
        return true;
    }
    static String clean(String s,int n){
        String v=Profile.clean(s).trim();return v.substring(0,v.offsetByCodePoints(0,Math.min(n,v.codePointCount(0,v.length()))));
    }
    void appearance(){
        Sheet s=show("Интерфейс");
        s.note("Тема");
        s.segment(new String[]{"Как в системе","Светлая","Тёмная"},prefs.getInt("mode",0),i->{prefs.putInt("mode",i);restyle();});
        s.note("Палитра");
        JPanel colors=new JPanel(new GridLayout(1,6));colors.setOpaque(false);
        for(int i=0;i<6;i++){
            int n=i;String title=ru(new String[]{"Лёд","Мята","Сирень","Мёд","Пион","Своя"}[i],new String[]{"Ice","Mint","Lilac","Honey","Peony","Custom"}[i]);
            colors.add(new Control(title,()->{
                if(n==5){custom();return;}
                prefs.putInt("palette",n);restyle();
            },(g,w,h)->{
                Color seed=c(n==5?prefs.getInt("custom",0x4562ad):seeds[n]);
                dot(g,seed,w/2.,25,19);if(n==prefs.getInt("palette",4))icon(g,"check",contrast(seed),w/2.,25,21);
                text(g,title,w/2.,58,medium,13,m.ink,true,w);
            }));
        }s.addLine(colors,72);
        s.item("ping","График скорости","Прозрачность и единицы скорости",this::chartSettings);
        s.item("edit","Главный экран","Приветствие, часы и ON/OFF",this::personalize);
        s.item("moon","Живой фон","Горы по времени · видео",this::scenePanel);
        s.item("file","Обои приветствия",ru("Фото с компьютера","Local image"),this::wallpaper);
        s.item("power","Плавающая кнопка в серверах",prefs.getBoolean("floating",true)?ru("Вкл.","On"):"Выкл.",()->{
            prefs.putBoolean("floating",!prefs.getBoolean("floating",true));rebuild();appearance();
        });
        s.note(ru("Скорость анимаций","Animation speed"));
        int[] speeds={0,5,10,15,20,50};
        s.segment(new String[]{"Выкл.","0.5×","1×","1.5×","2×","5×"},Arrays.binarySearch(speeds,prefs.getInt("motion",10)),i->prefs.putInt("motion",speeds[i]));
    }
    void chartSettings(){
        Sheet s=show("График скорости");
        SpeedGraph.Editor editor=new SpeedGraph.Editor(d.store,m);
        editor.setName("graphEditor");s.addLine(editor,326);
        s.submit("Сохранить",()->{graph=editor.draft;graph.save(d.store);rebuild();});
    }
    void restyle(){
        BufferedImage old=null;
        if(rate()>0&&sheet!=null&&(long)getWidth()*getHeight()<5500000){
            old=new BufferedImage(getWidth(),getHeight(),BufferedImage.TYPE_INT_RGB);
            Graphics2D layer=old.createGraphics();printAll(layer);layer.dispose();
        }
        resetTheme();d.setIconImage(logo());rebuild();
        if(sheet!=null){
            int pos=sheet.list.getVerticalScrollBar().getValue();
            appearance();sheet.start=time-320;sheet.animate();
            sheet.validate();sheet.list.getVerticalScrollBar().setValue(pos);
        }
        styleStart=time;previousStyle=old;
    }
    void custom(){
        Sheet s=show("Редактор темы");s.note(ru("Цвет акцента в формате HEX","Accent color in HEX"));
        JTextField input=s.input(String.format("#%06X",prefs.getInt("custom",0x4562ad)&0xffffff));
        s.submit("Сохранить",()->{
            String v=input.getText().replace("#","").trim();
            if(!v.matches("[a-fA-F0-9]{6}")){custom();message("HEX · #703049");return;}
            prefs.putInt("custom",Integer.parseInt(v,16));prefs.putInt("palette",5);restyle();appearance();
        });
    }
    void personalize(){
        Sheet s=show("Главный экран");
        s.note(ru("Ник и приветствие","Nickname and greeting"));
        JTextField nick=s.input(prefs.get("nick","Guest"));int[] choice={prefs.getInt("greeting",0),prefs.getInt("clock",0),prefs.getInt("badge",0),prefs.getInt("date",0),prefs.getBoolean("hideName",false)?1:0};
        s.segment(new String[]{"English","Русский",ru("Своё","Custom"),ru("Скрыть","Hide")},choice[0],i->choice[0]=i);
        JTextField phrase=s.input(prefs.get("phrase",ru("Снова в пути","On the road")));
        s.segment(new String[]{ru("Показать ник","Show name"),ru("Скрыть ник","Hide name")},choice[4],i->choice[4]=i);
        s.note(ru("Часы","Clock"));
        s.segment(new String[]{ru("В два ряда","Stacked"),ru("В строку","Inline"),ru("Скрыть","Hide")},choice[1],i->choice[1]=i);
        s.note(ru("Значок на кнопке","Power badge"));
        s.segment(new String[]{"ON / OFF","ВКЛ / ВЫКЛ",ru("Скрыть","Hide")},choice[2],i->choice[2]=i);
        s.note(ru("Дата","Date"));s.segment(new String[]{ru("С днём недели","Weekday"),ru("Числа","Numbers"),ru("Скрыть","Hide")},choice[3],i->choice[3]=i);
        s.submit("Сохранить",()->{
            String n=clean(nick.getText(),24);
            prefs.put("nick",n.isEmpty()?"Guest":n);prefs.put("phrase",clean(phrase.getText(),36));
            prefs.putInt("greeting",choice[0]);prefs.putInt("clock",choice[1]);prefs.putInt("badge",choice[2]);
            prefs.putInt("date",choice[3]);prefs.putBoolean("hideName",choice[4]==1);rebuild();
        });
    }
    final ClipPlayer player=new ClipPlayer(this);
    void scene(int n){
        player.stop();prefs.putInt("scene",n);repaint();
    }
    void scenePanel(){
        Sheet s=show("Живой фон");
        int mode=prefs.getInt("scene",0);
        s.note("Для блока «Горы и часы». Выбери статичный фон, чтобы отключить анимацию.");
        s.item(mode==0?"check":"moon","Статичный фон","Горы или выбранное фото",()->scene(0));
        s.item(mode==1?"check":"refresh","Горы по времени","Рассвет, день, закат и ночь",this::sunPanel);
        s.item("file","Выбрать видео",ru("MP4 · H.264 · до 48 МБ · без звука","MP4 · H.264 · up to 48 MB · silent"),()->{
            JFileChooser picker=new JFileChooser();
            picker.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("MP4","mp4"));
            if(picker.showOpenDialog(d)!=JFileChooser.APPROVE_OPTION)return;
            File f=picker.getSelectedFile();
            if(!f.isFile()||f.length()>48L*1024*1024||!f.getName().toLowerCase(Locale.ROOT).endsWith(".mp4")){
                message("Выбери MP4 до 48 МБ");return;
            }
            prefs.put("clip",f.getAbsolutePath());scene(2);
        });
        if(!prefs.get("clip","").isEmpty()){
            s.item(mode==2?"check":"power","Моё видео",new File(prefs.get("clip","")).getName(),()->scene(2));
            s.note("Затемнение видео");
            int[] shades={0,20,40,60,80};
            s.segment(new String[]{"0%","20%","40%","60%","80%"},Arrays.binarySearch(shades,prefs.getInt("clipShade",40)),i->{prefs.putInt("clipShade",shades[i]);repaint();});
            s.item("close",ru("Забыть видео","Forget video"),"Оригинал останется на устройстве",()->{
                prefs.remove("clip");if(mode==2)scene(0);
            });
        }
    }
    JSlider hourLine(Sheet s,String label,int low,int start){
        JSlider bar=new JSlider(low,low+11,start);bar.setOpaque(false);
        bar.setName(label);bar.setMajorTickSpacing(1);bar.setPaintTicks(true);bar.setSnapToTicks(true);
        bar.getAccessibleContext().setAccessibleName(tr(label));
        JLabel info=new JLabel();info.setForeground(m.ink);info.setFont(medium.deriveFont(16f));
        Runnable refresh=()->info.setText(tr(label)+String.format(Locale.ROOT,"   %02d:00",bar.getValue()));
        refresh.run();bar.addChangeListener(e->refresh.run());
        s.addLine(info,28);s.addLine(bar,45);return bar;
    }
    void sunPanel(){
        Sheet s=show("Горы по времени");
        s.note("По местному времени устройства, без геолокации.");
        JSlider rise=hourLine(s,"Рассвет",0,prefs.getInt("sunrise",6));
        JSlider set=hourLine(s,"Закат",12,prefs.getInt("sunset",19));
        s.submit("Включить",()->{prefs.putInt("sunrise",rise.getValue());prefs.putInt("sunset",set.getValue());scene(1);});
    }
    void wallpaper(){
        Sheet s=show("Обои приветствия");
        s.item("file","Открыть файл","PNG · JPEG",()->pickImage(false));
        s.note(ru("Затемнение фотографии","Photo shade"));
        int[] alpha={45,75,105,145,185};s.segment(new String[]{"18%","29%","41%","57%","73%"},Arrays.binarySearch(alpha,prefs.getInt("shade",105)),i->{prefs.putInt("shade",alpha[i]);repaint();});
        s.item("moon",ru("Вернуть горы","Restore mountains"),"",()->{imageRequest++;wall=null;prefs.remove("wall");scene(0);});
    }
    void language(){
        Sheet s=show("Язык · Language");s.segment(new String[]{"Русский","English"},Desktop.english?1:0,i->{
            Desktop.english=i==1;d.store.putBoolean("english",Desktop.english);closeSheet();rebuild();header.repaint();nav.repaint();
        });
    }
    void about(){
        Sheet s=show("О приложении");s.note("Vela 3.10 · "+(Session.WINDOWS?"Windows":"Linux")+" x64\nXray 26.11.9 · sing-box 1.14.10\nOpenJDK 21 · Roboto · ZXing");
        s.note(ru("Настройки сохраняются на компьютере. Чтобы сохранить профили после выхода, создай зашифрованную копию.","Preferences are stored locally. Create an encrypted backup to keep profiles after quitting."));
        s.note(ru("Сочетания клавиш Ctrl + 1, 2, 3 переключают вкладки. Esc закрывает панель.","Ctrl + 1, 2, 3 switch tabs. Esc closes a sheet."));
    }
    void search(){
        Sheet s=show(ru("Поиск и фильтры","Search and filters"));JTextField q=s.input(filter);
        s.segment(new String[]{ru("Все","All"),ru("Избранное","Favorites")},onlyFavorites?1:0,i->onlyFavorites=i==1);
        s.segment(new String[]{ru("По порядку","In order"),"По пингу"},sortPing?1:0,i->sortPing=i==1);
        s.submit(ru("Показать","Show"),()->{filter=q.getText().trim();rebuild();});
    }
    void access(){
        if(!editable())return;
        Sheet s=show("Обход блокировок");
        s.note(ru("Для России и других стран. DNS идёт через VPN. Блокировка UDP на порту 443 помогает браузеру выбрать TCP. Некоторые приложения требуют UDP. Прямые исключения сохраняются.","Routes DNS through VPN and blocks UDP on port 443 so browsers can use TCP. Some apps need UDP. Direct rules remain in effect."));
        s.submit(d.access.isSelected()?ru("Выключить режим","Disable"):ru("Включить режим","Enable"),()->{d.access.doClick(0);rebuild();});
    }
    void guard(){
        Sheet s=show("Защита при обрыве");
        s.note(ru("При сбое рабочего ядра Vela удерживает интерфейс VPN до перезапуска. При завершении самого приложения возможен прямой доступ.","Vela holds the tunnel during worker restarts. If the entire application exits, direct access may resume."));
        if(Session.WINDOWS){s.note(ru("Блокировка через брандмауэр Windows не включена.","Windows firewall lockdown is not enabled."));return;}
        s.note(ru("Дополнительная защита Linux блокирует прямой выход всей системы, в том числе SSH. Включай её только локально. После аварии восстанови сеть из папки Vela командой","The optional Linux firewall blocks direct traffic, including SSH. Enable locally only. After a crash, restore networking from the Vela directory with"));
        s.note("sudo ./unlock-linux");
        if(d.working)s.note("Сначала отключи VPN");
        else s.submit(d.strict?ru("Отключить фильтр Linux","Disable Linux firewall"):ru("Включить фильтр Linux","Enable Linux firewall"),()->{d.strict=!d.strict;rebuild();});
    }
    void dns(){
        if(!editable())return;
        Sheet s=show("Защищённый DNS");
        for(String url:new String[]{Options.DOH,Options.ADS,"tls://1.1.1.1","https://dns.quad9.net/dns-query"}){
            String label=url.equals(Options.ADS)?"AdGuard DNS":url.contains("quad9")?"Quad9":url.startsWith("tls:")?"Cloudflare · DoT":"Cloudflare · DoH";
            s.item(url.equals(d.resolver)?"check":"globe",label,url,()->{d.resolver=url;rebuild();});
        }
        JTextField address=s.input(d.resolver);
        s.submit("Сохранить",()->{try{String uri=address.getText().trim();Options.dns(uri);d.resolver=uri;rebuild();}catch(Exception e){dns();message("https://host/dns-query  ·  tls://host");}});
    }
    void application(){
        Sheet s=show("Приложения");
        if(!d.working){
            s.note(ru("Имя процесса, например firefox. Если система не определит его, трафик пойдёт на основной сервер. Для ручного SOCKS5 оставь поле пустым.","Process name, e.g. firefox. Unidentified flows use the primary server. Leave blank for manual SOCKS5."));
            JTextField key=s.input(d.appName.equals("@manual")?"":d.appName);
            s.item("server","Сервер для приложения",linked(d.target),()->{
                String v=key.getText().trim();
                if(!v.isEmpty()&&!v.matches("[a-zA-Z0-9._+ -]{1,100}")){message(ru("Проверь имя процесса","Check process name"));return;}
                pickTarget(false,v);
            });
        }
        s.item("link","SOCKS5",ru("Параметры текущего сеанса","Session details"),()->{
            Benchmark params=d.manual;
            Sheet a=show("SOCKS5");
            if(params==null){a.note(ru("Назначь сервер приложению и подключись.","Choose an app server and connect."));return;}
            a.note("127.0.0.1  ·  "+params.port+"\nUser   vela");a.item("shield",ru("Пароль на время сеанса","Session password"),ru("Показать на 20 секунд","Show for 20 seconds"),()->d.showPassword(params));
            a.note(ru("Не передавай этот пароль другим. Выбери DNS через прокси.","Keep private. Enable proxy DNS."));
        });
    }
    String linked(String link){for(Profile p:d.items)if(p.link.equals(link))return name(p);return tr("Выкл.");}
    void fallback(){
        if(!editable())return;Sheet s=show("Восстановление связи");
        s.note(ru("Если назначен резервный сервер, Vela проверяет TLS на connectivitycheck.gstatic.com каждые 30 секунд. После трёх ошибок сервер меняется.","Fallback enables a TLS check to connectivitycheck.gstatic.com every 30 seconds. Three failures switch servers."));
        s.item("refresh","Резервный сервер",linked(d.backup),()->pickTarget(true,""));
    }
    void pickTarget(boolean backup,String process){
        Sheet s=show(backup?"Резервный сервер":"Сервер для приложения");
        s.item("close","Выкл.","",()->{if(backup)d.backup="";else d.target=d.appName="";rebuild();});
        for(Profile p:d.items)if(!p.plain&&!p.blocked&&(!backup||p!=selected()))s.item("server",name(p),p.protocol,()->{
            if(backup)d.backup=p.link;else{d.appName=process.isBlank()?"@manual":process;d.target=p.link;}rebuild();
        });
    }
    void schedule(){
        if(!editable())return;
        Sheet s=show("Автообновление подписок");
        s.note(ru("Для последней HTTPS-подписки. Только когда окно открыто и VPN отключён. Изменения списка сбрасывают назначения серверов.","For the last HTTPS subscription while Vela is open and disconnected. Refreshing resets server assignments."));
        for(int i:new int[]{0,1,6,12,24})s.item(i==d.refreshHours?"check":"refresh",i==0?"Выкл.":i+ru(" ч"," h"),"",()->{
            d.refreshHours=i;d.nextRefresh=System.currentTimeMillis()+3600000L*i;rebuild();
        });
    }
    void privacy(){
        Sheet s=show("Конфиденциальность");
        s.item("file","Сохранить копию","AES-256-GCM · .vela",()->{if(editable())d.saveCopy(true);});
        s.item("refresh","Восстановить копию",".vela",()->{if(editable()){d.saveCopy(false);rebuild();}});
        s.item("info","Журнал событий","Только в памяти, без адресов и ключей",()->{
            Sheet a=show("Журнал событий");String log=d.journal.dump();a.note(log.isEmpty()?"—":log);a.submit("Очистить",d.journal::clear);
        });
    }
    void feedLibrary(){
        if(!editable())return;
        Sheet s=show("Группы подписок");
        s.note("Сохраняются ссылка и защищённые профили до выхода. Открытие группы заменяет список и сбрасывает резерв, приложения и расписание.");
        s.item("plus","Запомнить текущую","До 16 HTTPS-подписок",d::remember);
        int i=0;
        for(Desktop.Feed f:d.feeds.values()){
            String name=(++i)+" · "+f;
            s.item("link",name,Options.usage(f.batch.usage),()->{
                Sheet a=show(name);a.item("server","Открыть","Последняя сохранённая версия",()->d.switchFeed(f));
                a.item("trash","Забыть","Текущий список останется",()->{d.feeds.remove(f.url);feedLibrary();});
            });
        }
    }
    void subscriptions(){
        Sheet s=show("Подписки");
        s.note(d.quota.getText());
        s.item("link","Группы подписок","В памяти до выхода · "+d.feeds.size(),this::feedLibrary);
        s.item("plus","Добавить сервер","VLESS, TUIC, YAML, JSON, WireGuard, OpenVPN",()->editSource(false));
        if(!d.source.getText().isBlank()){
            s.item("edit","Изменить источник",ru("Ссылка или список профилей","Link or profile list"),()->editSource(true));
            s.item("refresh","Обновить","",this::refresh);
        }
        s.item("refresh","Автообновление подписок","",this::schedule);
        s.item("file","Сохранить копию",ru("Под паролем · ссылки по желанию","Password protected · optional subscription URLs"),()->{if(editable())d.saveCopy(true);});
        s.item("file","Восстановить копию",".vela",()->{if(editable()){d.saveCopy(false);rebuild();}});
    }
    void editSource(boolean edit){
        if(!editable())return;
        Sheet s=show(edit?"Изменить источник":"Добавить сервер");
        s.note(ru("HTTPS-подписка, ссылки по одной на строку или конфигурация. Профили хранятся до выхода.",
            "HTTPS subscription, one link per line or a configuration. Profiles are kept until exit."));
        JTextArea raw=s.multi(edit?d.source.getText():"");
        s.submit("Импортировать",()->importText(raw.getText()));
        s.item("paste","Из буфера","",this::paste);
        s.item("qr","QR-код","PNG · JPEG",()->pickImage(true));
        s.item("file","Файл","TXT · YAML · JSON · CONF · OVPN",this::pick);
        SwingUtilities.invokeLater(raw::requestFocusInWindow);
    }
    void paste(){
        if(!editable())return;
        try{importText((String)Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor));}
        catch(Exception ex){message("В буфере нет текста");}
    }
    void pick(){
        if(!editable())return;
        JFileChooser picker=new JFileChooser();
        if(picker.showOpenDialog(d)!=JFileChooser.APPROVE_OPTION)return;
        try{importText(new String(Profile.read(new java.io.FileInputStream(picker.getSelectedFile()),Profile.LIMIT),java.nio.charset.StandardCharsets.UTF_8));}
        catch(Exception ex){message("Не удалось прочитать файл");}
    }
    void refresh(){
        if(!editable())return;
        if(!d.source.getText().trim().startsWith("https://")){editSource(true);return;}
        importText(d.source.getText());
    }
    void importText(String input){
        if(!editable())return;
        String raw=input.trim();
        if(raw.isEmpty()||raw.length()>Profile.LIMIT){message("Проверь размер и содержимое файла");return;}
        boolean remote=raw.startsWith("https://")&&!raw.contains("\n");
        if(remote||!d.items.isEmpty()){
            String host="";
            if(remote)try{host=Profile.subscription(raw).getAuthority();}catch(Exception e){message("Проверь адрес подписки");return;}
            Sheet s=show(remote?"Подписка":"Импортировать");
            if(remote)s.note(ru("Загрузить список серверов с ","Load profiles from ")+host+"?");
            if(!d.items.isEmpty())s.note(ru("При успешном импорте текущий список будет заменён. Настройки резерва и приложений сбросятся.",
                "Successful import replaces this list and resets fallback and app settings."));
            s.submit("Импортировать",()->loadSource(raw,remote));
        }else loadSource(raw,false);
    }
    void confirmImport(Profile.Batch batch,String raw){
        int n=batch.plainCount();
        if(n==0){applyProfiles(batch,raw);return;}
        Sheet s=show("VLESS без защиты");
        s.note(ru("Незашифрованных профилей в списке","Unencrypted profiles")+" · "+n);
        s.note(ru("Ключ и незашифрованные данные могут быть перехвачены. Разрешение действует только на этот импорт. Сервер без защиты можно выбрать только вручную.",
            "Keys and unencrypted data can be intercepted. Consent is for this import only. Select an unprotected profile manually."));
        if(n<batch.items.size())s.submit("Только защищённые",()->{
            try{applyProfiles(batch.protectedOnly(),raw);}catch(Exception ex){message("Проверь формат ссылки или файла");}
        });
        s.item("shield","Добавить без защиты","VLESS",()->applyProfiles(batch,raw));
        s.item("close","Отмена","",()->{});
    }
    void applyProfiles(Profile.Batch batch,String raw){
        if(d.working||d.refreshing||batch.items.isEmpty())return;
        try{
            if(d.acceptReviewed(batch)){
                if(!d.source.getText().equals(raw))d.refreshHours=0;
                d.source.setText(raw);
                if(raw.startsWith("https://")&&!raw.contains("\n")){
                    d.imported=raw;
                    if(d.feeds.containsKey(raw))d.feeds.put(raw,new Desktop.Feed(raw,d.items,batch.usage));
                }
                filter="";onlyFavorites=false;ping.clear();go(1);rebuild();
            }
        }catch(Exception e){message("Проверь формат ссылки или файла");}
    }
    void loadSource(String raw,boolean remote){
        if(!editable())return;
        cancelProbe();loading=true;d.connect.setEnabled(false);rebuild();
        new SwingWorker<Profile.Batch,Void>(){
            protected Profile.Batch doInBackground()throws Exception{return remote?Profile.fetch(raw,null):Profile.review(raw);}
            protected void done(){
                try{
                    Profile.Batch batch=get();
                    if(batch.items.isEmpty())throw new IllegalArgumentException();
                    confirmImport(batch,raw);
                }catch(Exception e){
                    message(e.getCause() instanceof Profile.DeviceRequired?"Подписка требует HWID. На ПК он не отправляется.":
                        remote?"Не удалось загрузить подписку":"Проверь формат ссылки или файла");
                }finally{loading=false;d.connect.setEnabled(true);rebuild();}
            }
        }.execute();
    }
    void pickImage(boolean qr){
        if(qr&&!editable())return;
        JFileChooser picker=new JFileChooser();
        picker.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("PNG, JPEG","png","jpg","jpeg"));
        if(picker.showOpenDialog(d)==JFileChooser.APPROVE_OPTION)readImage(picker.getSelectedFile().toPath(),qr,true);
    }
    long imageRequest;
    void readImage(Path path,boolean qr,boolean notify){
        long request=++imageRequest;
        new SwingWorker<BufferedImage,Void>(){
            String data;
            protected BufferedImage doInBackground()throws Exception{
                if(!Files.isRegularFile(path)||Files.size(path)>16777216)throw new java.io.IOException();
                try(javax.imageio.stream.ImageInputStream stream=ImageIO.createImageInputStream(path.toFile())){
                    javax.imageio.ImageReader reader=ImageIO.getImageReaders(stream).next();
                    try{
                        reader.setInput(stream);int w=reader.getWidth(0),h=reader.getHeight(0);
                        if(w<1||h<1||(long)w*h>16777216)throw new java.io.IOException();
                        BufferedImage img=reader.read(0);
                        if(qr){
                            var lum=new com.google.zxing.RGBLuminanceSource(w,h,img.getRGB(0,0,w,h,null,0,w));
                            var bitmap=new com.google.zxing.BinaryBitmap(new com.google.zxing.common.HybridBinarizer(lum));
                            data=new com.google.zxing.qrcode.QRCodeReader().decode(bitmap).getText();
                        }
                        return img;
                    }finally{reader.dispose();}
                }
            }
            protected void done(){
                if(request!=imageRequest)return;
                try{
                    BufferedImage result=get();
                    if(qr){if(sheet==null)importText(data);}
                    else{wall=result;if(notify)scene(0);prefs.put("wall",path.toAbsolutePath().toString());repaint();}
                }catch(Exception ex){if(notify)message(qr?"Не удалось прочитать QR-код":"Не удалось открыть изображение");}
            }
        }.execute();
    }
    void routes(){
        if(!editable())return;
        Sheet s=show("Правила маршрутов");
        s.note(ru("Сверху вниз до первого совпадения. Остальное через VPN. Прямой маршрут раскрывает твой IP.","First match wins. Other traffic uses VPN. Direct routing exposes your IP."));
        s.item("plus","Добавить правило","",()->rule(-1,""));
        s.item("search","Проверить маршрут","Домен, IP или порт",()->{
            Sheet a=show("Проверить маршрут");a.note(Routes.SCOPE);a.note("example.org, 192.168.1.1, udp:443");
            JTextField dest=a.input("");
            a.submit("Проверить",()->{
                try{String result=new Routes(d.policy.getText()).preview(dest.getText());show("Маршрут").note(result);}
                catch(Profile.Problem bad){message(bad.getMessage());}
            });
        });
        s.item("globe","Готовые правила","Добавить в конец списка",()->{
            Sheet a=show("Готовые правила");a.note("Прямой маршрут открывает твой IP. Блокировка UDP 443 может нарушить работу приложений.");
            for(int i=0;i<Routes.PACKS.length;i++){
                int k=i;a.item("plus",Routes.PACKS[i],Routes.SETS[i].replace("\n"," · "),()->{
                    try{setRoutes(Routes.appendPack(d.policy.getText(),k));}catch(Profile.Problem bad){message(bad.getMessage());}
                });
            }
        });
        String policy=d.policy.getText();
        try{
            new Routes(policy);int i=0;
            for(String row:Routes.rows(policy)){
                int index=i++;
                s.item("globe",Routes.target(row),Routes.caption(row),()->rule(index,row));
            }
        }catch(Profile.Problem bad){s.note(bad.getMessage());}
        s.item("globe","Зоны","Напрямую",()->{
            Sheet a=show("Зоны");a.note("Сайты в этих зонах будут открываться напрямую.");
            for(int i=0;i<Options.COUNTRIES.length;i++){
                int k=i;a.item("globe",Options.COUNTRIES[i],"",()->setRoutes((policy+"\n"+Options.preset(k)).trim()));
            }
        });
        s.item("edit",ru("Редактор правил","Rule editor"),"",()->{
            Sheet a=show("Правила маршрутов");a.note(Routes.HELP);JTextArea input=a.multi(policy);
            a.submit("Применить",()->setRoutes(input.getText()));
        });
        s.note(ru("«Запомнить правила» сохраняет их в открытом виде на этом компьютере.","Remember rules stores them as plain text on this computer."));
        s.submit("Запомнить правила",()->d.save.doClick(0));
    }
    void setRoutes(String value){
        try{new Routes(value);d.policy.setText(value);rebuild();routes();}
        catch(Profile.Problem bad){message(bad.getMessage());}
    }
    void rule(int index,String old){
        Sheet s=show(index<0?"Добавить правило":"Изменить правило");
        int[] mode={index<0?0:Arrays.asList(Routes.CAPTIONS).indexOf(Routes.caption(old))};
        s.segment(Routes.CAPTIONS,mode[0],i->mode[0]=i);
        s.note(ru("Домен, IP, сеть или порт, например example.org, 192.0.2.0/24 или udp:443.","Domain, IP, network or port, e.g. example.org, 192.0.2.0/24 or udp:443."));
        JTextField value=s.input(index<0?"":Routes.target(old));
        s.submit("Применить",()->{
            try{setRoutes(Routes.change(d.policy.getText(),index,Routes.make(mode[0],value.getText()),false));}
            catch(Profile.Problem bad){message(bad.getMessage());}
        });
        if(index>=0)s.item("trash","Удалить","",()->{
            try{setRoutes(Routes.change(d.policy.getText(),index,"",false));}
            catch(Profile.Problem bad){message(bad.getMessage());}
        });
        SwingUtilities.invokeLater(value::requestFocusInWindow);
    }
    volatile java.net.Socket probeSocket;
    volatile Process probeWorker;
    void cancelProbe(){
        probeId++;probeBusy=false;
        try{if(probeSocket!=null)probeSocket.close();}catch(Exception ignored){}
        Process child=probeWorker;if(child!=null)child.destroy();
        requestRebuild();
    }
    void probe(boolean all,boolean auto){
        if(probeBusy){cancelProbe();return;}
        if(d.items.isEmpty()){editSource(false);return;}
        if(!all&&selected()==null){go(1);return;}
        measure(all?new ArrayList<>(d.items):Collections.singletonList(selected()),auto);
    }
    static org.json.JSONObject probeConfig(Profile p,Bridge local)throws Exception{
        if(p.blocked||p.plain)throw new java.io.IOException();
        if(p.tuic==null){
            org.json.JSONObject cfg=new org.json.JSONObject(p.config);
            cfg.put("inbounds",new org.json.JSONArray());
            return new org.json.JSONObject(new Benchmark(local).attach(cfg.toString()));
        }
        return local.tuic(p).put("inbounds",Profile.arr(Profile.obj("type","socks","listen",Bridge.HOST,"listen_port",local.port,
            "users",Profile.arr(Profile.obj("username","vela","password",local.secret)))));
    }
    long latency(Profile p,Benchmark active,long id)throws Exception{
        Process child=null;
        try(java.net.Socket raw=new java.net.Socket()){
            if(id!=probeId)return -1;
            probeSocket=raw;
            if(active==null){
                Bridge local=new Bridge();
                child=Session.spawn(p.tuic==null?"xray":"sing-box",probeConfig(p,local));
                probeWorker=child;
                if(id!=probeId)return -1;
                local.ready(child);active=new Benchmark(local);
            }
            long start=System.nanoTime();
            try(javax.net.ssl.SSLSocket tls=active.socket(raw,"connectivitycheck.gstatic.com")){
                return (System.nanoTime()-start)/1000000;
            }
        }finally{
            Session.terminate(child);
            if(id==probeId){probeWorker=null;probeSocket=null;}
        }
    }
    void measure(List<Profile> profiles,boolean auto){
        if(probeBusy){cancelProbe();return;}
        if(loading||d.refreshing)return;
        Benchmark active=d.benchmark;
        if(d.working&&(active==null||auto||profiles.size()!=1||profiles.get(0)!=selected())){
            message("Сначала отключи VPN");return;
        }
        profiles=new ArrayList<>(profiles);
        profiles.removeIf(p->p.plain||p.blocked);
        if(profiles.isEmpty()){message("Выбери защищённый сервер");return;}
        final List<Profile> jobs=profiles;
        long id=++probeId;probeBusy=true;rebuild();
        Map<String,Long> results=new LinkedHashMap<>();
        new SwingWorker<Profile,Long>(){
            int index=0;
            protected Profile doInBackground()throws Exception{
                if(active==null)CoreUpdate.verify(Path.of("."),Session.WINDOWS);
                long min=Long.MAX_VALUE;Profile best=null;
                for(Profile p:jobs){
                    if(id!=probeId)break;
                    long ms=-1;
                    try{ms=latency(p,active,id);}catch(Exception failed){}
                    results.put(p.id,ms);
                    if(ms>=0&&ms<min){min=ms;best=p;}
                    publish(ms);
                }
                return best;
            }
            protected void process(List<Long> values){
                if(id!=probeId)return;
                for(long ms:values)ping.put(jobs.get(index++).id,ms);
                requestRebuild();
            }
            protected void done(){
                if(id!=probeId)return;
                probeBusy=false;
                try{
                    Profile best=get();
                    results.forEach(quality::add);
                    if(auto&&best!=null){
                        long min=Long.MAX_VALUE;
                        for(Profile p:jobs){
                            long score=quality.score(p.id,results.getOrDefault(p.id,-1L));
                            if(score<min){best=p;min=score;}
                        }
                    }
                    if(best==null)message("Нет ответа");
                    else if(auto&&!d.working&&d.items.contains(best))select(d.items.indexOf(best));
                    else if(jobs.size()==1)message(delay(best));
                }catch(Exception ex){message("Проверь файлы ядер Vela");}
                rebuild();
            }
        }.execute();
    }
}
