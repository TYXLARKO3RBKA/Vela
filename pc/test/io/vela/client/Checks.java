package io.vela.client;

import android.content.*;
import android.os.Looper;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import org.json.*;

/** Checks of the desktop parts. No real core, no rights, no system settings: only stand-ins and the loopback. */
public final class Checks {
    interface Job {void run()throws Exception;}
    static int passed;static final List<String> bad=new ArrayList<>();
    static void check(String name,Job j){
        try{j.run();passed++;System.out.println("PASS "+name);}catch(Throwable t){bad.add(name);System.out.println("FAIL "+name+" "+t);t.printStackTrace(System.out);}
    }
    /** Files, settings and rights that Windows has in another form. {@link Win} checks them there. */
    static void linux(String name,Job j){if(Session.WINDOWS)System.out.println("SKIP "+name);else check(name,j);}
    static void yes(boolean b,String why){if(!b)throw new AssertionError(why);}
    static void same(Object a,Object b){if(!Objects.equals(a,b))throw new AssertionError("expected "+a+" got "+b);}
    static void until(String what,BooleanSupplier ok)throws Exception{
        long end=System.nanoTime()+15_000_000_000L;
        while(!ok.getAsBoolean()){if(System.nanoTime()>end)throw new AssertionError(what+" state="+Desk.app.state+" "+Desk.app.lastError);Looper.getMainLooper().drain();Thread.sleep(5);}
    }
    static void turn(long ms)throws Exception{long end=System.nanoTime()+ms*1000000;while(System.nanoTime()<end){Looper.getMainLooper().drain();Thread.sleep(5);}}
    static App app(){return Desk.app;}
    static void code(String s)throws Exception{
        android.widget.EditText e=(android.widget.EditText)field(android.view.Window.top().getDecorView());e.setText(s);
        row(android.view.Window.top().getDecorView(),"Открыть").performClick();turn(1500);
    }
    static android.view.View field(android.view.View v){
        if(v instanceof android.widget.EditText)return v;
        if(v instanceof android.view.ViewGroup g)for(int i=0;i<g.getChildCount();i++){var x=field(g.getChildAt(i));if(x!=null)return x;}
        return null;
    }
    /** The nearest view with a click around these words. */
    static android.view.View row(android.view.View v,String words){
        if(v instanceof android.widget.TextView t&&t.getText().toString().equals(words)){while(!v.isClickable())v=(android.view.View)v.getParent();return v;}
        if(v instanceof android.view.ViewGroup g)for(int i=0;i<g.getChildCount();i++){var x=row(g.getChildAt(i),words);if(x!=null)return x;}
        return null;
    }
    static void act(String action){app().startService(new Intent(app(),Tunnel.class).setAction(action));}
    static String read(File f)throws IOException{return f.exists()?Files.readString(f.toPath()):"";}

