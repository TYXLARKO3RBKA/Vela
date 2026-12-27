package io.vela.client;

import android.net.ConnectivityManager;
import android.os.Looper;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

/** All results are scripted. No server, DNS or system VPN is used. */
@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,manifest=Config.NONE)
public class Stability420Test {
    App app;
    final String source="https://feed.example.org/test";
    final CountDownLatch release=new CountDownLatch(1);
    @Before public void setup()throws Exception{
        app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.busy=false;app.state=App.OFF;app.data=new Vault.Data();
        StringBuilder text=new StringBuilder();
        for(int i=0;i<80;i++)text.append("trojan://demo@node").append(i).append(".example.org:443?security=tls#Test").append(i).append('\n');
        Profile.Batch batch=Profile.batch(text.toString());
        batch.source=source;app.data.merge(batch);assertEquals(80,app.data.entries.size());
    }
    private Object field(String name)throws Exception{
        var f=App.class.getDeclaredField(name);f.setAccessible(true);return f.get(app);
    }
    private ConnectivityManager.NetworkCallback watch()throws Exception{
        return (ConnectivityManager.NetworkCallback)field("watch");
    }
    private void blockWorkers()throws Exception{
        CountDownLatch ready=new CountDownLatch(App.PROBE_LIMIT);
        for(int i=0;i<App.PROBE_LIMIT;i++)app.probes.execute(()->{
            ready.countDown();
            try{release.await(8,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}
        });
        assertTrue(ready.await(3,TimeUnit.SECONDS));
    }
    @After public void cleanup(){
        app.cancelPings();if(app.trial!=null)app.trial.cancel();release.countDown();
    }
    @Test public void cancelAndRestartLargeBatchHasBoundedWorkQueue()throws Exception{
        blockWorkers();
        ThreadPoolExecutor executor=(ThreadPoolExecutor)app.probes;
        for(int n=0;n<12;n++){
            app.check(app.data.entries.values());
            assertEquals(80,app.tasks.size());
            assertTrue(executor.getQueue().size()<=App.PROBE_LIMIT);
            app.cancelPings();assertNull(watch());
        }
        release.countDown();
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(4);
        while((int)field("inFlight")!=0&&System.nanoTime()<end){
            Shadows.shadowOf(Looper.getMainLooper()).idle();Thread.sleep(10);
        }
        assertEquals(0,field("inFlight"));assertTrue(app.tasks.isEmpty());assertTrue(app.ping.isEmpty());
    }
    @Test public void changeOfNetworkDropsOldPingAndIgnoresStaleCallback()throws Exception{
        blockWorkers();
        String id=app.data.selected;
        app.recordPing(id,12,null);
        app.check(app.data.entries.values());
        var first=watch();assertNotNull(first);
        first.onAvailable(org.robolectric.shadows.ShadowNetwork.newInstance(2101));
        assertNull(watch());assertTrue(app.tasks.isEmpty());assertTrue(app.quality.samples.isEmpty());
        assertTrue(app.pingAt.isEmpty());assertTrue(app.ping.isEmpty());
        app.check(app.data.entries.values());assertNotNull(watch());
        first.onAvailable(org.robolectric.shadows.ShadowNetwork.newInstance(2102));
        assertEquals(80,app.tasks.size());
    }
    @Test public void interruptTrialAfterHandoverDoesNotChooseStaleWinner()throws Exception{
        String id=app.data.selected;
        Trial t=new Trial(app,source,Trial.Goal.FASTEST,"");
        AtomicInteger state=new AtomicInteger(0),runs=new AtomicInteger(0);
        CountDownLatch busy=new CountDownLatch(App.PROBE_LIMIT);
        assertTrue(t.start(state::set,(p,url)->{
            runs.incrementAndGet();busy.countDown();release.await(5,TimeUnit.SECONDS);return 9;
        }));
        assertTrue(busy.await(3,TimeUnit.SECONDS));
        assertEquals(0,((ThreadPoolExecutor)app.probes).getQueue().size());
        watch().onAvailable(org.robolectric.shadows.ShadowNetwork.newInstance(2103));
        release.countDown();VaultAuditTest.settle(app);
        assertEquals(-1,state.get());assertEquals(App.PROBE_LIMIT,runs.get());
        assertNull(app.trial);assertNull(watch());assertTrue(t.results.isEmpty());
        assertEquals(id,app.data.selected);assertTrue(app.ping.isEmpty());
    }
    @Test public void fullTrialProcessesAllProfilesAndReleasesWatcher()throws Exception{
        Trial t=new Trial(app,source,Trial.Goal.FASTEST,"");
        AtomicInteger count=new AtomicInteger(),progress=new AtomicInteger();
        assertTrue(t.start(progress::set,(p,url)->{count.incrementAndGet();return 32;}));
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);
        while(app.trial!=null&&System.nanoTime()<end){
            Shadows.shadowOf(Looper.getMainLooper()).idle();Thread.sleep(5);
        }
        VaultAuditTest.settle(app);
        assertEquals(80,progress.get());assertEquals(240,count.get());
        assertEquals(80,t.results.size());assertNull(watch());assertNull(app.trial);
    }
}
