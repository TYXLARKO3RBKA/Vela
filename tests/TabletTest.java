package io.vela.client;

import java.awt.*;
import java.awt.event.InputEvent;
import javax.swing.*;
import javax.imageio.ImageIO;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicReference;

/** Run in a disposable X11 display with an empty preferences directory. No VPN connection. */
public class TabletTest {
    static Desktop desktop;
    static Tablet ui;
    static Robot robot;
    static Path out;
    static boolean movie;
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static void edt(Runnable job)throws Exception{SwingUtilities.invokeAndWait(job);}
    static void waitFor(int ms)throws Exception{Thread.sleep(ms);edt(()->Toolkit.getDefaultToolkit().sync());}
    static void snap(String name)throws Exception{
        if(movie)return;
        waitFor(480);
        ImageIO.write(robot.createScreenCapture(desktop.getBounds()),"png",out.resolve(name+".png").toFile());
        System.out.println(name);
    }
    static Component find(Component c,String key){
        if(key.equals(c.getName()))return c;
        if(c instanceof Container)for(Component child:((Container)c).getComponents()){
            Component r=find(child,key);if(r!=null)return r;
        }
        return null;
    }
    static void click(String key)throws Exception{
        AtomicReference<Point> pos=new AtomicReference<>();
        edt(()->{
            Component c=find(ui.sheet==null?ui:ui.sheet,key);
            if(c==null)throw new AssertionError("Missing "+key);
            Point p=c.getLocationOnScreen();p.translate(c.getWidth()/2,c.getHeight()/2);pos.set(p);
        });
        Point p=pos.get();robot.mouseMove(p.x,p.y);Thread.sleep(movie?140:50);
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);Thread.sleep(movie?130:50);
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);waitFor(movie?900:350);
        if(!movie)for(int tries=0;tries<40;tries++){
            var busy=new java.util.concurrent.atomic.AtomicBoolean();
            edt(()->busy.set(ui.sheet!=null&&(ui.sheet.closing||ui.sheet.last<1)));
            if(!busy.get())break;
            waitFor(50);
        }
    }
    static String samples(){
        String uuid="ecabc912-0d1d-457e-b15f-6cec016a6944";
        String[] names={"🇩🇪 Frankfurt","🇫🇮 Helsinki","🇫🇷 Paris","🇳🇱 Amsterdam","🇸🇪 Stockholm","🇯🇵 Tokyo"};
        StringBuilder text=new StringBuilder();int i=0;
        for(String name:names){
            String host="@demo"+(++i)+".example.org:443";
            text.append(i%2==0?"tuic://"+uuid+":demo"+host+"?sni=example.org":"vless://"+uuid+host+"?security=tls");
            text.append("#").append(name.replace(" ","%20")).append("\n");
        }
        return text.toString();
    }
    static void test()throws Exception{
        robot=new Robot();robot.mouseMove(1300,950);
        edt(()->{
            desktop=new Desktop();desktop.setUndecorated(true);desktop.setBounds(0,0,1180,800);
            ui=desktop.tablet;desktop.setVisible(true);
        });
        waitFor(850);snap("Linux");
        if(movie){Files.writeString(out.resolve("ready"),"");Thread.sleep(2300);}
        if(!movie){
            click("power");check(ui.sheet!=null);snap("Import");click("Закрыть");check(ui.sheet==null);
            edt(()->desktop.setSize(480,900));snap("Portrait");check(!ui.wide);
            edt(()->desktop.setSize(900,600));snap("Compact");check(ui.wide);
            edt(()->desktop.setSize(1180,800));waitFor(300);
        }
        edt(()->ui.importText(samples()));waitFor(1050);
        check(desktop.items.size()==6&&ui.tab==1);snap("Servers");
        click("map");check(ui.sheet!=null);snap("Map");click("Закрыть");
        click("profile1");check(ui.tab==0&&ui.selected().protocol.equalsIgnoreCase("TUIC"));snap("Profile");
        if(!movie){
            click("Режим Vela");click("Простой");
            check(ui.simple() && find(ui,"metrics")==null&&find(ui,"side")==null);snap("Simple");
            click("Режим Vela");click("Настроить экран");click("Круг");snap("Customize");
            click("Сохранить");check(ui.m.buttonShape==1);snap("Circle");
            click("Режим Vela");click("Живой фон");click("Горы по времени");snap("SunSettings");
            click("Включить");check(ui.prefs.getInt("scene",-1)==1);snap("Sun");
            String clip=System.getenv("VELA_TEST_CLIP");
            if(clip!=null){
                edt(()->{ui.prefs.put("clip",clip);ui.scene(2);});
                waitFor(2500);check(ui.player.frame!=null);
                Process decoder=ui.player.process;
                java.awt.image.BufferedImage oldFrame=ui.player.frame;
                waitFor(500);check(ui.player.frame!=oldFrame&&decoder==ui.player.process);
                click("tab1");check(ui.player.process==null&&!decoder.isAlive());click("tab0");
            }
            click("Режим Vela");click("Живой фон");click("Статичный фон");
            check(ui.prefs.getInt("scene",-1)==0&&ui.player.process==null);
            click("Режим Vela");click("Полный");
            check(!ui.simple()&&ui.m.buttonShape==0&&find(ui,"metrics")!=null);
        }
        click("tab2");check(ui.tab==2);snap("Settings");click("Интерфейс");snap("Style");
        click("Тёмная");check(ui.prefs.getInt("mode",0)==2);
        click("Сирень");check(ui.prefs.getInt("palette",0)==2);snap("StyleNight");
        click("Закрыть");click("tab0");snap("Night");
        if(movie){
            waitFor(900);
            edt(()->{desktop.locked(true);desktop.showState("Connecting",Desktop.BLUE);});
            waitFor(1450);
            edt(()->{desktop.benchmark=new Benchmark(1,"demo");desktop.showState("Active",Desktop.BLUE);});
            waitFor(1900);
            edt(()->{desktop.benchmark=null;desktop.stopping=true;desktop.showState("Stopping",Desktop.MUTE);});
            waitFor(750);
            edt(()->{desktop.locked(false);desktop.showState("Off",Desktop.MUTE);});
            waitFor(1350);return;
        }
        edt(()->ui.loadSource("bad value",false));waitFor(580);check(desktop.items.size()==6);
        String insecure="vless://ecabc912-0d1d-457e-b15f-6cec016a6944@demo.example.org:443?security=none&type=tcp#demo";
        edt(()->ui.loadSource(insecure,false));waitFor(600);
        check(ui.sheet!=null&&find(ui.sheet,"Добавить без защиты")!=null);snap("Warning");click("Отмена");
        check(desktop.items.size()==6);
        Path file=out.resolve("test-qr.png");
        var matrix=new com.google.zxing.qrcode.QRCodeWriter().encode(samples().split("\n")[0],com.google.zxing.BarcodeFormat.QR_CODE,420,420);
        var qr=new java.awt.image.BufferedImage(420,420,java.awt.image.BufferedImage.TYPE_INT_RGB);
        for(int x=0;x<420;x++)for(int y=0;y<420;y++)qr.setRGB(x,y,matrix.get(x,y)?0:-1);
        ImageIO.write(qr,"png",file.toFile());
        edt(()->ui.readImage(file,true,true));waitFor(850);
        check(ui.sheet!=null&&find(ui.sheet,"Импортировать")!=null);click("Закрыть");Files.delete(file);
        for(int i=0;i<2;i++){
            Profile p=desktop.items.get(i);Bridge bridge=new Bridge();
            var cfg=Tablet.probeConfig(p,bridge);
            check(cfg.getJSONArray("inbounds").length()==1);
            Process proc=Session.spawn(i==0?"xray":"sing-box",cfg);
            try{bridge.ready(proc);}finally{Session.terminate(proc);}
        }
        click("tab2");click("Правила маршрутов");click("Добавить правило");click("Напрямую");
        edt(()->{for(Component c:ui.sheet.body.getComponents())if(c instanceof JTextField)((JTextField)c).setText("example.org");});
        click("Применить");check(desktop.policy.getText().equals("direct example.org"));snap("Routes");
        click("Закрыть");click("tab0");
        edt(()->{desktop.locked(true);desktop.showState("Connecting",Desktop.BLUE);});
        waitFor(350);check(ui.state==1);double angle=ui.spin;waitFor(200);check(ui.spin!=angle);
        edt(()->{desktop.benchmark=new Benchmark(1,"demo");desktop.showState("Active",Desktop.BLUE);});
        waitFor(800);check(ui.state==2&&ui.progress>.97);
        if(!movie){
            Profile chosen=ui.selected();
            click("Режим Vela");click("Простой");
            check(ui.state==2&&ui.m.buttonShape==1&&ui.selected()==chosen&&desktop.policy.getText().equals("direct example.org"));
            click("Режим Vela");click("Полный");
        }
        edt(()->Rate.example(new long[][]{ui.down,ui.up}));
        snap("Speed");check(find(ui,"graph")!=null);
        click("tab2");click("Интерфейс");click("График скорости");
        snap("Transparency");
        SpeedGraph.Editor edit=(SpeedGraph.Editor)find(ui.sheet,"graphEditor");
        edt(()->{edit.sliders[0].setValue(45);edit.sliders[1].setValue(30);});
        click("Сохранить");check(ui.graph.content==30&&ui.graph.background==45);
        SpeedGraph saved=new SpeedGraph(desktop.store);check(saved.content==30&&saved.background==45);
        click("tab0");check(find(ui,"graph")!=null);
        edt(()->{ui.graph.content=100;ui.rebuild();});check(find(ui,"graph")==null);
        edt(()->{
            WindowsSpeed view=new WindowsSpeed(desktop);
            view.accept("200 400",1000000000L);view.accept("3200 1900",2500000000L);
            check(view.down[43]==2000&&view.up[43]==1000);
            view.accept("-1 -1",3500000000L);check(view.down[43]==-1&&view.up[43]==-1);
            view.accept("0 10",4500000000L);check(view.down[43]==-1&&view.up[43]==-1);
            check(Rate.label(125000,true,false).equals("1,0 Мбит/с"));
            check(Rate.label(1024,false,true).equals("1.0 KiB/s"));
            for(int level:new int[]{0,50,100}){
                java.awt.image.BufferedImage image=new java.awt.image.BufferedImage(380,100,java.awt.image.BufferedImage.TYPE_INT_ARGB);
                Graphics2D g=image.createGraphics();
                saved.background=level;
                saved.paint(g,ui.m,380,100,ui.down,ui.up,10);
                g.dispose();check((image.getRGB(190,4)>>>24)==Rate.alpha(level));
            }
        });
        edt(()->{desktop.benchmark=null;desktop.showState("Hold",Desktop.WARN);});
        waitFor(320);check(ui.state==3);
        edt(()->{desktop.locked(false);desktop.showState("Off",Desktop.MUTE);});
        waitFor(350);check(ui.state==0);
        Profile.Batch full=Profile.batch(samples()),single=Profile.batch(samples().split("\n")[0]);
        edt(()->{
            try{
                String url="https://feed.example.org/demo";
                desktop.source.setText(url);desktop.imported=url;desktop.remember();
                check(desktop.feeds.size()==1);
                desktop.backup=desktop.items.get(2).link;String prior=desktop.backup;
                check(!desktop.refreshProfiles(single,desktop.items.get(0).id));
                check(desktop.refreshProfiles(full,desktop.items.get(0).id));check(desktop.backup.equals(prior));
                desktop.switchFeed(desktop.feeds.get(url));check(desktop.items.size()==6&&desktop.backup.isEmpty());
            }catch(Exception e){throw new AssertionError(e);}
        });
    }
    public static void main(String[] args)throws Exception{
        Thread.setDefaultUncaughtExceptionHandler((t,e)->{e.printStackTrace();System.exit(1);});
        out=Path.of(args[0]);movie=args.length>1;
        test();System.out.println("PASS tablet");System.exit(0);
    }
}
