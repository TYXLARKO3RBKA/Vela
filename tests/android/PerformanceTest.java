package io.vela.client;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.PowerManager;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.*;
import static io.vela.client.LayoutTest.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PerformanceTest {
    App app;
    @Before public void init()throws Exception{
        app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.busy=false;app.state=App.OFF;app.data=new Vault.Data();
    }
    void many()throws Exception{
        StringBuilder list=new StringBuilder();
        for(int i=0;i<128;i++)list.append("trojan://demo@node"+i+".example.org:443?security=tls#Test"+i+"\n");
        Profile.Batch feed=Profile.batch(list.toString());feed.source="https://feed.example.org/demo";app.data.merge(feed);
        assertEquals(128,app.data.entries.size());
    }
    @Test public void lazyPagesAndLongScroll()throws Exception{
        many();var c=Robolectric.buildActivity(Main.class).setup();
        Main ui=c.get();idleHome();
        ViewGroup servers=(ViewGroup)field(ui,"serverPage"),settings=(ViewGroup)field(ui,"settingsPage");
        Map<?,?> live=(Map<?,?>)field(ui,"delays");
        assertEquals(0,servers.getChildCount());assertEquals(0,settings.getChildCount());
        ui.page(1);idleHome();
        ScrollView scroll=(ScrollView)field(ui,"scroll");
        assertNotNull(labeled(servers,"Test0"));assertNull(labeled(servers,"Test127"));
        assertTrue(live.size()>0&&live.size()<=32);
        for(int i=0;i<3;i++){
            scroll.scrollTo(0,100000);idleHome();
            assertNotNull(labeled(servers,"Test127"));assertNull(labeled(servers,"Test0"));
            assertTrue(live.size()<=32);
            scroll.scrollTo(0,0);idleHome();
            assertNotNull(labeled(servers,"Test0"));assertNull(labeled(servers,"Test127"));
        }
        scroll.scrollTo(0,100000);idleHome();
        ui.page(2);idleHome();assertEquals(0,live.size());assertEquals(0,servers.getChildCount());
        assertNotNull(labeled(settings,"Память Vela"));
        ui.page(1);idleHome();assertNotNull(labeled(servers,"Test127"));
        View menu=SubscriptionUiTest.button(servers,"Действия · Test127");
        assertNotNull(menu);assertTrue(menu.performClick());idleHome();assertTrue(latest().isShowing());
        latest().dismiss();idleHome();ui.page(0);assertTrue(live.isEmpty());
        c.pause().stop().destroy();
    }
    @Test public void idleClockBatteryAndBackgroundVideo()throws Exception{
        var c=Robolectric.buildActivity(Main.class).setup();
        Main ui=c.get();Welcome w=(Welcome)field(ui,"welcome");
        assertTrue(ui.clockDelay()>0&&ui.clockDelay()<=60000);
        app.started=1;assertEquals(1000,ui.clockDelay());
        ui.page(1);assertEquals(0,ui.clockDelay());assertFalse(app.showingTraffic);
        ui.page(0);assertTrue(app.showingTraffic);
        ui.onWindowFocusChanged(true);ui.scene(Daylight.VIDEO);
        assertNotNull(w.movie);
        PowerManager manager=ui.getSystemService(PowerManager.class);
        Shadows.shadowOf(manager).setIsPowerSaveMode(true);ui.powerMode();
        assertNull(w.movie);assertEquals(Boolean.FALSE,field(w,"motionAllowed"));
        Shadows.shadowOf(manager).setIsPowerSaveMode(false);ui.powerMode();
        assertNotNull(w.movie);ui.onWindowFocusChanged(false);assertNull(w.movie);
        ui.onWindowFocusChanged(true);assertNotNull(w.movie);
        c.pause();assertNull(w.movie);assertFalse(app.showingTraffic);assertEquals(0,ui.clockDelay());
        c.stop().destroy();
    }
    @Test public void wallpaperIsReleasedAndRestored()throws Exception{
        Bitmap pic=Bitmap.createBitmap(64,32,Bitmap.Config.ARGB_8888);
        File f=new File(app.getNoBackupFilesDir(),"welcome.jpg");
        try(FileOutputStream out=new FileOutputStream(f)){assertTrue(pic.compress(Bitmap.CompressFormat.JPEG,90,out));}
        var c=Robolectric.buildActivity(Main.class).setup();
        VaultAuditTest.settle(app);idleHome();assertNotNull(app.wallpaper);
        c.pause().stop();assertNull(app.wallpaper);assertTrue(f.exists());
        c.restart().start().resume();VaultAuditTest.settle(app);idleHome();
        assertNotNull(app.wallpaper);assertEquals(64,app.wallpaper.getWidth());
        c.get().scene(Daylight.CYCLE);assertNull(app.wallpaper);
        c.pause().stop().destroy();assertTrue(f.delete());
    }
    @Test public void liteModeRestoresChoicesAndReleasesTabs()throws Exception{
        many();app.prefs.edit().putBoolean("noticeSpeed",true).putInt("scene",Daylight.CYCLE)
            .putBoolean("full.graph",true).putBoolean("full.landscape",true).apply();
        var c=Robolectric.buildActivity(Main.class).setup();
        Main ui=c.get();idleHome();assertNotNull(field(ui,"welcome"));assertNotNull(ui.graph);
        ui.settings();idleHome();ui.memoryPanel();idleHome();
        tap(dialogBody(),"Лёгкий режим выключен");idleHome();
        assertTrue(app.lite());assertFalse(app.noticeSpeed());assertNull(field(ui,"welcome"));assertNull(ui.graph);
        assertTrue(app.privateMode());assertNotNull(labeled(dialogBody(),"Лёгкий режим включён"));
        new LayoutTest().view("Lite316",dialogBody(),800,1560);
        latest().dismiss();idleHome();ui.page(0);idleHome();
        assertEquals(0,((ViewGroup)field(ui,"settingsPage")).getChildCount());assertEquals(0,ui.clockDelay());
        ui.layoutPanel();idleHome();
        assertTrue(((Switch)labeled(dialogBody(),"Горы и часы")).isChecked());
        latest().dismiss();idleHome();ui.memoryPanel();idleHome();
        tap(dialogBody(),"Лёгкий режим включён");idleHome();
        assertFalse(app.lite());assertTrue(app.noticeSpeed());assertNotNull(field(ui,"welcome"));
        assertNotNull(ui.graph);assertEquals(Daylight.CYCLE,app.prefs.getInt("scene",-1));
        latest().dismiss();idleHome();c.pause().stop().destroy();
    }
    @Test public void memoryPressureFreesOnlyHiddenViews()throws Exception{
        app.data.merge(Profile.batch("trojan://demo@node.example.org:443?security=tls#Test"));
        var c=Robolectric.buildActivity(Main.class).setup();
        Main ui=c.get();ui.page(1);idleHome();ui.settings();idleHome();
        ViewGroup servers=(ViewGroup)field(ui,"serverPage"),settings=(ViewGroup)field(ui,"settingsPage");
        assertTrue(servers.getChildCount()>0);
        ui.onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW);
        assertEquals(0,servers.getChildCount());assertTrue(settings.getChildCount()>0);
        ui.page(1);idleHome();assertNotNull(labeled(servers,"Test"));
        ui.onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN);
        assertEquals(0,settings.getChildCount());assertNotNull(labeled(servers,"Test"));
        c.pause().stop().destroy();
    }
    @Test public void localSessionPanelShowsChangesAndSafeRestart()throws Exception{
        app.data.merge(Profile.batch("trojan://demo@node.example.org:443?security=tls#Test"));
        var c=Robolectric.buildActivity(Main.class).setup();
        Main ui=c.get();idleHome();
        ui.sessionPanel();idleHome();assertNull(labeled(dialogBody(),"Перезапустить ядро"));
        latest().dismiss();idleHome();
        var service=Robolectric.buildService(TunnelSafetyTest.Harness.class).create();
        var tunnel=service.get();
        try{
            tunnel.onStartCommand(new android.content.Intent(Tunnel.START),0,1);
            for(int i=0;i<100&&app.state!=App.ON;i++){Thread.sleep(12);idleHome();}
            assertEquals(App.ON,app.state);
            ui.settings();idleHome();tap(ui.findViewById(android.R.id.content),"Текущий сеанс");
            assertNotNull(labeled(dialogBody(),"Перезапустить ядро"));
            tunnel.networkChanged(false);idleHome();idleHome();assertNotNull(labeled(dialogBody(),"Нет сети"));
            tunnel.networkChanged(true);idleHome();idleHome();assertNotNull(labeled(dialogBody(),"Туннель включён"));
            new LayoutTest().view("Session316",dialogBody(),800,1560);
            tap(dialogBody(),"Перезапустить ядро");
            for(int i=0;i<100&&app.state!=App.ON;i++){Thread.sleep(12);idleHome();}
            assertEquals(2,tunnel.starts);assertEquals(1,tunnel.opens);assertTrue(tunnel.raw.valid());
            assertEquals(0,tunnel.checks);
        }finally{
            service.destroy();c.pause().stop().destroy();
        }
    }
    @Test public void memoryPanelAndProcessFilter()throws Exception{
        ActivityManager.RunningAppProcessInfo other=new ActivityManager.RunningAppProcessInfo();
        other.uid=android.os.Process.myUid();other.pid=android.os.Process.myPid()+1;
        String pkg=app.getPackageName();
        other.processName=pkg+":core";assertTrue(MemorySample.owned(pkg,other));
        other.processName=pkg+".fake:core";assertFalse(MemorySample.owned(pkg,other));
        other.processName=pkg+":core2";other.uid++;assertFalse(MemorySample.owned(pkg,other));
        assertEquals("1,5 МиБ",MemorySample.size(1536,false));assertEquals("—",MemorySample.size(0,false));
        var c=Robolectric.buildActivity(Main.class).setup();Main ui=c.get();
        ui.settings();idleHome();tap(ui.findViewById(android.R.id.content),"Память Vela");
        VaultAuditTest.settle(app);idleHome();assertNotNull(labeled(dialogBody(),"Измерить снова"));
        assertNull(labeled(dialogBody(),"Измеряем…"));
        new LayoutTest().view("Memory315",dialogBody(),800,1560);
        latest().dismiss();idleHome();c.pause().stop().destroy();
    }
}
