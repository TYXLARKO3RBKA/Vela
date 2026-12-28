package io.vela.client;

import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.view.*;
import java.net.InetAddress;
import java.util.*;
import static io.vela.client.LayoutTest.*;
import static org.junit.Assert.*;

/** UDP ports that stay taken, a tunnel without answers, stretched blocks and glass. */
@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Release480Test {
    private App app;
    private final LayoutTest shots=new LayoutTest();
    @Before public void init()throws Exception{
        app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.busy=false;app.data=new Vault.Data();
        app.data.merge(Profile.batch("vless://demo@east.example.org:443?security=tls#Стокгольм\nvless://demo@west.example.org:443?security=tls#Лиссабон\ntrojan://demo@north.example.org:443?security=tls#Осло"));
        app.data.selected=app.data.entries.keySet().iterator().next();
    }
    private View home(Main ui)throws Exception{View v=ui.findViewById(android.R.id.content);shots.view("Release480",v,800,1680);return v;}
    private Main open()throws Exception{Main ui=Robolectric.buildActivity(Main.class).setup().get();idleHome();home(ui);return ui;}
    private static <T> T find(View v,Class<T> kind){
        if(kind.isInstance(v))return kind.cast(v);
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){T t=find(((ViewGroup)v).getChildAt(i),kind);if(t!=null)return t;}
        return null;
    }
    private static void send(View v,int action,float x,float y){MotionEvent e=MotionEvent.obtain(1,2,action,x,y,0);v.dispatchTouchEvent(e);e.recycle();}

    // Xray keeps the port of every QUIC attempt that a Vision server cannot carry (issue 7784).
    private static String link(String host,String flow){
        return "vless://11111111-1111-4111-8111-111111111111@"+host+".example.org:443?type=tcp&security=reality&pbk=jNXHt1yRo0vDuchQlIP6Z0ZvjT3KtzVI-T4E7RoLJS0&sni=www.example.org&fp=chrome"+(flow.isEmpty()?"":"&flow="+flow)+"#One";
    }
    /** Outbound that the first matching rule gives to a packet of the tunnel. */
    private static String route(JSONObject root,String net,int port,String domain)throws Exception{
        JSONObject routing=root.optJSONObject("routing");if(routing==null)return "proxy";
        JSONArray rules=routing.getJSONArray("rules");
        for(int i=0;i<rules.length();i++){
            JSONObject x=rules.getJSONObject(i);if(!x.getJSONArray("inboundTag").getString(0).equals("tun"))continue;
            if(!x.optString("network").isEmpty()&&!x.optString("network").equals(net)||x.optInt("port",port)!=port)continue;
            JSONArray d=x.optJSONArray("domain");if(d!=null&&(domain==null||!("."+domain).endsWith("."+d.getString(0).substring(7))))continue;
            return x.getString("outboundTag");
        }
        return "proxy";
    }
    private static JSONObject applied(String config)throws Exception{JSONObject root=new JSONObject(config);Tuning.dropQuic(root);return new JSONObject(root.toString());}
    private static int count(JSONObject root,String tag)throws Exception{int n=0;JSONArray o=root.getJSONArray("outbounds");for(int i=0;i<o.length();i++)if(o.getJSONObject(i).optString("tag").equals(tag))n++;return n;}
    @Test public void quicNeverReachesAVisionServer()throws Exception{
        String vision=Profile.parse(link("a","xtls-rprx-vision")).config;JSONObject r=applied(vision);
        assertEquals("block",route(r,"udp",443,null));assertEquals("proxy",route(r,"tcp",443,null));assertEquals("proxy",route(r,"udp",53,null));assertEquals("proxy",route(r,"udp",3478,null));
        assertEquals(1,count(r,"block"));assertEquals("proxy",r.getJSONArray("outbounds").getJSONObject(0).getString("tag"));
        for(String flow:new String[]{"","xtls-rprx-vision-udp443"}){String c=Profile.parse(link("a",flow)).config;assertEquals("Nothing to repair",new JSONObject(c).toString(),applied(c).toString());}
        Routes rules=new Routes("direct lan.example\nvpn work.example\nvpn udp:443\nblock ads.example");
        for(boolean access:new boolean[]{false,true})for(boolean guard:new boolean[]{false,true}){
            r=applied(rules.apply(vision,access,Options.DOH,true,guard));assertEquals(1,count(r,"block"));
            assertEquals("Direct rules keep working",access||guard?"block":"direct",route(r,"udp",443,"lan.example"));
            assertEquals("block",route(r,"udp",443,"work.example"));assertEquals("proxy",route(r,"tcp",443,"work.example"));
            assertEquals("block",route(r,"udp",443,null));assertEquals("dns-out",route(r,"udp",53,null));assertEquals("block",route(r,"tcp",80,"ads.example"));
        }
        Profile exit=Profile.parse(link("a","xtls-rprx-vision")),entry=Profile.parse(link("b",""));
        assertEquals("block",route(applied(Chain.build(exit.config,entry)),"udp",443,null));assertEquals("proxy",route(applied(Chain.build(entry.config,exit)),"udp",443,null));
        assertEquals("The tunnel uses the rule","block",route(new JSONObject(new Tuning(app.prefs,1430,false).apply(vision)),"udp",443,null));
    }
    @Test public void silenceIsNoticedWithoutRequests()throws Exception{
        Stall s=new Stall();long t=1000,out=0;
        for(int i=0;i<100;i++)assertFalse(s.tick(t+=4000,out+=20,8,true));
        long from=t,at=0;for(int i=0;i<5&&at==0;i++)if(s.tick(t+=4000,out+=6,8,false))at=t;
        assertTrue("Noticed after "+(at-from)+" ms",at>0&&at-from<=16000);
        int again=0;for(int i=0;i<1800;i++)if(s.tick(t+=4000,out+=6,8,false)){again++;assertTrue(t-at>=45000);at=t;}
        assertTrue("A dead server is not asked all the time: "+again,again>3&&again<=12);
        s=new Stall();t=1000;for(int i=0;i<900;i++){if(i%5==0)out++;assertFalse("An idle phone",s.tick(t+=4000,out,8,false));}
        assertTrue(Stall.received("proxy,uplink,5;proxy,downlink,7"));assertTrue(Stall.received("direct,downlink,1"));
        for(String none:new String[]{null,"","proxy,uplink,5","proxy,downlink,0;x"})assertFalse(Stall.received(none));
        InetAddress a=InetAddress.getByName("10.0.0.2"),b=InetAddress.getByName("10.0.0.3"),c=InetAddress.getByName("2001:db8::1");
        assertTrue(Tunnel.moved(Collections.singleton(a),Collections.singleton(b)));assertFalse(Tunnel.moved(Collections.singleton(a),Arrays.asList(a,c)));
        assertFalse(Tunnel.moved(Collections.emptySet(),Collections.singleton(b)));assertFalse(Tunnel.moved(Collections.singleton(a),Collections.emptySet()));
    }

    @Test public void ownWidthAndHeightAreKept(){
        Map<String,Board.Spot> m=Board.preset(6,Looks.sizes(1,400,false,640));String text=Board.write(m);
        assertEquals(text,Board.write(Board.read(text)));assertTrue(Board.read(text).get("power").tile());
        String old="landscape:500,0,100,1;graph:500,637,100,0;stats:500,460,100,1;list:500,555,100,1;status:500,358,100,1;server:500,401,100,1;refresh:93,207,100,1;ping:907,207,100,1;power:500,147,100,1";
        assertEquals("Layouts of earlier versions stay",old,Board.write(Board.read(old)));
        m.get("ping").tile(9000,9000);m.get("list").tile(1,1);Map<String,Board.Spot> n=Board.read(Board.write(m));
        assertEquals(1000,n.get("ping").w);assertEquals(Board.range("ping")[2],n.get("ping").h);assertEquals(Board.range("list")[0],n.get("list").w);assertEquals(Board.range("list")[1],n.get("list").h);
        for(String bad:new String[]{text+",1",text.replace(",612,",",x,")})assertNull(Board.read(bad));
        for(int kind:new int[]{6,7})for(int room:new int[]{0,400,700,1400})for(Board.Spot p:Board.preset(kind,Looks.sizes(1,400,false,room)).values())
            assertTrue(!p.shown||p.x-p.w/2>=-1&&p.x+p.w/2<=1001&&p.y>=0);
    }
    @Test public void aFingerStretchesTheButton()throws Exception{
        Main ui=open();ui.arrange();idleHome();Board b=find(home(ui),Board.class);View power=b.block("power");Board.Spot p=b.spots.get("power");
        assertFalse(p.tile());float right=power.getLeft()+power.getWidth()*power.getScaleX(),low=power.getTop()+power.getHeight()*power.getScaleY();int left=power.getLeft(),top=power.getTop();
        send(b,MotionEvent.ACTION_DOWN,right,low);for(int i=1;i<=8;i++)send(b,MotionEvent.ACTION_MOVE,right+ui.d(6)*i,low-ui.d(12)*i);send(b,MotionEvent.ACTION_UP,right+ui.d(48),low-ui.d(96));idleHome();home(ui);
        assertTrue(p.tile());assertEquals(left,power.getLeft(),3);assertEquals(top,power.getTop(),3);assertTrue(power.getWidth()>1.3f*power.getHeight());
        assertTrue("A stretched button becomes a tile",find(power,Power.class).flat());
        tap(home(ui),"Круг");assertFalse(find(b.block("power"),Power.class).flat());tap(home(ui),"Плитка");assertTrue(find(b.block("power"),Power.class).flat());
        tap(home(ui),"Отмена");assertFalse(app.prefs.contains("full.board"));assertFalse(app.prefs.contains("full.shape"));
        ui.arrange();idleHome();home(ui);tap(home(ui),"Плитки");home(ui);tap(home(ui),"Готово");home(ui);
        assertEquals(Power.TILE,app.prefs.getInt("full.shape",0));b=find(home(ui),Board.class);assertFalse(b.tight());
        assertNotNull("Servers stand on the home screen",labeled(b.block("list"),"Лиссабон"));assertNotNull(labeled(b.block("list"),"Все серверы · 3"));
        assertTrue(b.block("stats").getHeight()>b.block("stats").getWidth());
        tap(b.block("list"),"Все серверы · 3");assertEquals(1,((Number)field(ui,"tab")).intValue());
    }
    @Test public void nearestServersHoldTheChosenOne()throws Exception{
        List<String> ids=new ArrayList<>(app.data.entries.keySet());app.data.selected=ids.get(2);
        List<Vault.Entry> two=Main.nearest(app.data,2);assertEquals(2,two.size());assertEquals(ids.get(2),two.get(1).id);
        app.data.favorites.add(ids.get(1));assertEquals(ids.get(1),Main.nearest(app.data,3).get(0).id);assertEquals(3,Main.nearest(app.data,9).size());
    }

    @Test public void textOnGlassStaysReadable(){
        Random dice=new Random(7);int[] picture=new int[44*60];
        for(int i=0;i<picture.length;i++)picture[i]=0xff000000|(i%44<15?0xffffff:i%44<30?0:dice.nextInt(0x1000000));
        for(int palette:new int[]{0,1,2,4,7,9,10,11})for(int mode=1;mode<3;mode++){
            app.prefs.edit().putInt("palette",palette).putInt("mode",mode).apply();Art a=new Art(app,app);
            int[] fine=new int[picture.length*9];for(int y=0;y<180;y++)for(int x=0;x<132;x++)fine[y*132+x]=picture[y/3*44+x/3];
            for(int blur:new int[]{0,45,100}){
                int[] soft=Glass.soften(fine,44,60,3,blur),glass=new Glass.Ink(a.ink,a.muted,a.primary).cover(soft,44,60,a.card,.22);
                double plain=Tint.contrast(a.ink,a.card),quiet=Tint.contrast(a.muted,a.card);
                for(int c:glass){assertTrue(palette+" "+mode,Tint.contrast(c,a.ink)>=Math.min(5.9,plain*.92));assertTrue(palette+" "+mode,Tint.contrast(c,a.muted)>=Math.min(4.1,quiet*.92));}
            }
        }
    }
    @Test public void glassAndMenuAreOptional()throws Exception{
        Main ui=open();assertNull(ui.a.glass);assertNull("Nothing is offered on a new installation",labeled(home(ui),"Новое: жидкое стекло"));
        assertEquals(View.VISIBLE,((View)field(ui,"nav")).getVisibility());
        ui.glassPanel();idleHome();shots.view("Glass",dialogBody(),800,1700);tap(dialogBody(),"Стекло");tap(dialogBody(),"Меню-капля");tap(dialogBody(),"Сохранить");
        assertEquals(1,app.prefs.getInt(Glass.ON,0));assertEquals(1,app.prefs.getInt(Glass.DOCK,0));
        app.prefs.edit().putInt(Backdrop.MODE,Backdrop.SMOOTH).apply();ui.finish();ui=open();assertNotNull(ui.a.glass);
        Dock dock=find(home(ui),Dock.class);assertNotNull(dock);assertEquals(View.VISIBLE,dock.getVisibility());assertEquals(View.GONE,((View)field(ui,"nav")).getVisibility());
        tap(dock,"Серверы");home(ui);assertEquals(1,((Number)field(ui,"tab")).intValue());ui.settings();idleHome();home(ui);ui.page(0);idleHome();
        ui.arrange();idleHome();assertEquals(View.GONE,dock.getVisibility());ui.onBackPressed();idleHome();assertEquals(View.VISIBLE,dock.getVisibility());
        app.prefs.edit().putBoolean("lite316",true).apply();ui.finish();ui=open();assertNull("Light mode has no glass",ui.a.glass);assertNull(find(home(ui),Dock.class));app.prefs.edit().putBoolean("lite316",false).apply();
        ui.finish();app.prefs.edit().remove(Glass.ON).remove(Glass.DOCK).apply();ui=open();ui.glassOffer();idleHome();tap(dialogBody(),"Включить стекло");
        assertEquals(1,app.prefs.getInt(Glass.ON,0));assertEquals("Own wallpaper stays",Backdrop.SMOOTH,app.prefs.getInt(Backdrop.MODE,0));
    }
    @Test public void newNamesAreTranslated(){
        for(String name:Power.SHAPES)assertFalse(name,Lang.english(name).matches("(?s).*[а-яёА-ЯЁ].*"));
    }
}
