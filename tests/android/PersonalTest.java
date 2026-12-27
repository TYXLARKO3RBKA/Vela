package io.vela.client;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import android.os.*;
import java.util.*;
import java.io.*;
import org.json.*;
import static io.vela.client.LayoutTest.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PersonalTest {
    private App app;
    private LayoutTest shots=new LayoutTest();
    @Before public void init()throws Exception{
        app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.busy=false;app.data=new Vault.Data();
        app.prefs.edit().putInt("mode",2).putInt("palette",8).putString("nickname","Лис").apply();
        app.data.merge(Profile.batch("vless://demo@east.example.org:443?security=tls#Стокгольм"));
        app.data.selected=app.data.entries.keySet().iterator().next();
    }
    Main open(){return Robolectric.buildActivity(Main.class).setup().get();}
    @Test public void minimalAndRestore()throws Exception{
        String id=app.data.selected;
        Main ui=open();ui.modePanel();idleHome();tap(dialogBody(),"Одна кнопка");
        assertTrue(ui.minimal());assertNull(ui.graph);
        View home=ui.findViewById(android.R.id.content);
        assertEquals(View.GONE,((View)field(ui,"topBar")).getVisibility());
        assertEquals(View.GONE,((View)field(ui,"nav")).getVisibility());
        assertNull(labeled(home,"Пинг"));
        shots.view("OneButton",home,800,1680);
        app.state=App.ON;app.changed();idleHome();shots.view("OneConnected",home,680,1320);
        assertNotNull(labeled(home,"Подключено"));
        assertTrue(((Power)field(ui,"power")).performLongClick());idleHome();
        tap(dialogBody(),"Полный");
        assertFalse(ui.minimal());assertNotNull(ui.graph);assertEquals(id,app.data.selected);
        assertEquals(App.ON,app.state);assertEquals(View.VISIBLE,((View)field(ui,"nav")).getVisibility());
    }
    @Test public void skyAndTime()throws Exception{
        Main ui=open();ui.sunPanel();idleHome();tap(dialogBody(),"Снег");
        shots.view("SkyEditor",dialogBody(),800,1780);
        tap(dialogBody(),"Включить");assertEquals(Weather.SNOW,app.prefs.getInt("sky",0));
        Welcome scene=new Welcome(ui.a);
        for(int i=0;i<5;i++){
            scene.preview(i,6,19,new int[]{6,12,19,23,9}[i]);
            shots.view("Sky"+i,scene,960,384);
        }
        app.weather.refresh(app);assertEquals("",app.weather.status);
        ui.saveSky(Weather.CITY,6,18,true,new Weather.City(new JSONObject("{\"name\":\"Demo\",\"latitude\":51.233,\"longitude\":-2.067}")));
        assertEquals("51.2,-2.1",app.city.get().location);
        assertFalse(app.prefs.contains("meteoPoint"));assertFalse(app.prefs.contains("meteoName"));
        app.weather.refresh(app);assertEquals("",app.weather.status);
        ui.saveSky(Weather.FOG,7,17,false,null);
        assertFalse(app.prefs.contains("meteoPoint"));assertFalse(app.prefs.contains("meteoName"));
    }
    @Test public void manualCityRequiresTunnel()throws Exception{
        Main ui=open();ui.cityPanel(7,19,true);idleHome();
        EditText query=(EditText)SubscriptionUiTest.button(dialogBody(),"Название города");
        query.setText("Москва");tap(dialogBody(),"Найти город");
        assertNotNull(labeled(dialogBody(),"Сначала подключи защищённый VPN"));
        assertNull(Weather.tunnel(app));
    }
    @Test public void motionAndPalette()throws Exception{
        Main ui=open();
        ui.motionPanel();idleHome();tap(dialogBody(),"Волны");shots.view("Motion",dialogBody(),800,1650);
        tap(dialogBody(),"Без анимации");tap(dialogBody(),"Сохранить");
        assertEquals(4,app.prefs.getInt("powerMotion",-1));
        for(int i=0;i<5;i++){
            Power p=new Power(ui.a,"main",i,100);p.show(App.VERIFY,"",true);
            shots.view("Motion"+i,p,520,490);
            if(i==4)assertNull(field(p,"loop"));
        }
        for(int mode=1;mode<=2;mode++){
            app.prefs.edit().putInt("mode",mode).apply();
            for(int i=6;i<App.PALETTES.length;i++){
                Art a=new Art(app,app,i);
                assertTrue(HomeStyle.contrast(a.primary,a.bg)>=4.5);
                assertTrue(HomeStyle.contrast(a.onPrimary,a.primary)>=4.5);
            }
        }
    }
    @Test public void widgetStatusAndIcons()throws Exception{
        Context ctx=SheetTest.fromApk();
        LinearLayout row=new LinearLayout(ctx);row.setGravity(android.view.Gravity.CENTER);
        for(int id:Launcher.ICONS){
            ImageView image=new ImageView(ctx);
            image.setImageDrawable(ctx.getResources().getDrawable(id,null));
            row.addView(image,140,140);
        }
        shots.view("LauncherIcons",row,800,176);
        assertNotNull(ctx.getResources().getLayout(R.layout.quick));
        RemoteViews v=Quick.widget(app,new Art(app,app),240);
        assertEquals(R.layout.quick,v.getLayoutId());
        assertEquals("Выключен",Quick.status(app,false));
        app.state=App.UNREACHABLE;assertEquals("Нет ответа",Quick.status(app,false));
        assertTrue(Quick.launch(app).isImmutable());
        assertEquals("io.vela.client.Icon3",Launcher.alias(app,3).getClassName());
    }
    @Test public void appearanceAndThemeSelection()throws Exception{
        Main ui=open();ui.stylePanel();idleHome();shots.view("Appearance",dialogBody(),800,1680);
        app.prefs.edit().putInt(Backdrop.MODE,Backdrop.PIXELS).apply();
        ui.paperPanel();idleHome();shots.view("Wallpaper",dialogBody(),800,1500);
        tap(dialogBody(),"Гладкие капли");tap(dialogBody(),"Поставить");
        assertEquals(Backdrop.SMOOTH,Backdrop.mode(app.prefs));assertEquals(View.VISIBLE,ui.backdrop().getVisibility());
        ui.stylePanel();idleHome();
        tap(dialogBody(),"Палитра");shots.view("Palettes",dialogBody(),800,1800);
        tap(dialogBody(),"Индиго");assertEquals(11,app.prefs.getInt("palette",0));
    }
    @Test public void weatherCodesAndSizeLimits()throws Exception{
        assertEquals(Weather.RAIN,Weather.condition(61));assertEquals(Weather.FOG,Weather.condition(45));
        assertEquals(Weather.SNOW,Weather.condition(85));assertEquals(Weather.CLOUD,Weather.condition(3));
        assertEquals(Weather.CLEAR,Weather.condition(0));
        String header="HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n";
        assertArrayEquals("{}".getBytes(),Weather.body(new ByteArrayInputStream("2\r\n{}\r\n0\r\n\r\n".getBytes()),header));
        for(String bad:new String[]{"30000\r\n","-1\r\n","xyz\r\n","1\r\n{\r\n"}){
            try{Weather.body(new ByteArrayInputStream(bad.getBytes()),header);fail();}catch(IOException ok){}
        }
    }
    @Test public void signedLauncherAliases()throws Exception{
        int flags=android.content.pm.PackageManager.GET_ACTIVITIES|android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS;
        android.content.pm.PackageInfo info=app.getPackageManager().getPackageArchiveInfo(
            new File(System.getProperty("vela.apk")).getAbsolutePath(),flags);
        assertNotNull(info);
        String expected=System.getProperty("vela.package","io.vela.client.beta");
        assertTrue(expected.equals("io.vela.client.beta")||expected.equals("io.vela.client"));
        assertEquals(expected,info.packageName);
        int aliases=0,enabled=0;
        for(android.content.pm.ActivityInfo a:info.activities){
            if(a.targetActivity==null)continue;
            assertEquals("io.vela.client.Main",a.targetActivity);
            assertTrue(a.exported);assertTrue(a.icon!=0);
            if(a.enabled)enabled++;
            aliases++;
        }
        assertEquals(5,aliases);assertEquals(1,enabled);
    }
    @Test public void widgetLayoutFromApk()throws Exception{
        // Theme as well as layout must come from the APK's AssetManager.
        Context signed=SheetTest.fromApk();
        android.content.res.Resources.Theme theme=signed.getResources().newTheme();
        theme.applyStyle(android.R.style.Theme_Material_Light,true);
        Context ctx=new ContextWrapper(signed){
            @Override public android.content.res.Resources.Theme getTheme(){return theme;}
        };
        LinearLayout row=new LinearLayout(ctx);
        View widget=LayoutInflater.from(app).cloneInContext(ctx).inflate(R.layout.quick,row,false);
        assertNotNull(widget.findViewById(R.id.quick_area));
        assertNotNull(widget.findViewById(R.id.quick_power));
        assertNotNull(widget.findViewById(R.id.quick_status));
        shots.view("WidgetPreview",widget,452,136);
    }
}
