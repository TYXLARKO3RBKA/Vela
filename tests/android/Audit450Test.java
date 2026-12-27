package io.vela.client;

import android.app.Service;
import android.content.*;
import android.os.*;
import java.util.concurrent.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/** Regressions found in the 4.5.0 source review. No network traffic is sent. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=App.class,manifest=Config.NONE)
public class Audit450Test {
    static final String ID="ecabc912-0d1d-457e-b15f-6cec016a6944",OFFLINE="Сначала подключи VPN. Загрузка подписок без него выключена";
    private App app;
    private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
    @Before public void init()throws Exception{
        app=(App)RuntimeEnvironment.getApplication();app.io.submit(()->{}).get(5,TimeUnit.SECONDS);idle();
        app.locked=app.busy=false;app.state=App.OFF;app.pendingMessage=null;
        app.data=new Vault.Data();
        app.data.merge(Profile.batch("vless://"+ID+"@a.example.org:443?security=tls#A"));
    }
    private String addFeed()throws Exception{
        app.pendingMessage=null;
        // Port 1 on loopback refuses at once, so an allowed request fails without leaving the host.
        app.add("https://127.0.0.1:1/feed",false,null,null,b->{});
        app.io.submit(()->{}).get(30,TimeUnit.SECONDS);idle();
        assertFalse(app.busy);return app.pendingMessage;
    }
    @Test public void lostSelectionDoesNotAllowDirectFeedRequest()throws Exception{
        app.prefs.edit().putBoolean(Shield.FEEDS,true).commit();
        assertEquals(OFFLINE,addFeed());
        app.data.selected="";
        assertNull(app.data.current());assertTrue(app.data.hasUsable());
        assertEquals(OFFLINE,addFeed());
        // The first subscription still has to be loaded somehow.
        app.data=new Vault.Data();
        assertNotEquals(OFFLINE,addFeed());
        app.prefs.edit().putBoolean(Shield.FEEDS,false).commit();
    }
    // The notification is gone after a stop, so look at it when the service reports the refusal.
    private void refused(Share.Session session){
        app.share=session;app.pendingMessage=null;
        Share service=Robolectric.buildService(Share.class).create().get();
        boolean[] foreground={false};
        Runnable watch=()->foreground[0]|=Shadows.shadowOf(service).getLastForegroundNotification()!=null;
        app.listeners.add(watch);
        assertEquals(Service.START_NOT_STICKY,service.onStartCommand(new Intent(app,Share.class),0,1));
        app.listeners.remove(watch);idle();
        assertTrue("startForeground was skipped",foreground[0]);
        assertTrue(Shadows.shadowOf(service).isStoppedBySelf());
        assertEquals("Проверь выбранный сервер",app.pendingMessage);
        assertNull(app.share);assertNull(app.sharing);assertFalse(app.shareReady);
    }
    @Test public void refusedProxyEntersForegroundBeforeStopping()throws Exception{
        Vault.Data weak=new Vault.Data();
        weak.merge(Profile.batch("ss://"+java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("aes-256-gcm:pass".getBytes())+"@b.example.org:8388#B"));
        app.data=weak;
        app.prefs.edit().putBoolean(Shield.STRONG,true).commit();
        assertNotNull(Shield.refuse(app,weak.current().p));
        refused(new Share.Session(Bridge.HOST,weak.current(),false));
        refused(null);
        app.prefs.edit().putBoolean(Shield.STRONG,false).commit();
    }
    private void core(Class<?> type,String answer){
        Shadows.shadowOf(app).setComponentNameAndServiceForBindServiceForIntent(new Intent(app,type),new ComponentName(app,type),new Binder(){
            @Override protected boolean onTransact(int what,Parcel in,Parcel out,int flags){
                out.writeNoException();out.writeString(answer);return true;
            }
        });
    }
    @Test public void jsonWithEscapedSlashes()throws Exception{
        org.json.JSONObject v=(org.json.JSONObject)Formats.document("{\"a\":\"x\\/y\",\"b\":\"c:\\\\\\/d\\\\\",\"c\":\"\\\"\\n\\u0416\"}");
        assertEquals("x/y",v.getString("a"));assertEquals("c:\\/d\\",v.getString("b"));assertEquals("\"\n\u0416",v.getString("c"));
        // Outside JSON the two characters keep their meaning.
        assertEquals("x\\/y",((org.json.JSONObject)Formats.document("a: 'x\\/y'")).getString("a"));
    }
    @Test public void pingNeverUsesTheTunnelProcess()throws Exception{
        core(CoreService.class,"111");core(CoreService.Probe.class,"222");
        Future<Long> ping=app.probes.submit(()->app.measure(app.data.current().p,App.PROBE));
        for(int i=0;i<500&&!ping.isDone();i++){idle();Thread.sleep(10);}
        assertEquals(222L,(long)ping.get(1,TimeUnit.SECONDS));
    }
}