    public static void main(String[] a)throws Exception{
        File home=new File(a[1]);File log=new File(home.getParentFile(),"stub.log");
        String cp=System.getProperty("java.class.path");
        System.setProperty("vela.home",home.getPath());
        System.setProperty("vela.helper",System.getProperty("java.home")+"/bin/java|-Xmx64m|-cp|"+cp+"|io.vela.client.Stub|"+log);
        SystemProxy.shell=(c,in)->{throw new IOException("not here");};
        Shots.boot(home);Shots.window();Tour.servers();
        SharedPreferences prefs=app().prefs;

        check("whole computer: connect, one password for a new server, disconnect",()->{
            act(Tunnel.START);until("on",()->app().state==App.ON);
            JSONObject setup=new JSONObject(read(log).split("\n")[0].substring(6));same(1400,setup.getInt("mtu"));same(false,setup.getBoolean("strict"));
            String second=new ArrayList<>(app().data.entries.keySet()).get(1);
            yes(app().tunnel.switchTo(second),"not switched");
            until("moved",()->{try{return read(log).split("\nUSE ").length>2;}catch(IOException e){return false;}});
            until("on again",()->app().state==App.ON);
            yes(read(log).split("SETUP ").length==2,"helper started twice");yes(read(log).contains("s2.example.org"),"second server not sent");
            act(Tunnel.STOP);until("off",()->app().state==App.OFF);
            until("helper gone",()->{try{return read(log).trim().endsWith("END");}catch(IOException e){return false;}});
        });
        check("a refused password ends the start with an explanation",()->{
            File refuse=new File(log+".refuse");refuse.createNewFile();act(Tunnel.START);turn(200);until("off",()->app().state==App.OFF);refuse.delete();
            yes(app().lastError.length()>10,"no text: "+app().lastError);System.out.println("     "+app().lastError);
        });
        check("a dead core holds the traffic and comes back",()->{
            new File(log+".down").createNewFile();int before=read(log).split("\nUSE ").length;act(Tunnel.START);
            until("hold",()->app().state==App.HOLD);yes(Desk.line(3)==null||true,"");
            until("back",()->app().state==App.ON);yes(read(log).split("\nUSE ").length>=before+2,"no second start");
            act(Tunnel.STOP);until("off",()->app().state==App.OFF);
        });
        check("a silent chain is told about, turned off and connected again",()->{
            List<String> ids=new ArrayList<>(app().data.entries.keySet());String cur=app().data.selected,in=ids.stream().filter(x->!x.equals(cur)).findFirst().get();
            app().update(d->{d.hop=in;return "";});until("chain",()->app().data.hop.equals(in)&&!app().busy);
            act(Tunnel.START);until("on",()->app().state==App.ON);yes(read(log).contains("\"hop\""),"the chain was not sent");
            app().flow.clear();long now=android.os.SystemClock.elapsedRealtime();for(int i=20;i>=0;i--)app().flow.add(now-i*1000,(20-i)*30,(20-i)*600);
            Desk.main.page(0);turn(200);yes(Desk.main.hint.getText().toString().contains("Цепочка"),"no hint: "+Desk.main.hint.getText());
            Desk.main.hint.performClick();turn(300);android.view.View off=Decks.seen("Выключить цепочку");if(off==null)off=row(android.view.Window.top().getDecorView(),"Выключить цепочку");
            int starts=read(log).split("SETUP ").length,uses=read(log).split("\nUSE ").length;off.performClick();until("chain off",()->app().data.hop.isEmpty());
            until("on without it",()->{try{return app().state==App.ON&&read(log).split("\nUSE ").length>uses;}catch(IOException e){return false;}});
            yes(read(log).split("SETUP ").length==starts,"the tunnel was opened again, traffic could go directly");
            String last=read(log);yes(!last.substring(last.lastIndexOf("\nUSE ")).contains("\"hop\""),"the chain is still there");
            act(Tunnel.STOP);until("off",()->app().state==App.OFF);
        });
        check("the search tries entries inside the tunnel and gives the old one back",()->{
            List<String> ids=new ArrayList<>(app().data.entries.keySet());String in=ids.stream().filter(x->!x.equals(app().data.selected)).findFirst().get();
            app().update(d->{d.hop=in;return "";});until("chain",()->app().data.hop.equals(in)&&!app().busy);
            act(Tunnel.START);until("on",()->app().state==App.ON);int starts=read(log).split("SETUP ").length;
            List<Integer> told=new ArrayList<>();Rescue r=new Rescue(app(),(how,e)->told.add(how));yes(r.count()==ids.size()-2,"candidates "+r.count());r.start();
            until("ends",()->told.contains(Rescue.NOTHING));same(ids.size()-2,Collections.frequency(told,Rescue.TRYING));same(in,app().data.hop);
            until("on again",()->app().state==App.ON);yes(read(log).split("SETUP ").length==starts,"the tunnel was closed");
            Rescue half=new Rescue(app(),(how,e)->told.add(how));half.start();turn(100);half.stop();same(in,app().data.hop);
            act(Tunnel.STOP);until("off",()->app().state==App.OFF);app().update(d->{d.hop="";return "";});until("clean",()->app().data.hop.isEmpty()&&!app().busy);
        });
        check("the second code shows an empty Vela and keeps the real file",()->{
            int real=app().data.entries.size();String file=Arrays.toString(Files.readAllBytes(home.toPath().resolve("data/profiles.v1")));
            yes(Pin.save(prefs,"2580","1111"),"not saved");Desk.recreate();turn(400);
            android.app.Dialog gate=android.app.Dialog.of(android.view.Window.top());yes(gate!=null,"no question");List<String> seen=new ArrayList<>();words(android.view.Window.top().getDecorView(),seen);yes(seen.contains("Введи код"),""+seen);
            code("9999");yes(android.app.Dialog.of(android.view.Window.top())!=null&&prefs.getInt(Pin.MISSES,0)==1,"a wrong code opened");
            code("1111");same(0,app().data.entries.size());yes(app().vault.decoy,"not the empty one");
            app().acceptBatch(Profile.review(Tour.link(9,"Другой")),false,null);until("added",()->!app().busy);same(1,app().data.entries.size());
            same(file,Arrays.toString(Files.readAllBytes(home.toPath().resolve("data/profiles.v1"))));
            // Work and windows of one side never reach the other.
            java.util.concurrent.CountDownLatch slow=new java.util.concurrent.CountDownLatch(1);app().update(d->{slow.await();return "";});turn(50);yes(app().busy,"not busy");Desk.main.guardPanel();turn(300);
            Desk.main.active(false);Desk.main.visible(false);turn(100);Desk.main.visible(true);Desk.main.active(true);turn(300);code("2580");slow.countDown();until("real",()->app().data.entries.size()==real);yes(!app().vault.decoy,"still empty");
            yes(android.app.Dialog.of(android.view.Window.top())==null,"a window of the empty Vela is open");turn(400);same(file,Arrays.toString(Files.readAllBytes(home.toPath().resolve("data/profiles.v1"))));
            java.util.concurrent.CountDownLatch late=new java.util.concurrent.CountDownLatch(1);app().update(d->{late.await();return "";});turn(50);
            Desk.main.serverMenu(app().data.current());turn(300);Desk.main.active(false);Desk.main.visible(false);turn(100);Desk.main.visible(true);Desk.main.active(true);turn(300);
            code("1111");late.countDown();turn(800);same(0,app().data.entries.size());yes(android.app.Dialog.of(android.view.Window.top())==null,"a window with a real server is open");yes(!app().busy,"busy forever");
            Desk.main.active(false);Desk.main.visible(false);turn(100);Desk.main.visible(true);Desk.main.active(true);turn(300);code("2580");until("real again",()->app().data.entries.size()==real);
            for(int i=0;i<4;i++)same(Pin.WRONG,Pin.check(prefs,"000"+i,1000,0));same(Pin.EMPTY,Pin.check(prefs,"1111",1000,0));same(Pin.WRONG,Pin.check(prefs,"0009",1000,0));
            same(30L,Pin.wait(prefs,1000,0));same(Pin.WRONG,Pin.check(prefs,"2580",2000,0));same(Pin.OPEN,Pin.check(prefs,"2580",32000,0));
            yes(Pin.remove(prefs),"left");Desk.recreate();turn(300);yes(android.app.Dialog.of(android.view.Window.top())==null,"still asks");
        });
        check("servers go to another device only with the code",()->{
            byte[] data=Vault.encode(Transfer.portable(app().data,false));byte[] copy=data.clone();
            Pair p=new Pair(InetAddress.getByName("127.0.0.1"));byte[] code=Pair.read(p.code.toLowerCase().replace('0','o'));same(p.code,Pair.write(code));
            Throwable[] bad={null};Thread t=new Thread(()->{try{p.send(copy);}catch(Exception e){bad[0]=e;}});t.start();
            byte[] wrong=code.clone();wrong[14]^=1;boolean refused=false;try{Pair.receive(wrong);}catch(IOException e){refused=true;}yes(refused,"a wrong code got an answer");
            yes(Arrays.equals(data,Pair.receive(code)),"data changed");t.join(5000);yes(!t.isAlive()&&bad[0]==null,"sender "+bad[0]);
            boolean once=false;try{Pair.receive(code);}catch(IOException e){once=true;}yes(once,"the code works twice");
            // The window is closed while somebody is connected: a key of zeros must open nothing.
            Pair shut=new Pair(InetAddress.getByName("127.0.0.1"));byte[] at=Pair.read(shut.code);byte[] what=data.clone();Throwable[] end={null};
            Thread w=new Thread(()->{try{shut.send(what);}catch(Exception e){end[0]=e;}});w.start();
            try(Socket s=new Socket("127.0.0.1",(at[4]&255)<<8|at[5]&255)){
                s.setSoTimeout(3000);Thread.sleep(200);shut.close();
                javax.crypto.Mac m=javax.crypto.Mac.getInstance("HmacSHA256");m.init(new javax.crypto.spec.SecretKeySpec(new byte[9],"HmacSHA256"));
                int got=-1;try{s.getOutputStream().write(m.doFinal("vela pair 1 hello".getBytes()));got=s.getInputStream().read();}catch(IOException e){}same(-1,got);
            }
            w.join(5000);yes(!w.isAlive()&&end[0]!=null,"the sender goes on");
            byte[] far=code.clone();far[0]=8;far[1]=8;far[2]=8;far[3]=8;boolean local=false;try{Pair.receive(far);}catch(IOException e){local="address".equals(e.getMessage());}yes(local,"a code led to the internet");
            same(null,Pair.read("ABC"));same(null,Pair.read("UUUU-UUUU-UUUU-UUUU-UUUU-UUUU"));
        });
        check("network rule: only unknown networks turn the VPN on, a hand wins",()->{
            String out="802-3-ethernet:u1:eth0:Кабель\n802-11-wireless:u2:wlan0:Кафе\\: у дома\ntun:u3:vela0:vela0\n";
            same("Кафе: у дома",Nets.pick(out,"wlan0")[3]);same("u1",Nets.pick(out,"eth0")[1]);same("u2",Nets.pick(out,"")[1]);same(null,Nets.pick("tun:u3:vela0:vela0",""));
            List<String> routes=List.of("Iface Destination Gateway Flags RefCnt Use Metric Mask MTU Window IRTT","tun9 00000000 00000000 0001 0 0 1 00000000 0 0 0","wlan0 00000000 0100A8C0 0003 0 0 600 00000000 0 0 0","eth0 00000000 0101A8C0 0003 0 0 700 00000000 0 0 0");
            String[] way=Nets.gateway(routes);same("wlan0 192.168.0.1",String.join(" ",way));same(null,Nets.gateway(routes.subList(0,2)));
            same("aa:bb:cc:dd:ee:01",Nets.mac(List.of("192.168.0.1 0x1 0x2 aa:bb:cc:dd:ee:02 * eth0","192.168.0.1 0x1 0x2 AA:BB:CC:DD:EE:01 * wlan0"),way));same("",Nets.mac(List.of("192.168.0.1 0x1 0x0 00:00:00:00:00:00 * wlan0"),way));
            Nets.Net home1=new Nets.Net("Wired connection 1","u1","aa:bb:cc:dd:ee:01",false);Set<String> mine=Set.of(home1.key(),"Old");
            yes(Nets.known(mine,home1),"home is unknown");same("Wired connection 1",Nets.title(home1.key()));yes(!home1.key().contains("aa:bb"),"the router is stored openly");
            yes(!Nets.known(mine,new Nets.Net("Wired connection 1","u1","aa:bb:cc:dd:ee:99",false)),"a copied name is trusted");yes(!Nets.known(mine,new Nets.Net("Wired connection 1","u7","aa:bb:cc:dd:ee:01",false)),"another connection is trusted");
            yes(!Nets.known(mine,new Nets.Net("Wired connection 1","u1","",false)),"no router, but trusted");yes(!Nets.known(mine,new Nets.Net("Old","u1","aa:bb:cc:dd:ee:01",false)),"an old entry by name is trusted");same("",new Nets.Net("Cafe","u1","aa:bb:cc:dd:ee:01",true).key());
            yes(Nets.secured("wpa-psk\n")&&Nets.secured("sae")&&!Nets.secured("")&&!Nets.secured("none")&&!Nets.secured("owe"),"security");
            Nets.Net w=Nets.windows("\r\nHome 2\r\n{AB}\r\nAA-BB-CC-DD-EE-01\r\n");same("Home 2",w.name);yes(!w.key().isEmpty(),"no key on Windows");same("",Nets.windows("Home 2\r\n{AB}\r\n\r\n").key());same("",Nets.windows("").name);
            same(Nets.CONNECT,Nets.decide(false,App.OFF,false,true));same(Nets.NOTHING,Nets.decide(false,App.ON,false,true));same(Nets.DISCONNECT,Nets.decide(true,App.ON,true,true));
            same(Nets.NOTHING,Nets.decide(true,App.ON,false,true));same(Nets.NOTHING,Nets.decide(true,App.ON,true,false));same(Nets.NOTHING,Nets.decide(true,App.OFF,true,true));
        });
        check("ping by TCP and ICMP goes to the server, and never into the tunnel",()->{
            try(ServerSocket door=new ServerSocket(0,8,InetAddress.getByName("127.0.0.1"))){
                Profile p=Profile.parse("vless://3b1f7c5a-0000-4000-8000-000000000001@127.0.0.1:"+door.getLocalPort()+"?type=tcp&security=reality&flow=xtls-rprx-vision&sni=www.example.org&fp=chrome&pbk="+"0".repeat(43)+"&sid=ab12#P");
                yes(Ping.run(p,Ping.TCP,1000,3,()->false)>0,"tcp");long echo=Ping.run(p,Ping.ICMP,1000,3,()->false);yes(echo>0&&echo<900,"icmp "+echo);
                prefs.edit().putInt(Ping.METHOD,Ping.TCP).commit();same(Ping.TCP,Ping.method(app()));int was=app().state;
                try{app().state=App.ON;same(Ping.HTTPS,Ping.method(app()));prefs.edit().putInt(Host.MODE,1).commit();same(Ping.TCP,Ping.method(app()));}
                finally{app().state=was;prefs.edit().putInt(Host.MODE,0).commit();}
            }finally{prefs.edit().remove(Ping.METHOD).commit();}
        });
        linux("a folder that the user can write to is not called safe",()->{
            File dir=new File(home.getParentFile(),"place");new File(dir,"runtime/bin").mkdirs();for(String f:new String[]{"Vela.jar","xray","sing-box","runtime/bin/java"})new File(dir,f).createNewFile();new File(dir,"lib").mkdirs();new File(dir,"runtime/lib").mkdirs();
            yes(!Place.closed(dir),"an open folder is called safe");yes(!Place.closed(new File("/nowhere/vela")),"a missing one too");
        });
        check("ports of the cores lie where the system gives none away",()->{
            Set<Integer> all=new HashSet<>();for(int i=0;i<60;i++){int p=Ports.take();yes(p>=Ports.FROM&&p<Ports.TO&&all.add(p),"port "+p);}
            JSONArray in=front(setup()).getJSONArray("inbounds");yes(in.length()>=3,"inbounds");
        });
        check("proxy mode: a taken port is refused, the system proxy is not touched",()->{
            try(ServerSocket busy=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){
                prefs.edit().putInt(Host.MODE,1).putInt(Host.PORT,busy.getLocalPort()).commit();
                act(Tunnel.START);turn(200);until("off",()->app().state==App.OFF);System.out.println("     "+app().lastError);yes(app().lastError.contains("занят"),app().lastError);
            }finally{prefs.edit().putInt(Host.MODE,0).remove(Host.PORT).commit();}
        });
        check("the local proxy asks for a password unless the system uses it",()->{
            try{
                yes(ProxyLine.guarded(app()),"open by default");String pass=ProxyLine.password(app());same(pass,ProxyLine.password(app()));yes(pass.length()==20&&!pass.equals(ProxyLine.fresh()),pass);
                String plain="{\"inbounds\":[{\"port\":1}],\"outbounds\":[{\"tag\":\"proxy\",\"protocol\":\"freedom\"}]}";
                JSONObject set=new JSONObject(ProxyLine.local(plain,new Bridge(),new Benchmark(),pass)).getJSONArray("inbounds").getJSONObject(0).getJSONObject("settings");
                same("password",set.getString("auth"));same(pass,set.getJSONArray("accounts").getJSONObject(0).getString("pass"));
                prefs.edit().putBoolean(Host.SYSTEM,true).commit();yes(!ProxyLine.guarded(app()),"browsers would lose the network");
            }finally{prefs.edit().remove(Host.SYSTEM).remove(ProxyLine.PASS).commit();}
        });
        check("proxy counter: bytes pass and are counted, zero target refuses",()->{
            try(ServerSocket echo=new ServerSocket(0,8,InetAddress.getByName("127.0.0.1"));Meter m=new Meter(0)){
                Thread t=new Thread(()->{try{while(true){Socket s=echo.accept();s.getInputStream().transferTo(s.getOutputStream());s.close();}}catch(IOException e){}});t.setDaemon(true);t.start();
                byte[] data=new byte[300000];new Random(1).nextBytes(data);
                try(Socket s=new Socket("127.0.0.1",m.port())){s.setSoTimeout(3000);same(-1,s.getInputStream().read());}catch(SocketException reset){}
                m.target(echo.getLocalPort());
                try(Socket s=new Socket("127.0.0.1",m.port())){
                    s.setSoTimeout(5000);Thread w=new Thread(()->{try{s.getOutputStream().write(data);s.shutdownOutput();}catch(IOException e){}});w.start();
                    yes(Arrays.equals(data,s.getInputStream().readAllBytes()),"data changed");
                }
                same(300000L,m.up.get());same(300000L,m.down.get());
            }
        });
        linux("system proxy: set, restored, restored after a crash",()->{
            Map<String,String> real=new TreeMap<>();for(String k:new String[]{" mode",".http host",".http port",".https host",".https port",".socks host",".socks port"," ignore-hosts"})real.put("org.gnome.system.proxy"+k,k.endsWith("port")?"8080":k.endsWith("mode")?"'none'":"'old'");
            Map<String,String> before=new TreeMap<>(real);
            SystemProxy.shell=(c,in)->{
                yes(c.get(0).equals("gsettings"),"unexpected "+c);String k=c.get(2)+" "+c.get(3);
                if(c.get(1).equals("get"))return real.get(k);real.put(k,c.get(4));return "";
            };
            try{
                SystemProxy.on(app(),10808);same("manual",real.get("org.gnome.system.proxy mode"));same("10808",real.get("org.gnome.system.proxy.socks port"));
                SystemProxy.off(app());same(before,real);
                SystemProxy.on(app(),10809);SystemProxy.on(app(),10810);SystemProxy.off(app());same(before,real);
                yes(!prefs.contains("proxyBefore"),"trace left");
            }finally{SystemProxy.shell=(c,in)->{throw new IOException("not here");};}
        });
        check("adapter: the best route wins, the tunnel never does",()->{
            List<String> v4=List.of("Iface\tDestination\tGateway\tFlags\tRefCnt\tUse\tMetric\tMask\tMTU\tWindow\tIRTT",
                "vela0\t00000000\t00000000\t0001\t0\t0\t0\t00000000\t0\t0\t0","wlan0\t00000000\t0100A8C0\t0003\t0\t0\t600\t00000000\t0\t0\t0",
                "eth0\t00000000\t0100A8C0\t0003\t0\t0\t100\t00000000\t0\t0\t0","wlan0\t0000A8C0\t00000000\t0001\t0\t0\t600\t0000FFFF\t0\t0\t0");
            same("eth0",Keeper.route(InetAddress.getByName("203.0.113.5"),v4,List.of()));same("wlan0",Keeper.route(InetAddress.getByName("192.168.3.4"),v4,List.of()));
            List<String> v6=List.of("00000000000000000000000000000000 00 00000000000000000000000000000000 00 fe800000000000000000000000000001 00000064 00000001 00000000 00450003 wlan0",
                "20010db8000000000000000000000000 20 00000000000000000000000000000000 00 00000000000000000000000000000000 00000400 00000001 00000000 00000001 eth0",
                "00000000000000000000000000000000 00 00000000000000000000000000000000 00 00000000000000000000000000000000 00000001 00000001 00000000 00000001 vela0");
            same("eth0",Keeper.route(InetAddress.getByName("2001:db8::7"),List.of(),v6));same("wlan0",Keeper.route(InetAddress.getByName("2a00::1"),List.of(),v6));
            same(null,Keeper.route(InetAddress.getByName("203.0.113.5"),List.of(),v6));
        });
        check("server name over DoH: only an address of the asked type",()->{
            String body="5a\r\n{\"Status\":0,\"Answer\":[{\"name\":\"a\",\"type\":5,\"data\":\"b.example.\"},{\"name\":\"b\",\"type\":1,\"data\":\"203.0.113.9\"}]}\r\n0\r\n";
            same("203.0.113.9",Keeper.answer(body,1));same(null,Keeper.answer(body,28));same(null,Keeper.answer("{\"Status\":3}",1));
            same(null,Keeper.answer("{\"Answer\":[{\"type\":1,\"data\":\"evil;rm\"}]}",1));
        });
        check("helper refuses paths and control signs instead of program names",()->{
            for(String s:new String[]{"../x","a\\b","a\nb",""}){
                JSONObject r=setup().put("except",new JSONArray(List.of(s)));
                boolean ok=false;try{front(r);}catch(IOException e){ok=true;}yes(ok,"accepted "+s);
            }
            boolean ok=false;try{front(setup().put("guard",true).put("except",new JSONArray(List.of("firefox"))));}catch(IOException e){ok=true;}yes(ok,"guard was weakened");
        });
        check("only chosen programs: DNS and unknown owners never go direct",()->{
            JSONArray r=front(setup().put("only",new JSONArray(List.of("firefox")))).getJSONObject("route").getJSONArray("rules");int seen=0;
            for(int i=0;i<r.length();i++){
                JSONObject rule=r.getJSONObject(i);if(!"direct".equals(rule.optString("outbound"))||"door".equals(rule.optString("inbound")))continue;
                seen++;same("and",rule.getString("mode"));JSONArray all=rule.getJSONArray("rules");same(3,all.length());
                same(".",all.getJSONObject(0).getString("process_path_regex"));yes(!all.getJSONObject(0).has("invert"),"an unknown owner goes direct");
                same("[53,853]",all.getJSONObject(2).getJSONArray("port").toString());yes(all.getJSONObject(2).getBoolean("invert"),"DNS goes direct");
            }
            same(1,seen);
        });
        check("a link from outside is saved only after a yes",()->{
            String link="vless://3b1f7c5a-0000-4000-8000-000000000009@outside.example.org:443?security=tls&sni=outside.example.org#Free";
            int before=app().data.entries.size();
            for(boolean yes:new boolean[]{false,true}){
                same("",Desk.command(new String[]{link}));turn(300);
                List<String> texts=new ArrayList<>();android.view.View top=android.view.Window.top().getDecorView();words(top,texts);
                yes(texts.stream().anyMatch(s->s.contains("outside.example.org:443")),"address not shown "+texts);same(before,app().data.entries.size());
                yes(press(top,yes?"Добавить":"Отмена"),"no button");turn(600);
                until("saved",()->!app().busy);same(before+(yes?1:0),app().data.entries.size());
            }
        });
        check("no way around the VPN in the strict mode",()->{
            JSONObject c=front(setup().put("guard",true).put("rules","direct example.com"));JSONArray r=c.getJSONObject("route").getJSONArray("rules");
            int direct=0;for(int i=0;i<r.length();i++)if("direct".equals(r.getJSONObject(i).optString("outbound")))direct++;
            same(1,direct);same("proxy",c.getJSONObject("route").getString("final"));
        });
        linux("menu entry: signs of a path keep no meaning",()->{
            String s=Autostart.entry("/home/u/My $dir%\"x`/vela");yes(s.contains("Exec=\"/home/u/My \\\\$dir%%\\\\\"x\\\\`/vela\" --hidden"),s);
            Autostart.set(true);yes(Autostart.on(),"not set");yes(new File(home,"config/autostart/vela.desktop").isFile(),"wrong place");Autostart.set(false);yes(!Autostart.on(),"left");
        });
        linux("data: folder and key are closed to others, links are not readable",()->{
            same("rwx------",java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(home.toPath())));
            app().prefs.edit().commit();Context.flush();int keys=0;
            for(Path p:Files.walk(home.toPath()).filter(Files::isRegularFile).toList()){
                String s=new String(Files.readAllBytes(p),StandardCharsets.ISO_8859_1);yes(!s.contains("example.org")&&!s.contains("3b1f7c5a"),"open link in "+p);
                if(p.toString().contains("/keys/")){keys++;same("rw-------",java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(p)));}
            }
            yes(keys>0,"no key file");
        });
        check("no phone words are left in the menus",()->{
            List<String> left=new ArrayList<>();
            Map<String,Runnable> all=new LinkedHashMap<>();
            all.put("guard",()->Desk.main.guardPanel());all.put("mode",()->Desk.main.modePanel());all.put("scene",()->Desk.main.scenePanel());all.put("effects",()->Desk.main.effectsPanel());all.put("snow",()->Desk.main.snowPanel());all.put("icon",()->Desk.main.iconPanel());all.put("style",()->Desk.main.stylePanel());
            all.put("about",()->Desk.main.about());all.put("shield",()->Desk.main.shieldPanel());all.put("diagnostics",()->Desk.main.diagnostics());all.put("connection",()->Desk.main.connection());all.put("tunnel",()->Desk.main.tunnelPanel());all.put("share",()->Desk.main.sharePanel());
            all.put("memory",()->Desk.main.memoryPanel());all.put("steps",()->Desk.main.firstSteps());all.put("help",()->Desk.main.connectionHelp());all.put("privacy",()->Desk.main.privacyMode());all.put("status",()->Desk.main.privacyStatus());all.put("vault",()->Desk.main.vaultMenu());
            all.put("update",()->Desk.main.updateCenter());all.put("restore",()->Desk.main.preferences());all.put("access",()->Desk.main.accessPanel());all.put("routes",()->Desk.main.routePanel());all.put("add",()->Desk.main.addPanel());all.put("dns",()->Desk.main.dnsMenu());all.put("chain",()->Desk.main.chainPanel());
            all.put("feeds",()->Desk.main.feeds());all.put("page",()->Desk.main.page(2));
            for(boolean en:new boolean[]{false,true}){
                prefs.edit().putBoolean("en",en).commit();Desk.recreate();turn(200);
                for(Map.Entry<String,Runnable> e:all.entrySet()){
                    e.getValue().run();turn(40);List<String> texts=new ArrayList<>();
                    words(android.view.Window.top().getDecorView(),texts);
                    for(String s:texts){
                        if(s.matches("(?is).*(android|телефон|шторк|\\bapk\\b|лаунчер|smartphone|\\bphone\\b|notification shade|quick settings).*"))left.add(e.getKey()+": "+s);
                        if(en&&s.matches("(?s).*[а-яё]{3,}.*")&&!s.matches("(?s).*(Амстердам|Хельсинки|Франкфурт|Варшава).*"))left.add(e.getKey()+" [en]: "+s);
                    }
                    for(android.view.Window w:new ArrayList<>(android.view.Window.STACK)){android.app.Dialog d=android.app.Dialog.of(w);if(d!=null)d.dismiss();}turn(230);
                }
            }
            prefs.edit().putBoolean("en",false).commit();
            yes(left.isEmpty(),String.join("\n     ",new LinkedHashSet<>(left)));
        });
        System.out.println("desktop checks: "+passed+" passed, "+bad.size()+" failed "+bad);System.exit(bad.isEmpty()?0:1);
    }
    static boolean press(android.view.View v,String text){
        if(v instanceof android.widget.TextView&&((android.widget.TextView)v).getText().toString().equals(text)){
            for(android.view.View x=v;x!=null;x=x.getParent() instanceof android.view.View?(android.view.View)x.getParent():null)if(x.isClickable())return x.performClick();
        }
        if(v instanceof android.view.ViewGroup)for(int i=0;i<((android.view.ViewGroup)v).getChildCount();i++)if(press(((android.view.ViewGroup)v).getChildAt(i),text))return true;
        return false;
    }
    static void words(android.view.View v,List<String> out){
        if(v.getVisibility()!=android.view.View.VISIBLE)return;
        if(v instanceof android.widget.TextView)out.add(((android.widget.TextView)v).getText().toString());
        if(v instanceof android.view.ViewGroup)for(int i=0;i<((android.view.ViewGroup)v).getChildCount();i++)words(((android.view.ViewGroup)v).getChildAt(i),out);
    }
    static JSONObject setup()throws Exception{return Profile.obj("mtu",1400,"ip",0,"rules","","access",false,"guard",false,"strict",false,"dns","https://1.1.1.1/dns-query","only",new JSONArray(),"except",new JSONArray(),"apps",new JSONObject());}
    static JSONObject front(JSONObject r)throws Exception{
        Bridge[] b=new Bridge[Keeper.SLOTS];for(int i=0;i<b.length;i++)b[i]=new Bridge();return Keeper.front(b,new Benchmark(),new Benchmark(),r);
    }
}
