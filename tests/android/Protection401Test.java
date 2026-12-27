package io.vela.client;

import android.view.WindowManager;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.security.*;
import javax.crypto.KeyGenerator;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import static io.vela.client.LayoutTest.*;

@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Protection401Test {
    App app;
    @Before public void init()throws Exception{
        app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.busy=false;app.state=App.OFF;app.data=new Vault.Data();
        app.data.merge(Profile.batch("trojan://demo@a.example.org:443?security=tls#A"));
    }
    @Test public void protectionTogglesWithoutDestroyingPreferences()throws Exception{
        app.prefs.edit().putBoolean(App.PRIVATE,false).putBoolean("strictDns",false)
            .putBoolean("onlyApps",true).putStringSet("included",Collections.singleton("org.demo"))
            .putStringSet("excluded",Collections.singleton("org.two")).commit();
        app.data.routes="direct example.org\nblock tcp:80";
        assertFalse(app.guard());assertTrue(Tuning.only(app.prefs));
        var c=Robolectric.buildActivity(Main.class).setup();Main ui=c.get();
        ui.privacyStatus();idleHome();tap(dialogBody(),"Без обхода VPN");idleHome();
        assertTrue((latest().getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
        tap(dialogBody(),"Включить без обхода");idleHome();
        assertTrue(app.guard());assertFalse(Tuning.only(app.prefs));assertTrue(Tuning.appList(app.prefs).isEmpty());
        Tuning t=new Tuning(app.prefs,1500,false);
        assertTrue(t.guard&&t.strict);assertEquals(Options.DOH,t.resolver);
        tap(dialogBody(),"Без обхода VPN");idleHome();
        tap(dialogBody(),"Разрешить свои исключения");idleHome();
        assertFalse(app.guard());assertTrue(Tuning.only(app.prefs));
        assertEquals(Collections.singleton("org.demo"),Tuning.appList(app.prefs));
        assertEquals("direct example.org\nblock tcp:80",app.data.routes);
        assertFalse(new Tuning(app.prefs,1500,false).strict);
        latest().dismiss();c.pause().stop().destroy();
    }
    @Test public void cannotChangeGuardDuringLiveTunnel()throws Exception{
        app.state=App.ON;
        var c=Robolectric.buildActivity(Main.class).setup();Main ui=c.get();
        ui.guardSettings();idleHome();tap(dialogBody(),"Включить без обхода");idleHome();
        assertFalse(app.guard());c.pause().stop().destroy();
    }
    @Test public void dnsAndDomainRulesStayOnProtectedPath()throws Exception{
        String base=app.data.current().p.config;
        Routes r=new Routes("block evil.example.org\ndirect example.org\ndirect udp:53\ndirect tcp:853\ndirect 0.0.0.0/0\ndirect ::/0");
        assertThrows(IllegalArgumentException.class,()->r.apply(base,false,"",false,true));
        for(String endpoint:new String[]{Options.DOH,"tls://1.1.1.1","tls://dns.example.org:8853","tls://[2606:4700:4700::1111]"}){
            for(boolean access:new boolean[]{false,true}){
                String encoded=r.apply(base,access,endpoint,false,true);
                JSONObject cfg=new JSONObject(encoded);
                assertFalse(encoded.contains("\"direct\""));
                JSONObject dns=cfg.getJSONObject("dns");
                assertTrue(dns.getBoolean("disableFallback"));assertEquals(1,dns.getJSONArray("servers").length());
                JSONArray rules=cfg.getJSONObject("routing").getJSONArray("rules");
                assertEquals("dns-out",rules.getJSONObject(1).getString("outboundTag"));
                assertEquals(53,rules.getJSONObject(1).getInt("port"));
                boolean port=false;
                for(int i=2;i<rules.length();i++){
                    JSONObject rule=rules.getJSONObject(i);
                    if(rule.optInt("port")==853&&"proxy".equals(rule.getString("outboundTag")))port=true;
                    else assertEquals("block",rule.getString("outboundTag"));
                }
                assertTrue(port);
                if(endpoint.startsWith("tls")){
                    JSONObject stream=cfg.getJSONArray("outbounds").getJSONObject(1).getJSONObject("streamSettings");
                    assertEquals("tls",stream.getString("security"));
                    assertEquals("proxy",stream.getJSONObject("sockopt").getString("dialerProxy"));
                    assertFalse(stream.getJSONObject("tlsSettings").optBoolean("allowInsecure",false));
                }
            }
        }
        assertTrue(r.apply(base,false,Options.DOH,true,false).contains("\"direct\""));
    }
    @Test public void unknownOwnersAreRejectedInGuardedSplitRouting(){
        Map<Integer,Integer> apps=Collections.singletonMap(10122,2);
        assertEquals(-1,AppRouter.channel(apps,-1,true));
        assertEquals(0,AppRouter.channel(apps,-1,false));
        assertEquals(2,AppRouter.channel(apps,10122,true));
        assertEquals(0,AppRouter.channel(apps,10123,true));
    }
    @Test public void switchingToPrivateCancelsWeatherAndManualId()throws Exception{
        assertTrue(app.setPrivateMode(false));
        int ticket=app.weather.revision();
        Socket socket=new Socket(Proxy.NO_PROXY);app.weather.register(socket,ticket);
        HardeningTest.FakeConnection conn=new HardeningTest.FakeConnection();
        Refresh.Run run=app.deviceRequest=new Refresh.Run();
        assertTrue(run.start(conn));
        assertTrue(app.setPrivateMode(true));assertTrue(socket.isClosed());assertTrue(run.cancelled());
        assertTrue(conn.disconnected.await(3,TimeUnit.SECONDS));
        assertTrue(app.setPrivateMode(false));
        try(Socket later=new Socket(Proxy.NO_PROXY)){
            assertThrows(IOException.class,()->app.weather.register(later,ticket));
        }
        assertThrows(CancellationException.class,()->run.fetch("https://example.invalid","11"));
    }
    @Test public void cityMovesOutOfPlaintextAndCannotReplaceTheVault()throws Exception{
        KeyGenerator kg=KeyGenerator.getInstance("AES");kg.init(256);
        VaultAuditTest.TestKeys.temporary=kg.generateKey();
        Provider provider=new Provider("Vela401City","1.0","temporary test key"){};
        provider.put("KeyStore.AndroidKeyStore",VaultAuditTest.TestKeys.class.getName());
        Security.insertProviderAt(provider,1);
        try{
            app.vault.save(app.data);byte[] old=app.vault.file.readFully();
            app.prefs.edit().putInt("sky",Weather.CITY).putString("meteoName","Fixture City").putString("meteoPoint","45.0,53.1").commit();
            app.city.load(app);VaultAuditTest.settle(app);
            assertEquals("Fixture City",app.city.get().label);
            assertFalse(app.prefs.contains("meteoName"));assertFalse(app.prefs.contains("meteoPoint"));
            String record=app.prefs.getString(CityStore.RECORD,null);
            assertNotNull(record);assertFalse(record.contains("Fixture City"));
            byte[] ciphertext=Base64.getDecoder().decode(record);
            assertThrows(Exception.class,()->app.vault.traffic(ciphertext,false));
            assertThrows(Exception.class,()->app.vault.city(old,false));
            CityStore saved=new CityStore();saved.load(app);VaultAuditTest.settle(app);
            assertEquals("45.0,53.1",saved.get().location);
            ciphertext[13]^=1;
            app.prefs.edit().putString(CityStore.RECORD,Base64.getEncoder().encodeToString(ciphertext)).commit();
            CityStore damaged=new CityStore();damaged.load(app);VaultAuditTest.settle(app);assertNull(damaged.get());
            app.city.choose(app,null);VaultAuditTest.settle(app);
            assertNull(app.city.get());assertFalse(app.prefs.contains(CityStore.RECORD));
            assertArrayEquals(old,app.vault.file.readFully());
        }finally{app.vault.file.delete();Security.removeProvider(provider.getName());VaultAuditTest.TestKeys.temporary=null;}
    }
    @Test public void cityWithoutKeystoreDoesNotUsePlaintext()throws Exception{
        app.prefs.edit().putInt("sky",Weather.CITY).putString("meteoName","Demo").putString("meteoPoint","44.0,51.1").commit();
        app.city.load(app);VaultAuditTest.settle(app);
        assertFalse(app.prefs.contains("meteoName"));assertFalse(app.prefs.contains("meteoPoint"));
        assertFalse(app.prefs.contains(CityStore.RECORD));
    }
}
