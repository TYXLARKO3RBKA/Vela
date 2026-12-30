package io.vela.client;

import static org.junit.Assert.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** What of the real Vela is left when the second code is typed. */
@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,manifest=Config.NONE)
public class SecondCodeTest {
    private App app(){return (App)RuntimeEnvironment.getApplication();}
    private static String link(int i){return "vless://3b1f7c5a-0000-4000-8000-00000000000"+i+"@s"+i+".example.org:443?type=tcp&security=reality&flow=xtls-rprx-vision&sni=www.example.org&fp=chrome&pbk="+"0".repeat(43)+"&sid=ab12#S"+i;}
    private static Vault.Data chain()throws Exception{
        Vault.Data d=new Vault.Data();for(int i=1;i<=2;i++){Vault.Entry e=new Vault.Entry(Profile.parse(link(i)),"","");d.entries.put(e.id,e);if(i==1)d.selected=e.id;else d.hop=e.id;}return d;
    }
    @Test public void theSecondCodeEndsAProxyWithoutTheVpn()throws Exception{
        App a=app();a.data=chain();a.state=App.OFF;a.share=new Share.Session(Bridge.HOST,a.data.current(),false);
        a.decoy(true);assertNull(a.share);assertTrue(a.data.entries.isEmpty());assertNull("no tunnel, nothing to keep",a.kept);
    }
    @Test public void theSecondCodeEndsARunningProxyService()throws Exception{
        App a=app();a.data=chain();a.state=App.OFF;a.share=new Share.Session(Bridge.HOST,a.data.current(),false);
        Share s=Robolectric.buildService(Share.class).create().get();a.sharing=s;
        java.lang.reflect.Field app=Share.class.getDeclaredField("app"),session=Share.class.getDeclaredField("session");app.setAccessible(true);session.setAccessible(true);app.set(s,a);session.set(s,a.share);a.shareReady=true;
        a.decoy(true);assertNull(a.share);assertNull(a.sharing);assertFalse(a.shareReady);
    }
    @Test public void aTunnelThatMayNotStopKeepsItsChain()throws Exception{
        App a=app();Vault.Data real=chain();real.routes="";a.data=real;a.state=App.ON;Profile exit=real.current().p;
        assertTrue(new RemoteEngine(a).prepare(exit).contains("dialerProxy"));
        a.decoy(true);assertTrue(a.data.entries.isEmpty());assertSame(real,a.live());
        String config=new RemoteEngine(a).prepare(exit);assertTrue("the exit would see the phone",config.contains("dialerProxy")&&config.contains("s2.example.org"));
        // Until the real file is read again the list is still empty, and a reconnect must not use it.
        a.decoy(false);assertSame(real,a.live());a.decoy(true);assertSame(real,a.live());
    }
}
