package io.vela.client;

import android.app.*;
import android.content.*;
import android.content.res.AssetManager;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowChoreographer;
import static io.vela.client.LayoutTest.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-night-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TunnelCardTest {
    private App app;
    @Before public void setup()throws Exception{
        app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.busy=false;app.state=App.OFF;
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
        String apk=new File(System.getProperty("vela.apk")).getAbsolutePath();
        AssetManager.class.getMethod("addAssetPath",String.class).invoke(app.getAssets(),apk);
    }
    private View inflate(RemoteViews views){
        assertNotNull(views);
        return views.apply(app,new FrameLayout(app));
    }
    private Notification active(){
        for(android.service.notification.StatusBarNotification s:app.getSystemService(NotificationManager.class).getActiveNotifications())
            if(s.getId()==Tunnel.NOTICE)return s.getNotification();
        throw new AssertionError("Missing VPN notification");
    }
    private Notification waveCard(){
        PendingIntent open=PendingIntent.getActivity(app,7,new Intent(app,Main.class),PendingIntent.FLAG_IMMUTABLE);
        return TunnelCard.build(app,new Notification.Builder(app,Tunnel.CHANNEL).setSmallIcon(R.drawable.sail),
            "Подключено","↓ 275 кбит/с   ↑ 22,1 кбит/с",0,open,open,open,open);
    }
    private void waveState(View root,boolean moving){
        assertEquals(moving?View.VISIBLE:View.GONE,root.findViewById(R.id.n_motion).getVisibility());
        assertEquals(moving?View.GONE:View.VISIBLE,root.findViewById(R.id.n_wave).getVisibility());
    }
    @Test public void waveTracksConnectionAndSettings(){
        float scale=android.animation.ValueAnimator.getDurationScale();
        try{
            android.animation.ValueAnimator.setDurationScale(1f);
            app.state=App.ON;
            View root=inflate(waveCard().bigContentView);
            assertNull(inflate(waveCard().contentView).findViewById(R.id.n_motion));
            for(int state:new int[]{App.ON,App.PAUSED,App.STARTING,App.VERIFY,App.ON,App.UNREACHABLE,App.HOLD,App.STOPPING,App.OFF,App.ON}){
                app.state=state;
                waveCard().bigContentView.reapply(app,root);
                waveState(root,state==App.ON);
            }
            ProgressBar wave=root.findViewById(R.id.n_motion);
            assertEquals(waveCard().color,wave.getIndeterminateTintList().getDefaultColor());
            app.prefs.edit().putBoolean("noticeWave",false).commit();
            waveCard().bigContentView.reapply(app,root);waveState(root,false);
            app.prefs.edit().putBoolean("noticeWave",true).commit();
            android.animation.ValueAnimator.setDurationScale(0f);
            waveCard().bigContentView.reapply(app,root);waveState(root,false);
        }finally{android.animation.ValueAnimator.setDurationScale(scale);}
    }
    @Test public void movingWaveDrawsDifferentFrames()throws Exception{
        float scale=android.animation.ValueAnimator.getDurationScale();
        android.animation.ValueAnimator.setDurationScale(1f);
        boolean paused=ShadowChoreographer.isPaused();
        java.time.Duration delay=ShadowChoreographer.getFrameDelay();
        var host=Robolectric.buildActivity(Activity.class).setup();
        try{
            app.prefs.edit().putBoolean("noticeArt",false).putInt("noticeColor",1)
                .putInt("palette",5).putInt("ink2",0xffd5c3a5).commit();
            app.state=App.ON;app.started=SystemClock.elapsedRealtime()-32000;
            View card=inflate(waveCard().bigContentView);
            FrameLayout panel=new FrameLayout(host.get());
            panel.setBackgroundColor(0xff1e1e1e);panel.setPadding(32,24,32,28);
            panel.addView(card);
            ProgressBar wave=card.findViewById(R.id.n_motion);
            var motion=(android.graphics.drawable.AnimatedVectorDrawable)wave.getIndeterminateDrawable();
            // Render through the software canvas and step vsync: Robolectric otherwise
            // fast-forwards finite test animations and caps infinite repeats.
            motion.forceAnimationOnUI();
            ShadowChoreographer.setPaused(true);
            ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(20));
            host.get().setContentView(panel,new ViewGroup.LayoutParams(640,328));
            var main=Shadows.shadowOf(Looper.getMainLooper());
            boolean save=Boolean.getBoolean("vela.wavePreview");
            File dir=new File("build/wave");
            if(save)dir.mkdirs();
            Bitmap frame=Bitmap.createBitmap(640,328,Bitmap.Config.ARGB_8888);
            Bitmap first=null;
            for(int i=0;i<(save?60:12);i++){
                main.idleFor(java.time.Duration.ofMillis(40));
                panel.draw(new Canvas(frame));
                if(i==3){
                    assertTrue(motion.isRunning());
                    first=Bitmap.createBitmap(frame,45,157,370,18);
                }
                if(i==11)assertFalse(first.sameAs(Bitmap.createBitmap(frame,45,157,370,18)));
                if(save)try(var out=new java.io.FileOutputStream(new File(dir,String.format(java.util.Locale.ROOT,"%03d.png",i)))){
                    frame.compress(Bitmap.CompressFormat.PNG,100,out);
                }
            }
            app.state=App.PAUSED;waveCard().bigContentView.reapply(app,card);
            main.idleFor(java.time.Duration.ofMillis(80));waveState(card,false);
            assertFalse(motion.isRunning());
        }finally{
            host.pause().stop().destroy();
            ShadowChoreographer.setFrameDelay(delay);
            ShadowChoreographer.setPaused(paused);
            android.animation.ValueAnimator.setDurationScale(scale);
        }
    }
    @Test public void coloursAndControls(){
        app.state=App.ON;app.started=SystemClock.elapsedRealtime();
        app.prefs.edit().putInt("noticeColor",2).commit();
        PendingIntent open=PendingIntent.getActivity(app,7,new Intent(app,Main.class),PendingIntent.FLAG_IMMUTABLE);
        Notification n=TunnelCard.build(app,new Notification.Builder(app,Tunnel.CHANNEL).setSmallIcon(R.drawable.sail),
            "Подключено","↓ 275 кбит/с   ↑ 22,1 кбит/с",0,open,open,open,open);
        View big=inflate(n.bigContentView),small=inflate(n.contentView);
        assertEquals("Пауза 5 мин",((TextView)big.findViewById(R.id.n_label)).getText().toString());
        assertEquals("Отключить",big.findViewById(R.id.n_right).getContentDescription());
        assertEquals("Подключено",((TextView)small.findViewById(R.id.n_status)).getText().toString());
        assertEquals("Переподключить",big.findViewById(R.id.n_left).getContentDescription());
        assertTrue(big.findViewById(R.id.n_left).isClickable());
        assertTrue(big.findViewById(R.id.n_center).isClickable());
        assertTrue(big.findViewById(R.id.n_right).isClickable());
        for(View v:new View[]{big,small}){
            Chronometer timer=v.findViewById(R.id.n_time);
            timer.setBase(SystemClock.elapsedRealtime()-32000);
        }
        try{
            new LayoutTest().view("Player",big,660,276);
            new LayoutTest().view("PlayerMini",small,580,96);
        }catch(Exception e){throw new AssertionError(e);}
    }
    @Test public void transparentOnDarkShade()throws Exception{checkShade("Dark",0xff1e1e1e);}
    @Test @Config(qualifiers="ru-w400dp-h840dp-notnight-xhdpi")
    public void transparentOnLightShade()throws Exception{checkShade("Light",0xfffafafa);}
    private void checkShade(String theme,int background)throws Exception{
        app.state=App.ON;app.started=SystemClock.elapsedRealtime()-11251000;
        app.prefs.edit().putBoolean("noticeArt",false).putInt("noticeColor",1)
            .putInt("palette",5).putInt("ink2",0xffd5c3a5).commit();
        PendingIntent open=PendingIntent.getActivity(app,7,new Intent(app,Main.class),PendingIntent.FLAG_IMMUTABLE);
        Notification n=TunnelCard.build(app,new Notification.Builder(app,Tunnel.CHANNEL).setSmallIcon(R.drawable.sail),
            "Подключено","↓ 0 бит/с   ↑ 0 бит/с",0,open,open,null,open);
        for(boolean big:new boolean[]{true,false}){
            View content=inflate(big?n.bigContentView:n.contentView);
            int w=576,h=big?276:96;
            content.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h,big?View.MeasureSpec.AT_MOST:View.MeasureSpec.EXACTLY));
            assertEquals(h,content.getMeasuredHeight());
            content.layout(0,0,w,h);
            Bitmap raw=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            content.draw(new Canvas(raw));
            // Sample unused space between labels and timer, inside any inset rounded panel.
            assertEquals(Color.TRANSPARENT,raw.getPixel(w/2,h/4));
            for(int id:new int[]{R.id.n_status,R.id.n_detail,R.id.n_time}){
                TextView text=content.findViewById(id);
                double a=Tint.light(text.getCurrentTextColor()),b=Tint.light(background);
                assertTrue((Math.max(a,b)+.05)/(Math.min(a,b)+.05)>=4.5);
            }
            FrameLayout shade=new FrameLayout(app);
            shade.setBackgroundColor(background);shade.setPadding(32,24,32,28);
            shade.addView(content);
            new LayoutTest().view("Shade"+theme+(big?"":"Mini"),shade,w+64,h+52);
        }
    }
    @Test public void previewAndPreferences()throws Exception{
        var c=Robolectric.buildActivity(Main.class).setup();
        Main ui=c.get();idleHome();
        AssetManager.class.getMethod("addAssetPath",String.class).invoke(ui.getAssets(),new File(System.getProperty("vela.apk")).getAbsolutePath());
        app.prefs.edit().putInt("noticeColor",3).commit();
        TunnelCard.settings(ui);idleHome();
        assertNotNull(dialogBody().findViewById(R.id.n_status));
        assertEquals(View.VISIBLE,dialogBody().findViewById(R.id.n_time).getVisibility());
        new LayoutTest().view("PlayerSettings",dialogBody(),800,1600);
        tap(dialogBody(),"Палитра");idleHome();tap(dialogBody(),"Мята");idleHome();
        assertEquals(2,app.prefs.getInt("noticeColor",0));
        tap(dialogBody(),"Движение волны");idleHome();
        assertFalse(app.prefs.getBoolean("noticeWave",true));
        waveState(dialogBody(),false);
        tap(dialogBody(),"Кнопка паузы");idleHome();
        assertEquals("Открыть Vela",((TextView)dialogBody().findViewById(R.id.n_label)).getText().toString());
        tap(dialogBody(),"Таймер");idleHome();
        assertEquals(View.GONE,dialogBody().findViewById(R.id.n_time).getVisibility());
        tap(dialogBody(),"Иллюстрация");idleHome();
        assertEquals(View.GONE,dialogBody().findViewById(R.id.n_art).getVisibility());
        tap(dialogBody(),"Вид плеера");idleHome();
        assertFalse(app.prefs.getBoolean("noticePlayer",true));
        assertNull(dialogBody().findViewById(R.id.n_controls));
        latest().dismiss();idleHome();c.pause().stop().destroy();
    }
    private Intent command(View card,int id){
        // Android 14 RemoteViews attaches the bound PendingIntent to each button.
        PendingIntent action=(PendingIntent)card.findViewById(id).getTag(com.android.internal.R.id.pending_intent_tag);
        assertNotNull(action);assertTrue(action.isService());assertTrue(action.isImmutable());
        Intent intent=Shadows.shadowOf(action).getSavedIntent();
        assertEquals(new ComponentName(app,Tunnel.class),intent.getComponent());
        return intent;
    }
    private void state(int expected)throws Exception{
        for(int i=0;i<400&&app.state!=expected;i++){
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(4));Thread.sleep(12);
        }
        assertEquals(expected,app.state);
    }
    @Test public void controlsSurviveTaskRemoval()throws Exception{
        app.data=new Vault.Data();
        app.data.merge(Profile.batch("trojan://demo@second.example.org:443?security=tls#B"));
        var c=Robolectric.buildActivity(Main.class).setup();
        TunnelSafetyTest.Harness svc=Robolectric.buildService(TunnelSafetyTest.Harness.class).create().get();
        try{
            assertEquals(Service.START_STICKY,svc.onStartCommand(new Intent(Tunnel.START),0,1));
            state(App.ON);long epoch=app.started;
            c.pause().stop().destroy();svc.onTaskRemoved(new Intent(app,Main.class));
            assertTrue(svc.raw.valid()&&svc.running);assertEquals(epoch,app.started);
            assertEquals(1,svc.starts);
            Notification n=active();
            assertEquals(Notification.CATEGORY_SERVICE,n.category);
            assertEquals(Notification.VISIBILITY_SECRET,n.visibility);
            assertTrue((n.flags&Notification.FLAG_ONGOING_EVENT)!=0);
            assertNotNull(n.bigContentView);
            View big=inflate(n.bigContentView);
            assertEquals("Пауза 5 мин",((TextView)big.findViewById(R.id.n_label)).getText().toString());
            assertEquals("Отключить",big.findViewById(R.id.n_right).getContentDescription());
            app.prefs.edit().putBoolean("noticePause",false).putBoolean("noticeTimer",false).commit();
            svc.noticeOptions();
            View locked=inflate(active().bigContentView);
            assertEquals("Открыть Vela",((TextView)locked.findViewById(R.id.n_label)).getText().toString());
            assertEquals(View.GONE,locked.findViewById(R.id.n_time).getVisibility());
            assertEquals(1,svc.starts);
            app.prefs.edit().putBoolean("noticePause",true).commit();
            svc.noticeOptions();
            svc.onStartCommand(command(big,R.id.n_left),0,2);state(App.ON);
            assertEquals(2,svc.starts);assertEquals(1,svc.opens);
            svc.onStartCommand(command(big,R.id.n_center),0,3);state(App.PAUSED);
            View paused=inflate(active().bigContentView);
            assertTrue(((Chronometer)paused.findViewById(R.id.n_time)).isCountDown());
            assertEquals("Включить",((TextView)paused.findViewById(R.id.n_label)).getText().toString());
            svc.onStartCommand(command(paused,R.id.n_center),0,4);state(App.ON);
            svc.onStartCommand(command(big,R.id.n_right),0,5);state(App.OFF);
            svc.onTaskRemoved(null);assertNull(app.tunnel);
            assertFalse(svc.raw.valid());
        }finally{svc.onDestroy();}
    }
}
