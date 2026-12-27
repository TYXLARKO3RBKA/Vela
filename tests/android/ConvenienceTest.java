package io.vela.client;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.app.*;
import android.app.job.*;
import android.os.SystemClock;
import android.view.*;
import android.content.pm.PackageManager;
import android.Manifest;
import java.time.*;
import java.util.*;
import java.security.*;
import javax.crypto.KeyGenerator;
import static org.junit.Assert.*;
import static io.vela.client.LayoutTest.*;

@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ConvenienceTest {
    App app;
    final String source="https://feed.example.org/private-token";
    @Before public void init()throws Exception{
        app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.busy=false;app.state=App.OFF;app.data=new Vault.Data();
        Profile.Batch b=Profile.batch("trojan://demo@a.example.org:443?security=tls#A\ntrojan://demo@b.example.org:443?security=tls#B");
        b.source=source;app.data.merge(b);
    }
    @Test public void cameraFrameAndDeniedPermission()throws Exception{
        String raw="https://demo.example.org/private-token";
        int w=640,h=480;
        var bits=new com.google.zxing.qrcode.QRCodeWriter().encode(raw,com.google.zxing.BarcodeFormat.QR_CODE,w,h);
        byte[] frame=new byte[w*h*3/2];
        for(int i=0;i<w*h;i++)frame[i]=(byte)(bits.get(i%w,i/w)?0:255);
        assertEquals(raw,QrScanner.decode(frame,w,h));
        for(int i=0;i<w*h;i++)frame[i]=(byte)~frame[i];
        assertEquals(raw,QrScanner.decode(frame,w,h));
        assertNull(QrScanner.decode(new byte[8],w,h));
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.CAMERA);
        var c=Robolectric.buildActivity(Main.class).setup();
        Main ui=c.get();ui.addPanel();idleHome();
        assertNotNull(labeled(dialogBody(),"QR-код из галереи"));
        tap(dialogBody(),"Сканировать QR-код");
        ui.onRequestPermissionsResult(146,new String[]{Manifest.permission.CAMERA},new int[]{PackageManager.PERMISSION_DENIED});
        idleHome();assertNotNull(labeled(dialogBody(),"Камера недоступна"));assertNull(ui.scanner);
        latest().dismiss();idleHome();
        ui.confirmScan(raw);idleHome();
        assertNull(labeled(dialogBody(),raw));tap(dialogBody(),"Продолжить");
        assertNotNull(labeled(dialogBody(),"Добавить подписку?"));
        assertTrue(app.tasks.isEmpty());assertFalse(app.busy);
        latest().dismiss();c.pause().stop().destroy();
    }
    @Test public void trafficBucketsAndOptOut(){
        TrafficHistory h=app.traffic;
        LocalDate d=LocalDate.of(2028,2,29);
        h.add(d.atTime(22,5),321,21);h.add(d.atTime(22,59),10,1);
        h.add(d.atTime(23,50),12,2);h.add(d.plusDays(1).atStartOfDay(),90,20);
        assertEquals(331,h.series(d,false)[0][22]);assertEquals(22,h.series(d,false)[1][22]);
        assertEquals(29,h.series(d,true)[0].length);assertEquals(343,h.series(d,true)[0][28]);
        assertEquals(24,h.series(d,true)[1][28]);assertEquals(90,h.series(d.plusDays(1),true)[0][0]);
        h.add(d.plusDays(62).atStartOfDay(),10,20);assertEquals(0,h.series(d,false)[0][22]);
        h.enable(false);h.add(d.atStartOfDay(),1,1);assertEquals(0,h.series(d,false)[0][0]);
    }
    @Test public void historyIsPrivateAndIndependentOfVault()throws Exception{
        KeyGenerator kg=KeyGenerator.getInstance("AES");kg.init(256);
        VaultAuditTest.TestKeys.temporary=kg.generateKey();
        Provider provider=new Provider("VelaTrafficTest","1.0","in-memory test only"){};
        provider.put("KeyStore.AndroidKeyStore",VaultAuditTest.TestKeys.class.getName());
        Security.insertProviderAt(provider,1);
        try{
            app.vault.save(app.data);
            byte[] vault=app.vault.file.readFully();
            TrafficHistory h=app.traffic;
            LocalDate day=LocalDate.now();h.add(day.atTime(14,15),12345,6789);
            h.flush();VaultAuditTest.settle(app);assertFalse(h.storageError);
            TrafficHistory read=new TrafficHistory(app);read.load();
            assertEquals(12345,read.series(day,false)[0][14]);
            assertArrayEquals(vault,app.vault.file.readFully());
            assertThrows(Exception.class,()->app.vault.traffic(vault,false));
            h.enable(false);VaultAuditTest.settle(app);assertFalse(h.file.getBaseFile().exists());
        }finally{app.vault.file.delete();Security.removeProvider(provider.getName());VaultAuditTest.TestKeys.temporary=null;}
    }
    @Test public void chartsNavigation()throws Exception{
        LocalDate d=LocalDate.now();
        for(int i=0;i<24;i++)app.traffic.add(d.atTime(i,0),i*3215481L,75000L*(i%5+1));
        for(int i=1;i<d.getDayOfMonth();i++)app.traffic.add(d.withDayOfMonth(i).atStartOfDay(),i*8154151L,3788541L);
        var c=Robolectric.buildActivity(Main.class).setup();
        Main ui=c.get();ui.settings();idleHome();
        tap(ui.findViewById(android.R.id.content),"Расход трафика");
        new LayoutTest().view("Day3171",dialogBody(),800,1560);
        tap(dialogBody(),"Месяц");new LayoutTest().view("Month3171",dialogBody(),800,1560);
        tap(dialogBody(),"Отключить и очистить историю");tap(dialogBody(),"Отключить и очистить");
        assertNotNull(labeled(dialogBody(),"Учёт отключён"));
        latest().dismiss();c.pause().stop().destroy();
    }
    @Test public void localExpiryDedupAndRenewal(){
        long now=System.currentTimeMillis()/1000;
        assertEquals(now,Expiry.seconds("upload=0; expire="+now+"000"));
        assertEquals(0,Expiry.seconds("expire=bad"));
        assertEquals(0,Expiry.stage(now+259201,now));assertEquals(1,Expiry.stage(now+259200,now));
        assertEquals(2,Expiry.stage(now+86400,now));assertEquals(3,Expiry.stage(now,now));
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        app.data.usage.put(source,"expire="+(now+150000));
        NotificationManager m=app.getSystemService(NotificationManager.class);
        JobScheduler scheduler=app.getSystemService(JobScheduler.class);
        Expiry.enable(app,true);
        assertTrue(app.privateMode());assertNotNull(scheduler.getPendingJob(Expiry.JOB));
        assertEquals(JobInfo.NETWORK_TYPE_NONE,scheduler.getPendingJob(Expiry.JOB).getNetworkType());
        assertEquals(1,m.getActiveNotifications().length);
        Notification n=m.getActiveNotifications()[0].getNotification();
        assertEquals(Notification.VISIBILITY_SECRET,n.visibility);
        assertFalse(n.extras.toString().contains("private-token"));assertFalse(n.extras.toString().contains("example.org"));
        m.cancel(Expiry.NOTICE);Expiry.sync(app);assertEquals(0,m.getActiveNotifications().length);
        app.data.usage.put(source,"expire="+(now+3600));Expiry.sync(app);
        assertEquals(1,m.getActiveNotifications().length);
        app.data.usage.put(source,"expire="+(now+999999));Expiry.sync(app);
        assertEquals(0,m.getActiveNotifications().length);
        Expiry.enable(app,false);assertNull(scheduler.getPendingJob(Expiry.JOB));
    }
    @Test public void stableWinnerBeatsSingleFastSample()throws Exception{
        Trial t=new Trial(app,source,Trial.Goal.FASTEST,"");
        Iterator<String> ids=t.targets.keySet().iterator();
        String a=ids.next(),b=ids.next();
        Iterator<Long> noisy=Arrays.asList(10L,420L,8L).iterator();
        Trial.Result bad=Trial.stable(t.targets.get(a),t.site,(p,u)->noisy.next(),()->false);
        Trial.Result good=Trial.stable(t.targets.get(b),t.site,(p,u)->75,()->false);
        assertTrue(t.rank(b,good)<t.rank(a,bad));
        for(long value:bad.samples)app.recordPing(a,value,null);
        for(long value:good.samples)app.recordPing(b,value,null);
        long now=SystemClock.elapsedRealtime();
        assertSame(app.data.current(),app.preferred(now));
        app.prefs.edit().putBoolean("stableConnect",true).apply();
        assertEquals(b,app.preferred(now).id);assertSame(app.data.current(),app.preferred(now+900001));
        app.recordPing(b,-1,null);assertEquals(a,app.preferred(now).id);
        assertNull(Trial.stable(t.targets.get(a),t.site,(p,u)->4,()->true));
    }
}
