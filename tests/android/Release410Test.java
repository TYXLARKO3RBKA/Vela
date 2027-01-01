package io.vela.client;

import java.io.*;
import android.net.Uri;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static io.vela.client.LayoutTest.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Release410Test {
    App app;
    @Before public void prepare()throws Exception{
        app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.busy=false;app.state=App.OFF;app.data=new Vault.Data();
        app.prefs.edit().putBoolean("en",false).putBoolean("gate",false).commit();
    }
    @Test public void verifyBytesAtCommit()throws Exception{
        byte[] apk={97,98,99};
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] expected=UpdateCheck.copy(new ByteArrayInputStream(apk),out,3);
        assertArrayEquals(apk,out.toByteArray());
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",UpdateCheck.hex(expected));
        out.reset();UpdateCheck.copyVerified(new ByteArrayInputStream(apk),out,3,expected);
        assertArrayEquals(apk,out.toByteArray());
        try{UpdateCheck.copyVerified(new ByteArrayInputStream(apk),out,4,expected);fail();}
        catch(IOException refused){}
        for(byte[] other:new byte[][]{{97,98,100},{97,98},{97,98,99,100},{}}){
            try{UpdateCheck.copyVerified(new ByteArrayInputStream(other),out,3,expected);fail();}
            catch(IOException refused){}
        }
    }
    @Test public void rejectUnboundedOrStalledStreams()throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        for(InputStream in:new InputStream[]{null,new ByteArrayInputStream(new byte[0]),new ByteArrayInputStream(new byte[5]),
                new InputStream(){public int read(){return -1;}public int read(byte[] dest){return 0;}}}){
            try{UpdateCheck.copy(in,out,4);fail();}catch(IOException refused){}
        }
        assertEquals(0,out.size());
        try{UpdateCheck.copy(new ByteArrayInputStream(new byte[1]),out,UpdateCheck.MAX+1);fail();}catch(IOException refused){}
    }
    @Test public void displaySignerAndCandidateOnlyAfterReview()throws Exception{
        assertEquals("",Features.signerHash(null));
        assertEquals("039058c6f2c0cb492c533b0a4d14ef77cc0f78abccced5287d84a1a2011cfb81",Features.signerHash(HardeningTest.pkg(34)));
        var c=Robolectric.buildActivity(Main.class).setup();Main ui=c.get();
        ui.confirmUpdate(Uri.parse("content://example.invalid/fixture"),HardeningTest.pkg(34),HardeningTest.pkg(35),1,new byte[32]);
        idleHome();
        assertNotNull(labeled(dialogBody(),"Vela · 34 → 35"));
        assertNotNull(labeled(dialogBody(),"Продолжить установку"));
        assertNotNull(labeled(dialogBody(),UpdateCheck.hex(new byte[32])));
        latest().dismiss();c.pause().stop().destroy();
    }
    @Test public void onboardingAndHelp()throws Exception{
        var c=Robolectric.buildActivity(Main.class).setup();Main ui=c.get();idleHome();
        tap(ui.findViewById(android.R.id.content),"Как подключиться");idleHome();
        assertNotNull(labeled(dialogBody(),"Сканировать QR-код"));
        new LayoutTest().view("Guide410",dialogBody(),800,1560);
        tap(dialogBody(),"Не получается подключиться?");idleHome();
        assertNotNull(labeled(dialogBody(),"Сервер не отвечает"));
        latest().dismiss();c.pause().stop().destroy();
    }
    @Test public void englishScreens()throws Exception{
        app.prefs.edit().putBoolean("en",true).commit();
        var c=Robolectric.buildActivity(Main.class).setup();Main ui=c.get();
        ui.firstSteps();idleHome();
        assertNotNull(labeled(dialogBody(),"2 · Import a profile"));
        tap(dialogBody(),"Trouble connecting?");idleHome();
        assertNotNull(labeled(dialogBody(),"No servers"));latest().dismiss();idleHome();
        ui.updateCenter();idleHome();
        assertNotNull(labeled(dialogBody(),"Choose a downloaded APK"));latest().dismiss();
        c.pause().stop().destroy();
    }
}
