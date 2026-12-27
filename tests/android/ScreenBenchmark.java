package io.vela.client;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.view.*;
import java.util.*;
import static io.vela.client.LayoutTest.field;
import static org.junit.Assert.*;

/** Local JVM microbenchmark only. No real tunnel, frame rendering or device PSS. */
@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreenBenchmark {
    static int views(View v){
        int n=1;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++)n+=views(g.getChildAt(i));
        }
        return n;
    }
    @Test public void initialUi()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();
        VaultAuditTest.settle(app);app.locked=false;app.busy=false;app.state=App.OFF;
        app.data=new Vault.Data();
        StringBuilder list=new StringBuilder();
        for(int i=0;i<128;i++)list.append("trojan://demo@node"+i+".example.org:443?security=tls#Test"+i+"\n");
        Profile.Batch feed=Profile.batch(list.toString());feed.source="https://feed.example.org/demo";app.data.merge(feed);
        assertEquals(128,app.data.entries.size());
        var meter=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();
        long tid=Thread.currentThread().getId();
        long[] times=new long[5],alloc=new long[5];
        for(int i=-2;i<5;i++){
            long start=meter.getThreadCpuTime(tid),heap=meter.getThreadAllocatedBytes(tid);
            var controller=Robolectric.buildActivity(Main.class).setup();
            Main ui=controller.get();
            long elapsed=meter.getThreadCpuTime(tid)-start,allocated=meter.getThreadAllocatedBytes(tid)-heap;
            if(i>=0){
                times[i]=elapsed;alloc[i]=allocated;
                int hidden=views((View)field(ui,"serverPage"))+views((View)field(ui,"settingsPage"))-2;
                System.out.printf(Locale.ROOT,"run=%d prebuiltSecondaryViews=%d cpuMs=%.1f allocatedMiB=%.2f%n",i,hidden,elapsed/1e6,allocated/1048576d);
            }
            controller.pause().stop().destroy();LayoutTest.idleHome();
        }
        Arrays.sort(times);Arrays.sort(alloc);
        System.out.printf(Locale.ROOT,"medianCpuMs=%.1f medianAllocatedMiB=%.2f%n",times[2]/1e6,alloc[2]/1048576d);
    }
}
