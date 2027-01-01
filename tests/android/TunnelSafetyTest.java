package io.vela.client;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.content.*;
import android.os.*;
import android.net.VpnService;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.provider.Settings;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import static org.junit.Assert.*;

/** Exercises the production Tunnel lifecycle with a test descriptor and scripted readers.
 * No host routes are changed, no VPN credentials are used and no network traffic is sent. */
@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
public class TunnelSafetyTest {
    private App app;
    private Harness svc;
    private String a,b;
    public static class Harness extends Tunnel {
        volatile int opens,starts,stops,checks,healthReads,counterReads;
        volatile boolean readerLost;
        volatile boolean failNext,noRoute,running,allow=true;
        volatile long latency=17;
        volatile String counters="proxy,downlink,1024;proxy,uplink,512";
        volatile CountDownLatch delay,entered,holdStart;
        volatile ParcelFileDescriptor lease;
        volatile FileDescriptor raw;
        List<Integer> used=new CopyOnWriteArrayList<>();
        volatile boolean enforceSystemPolicy;
        @Override boolean lockdownActive(){return enforceSystemPolicy;}
        @Override void refreshPolicy(){
            if(!enforceSystemPolicy){super.refreshPolicy();return;}
            App owner=(App)getApplication();
            owner.alwaysOn=owner.lockdown=owner.policyKnown=true;
        }
        @Override boolean permissionGranted(){return allow;}
        @Override ParcelFileDescriptor openRoute()throws Exception{
            opens++;if(noRoute)return null;
            lease=ParcelFileDescriptor.open(new File(getCacheDir(),"test-route"),ParcelFileDescriptor.MODE_CREATE|ParcelFileDescriptor.MODE_READ_WRITE);
            raw=lease.getFileDescriptor();
            return lease;
        }
        @Override Engine createEngine(){
            return new Engine(){
                public void start(String config,int fd)throws Exception {
                    assertTrue(raw.valid());used.add(fd);starts++;
                    if(holdStart!=null)holdStart.await(5,TimeUnit.SECONDS);
                    if(failNext){failNext=false;throw new IOException("test only");}
                    running=true;
                }
                public void stop(){stops++;running=false;}
                public boolean active(){return running;}
                public long measure()throws Exception{
                    checks++;long status=latency;
                    CountDownLatch latch=delay;
                    if(latch!=null){entered.countDown();latch.await(5,TimeUnit.SECONDS);}
                    return status;
                }
                public boolean healthy(){healthReads++;return running&&!readerLost;}
                public String stats(){counterReads++;return counters;}
            };
        }
    }
    void idle(long ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms));}
    void until(String what,BooleanSupplier condition)throws Exception{
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(7);
        while(!condition.getAsBoolean()&&System.nanoTime()<end){idle(2);Thread.sleep(12);}
        assertTrue(what+" state="+app.state+" attempts="+svc.starts+" opens="+svc.opens,condition.getAsBoolean());
    }
    void state(int expected)throws Exception{until("expected state "+expected,()->app.state==expected);}
    @Before public void init()throws Exception{
        app=(App)RuntimeEnvironment.getApplication();app.io.submit(()->{}).get(5,TimeUnit.SECONDS);idle(10);
        app.locked=false;app.busy=false;app.state=App.OFF;
        app.data=new Vault.Data();
        app.data.merge(Profile.batch("vless://ecabc912-0d1d-457e-b15f-6cec016a6944@first.example.org:443?security=tls#A\n"+
                "trojan://demo@second.example.org:443?security=tls#B"));
        Iterator<String> ids=app.data.entries.keySet().iterator();a=ids.next();b=ids.next();
        svc=Robolectric.buildService(Harness.class).create().get();
    }
    void act(String action){svc.onStartCommand(new Intent(action),0,1);}
    @After public void cleanup()throws Exception{
        if(svc.delay!=null)svc.delay.countDown();
        svc.onDestroy();state(App.OFF);app.io.submit(()->{}).get(5,TimeUnit.SECONDS);idle(5);
    }
    private Notification activeNotice(){
        NotificationManager m=app.getSystemService(NotificationManager.class);
        for(android.service.notification.StatusBarNotification s:m.getActiveNotifications())
            if(s.getId()==Tunnel.NOTICE)return s.getNotification();
        return null;
    }
    @Test public void closingActivityAndDismissingTaskKeepsSessionUntilNotificationStop()throws Exception{
        app.prefs.edit().putBoolean("noticePlayer",false).commit();
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
        var ui=Robolectric.buildActivity(Main.class).setup();
        assertEquals(Service.START_STICKY,svc.onStartCommand(new Intent(Tunnel.START),0,1));
        state(App.ON);long epoch=app.started;
        ui.pause().stop();idle(40);
        assertTrue(svc.running);assertTrue(svc.raw.valid());
        ui.destroy();svc.onTaskRemoved(new Intent(app,Main.class));idle(60);
        assertSame(svc,app.tunnel);assertEquals(1,svc.starts);assertEquals(0,svc.stops);
        assertEquals(App.ON,app.state);assertEquals(epoch,app.started);assertTrue(svc.raw.valid());
        Notification n=activeNotice();
        assertNotNull(n);assertTrue((n.flags&Notification.FLAG_ONGOING_EVENT)!=0);
        assertTrue(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER));
        assertEquals(2,n.actions.length);
        assertEquals("Пауза 5 мин",n.actions[1].title.toString());
        assertEquals("Отключить",n.actions[0].title.toString());
        PendingIntent stop=n.actions[0].actionIntent;
        assertTrue(stop.isImmutable());assertTrue(stop.isService());
        Intent request=Shadows.shadowOf(stop).getSavedIntent();
        assertEquals(new ComponentName(app,Tunnel.class),request.getComponent());
        assertEquals(Service.START_NOT_STICKY,svc.onStartCommand(request,0,2));
        state(App.OFF);assertFalse(svc.raw.valid());assertEquals(1,svc.stops);
        assertNull(activeNotice());svc.onTaskRemoved(null);idle(90000);
        assertNull(app.tunnel);assertEquals(1,svc.starts);
    }
    @Test public void pauseEndsByItself()throws Exception{
        act(Tunnel.START);state(App.ON);
        assertTrue(svc.pause());state(App.PAUSED);
        until("route closed",()->!svc.raw.valid()&&!svc.running);
        assertFalse(app.editable());assertFalse(app.importable());assertFalse(svc.pause());
        idle(Tunnel.PAUSE_MS-10000);assertEquals(App.PAUSED,app.state);assertEquals(1,svc.opens);
        idle(10100);state(App.ON);assertEquals(2,svc.opens);assertTrue(svc.raw.valid());
        assertTrue(svc.pause());state(App.PAUSED);svc.resume();state(App.ON);assertTrue(svc.raw.valid());
        assertTrue(svc.pause());state(App.PAUSED);act(Tunnel.STOP);state(App.OFF);
        int opened=svc.opens;idle(Tunnel.PAUSE_MS*2);assertEquals(App.OFF,app.state);assertEquals(opened,svc.opens);
    }
    @Test public void staleNotificationCannotStopNewConnection()throws Exception{
        app.prefs.edit().putBoolean("noticePlayer",false).commit();
        act(Tunnel.START);state(App.ON);
        Intent old=new Intent(Shadows.shadowOf(activeNotice().actions[0].actionIntent).getSavedIntent());
        act(Tunnel.STOP);state(App.OFF);svc.onDestroy();
        svc=Robolectric.buildService(Harness.class).create().get();
        act(Tunnel.START);state(App.ON);
        assertEquals(Service.START_STICKY,svc.onStartCommand(old,0,2));idle(150);
        assertEquals(App.ON,app.state);assertEquals(0,svc.stops);assertTrue(svc.raw.valid());
    }
    @Test public void restoresNotificationAfterPermissionBecomesAvailable()throws Exception{
        Shadows.shadowOf(app).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
        act(Tunnel.START);state(App.ON);
        assertFalse(Tunnel.notificationsAllowed(app));
        NotificationManager m=app.getSystemService(NotificationManager.class);
        m.cancel(Tunnel.NOTICE);assertNull(activeNotice());
        svc.restoreNotice();assertNull(activeNotice());
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
        assertTrue(Tunnel.notificationsAllowed(app));svc.restoreNotice();
        assertNotNull(activeNotice());assertEquals(1,svc.opens);assertEquals(0,svc.stops);
    }
    @Test public void taskRemovedDuringStartupDoesNotStartExtraReaders()throws Exception{
        app.busy=true;act(Tunnel.START);svc.onTaskRemoved(null);
        assertEquals(0,svc.starts);
        app.busy=false;app.changed();state(App.ON);svc.onTaskRemoved(null);
        assertEquals(1,svc.opens);assertEquals(1,svc.starts);assertTrue(svc.raw.valid());
    }
    @Test public void switchRetainsRouteUntilManualDisconnect()throws Exception{
        act(Tunnel.START);state(App.ON);
        assertFalse(svc.switchTo("missing"));
        assertTrue(svc.switchTo(b));state(App.ON);
        assertTrue(svc.raw.valid());assertEquals(1,svc.opens);assertEquals(1,svc.stops);
        assertEquals(svc.used.get(0),svc.used.get(1));assertEquals(b,app.data.selected);
        act(Tunnel.STOP);state(App.OFF);assertFalse(svc.raw.valid());
    }
    @Test public void failedSwitchHoldsAndRetries()throws Exception{
        act(Tunnel.START);state(App.ON);svc.failNext=true;
        assertTrue(svc.switchTo(b));state(App.HOLD);
        assertTrue(svc.raw.valid());assertEquals(b,app.data.selected);
        idle(2200);state(App.ON);assertEquals(1,svc.opens);assertEquals(3,svc.starts);
        assertEquals(1,new HashSet<>(svc.used).size());
    }
    @Test public void trafficLedgerDoesNotDoubleCountReattachment()throws Exception{
        app.prefs.edit().putBoolean("noticeSpeed",false).commit();
        java.time.LocalDate date=java.time.LocalDate.now();
        act(Tunnel.START);state(App.ON);
        until("first reader",()->app.rx>=1024);
        assertTrue(svc.reconnectHere());state(App.ON);
        until("second reader",()->app.rx>=2048);
        act(Tunnel.STOP);state(App.OFF);
        long[][] sampled=app.traffic.series(date,false);
        long down=Arrays.stream(sampled[0]).sum(),up=Arrays.stream(sampled[1]).sum();
        if(!date.equals(java.time.LocalDate.now())){
            long[][] tomorrow=app.traffic.series(date.plusDays(1),false);
            down+=Arrays.stream(tomorrow[0]).sum();up+=Arrays.stream(tomorrow[1]).sum();
        }
        assertEquals(1024L*svc.counterReads,down);assertEquals(512L*svc.counterReads,up);
        assertEquals(1,svc.opens);
    }
    @Test public void warmRestartKeepsTotalsAndRouteUntilExplicitStop()throws Exception{
        act(Tunnel.START);state(App.ON);
        long origin=app.started;
        until("first counter",()->app.rx>=1024);
        long down=app.rx,up=app.tx;
        assertTrue(svc.reconnectHere());assertFalse(svc.reconnectHere());state(App.ON);
        assertEquals(origin,app.started);assertEquals(1,svc.opens);assertEquals(a,app.data.selected);
        assertEquals(0,svc.summary.recoveries);assertTrue(svc.raw.valid());
        until("second counter",()->app.rx>=down+1024&&app.tx>=up+512);
        assertTrue(svc.switchTo(b));state(App.ON);
        assertEquals(origin,app.started);assertTrue(app.rx>=down+1024);
        assertEquals(0,svc.checks);assertEquals(1,svc.opens);
        act(Tunnel.STOP);state(App.OFF);assertFalse(svc.reconnectHere());
        assertEquals(0,app.rx);assertEquals(0,app.tx);assertEquals(0,app.started);
    }
    @Test public void sessionIgnoresDuplicateLossAndProtectsBusyConnection()throws Exception{
        act(Tunnel.START);state(App.ON);
        svc.networkChanged(false);idle(1100);svc.networkChanged(false);idle(1000);
        assertFalse(svc.reconnectHere());assertEquals(1,svc.summary.losses);
        svc.networkChanged(true);state(App.ON);
        long interrupted=svc.summary.offlineTime(SystemClock.elapsedRealtime());
        assertTrue(interrupted>=2100);idle(2000);assertEquals(interrupted,svc.summary.offlineTime(SystemClock.elapsedRealtime()));
        app.measuring.set(true);assertFalse(svc.reconnectHere());app.measuring.set(false);
        app.locked=true;assertFalse(svc.reconnectHere());app.locked=false;
        assertEquals(1,svc.opens);assertEquals(1,svc.starts);assertEquals(0,svc.checks);
    }
    @Test public void stablePrivateReaderResetsBackoffWithoutProbes()throws Exception{
        act(Tunnel.START);state(App.ON);long origin=app.started;
        svc.running=false;state(App.HOLD);svc.retryNow();state(App.ON);
        assertEquals(1,svc.summary.recoveries);assertEquals(origin,app.started);
        idle(60100);svc.running=false;state(App.HOLD);
        idle(2100);state(App.ON);
        assertEquals(2,svc.summary.recoveries);assertEquals(1,svc.opens);
        assertTrue(svc.raw.valid());assertEquals(0,svc.checks);
    }
    @Test public void initialCoreFailureHoldsUntilExplicitStop()throws Exception{
        svc.failNext=true;act(Tunnel.START);state(App.HOLD);
        assertTrue(svc.raw.valid());act(Tunnel.STOP);state(App.OFF);
        idle(40000);assertEquals(1,svc.starts);assertFalse(svc.raw.valid());
    }
    @Test public void readerFailureRetainsDescriptor()throws Exception{
        act(Tunnel.START);state(App.ON);svc.running=false;state(App.HOLD);
        assertTrue(svc.raw.valid());svc.retryNow();state(App.ON);
        assertEquals(1,svc.opens);assertEquals(2,svc.starts);
    }
    @Test public void failedProbeDoesNotReleaseRoute()throws Exception{
        app.prefs.edit().putBoolean(App.PRIVATE,false).commit();
        svc.latency=-1;act(Tunnel.START);state(App.UNREACHABLE);
        assertTrue(svc.raw.valid());svc.latency=38;act(Tunnel.TEST);state(App.ON);
        assertEquals(0,svc.stops);assertEquals(1,svc.opens);
    }
    @Test public void lateSuccessFromOldProfileIsIgnored()throws Exception{
        app.prefs.edit().putBoolean(App.PRIVATE,false).commit();
        svc.delay=new CountDownLatch(1);svc.entered=new CountDownLatch(1);act(Tunnel.START);state(App.VERIFY);
        assertTrue(svc.entered.await(3,TimeUnit.SECONDS));
        svc.latency=-1;assertTrue(svc.switchTo(b));CountDownLatch gate=svc.delay;svc.delay=null;gate.countDown();
        state(App.UNREACHABLE);assertFalse(app.ping.containsKey(a));
        assertEquals(Long.valueOf(-1),app.ping.get(b));assertTrue(svc.raw.valid());
    }
    @Test public void androidStartWaitsForProfilesAndRevokeCloses()throws Exception{
        app.busy=true;act(VpnService.SERVICE_INTERFACE);assertEquals(App.STARTING,app.state);
        assertEquals(0,svc.opens);app.busy=false;app.changed();state(App.ON);
        act(VpnService.SERVICE_INTERFACE);assertEquals(1,svc.opens);
        svc.onRevoke();state(App.OFF);assertFalse(svc.raw.valid());
    }
    @Test public void systemRestartRestoresSelectedEntry()throws Exception{
        app.data.selected=b;svc.onStartCommand(null,0,2);state(App.ON);
        assertEquals(b,app.data.selected);assertEquals(1,svc.opens);
    }
    @Test public void staleStopRequestCannotDisableAlwaysOn()throws Exception{
        app.prefs.edit().putBoolean("noticePlayer",false).commit();
        svc.enforceSystemPolicy=true;
        act(VpnService.SERVICE_INTERFACE);state(App.ON);
        assertTrue(app.alwaysOn&&app.lockdown);
        Notification n=activeNotice();
        assertNotNull(n);assertEquals("Настройки VPN",n.actions[0].title.toString());
        assertEquals(Settings.ACTION_VPN_SETTINGS,Shadows.shadowOf(n.actions[0].actionIntent).getSavedIntent().getAction());
        act(Tunnel.STOP);idle(200);assertEquals(App.ON,app.state);
        assertEquals(0,svc.stops);assertTrue(svc.raw.valid());
        svc.onRevoke();state(App.OFF);assertFalse(svc.raw.valid());
    }
    @Test public void noPermissionNeverClaimsConnection()throws Exception{
        svc.allow=false;act(Tunnel.START);state(App.OFF);assertEquals(0,svc.opens);assertFalse(app.lastError.isEmpty());
    }
    @Test public void missingInterfaceCannotClaimProtection()throws Exception{
        svc.noRoute=true;act(Tunnel.START);state(App.OFF);assertEquals(0,svc.starts);assertFalse(app.lastError.isEmpty());
    }
    private Profile.Batch batch(String origin,String node)throws Exception{
        Profile.Batch b=Profile.batch("vless://demo@"+node+".example.org:443?security=tls#"+node);
        b.source="https://"+origin+".example.org/fixture";return b;
    }
    @Test public void disappearedSelectionBlocksSystemStartup()throws Exception{
        app.data=new Vault.Data();
        app.data.merge(batch("one","aa"));
        app.data.merge(batch("two","bb"));
        assertEquals("aa",app.data.current().name());
        app.data.merge(batch("one","cc"));
        assertTrue(app.data.needsChoice());
        assertNull(app.data.current());assertEquals("",app.data.selected);
        app.data.merge(batch("two","dd"));
        assertNull(app.data.current());
        act(VpnService.SERVICE_INTERFACE);state(App.OFF);
        assertEquals(0,svc.opens);assertEquals(0,svc.starts);
        assertTrue(app.lastError.contains("выбери"));
    }
    @Test public void keepExistingButNeverFallbackOnDelete()throws Exception{
        app.data=new Vault.Data();
        app.data.merge(batch("one","aa"));app.data.merge(batch("two","bb"));
        String original=app.data.selected;
        app.data.merge(batch("one","aa"));
        assertEquals(original,app.data.selected);
        app.data.entries.remove(original);app.data.settle();
        assertNull(app.data.current());
        app.data.choose(app.data.entries.keySet().iterator().next());
        assertEquals("bb",app.data.current().name());
        act(Tunnel.START);state(App.ON);assertEquals(1,svc.starts);
    }
    @Test public void legacyProfileCannotStartSwitchOrPing()throws Exception{
        Profile legacy=Profile.fromVault("vless://demo@192.168.10.5:443?security=none#Old");
        Vault.Entry item=new Vault.Entry(legacy,"","");
        app.data.entries.put(legacy.id,item);
        try{app.data.choose(legacy.id);fail("legacy selection");}catch(Profile.Problem expected){}
        app.check(Collections.singleton(item));
        assertTrue(app.tasks.isEmpty());assertFalse(app.ping.containsKey(legacy.id));
        act(Tunnel.START);state(App.ON);
        assertFalse(svc.switchTo(legacy.id));assertEquals(1,svc.starts);
    }
    @Test public void detectsLossAndRecoveryWithoutUserAction()throws Exception{
        app.prefs.edit().putBoolean(App.PRIVATE,false).commit();
        act(Tunnel.START);state(App.ON);long initial=app.checkedAt;
        assertTrue(initial>=0);assertEquals(1,svc.checks);
        svc.latency=-1;idle(Tunnel.CHECK_MS+1);state(App.UNREACHABLE);
        assertTrue(app.checkedAt>initial);assertEquals(2,svc.checks);
        assertTrue(svc.raw.valid());assertEquals(0,svc.stops);
        svc.latency=47;idle(Tunnel.CHECK_MS+1);state(App.ON);
        assertEquals(3,svc.checks);assertEquals(Long.valueOf(47),app.ping.get(a));
        act(Tunnel.STOP);state(App.OFF);idle(90000);
        assertEquals(3,svc.checks);assertEquals(-1L,app.checkedAt);
    }
    @Test public void offlinePausesChecksAndKeepsRoute()throws Exception{
        app.prefs.edit().putBoolean(App.PRIVATE,false).commit();
        act(Tunnel.START);state(App.ON);
        svc.networkChanged(false);state(App.UNREACHABLE);
        idle(3*Tunnel.CHECK_MS);assertEquals(1,svc.checks);
        assertTrue(svc.raw.valid());assertEquals(1,svc.opens);
        svc.networkChanged(true);idle(Tunnel.CHANGE_MS+8);state(App.ON);
        assertEquals(2,svc.checks);assertEquals(1,svc.opens);
    }
    @Test public void offlineHoldResumesOnce()throws Exception{
        act(Tunnel.START);state(App.ON);
        svc.running=false;state(App.HOLD);svc.networkChanged(false);
        idle(9000);assertEquals(1,svc.starts);assertTrue(svc.raw.valid());
        svc.networkChanged(true);svc.networkChanged(true);
        idle(Tunnel.CHANGE_MS+8);state(App.ON);assertEquals(2,svc.starts);
        assertEquals(1,svc.opens);
    }
    @Test public void lostNetworkClearsStatusThenChecksNewNetwork()throws Exception{
        app.prefs.edit().putBoolean(App.PRIVATE,false).commit();
        act(Tunnel.START);state(App.ON);
        svc.networkChanged(false);state(App.UNREACHABLE);
        assertFalse(app.ping.containsKey(a));assertEquals(-1L,app.checkedAt);
        svc.networkChanged(true);svc.networkChanged(true);
        assertEquals(App.VERIFY,app.state);
        idle(Tunnel.CHANGE_MS+5);state(App.ON);
        assertEquals(2,svc.checks);assertEquals(1,svc.opens);
    }
    @Test public void stalledProbeHasDeadlineAndRouteStaysOpen()throws Exception{
        app.prefs.edit().putBoolean(App.PRIVATE,false).commit();
        act(Tunnel.START);state(App.ON);
        svc.delay=new CountDownLatch(1);svc.entered=new CountDownLatch(1);
        idle(Tunnel.CHECK_MS+5);
        assertTrue(svc.entered.await(3,TimeUnit.SECONDS));
        idle(Tunnel.TIMEOUT_MS+10);state(App.UNREACHABLE);
        CountDownLatch old=svc.delay;svc.delay=null;old.countDown();
        idle(100);assertEquals(App.UNREACHABLE,app.state);
        assertTrue(svc.raw.valid());assertEquals(0,svc.stops);
        act(Tunnel.TEST);state(App.ON);
    }
    @Test public void lateResultFromLostNetworkCannotRestoreOn()throws Exception{
        app.prefs.edit().putBoolean(App.PRIVATE,false).commit();
        svc.delay=new CountDownLatch(1);svc.entered=new CountDownLatch(1);
        act(Tunnel.START);state(App.VERIFY);
        assertTrue(svc.entered.await(3,TimeUnit.SECONDS));
        svc.networkChanged(false);svc.delay.countDown();
        idle(100);assertEquals(App.UNREACHABLE,app.state);
        assertFalse(app.ping.containsKey(a));assertTrue(svc.raw.valid());
    }
    @Test public void foregroundAfterSleepRefreshesExpiredStatus()throws Exception{
        app.prefs.edit().putBoolean(App.PRIVATE,false).commit();
        act(Tunnel.START);state(App.ON);
        app.checkedAt=0;svc.latency=-1;
        android.os.SystemClock.sleep(Tunnel.CHECK_MS+2);
        svc.recheckIfDue();state(App.UNREACHABLE);assertTrue(svc.raw.valid());
    }
    @Test public void failsOverRetainingDescriptor()throws Exception{
        app.prefs.edit().putBoolean(App.PRIVATE,false).commit();
        app.prefs.edit().putBoolean("reconnect",true).putBoolean("failover",true).commit();
        act(Tunnel.START);state(App.ON);svc.latency=-1;
        for(int count=2;count<=4;count++){
            final int expected=count;final long before=app.checkedAt;
            idle(Tunnel.CHECK_MS+1);
            // The state is left from the check before. Wait for this result, or the clock runs ahead of it.
            until("failed check",()->svc.checks>=expected&&(app.state==App.UNREACHABLE&&app.checkedAt>before||svc.starts>=2));
        }
        until("fallback",()->svc.starts==2);
        assertEquals(1,svc.opens);assertTrue(svc.raw.valid());assertEquals(b,app.data.selected);
    }
    @Test public void strictSessionRetainsTunUntilLockdownReturns()throws Exception{
        app.prefs.edit().putBoolean("strict",true).putBoolean(App.PRIVATE,false)
            .putBoolean("strictDns",false).commit();
        svc.enforceSystemPolicy=true;
        act(Tunnel.START);state(App.ON);
        assertTrue(svc.tuning.strict);assertFalse(svc.tuning.resolver.isEmpty());
        assertFalse(svc.canPause());
        svc.enforceSystemPolicy=false;state(App.HOLD);
        assertTrue(svc.raw.valid());assertFalse(svc.running);
        svc.retryNow();state(App.HOLD);assertEquals(1,svc.starts);
        svc.enforceSystemPolicy=true;svc.retryNow();state(App.ON);
        assertEquals(2,svc.starts);assertEquals(1,svc.opens);
    }
    @Test public void lockdownRequiredBeforeTunnelStarts()throws Exception{
        app.prefs.edit().putBoolean("strict",true).commit();
        act(Tunnel.START);state(App.OFF);assertEquals(0,svc.opens);
    }
    @Test public void roundTripV3VaultAndPruneMappings()throws Exception{
        app.data.resolver=Options.ADS;app.data.favorites.add(b);app.data.apps.put("test.pkg",b);
        Vault.Data copy=Vault.decode(Vault.encode(app.data));
        assertEquals(b,copy.apps.get("test.pkg"));assertEquals(Options.ADS,copy.resolver);assertTrue(copy.favorites.contains(b));
        copy.entries.remove(b);copy.settle();assertTrue(copy.favorites.isEmpty());assertTrue(copy.apps.isEmpty());
    }
    @Test public void favoritesGroupAndConsent()throws Exception{
        String raw="vless://ecabc912-0d1d-457e-b15f-6cec016a6944@third.example.org:443?security=none";
        app.data.merge(Profile.review(raw));
        Map<String,Long> ping=new HashMap<>();
        assertEquals(b,Tunnel.alternative(app.data,app.data.current(),new HashSet<>(),ping).id);
        assertNull(Tunnel.alternative(app.data,app.data.current(),Collections.singleton(app.data.entries.get(b).p.id),ping));
    }
    @Test public void appPacketFlowTCPAndUDP()throws Exception{
        byte[] v4=new byte[40];v4[0]=69;v4[9]=6;v4[20]=1;v4[23]=80;
        AppRouter.Flow flow=new AppRouter.Flow(v4,40);
        assertEquals(80,flow.to.getPort());assertEquals(256,flow.from.getPort());
        assertEquals(flow,new AppRouter.Flow(v4.clone(),40));
        byte[] v6=new byte[48];v6[0]=96;v6[6]=17;v6[43]=53;
        assertEquals(53,new AppRouter.Flow(v6,48).to.getPort());
        try{new AppRouter.Flow(v4,19);fail();}catch(IOException ok){}
    }
    @Test public void widgetRequiresPrivateToken()throws Exception{
        var ui=Robolectric.buildActivity(Main.class).setup();
        Main main=ui.get();
        main.readAction(new Intent(Quick.ACTION));assertFalse(main.requested);
        main.readAction(Quick.action(app));assertTrue(main.requested);
        main.readAction(new Intent(Quick.ACTION).putExtra("token","bad"));assertFalse(main.requested);
        ui.pause().stop().destroy();
    }
    @Test public void localeAndMap()throws Exception{
        assertEquals("NL",Charts.country("🇳🇱 Amsterdam"));
        assertEquals("FR",Charts.country("FR 01"));assertEquals("",Charts.country("private node"));
        assertEquals("Settings",Lang.english("Настройки"));
    }

    @Test public void deniedNotificationsDoNotPollHiddenSpeed()throws Exception{
        app.prefs.edit().putBoolean("noticeSpeed",true).commit();
        Shadows.shadowOf(app.getSystemService(NotificationManager.class)).setNotificationsEnabled(false);
        Shadows.shadowOf(app.getSystemService(android.os.PowerManager.class)).setIsInteractive(true);
        assertFalse(Tunnel.notificationsAllowed(app));
        app.showingTraffic=false;
        act(Tunnel.START);state(App.ON);
        until("health checks without hidden traffic",()->svc.healthReads>=2);
        assertEquals(1,svc.counterReads);
        app.showingTraffic=true;
        until("visible counters",()->svc.counterReads>=2);
        assertTrue(svc.raw.valid());assertEquals(1,svc.opens);
    }
    @Test public void backgroundChecksReaderEvenWithoutCounters()throws Exception{
        assertEquals(1,Tunnel.counterPeriod(true,false));
        assertEquals(2,Tunnel.counterPeriod(false,true));
        assertEquals(10,Tunnel.counterPeriod(false,false));
        app.prefs.edit().putBoolean("noticeSpeed",false).commit();
        act(Tunnel.START);state(App.ON);
        until("first counter",()->svc.counterReads==1&&app.rx==1024);
        svc.readerLost=true;
        state(App.HOLD);
        assertTrue(svc.healthReads>0);assertEquals(1,svc.counterReads);
        assertTrue(svc.raw.valid());assertEquals(1,svc.opens);assertEquals(0,svc.checks);
    }
    @Test public void silentReaderIsReplacedOnTheSameRoute()throws Exception{
        Shadows.shadowOf(app.getSystemService(android.os.PowerManager.class)).setIsInteractive(true);app.showingTraffic=true;
        act(Tunnel.START);state(App.ON);until("first counter",()->app.rx==1024);
        svc.counters="proxy,uplink,900";
        for(int i=0;i<14&&svc.starts<2;i++){idle(4000);Thread.sleep(1050);}
        until("a new reader",()->svc.starts==2&&app.state==App.ON);
        assertEquals("Private mode sends no probes",0,svc.checks);assertEquals(1,svc.opens);assertTrue(svc.raw.valid());
        assertTrue(app.journal.dump().contains("STALL"));app.showingTraffic=false;
    }
    @Test public void privateRepeatedNetworkChangesKeepSameRoute()throws Exception{
        act(Tunnel.START);state(App.ON);
        for(int i=0;i<30;i++){
            svc.networkChanged(false);state(App.UNREACHABLE);
            svc.networkChanged(true);idle(Tunnel.CHANGE_MS+8);state(App.ON);
            idle(60000);assertTrue(svc.raw.valid());
        }
        assertEquals(0,svc.checks);assertEquals(1,svc.opens);
    }
    @Test public void privateByDefaultEvenAfterUpgrade()throws Exception{
        app.prefs.edit().putBoolean("linkOnStart",true).putBoolean("failover",true)
                .putBoolean("secondSite",true).putBoolean("strictDns",false).putInt("autoHours",1).commit();
        assertTrue(app.privateMode());assertEquals(0,app.refreshHours());
        act(Tunnel.START);state(App.ON);
        assertTrue(svc.tuning.strict);assertEquals(0,svc.checks);
        idle(Tunnel.CHECK_MS*4);svc.recheckIfDue();idle(45);
        svc.networkChanged(false);state(App.UNREACHABLE);
        svc.networkChanged(true);idle(Tunnel.CHANGE_MS+8);state(App.ON);
        assertTrue(svc.switchTo(b));state(App.ON);
        assertEquals(-1L,app.checkedAt);assertEquals(0,svc.checks);
        assertEquals(1,svc.opens);assertTrue(svc.raw.valid());
    }
    @Test public void privateTestRunsJustOnce()throws Exception{
        act(Tunnel.START);state(App.ON);
        act(Tunnel.TEST);state(App.ON);assertEquals(1,svc.checks);
        assertTrue(app.checkedAt>=0);
        idle(Tunnel.CHECK_MS*5);svc.recheckIfDue();idle(40);
        assertEquals(1,svc.checks);assertEquals(1,svc.starts);
        svc.networkChanged(true);state(App.ON);
        assertEquals(-1L,app.checkedAt);assertFalse(app.ping.containsKey(a));
    }
    @Test public void privateFailureDoesNotTriggerFailover()throws Exception{
        app.prefs.edit().putBoolean("failover",true).putInt("missLimit",1).commit();
        act(Tunnel.START);state(App.ON);svc.latency=-1;
        act(Tunnel.TEST);state(App.UNREACHABLE);idle(Tunnel.CHECK_MS*3);
        assertEquals(a,app.data.selected);assertEquals(1,svc.checks);assertTrue(svc.raw.valid());
    }
    @Test public void privateModeCancelsOldMonitor()throws Exception{
        app.prefs.edit().putBoolean(App.PRIVATE,false).commit();
        svc.delay=new CountDownLatch(1);svc.entered=new CountDownLatch(1);
        act(Tunnel.START);state(App.VERIFY);assertTrue(svc.entered.await(3,TimeUnit.SECONDS));
        assertTrue(app.setPrivateMode(true));svc.delay.countDown();state(App.ON);
        idle(Tunnel.CHECK_MS*3);assertEquals(1,svc.checks);assertEquals(-1L,app.checkedAt);
        assertTrue(svc.raw.valid());assertEquals(1,svc.opens);
    }
    @Test public void enablingPrivacyPromotesOldDnsWithoutReleasingRoute()throws Exception{
        app.prefs.edit().putBoolean(App.PRIVATE,false).putBoolean("strictDns",false).commit();
        act(Tunnel.START);state(App.ON);assertFalse(svc.tuning.strict);
        assertTrue(app.setPrivateMode(true));state(App.ON);
        assertTrue(svc.tuning.strict);assertEquals(Options.DOH,svc.tuning.resolver);
        assertEquals(1,svc.opens);assertTrue(svc.raw.valid());assertEquals(1,svc.checks);
    }
    private android.net.ConnectivityManager.NetworkCallback callbacks()throws Exception{
        var field=Tunnel.class.getDeclaredField("networks");field.setAccessible(true);
        return (android.net.ConnectivityManager.NetworkCallback)field.get(svc);
    }
    private android.net.Network network(int id){
        return org.robolectric.shadows.ShadowNetwork.newInstance(id);
    }
    private android.net.Network firstNetwork()throws Exception{
        var field=Tunnel.class.getDeclaredField("currentNetwork");field.setAccessible(true);
        var first=(android.net.Network)field.get(svc);
        if(first==null){first=network(900);callbacks().onAvailable(first);}
        return first;
    }
    @Test public void privateHandoverCoalescesAndIgnoresLossOfOldNetwork()throws Exception{
        act(Tunnel.START);state(App.ON);long origin=app.started;
        var wifi=firstNetwork();var cb=callbacks();
        app.recordPing(b,25,null);app.tasks.put(b,21);
        cb.onAvailable(network(901));cb.onLost(wifi);
        cb.onAvailable(network(902));cb.onAvailable(network(902));
        assertTrue(app.pingAt.isEmpty()&&app.quality.samples.isEmpty()&&app.tasks.isEmpty());
        assertFalse(svc.offline());assertTrue(svc.raw.valid());
        idle(Tunnel.CHANGE_MS-1);assertEquals(1,svc.starts);
        idle(2);until("new reader",()->svc.starts==2);state(App.ON);
        idle(2000);assertEquals(2,svc.starts);assertEquals(1,svc.stops);
        assertEquals(1,svc.opens);assertEquals(origin,app.started);assertEquals(a,app.data.selected);
        assertEquals(0,svc.checks);assertTrue(svc.raw.valid());
    }
    @Test public void networkFlapsBackToSameLinkOrIsDisabled()throws Exception{
        act(Tunnel.START);state(App.ON);
        var first=firstNetwork();var cb=callbacks();
        cb.onLost(first);assertTrue(svc.offline());
        cb.onAvailable(network(901));idle(120);cb.onAvailable(first);
        idle(1500);assertEquals(1,svc.starts);assertFalse(svc.offline());
        app.prefs.edit().putBoolean("reconnect",false).commit();
        cb.onAvailable(network(903));idle(1500);state(App.ON);
        assertEquals(1,svc.starts);assertEquals(0,svc.checks);assertTrue(svc.raw.valid());
    }
    @Test public void userStopCancelsDelayedHandover()throws Exception{
        act(Tunnel.START);state(App.ON);firstNetwork();callbacks().onAvailable(network(911));
        act(Tunnel.STOP);state(App.OFF);idle(3000);
        assertEquals(1,svc.starts);assertFalse(svc.raw.valid());
    }
    @Test public void handoverDuringCoreStartupDoesNotLeaveReaderOnOldLink()throws Exception{
        svc.holdStart=new CountDownLatch(1);
        try{
            act(Tunnel.START);until("start blocked",()->svc.starts==1);
            firstNetwork();callbacks().onAvailable(network(905));idle(900);
            assertEquals(1,svc.starts);
        }finally{svc.holdStart.countDown();}
        state(App.ON);idle(Tunnel.CHANGE_MS+5);
        until("replacement",()->svc.starts==2);state(App.ON);
        assertEquals(1,svc.opens);assertTrue(svc.raw.valid());assertEquals(0,svc.checks);
    }
    @Test public void switchDuringHandoverKeepsNewSelection()throws Exception{
        act(Tunnel.START);state(App.ON);firstNetwork();callbacks().onAvailable(network(910));
        assertTrue(svc.switchTo(b));state(App.ON);idle(Tunnel.CHANGE_MS+1000);
        assertEquals(b,app.data.selected);assertEquals(2,svc.starts);
        assertEquals(1,svc.opens);assertEquals(0,svc.checks);
    }
    @Test public void offlineStillWatchesCoreAndPausesBytePolling()throws Exception{
        act(Tunnel.START);state(App.ON);svc.networkChanged(false);state(App.UNREACHABLE);
        int reads=svc.counterReads;
        until("offline watchdog",()->svc.healthReads>0);
        assertEquals(reads,svc.counterReads);
        svc.readerLost=true;state(App.HOLD);idle(5000);
        assertEquals(1,svc.starts);assertTrue(svc.raw.valid());
        svc.readerLost=false;svc.networkChanged(true);idle(Tunnel.CHANGE_MS+2);state(App.ON);
        assertEquals(2,svc.starts);assertEquals(1,svc.opens);
    }
    @Test public void staleNetworkSettingsFallBackToSafeDefaults()throws Exception{
        app.prefs.edit().putBoolean("tuneAuto",false).putInt("mtuChoice",21).putInt("bufferChoice",-1)
            .putInt("dns",87).putInt("ipChoice",99).putInt("delayMode",-2).putInt("checkSite",-1)
            .putString("checkTime","old").putInt("missLimit",-2).commit();
        act(Tunnel.START);state(App.ON);
        assertEquals(0,svc.tuning.mode);assertEquals(0,svc.tuning.ip);
        assertEquals(App.DNS[0],svc.tuning.dns);assertTrue(svc.tuning.adaptive);
        assertTrue(svc.tuning.strict);assertEquals(30000L,app.interval());
        assertEquals(App.TEST_URLS[0],app.probe());assertEquals(0,svc.checks);
    }
    @Test public void successfulCheckOnNewNetworkAvoidsRestart()throws Exception{
        app.prefs.edit().putBoolean(App.PRIVATE,false).commit();
        act(Tunnel.START);state(App.ON);firstNetwork();callbacks().onAvailable(network(912));
        idle(Tunnel.CHANGE_MS+10);state(App.ON);
        assertEquals(1,svc.opens);assertEquals(1,svc.starts);assertEquals(2,svc.checks);
    }
    @Test public void failedCheckOnNewNetworkReconnectsInPlace()throws Exception{
        app.prefs.edit().putBoolean(App.PRIVATE,false).commit();
        act(Tunnel.START);state(App.ON);firstNetwork();svc.latency=-1;
        callbacks().onAvailable(network(913));idle(Tunnel.CHANGE_MS+10);
        until("retry same server",()->svc.starts==2);state(App.UNREACHABLE);
        assertEquals(a,app.data.selected);assertEquals(1,svc.opens);assertTrue(svc.raw.valid());
        assertEquals(3,svc.checks);assertEquals(2,svc.starts);
    }
    @Test public void shortReaderStillRecordsTrafficOnSwitchAndIgnoresMalformedRows()throws Exception{
        svc.counters="proxy,downlink,invalid;proxy,uplink,-500;proxy,downlink,500;proxy,uplink,13";
        act(Tunnel.START);state(App.ON);
        assertTrue(svc.switchTo(b));state(App.ON);
        assertTrue(svc.counterReads>=1);
        assertEquals(500L*svc.counterReads,app.rx);assertEquals(13L*svc.counterReads,app.tx);
        assertEquals(1,svc.opens);assertTrue(svc.raw.valid());
    }
}