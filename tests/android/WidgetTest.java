package io.vela.client;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.content.pm.*;
import android.content.res.AssetManager;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static io.vela.client.LayoutTest.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-night-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WidgetTest {
    private App app;
    private final String apk=new File(System.getProperty("vela.apk")).getAbsolutePath();
    private final Class<?>[] providers={Quick.Mini.class,Quick.class,Quick.Timer.class,Quick.Voyage.class};
    private final int[] layouts={R.layout.widget_mini,R.layout.quick,R.layout.widget_timer,R.layout.widget_voyage};
    private final int[] widths={64,196,144,306},heights={64,64,140,144};
    @Before public void setup()throws Exception{
        app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.busy=false;app.state=App.OFF;
        AssetManager.class.getMethod("addAssetPath",String.class).invoke(app.getAssets(),apk);
    }
    @Test public void providersInApk(){
        PackageInfo info=app.getPackageManager().getPackageArchiveInfo(apk,PackageManager.GET_RECEIVERS|PackageManager.GET_META_DATA);
        Set<Integer> ids=new HashSet<>();
        for(ActivityInfo r:info.receivers){
            if(r.metaData==null||!r.metaData.containsKey(AppWidgetManager.META_DATA_APPWIDGET_PROVIDER))continue;
            assertFalse(r.exported);
            ids.add(r.metaData.getInt(AppWidgetManager.META_DATA_APPWIDGET_PROVIDER));
        }
        assertEquals(Set.of(R.xml.widget,R.xml.widget_mini,R.xml.widget_timer,R.xml.widget_voyage),ids);
    }
    @Test public void allStatesUsePrivateEntry(){
        app.started=SystemClock.elapsedRealtime();
        for(int i=0;i<providers.length;i++){
            for(int state=App.OFF;state<=App.PAUSED;state++){
                app.state=state;
                RemoteViews v=Quick.render(app,providers[i],widths[i],false);
                assertEquals(layouts[i],v.getLayoutId());
                View root=v.apply(app,new FrameLayout(app));
                PendingIntent tap=(PendingIntent)root.getTag(com.android.internal.R.id.pending_intent_tag);
                assertNotNull(tap);assertTrue(tap.isImmutable());
                assertEquals(Quick.Entry.class.getName(),Shadows.shadowOf(tap).getSavedIntent().getComponent().getClassName());
                assertTrue(root.getContentDescription().toString().contains(Quick.status(app,false)));
                assertNotNull(root.findViewById(R.id.quick_power));
                if(i>0)assertEquals(Quick.status(app,false),((TextView)root.findViewById(R.id.quick_status)).getText());
                if(i>=2&&state==App.ON)assertEquals(app.started,((Chronometer)root.findViewById(R.id.quick_time)).getBase());
                assertFalse(Quick.render(app,providers[i],widths[i],true).apply(app,new FrameLayout(app)).isClickable());
            }
        }
    }
    @Test public void resizeAndReapply(){
        app.state=App.ON;app.started=SystemClock.elapsedRealtime();
        AppWidgetManager manager=AppWidgetManager.getInstance(app);
        var host=Shadows.shadowOf(manager);
        int id=host.createWidget(Quick.Timer.class,R.layout.widget_timer);
        View timer=host.getViewFor(id);
        assertEquals("Подключён",((TextView)timer.findViewById(R.id.quick_status)).getText());
        Bundle size=new Bundle();size.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,102);
        new Quick.Timer().onAppWidgetOptionsChanged(app,manager,id,size);
        assertEquals("Вкл.",((TextView)host.getViewFor(id).findViewById(R.id.quick_status)).getText());
        app.state=App.OFF;app.started=0;
        RemoteViews cached=Quick.render(app,Quick.Timer.class,140,false);
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMinutes(2));
        cached.reapply(app,timer);
        assertEquals("00:00",((Chronometer)timer.findViewById(R.id.quick_time)).getText());
        assertEquals("Выключен",((TextView)timer.findViewById(R.id.quick_status)).getText());
    }
    @Test public void darkWidgets()throws Exception{draw("Night",App.ON);}
    @Test @Config(qualifiers="ru-w400dp-h840dp-notnight-xhdpi")
    public void lightWidgets()throws Exception{draw("Day",App.OFF);}
    private void draw(String theme,int state)throws Exception{
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofHours(2));
        LayoutTest shots=new LayoutTest();
        var c=Robolectric.buildActivity(Main.class).setup();
        Main main=c.get();idleHome();
        AssetManager.class.getMethod("addAssetPath",String.class).invoke(main.getAssets(),apk);
        app.state=state;app.started=state==App.ON?SystemClock.elapsedRealtime()-4532000:0;
        for(int i=0;i<providers.length;i++){
            View root=Quick.render(app,providers[i],widths[i],false).apply(app,new FrameLayout(app));
            shots.view("Widget"+theme+i,root,widths[i]*2,heights[i]*2);
            if(i>=2){
                Chronometer clock=root.findViewById(R.id.quick_time);
                assertTrue(clock.getHeight()>0);
                assertTrue(clock.getText().toString(),state==App.ON?clock.getText().toString().startsWith("1:15:"):"00:00".contentEquals(clock.getText()));
            }
        }
        Shadows.shadowOf(AppWidgetManager.getInstance(main)).setRequestPinAppWidgetSupported(true);
        main.widgetPanel();idleHome();
        assertNotNull(dialogBody().findViewById(R.id.quick_time));
        shots.view("WidgetGallery"+theme,dialogBody(),800,1440);
        latest().dismiss();idleHome();c.pause().stop().destroy();
    }
}
