package io.vela.client;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.view.*;
import android.graphics.*;
import android.app.*;
import android.os.*;
import java.util.*;
import java.io.*;
@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LayoutTest {
    void view(String f,View v,int w,int h)throws Exception{
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(780));
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);
        Bitmap bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(bmp));
        try(FileOutputStream file=new FileOutputStream(f+".png")){bmp.compress(Bitmap.CompressFormat.PNG,95,file);}
    }
    @Test public void nicknameAndTime() {
        int[] hours={0,4,5,11,12,16,17,21,22,23};
        String[] times={"night","night","morning","morning","afternoon","afternoon","evening","evening","night","night"};
        for(int i=0;i<hours.length;i++)Assert.assertEquals("Good "+times[i],Welcome.greeting(hours[i]));
        Assert.assertEquals("Guest",Welcome.nickname("  "));
        Assert.assertEquals("Лис 42",Welcome.nickname("  Лис   42  "));
        Assert.assertEquals("12345678901234567890123🥞",Welcome.nickname("12345678901234567890123🥞X"));
    }
    @Test public void homeFollowsPaletteUntilOverridden()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        app.prefs.edit().putInt("palette",1).apply();
        HomeStyle mint=new HomeStyle(new Art(ui,app),app.prefs);
        mint.greeting=1;Assert.assertEquals("Доброе утро,",mint.message(9));
        Assert.assertEquals("Добрый день,",mint.message(12));Assert.assertEquals("Добрый вечер,",mint.message(18));
        Assert.assertEquals("Доброй ночи,",mint.message(1));
        mint.greeting=2;mint.phrase="  Добро\nпожаловать  ";mint.nickname="Лис";
        mint.override[HomeStyle.TIME_A]=0xff9f34dc;mint.badge=1;mint.date=1;mint.clock=1;mint.save(app.prefs);
        app.prefs.edit().putInt("palette",0).apply();
        HomeStyle cool=new HomeStyle(new Art(ui,app),app.prefs);
        Assert.assertNotEquals(mint.color(HomeStyle.TIME_B),cool.color(HomeStyle.TIME_B));
        Assert.assertEquals(0xff9f34dc,cool.color(HomeStyle.TIME_A));
        Assert.assertEquals("Добропожаловать",cool.message(13));Assert.assertEquals("Лис",cool.nickname);
        Assert.assertEquals("ВКЛ",cool.status(App.ON));Assert.assertEquals("ВЫКЛ",cool.status(App.OFF));
        Assert.assertEquals("!",cool.status(App.UNREACHABLE));Assert.assertEquals("•••",cool.status(App.VERIFY));
        for(int i=0;i<10;i++)cool.override[i]=Color.rgb(75,i*22,103);
        cool.save(app.prefs);HomeStyle saved=new HomeStyle(ui.a,app.prefs);
        for(int i=0;i<10;i++)Assert.assertEquals(cool.override[i],saved.color(i));
        saved.override[0]=0;saved.save(app.prefs);Assert.assertFalse(app.prefs.contains("home.hello"));
        saved.hideName=true;saved.clock=2;saved.date=2;saved.greeting=3;
        Welcome w=new Welcome(ui.a,saved);w.restyle(saved);
        Assert.assertFalse(w.getContentDescription().toString().contains("Лис"));
    }
    static Dialog latest(){return org.robolectric.shadows.ShadowDialog.getLatestDialog();}
    static View dialogBody(){return latest().findViewById(android.R.id.content);}
    static void idleHome(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(700));}
    static void touchAt(View view,float x,float y){
        long start=SystemClock.uptimeMillis();
        for(int op=0;op<2;op++){
            MotionEvent event=MotionEvent.obtain(start,start+op*38,op,x,y,0);
            Assert.assertTrue(view.dispatchTouchEvent(event));event.recycle();
        }
        idleHome();
    }
    @Test public void styleEditorsAndTapTargets()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.prefs.edit().putInt("mode",2).putInt("palette",1).putString("nickname","Sailor").apply();
        app.data=new Vault.Data();app.data.merge(Profile.batch("vless://test@demo.example.org:443?security=tls#France"));
        app.state=App.ON;app.busy=false;app.locked=false;
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        View main=ui.findViewById(android.R.id.content);
        view("home-theme",main,800,1670);
        Power power=(Power)field(ui,"power");Welcome welcome=(Welcome)field(ui,"welcome");
        int[] powerClicks={0};power.setOnClickListener(v->powerClicks[0]++);
        float s=Math.min(power.getWidth()/209f,power.getHeight()/212f);
        touchAt(power,power.getWidth()*.5f+76*s,power.getHeight()*.52f-73*s);
        Assert.assertEquals(0,powerClicks[0]);Assert.assertEquals(App.ON,app.state);
        View studio=dialogBody();view("home-status",studio,800,1560);
        tap(studio,"Фон ON");View picker=dialogBody();
        view("home-picker",picker,800,1450);
        android.widget.EditText hex=(android.widget.EditText)SubscriptionUiTest.button(picker,"Цвет HEX");
        hex.setText("bad");tap(picker,"Применить");Assert.assertNotNull(hex.getError());
        hex.setText("#266865");tap(picker,"Применить");
        Assert.assertFalse(app.prefs.contains("home.onBg"));
        tap(studio,"ВКЛ / ВЫКЛ");tap(studio,"Сохранить");
        Assert.assertEquals(0xff266865,app.prefs.getInt("home.onBg",0));Assert.assertEquals(App.ON,app.state);
        Assert.assertEquals(1,app.prefs.getInt("home.badge",0));
        touchAt(power,power.getWidth()*.50f,power.getHeight()*.52f);
        Assert.assertEquals(1,powerClicks[0]);
        touchAt(welcome,welcome.getWidth()*.81f,welcome.getHeight()*.5f);
        studio=dialogBody();view("home-clock",studio,800,1510);
        tap(studio,"В строку");tap(studio,"Цифры 2 и 3");
        picker=dialogBody();
        ((android.widget.EditText)SubscriptionUiTest.button(picker,"Цвет HEX")).setText("FDDA96");
        tap(picker,"Применить");tap(studio,"Текст");tap(studio,"Русский");
        view("home-text",studio,800,1590);tap(studio,"Сохранить");
        Assert.assertEquals(0xfffdda96,app.prefs.getInt("home.timeB",0));
        Assert.assertEquals(1,app.prefs.getInt("home.clock",0));
        Assert.assertEquals(1,app.prefs.getInt("home.greeting",0));
        view("home-custom",main,800,1670);
        Assert.assertTrue(welcome.performLongClick());idleHome();
        studio=dialogBody();tap(studio,"Своё");
        ((android.widget.EditText)SubscriptionUiTest.button(studio,"Свой текст")).setText("Снова в пути");
        view("home-small",studio,640,1290);
        latest().dismiss();idleHome();
        Assert.assertEquals(1,app.prefs.getInt("home.greeting",0));Assert.assertEquals(App.ON,app.state);
        ui.homeEditor(2);idleHome();studio=dialogBody();tap(studio,"Сбросить");tap(studio,"Сохранить");
        Assert.assertFalse(app.prefs.contains("home.onBg"));Assert.assertTrue(app.prefs.contains("home.timeB"));
    }
    @Test public void qr()throws Exception{
        String raw="vless://ecabc912-0d1d-457e-b15f-6cec016a6944@example.org:443?security=tls#test";
        com.google.zxing.common.BitMatrix m=new com.google.zxing.qrcode.QRCodeWriter().encode(raw,com.google.zxing.BarcodeFormat.QR_CODE,384,384);
        int[] pixels=new int[384*384];
        for(int i=0;i<pixels.length;i++)pixels[i]=m.get(i%384,i/384)?Color.BLACK:Color.WHITE;
        Bitmap bmp=Bitmap.createBitmap(pixels,384,384,Bitmap.Config.ARGB_8888);
        ByteArrayOutputStream o=new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.PNG,96,o);
        Assert.assertEquals(raw,Panels.scan(o.toByteArray()));
    }
    static View labeled(View v,String label){
        if(v instanceof android.widget.TextView && label.contentEquals(((android.widget.TextView)v).getText()))return v;
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++){
                View found=labeled(group.getChildAt(i),label);
                if(found!=null)return found;
            }
        }
        return null;
    }
    private static View locate(View v,Class<?> k){
        if(k.isInstance(v))return v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){View r=locate(g.getChildAt(i),k);if(r!=null)return r;}
        }
        return null;
    }
    static Object field(Object o,String name)throws Exception{
        java.lang.reflect.Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);
    }
    void demoMotion(Main ui,App app,View root)throws Exception{
        Class.forName("android.animation.ValueAnimator").getMethod("setDurationScale",float.class).invoke(null,1f);
        int w=800,h=1770;
        Power power=(Power)field(ui,"power");
        Welcome welcome=(Welcome)field(ui,"welcome");
        Calendar local=Calendar.getInstance();
        Bitmap bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(bmp);
        boolean save="true".equals(System.getProperty("vela.preview"));
        if(save)new File("frames").mkdirs();
        int n=save?168:120;
        boolean spun=false;
        java.util.IdentityHashMap<android.animation.ValueAnimator,Integer> firstFrame=new java.util.IdentityHashMap<>();
        for(int i=0;i<n;i++){
            if(i==16)power.setPressed(true);
            if(i==22){power.setPressed(false);app.state=App.STARTING;app.changed();}
            if(i==55){app.started=SystemClock.elapsedRealtime();app.state=App.VERIFY;app.changed();}
            if(i==83){app.state=App.ON;app.changed();}
            if(i>83&&i<133){app.rx=(i-83)*1788;app.tx=(i-83)*682;}
            if(i==118)power.setPressed(true);
            if(i==124){power.setPressed(false);app.state=App.STOPPING;app.changed();}
            if(i==145){app.state=App.OFF;app.started=0;app.tx=app.rx=0;app.changed();}
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(i%3==0?34:33));
            // Sample the real animators at 30 fps for preview export. Test clocks may
            // otherwise jump when rendering frames, and Robolectric caps repeat counts.
            if(save){
                for(String property:new String[]{"loop","release","pressAnim","fade"}){
                    android.animation.ValueAnimator anim=(android.animation.ValueAnimator)field(power,property);
                    if(anim==null || (property.equals("release") && field(power,"loop")!=null))continue;
                    if(!firstFrame.containsKey(anim))firstFrame.put(anim,i);
                    long position=(i-firstFrame.get(anim))*1000L/30;
                    anim.setCurrentPlayTime("loop".equals(property)?position%anim.getDuration():Math.min(position,anim.getDuration()));
                }
                if(app.started!=0)app.started=SystemClock.elapsedRealtime()-(i-55)*1000L/30;
                app.changed();
            }
            if(i==45)spun=(float)field(power,"turn")>5;
            if(i%20==0)System.out.println("frame "+i+" angle="+field(power,"turn")+" visible="+field(power,"visible")+" state="+app.state);
            welcome.update(local,"Demo");
            if(save){
                root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
                root.layout(0,0,w,h);
                c.drawColor(Color.WHITE);
                root.draw(c);
                try(FileOutputStream file=new FileOutputStream(String.format(Locale.ROOT,"frames/%03d.png",i))){bmp.compress(Bitmap.CompressFormat.PNG,95,file);}
            }
        }
        app.started=0;app.state=App.OFF;app.tx=app.rx=0;app.changed();
        Assert.assertTrue("Power animation advanced while the VPN was connecting",spun);
        Assert.assertNull(field(power,"loop"));
    }
    static void tap(View root,String label){
        View button=labeled(root,label);
        Assert.assertNotNull(label,button);
        while(!button.isClickable()&&button.getParent() instanceof View)button=(View)button.getParent();
        Assert.assertTrue(button.performClick());
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(460));
    }
    @Test public void profileReviewAndHealth()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();
        VaultAuditTest.settle(app);app.locked=false;app.busy=false;
        app.prefs.edit().putString("nickname","Demo").apply();
        app.data=new Vault.Data();
        Profile.Batch batch=Profile.batch("vless://demo@east.example.org:443?security=tls#Стокгольм");
        batch.source="https://feed.example.org/demo";app.data.merge(batch);
        Profile legacy=Profile.fromVault("trojan://demo@192.168.10.5:443?security=none#Дом");
        app.data.entries.put(legacy.id,new Vault.Entry(legacy,"",""));
        app.data.selected=legacy.id;app.data.settle();
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        View main=ui.findViewById(android.R.id.content);
        view("review",main,800,1700);ui.page(1);view("locked-profiles",main,800,1620);
        ui.page(0);Assert.assertNotNull(labeled(main,"Сервер не выбран"));ui.page(1);
        Assert.assertNotNull(labeled(main,"Без защиты · заблокирован"));
        tap(main,"Дом");
        Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        Assert.assertNull(labeled(dialog.findViewById(android.R.id.content),"Проверить пинг"));
        dialog.dismiss();Assert.assertNull(app.data.current());
        tap(main,"Стокгольм");
        Dialog prompt=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View content=prompt.findViewById(android.R.id.content);
        view("choose",content,800,1510);
        Assert.assertNotNull(labeled(content,"Выбрать сервер?"));
        Assert.assertNotNull(labeled(content,"Подписка · feed.example.org"));
        Assert.assertNull(app.data.current());
        javax.crypto.KeyGenerator kg=javax.crypto.KeyGenerator.getInstance("AES");
        kg.init(256);VaultAuditTest.TestKeys.temporary=kg.generateKey();
        java.security.Provider provider=new java.security.Provider("VelaUiKeys","1.0","fixture"){};
        provider.put("KeyStore.AndroidKeyStore",VaultAuditTest.TestKeys.class.getName());
        java.security.Security.insertProviderAt(provider,1);
        try{
            tap(content,"Выбрать");VaultAuditTest.settle(app);
            Assert.assertEquals("Стокгольм",app.data.current().name());
            Assert.assertEquals(app.data.selected,app.vault.load().selected);
            app.state=App.ON;app.started=SystemClock.elapsedRealtime();
            app.checkedAt=app.started;app.ping.put(app.data.selected,37L);app.changed();
            ui.page(0);view("health",main,800,1720);
            android.widget.TextView freshness=(android.widget.TextView)field(ui,"freshness");
            Assert.assertTrue(freshness.getText().toString().contains("Проверено"));
            app.state=App.UNREACHABLE;app.checkedAt=SystemClock.elapsedRealtime();
            app.ping.put(app.data.selected,-1L);app.changed();
            Assert.assertNotNull(labeled(main,"Нет ответа"));
            app.state=App.OFF;app.checkedAt=-1;app.changed();
            Assert.assertEquals(View.GONE,freshness.getVisibility());
        }finally{
            app.vault.file.delete();java.security.Security.removeProvider(provider.getName());VaultAuditTest.TestKeys.temporary=null;
        }
    }
    @Test public void groupedSubscriptions()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();
        VaultAuditTest.settle(app);app.busy=false;app.locked=false;
        app.prefs.edit().putString("nickname","Demo").putInt("mode",1).commit();
        String it="vless://demo@it.example.org:443?security=tls#🇮🇹 Италия";
        String fr="trojan://demo@fr.example.org:443?security=tls#🇫🇷 Франция";
        String de="hy2://demo@de.example.org:443#🇩🇪 Германия";
        String es="vless://demo@es.example.org:443?security=tls#🇪🇸 Испания";
        Profile.Batch a=Profile.batch(it+"\n"+fr),b=Profile.batch(de+"\n"+es);
        a.source="https://feed.example.org/private-path-a";
        b.source="https://feed.example.org/private-path-b";
        app.data=new Vault.Data();
        app.data.merge(a);app.data.merge(b);
        app.data.renameFeed(a.source,"VPN");
        app.data.renameFeed(b.source,"VPN 2");
        int ping=32;
        for(Vault.Entry e:app.data.entries.values()){app.ping.put(e.id,(long)ping);ping+=7;}
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        View main=ui.findViewById(android.R.id.content);
        view("groups-full",main,800,1680);ui.page(1);
        android.widget.ScrollView scroll=(android.widget.ScrollView)field(ui,"scroll");
        view("groups",main,800,1620);
        scroll.scrollTo(0,2000);
        view("groups",main,800,1620);
        Assert.assertFalse(Shadows.shadowOf(main).innerText().contains("private-path"));
        Assert.assertNotNull(labeled(main,"VPN 2"));
        Assert.assertTrue(labeled(main,"Италия").isShown());
        tap(main,"VPN");
        Assert.assertFalse(labeled(main,"Италия").isShown());
        Assert.assertTrue(labeled(main,"Испания").isShown());
        Assert.assertEquals(a.source,app.data.current().source);
        Vault.Data copy=new Vault.Data(app.data);
        copy.merge(Profile.batch("trojan://demo@pl.example.org:443?security=tls#🇵🇱 Польша"));
        app.data=copy;app.changed();
        view("groups-small",main,640,1390);
        scroll.scrollTo(0,2000);view("groups-small",main,640,1390);
        Assert.assertNotNull(labeled(main,"Без подписки"));
        Assert.assertFalse(labeled(main,"Италия").isShown());
        tap(main,"VPN");
        Assert.assertTrue(labeled(main,"Италия").isShown());
        View more=SubscriptionUiTest.button(main,"Подписка · VPN 2");
        Assert.assertNotNull(more);more.performClick();
        Dialog menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View m=menu.findViewById(android.R.id.content);
        view("group-menu",m,800,728);
        Assert.assertFalse(Shadows.shadowOf(m).innerText().contains("private-path"));
        tap(m,"Переименовать подписку");
        Dialog rename=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View form=rename.findViewById(android.R.id.content);
        android.widget.EditText edit=(android.widget.EditText)locate(form,android.widget.EditText.class);
        Assert.assertEquals("VPN 2",edit.getText().toString());
        edit.setText("Вторая подписка");
        javax.crypto.KeyGenerator kg=javax.crypto.KeyGenerator.getInstance("AES");
        kg.init(256);VaultAuditTest.TestKeys.temporary=kg.generateKey();
        java.security.Provider provider=new java.security.Provider("VelaFeedTest","1.0","fixture"){};
        provider.put("KeyStore.AndroidKeyStore",VaultAuditTest.TestKeys.class.getName());
        java.security.Security.insertProviderAt(provider,1);
        try{
            tap(form,"Сохранить");VaultAuditTest.settle(app);
            Assert.assertNotNull(labeled(main,"Вторая подписка"));
            Assert.assertEquals("Вторая подписка",app.vault.load().groups().get(1).title);
            tap(main,"Германия");VaultAuditTest.settle(app);
            Assert.assertEquals(b.source,app.data.current().source);
            Assert.assertEquals("🇩🇪 Германия",app.vault.load().current().name());
            app.prefs.edit().putInt("mode",2).commit();
            Main night=Robolectric.buildActivity(Main.class).setup().get();
            night.page(1);View dark=night.findViewById(android.R.id.content);
            android.widget.ScrollView darkScroll=(android.widget.ScrollView)field(night,"scroll");
            view("groups-dark",dark,800,1760);
            darkScroll.scrollTo(0,2300);view("groups-dark",dark,800,1760);
            SubscriptionUiTest.button(dark,"Подписка · Вторая подписка").performClick();
            Dialog actions=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            tap(actions.findViewById(android.R.id.content),"Удалить подписку");
            Dialog confirm=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            tap(confirm.findViewById(android.R.id.content),"Удалить");VaultAuditTest.settle(app);
            Assert.assertNull(labeled(dark,"Вторая подписка"));
            Assert.assertNotNull(labeled(dark,"Франция"));
            Assert.assertNotNull(labeled(dark,"Польша"));
            Vault.Data after=app.vault.load();
            Assert.assertEquals(3,after.entries.size());
            Assert.assertFalse(after.feedNames.containsKey(b.source));
            Assert.assertTrue(after.needsChoice());

        }finally{
            app.vault.file.delete();java.security.Security.removeProvider(provider.getName());VaultAuditTest.TestKeys.temporary=null;
        }
    }
    @Test public void tcpSubscriptionUpdate()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        String old="vless://secret@demo.example.org:443?type=xhttp&security=tls#Sensitive";
        String source="https://feed.example.org/private";
        Vault.Data data=new Vault.Data();
        Profile.Batch initial=Profile.batch(old);
        initial.source=source;data.merge(initial);
        String chosen=data.selected;
        StringBuilder text=new StringBuilder(old);
        for(int i=0;i<4;i++)text.append("\nvless://secret@clear").append(i).append(".example.org:443?type=tcp&security=none");
        for(int i=0;i<9;i++)text.append("\nvless://secret@server").append(i).append(".example.org:443?type=raw&headerType=http&security=tls&host=test.example.org&path=%2Fdemo");
        Profile.Batch batch=Profile.batch(text.toString());
        batch.source=source;data.merge(batch);
        Assert.assertEquals(chosen,data.selected);
        Assert.assertEquals(10,data.entries.size());
        Profile.Report report=Profile.Report.restore(data.reports.get(source).json());
        Assert.assertEquals(4,report.skipped());Assert.assertEquals(9,report.acceptedHttp);
        for(String word:new String[]{"secret","demo.example","Sensitive","private","/demo"})
            Assert.assertFalse(report.json().toString().contains(word));
        ui.report(report);Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View body=dialog.findViewById(android.R.id.content);
        view("tcp-report",body,800,1300);
        Assert.assertNotNull(labeled(body,"Из них принято с TCP + HTTP · 9"));
        dialog.dismiss();
    }
    @Test public void visionReportAndModePicker()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        app.locked=false;app.busy=false;app.state=App.OFF;app.data=new Vault.Data();
        StringBuilder text=new StringBuilder("vless://secret@demo.example.org:443?type=xhttp&security=tls");
        for(int i=0;i<4;i++)text.append("\nvless://secret@clear").append(i).append(".example.org:443?security=none");
        for(int i=0;i<9;i++)text.append("\nvless://secret@server").append(i).append(".example.org:443?flow=xtls-rprx-vision&type=tcp&headerType=http&security=tls&host=example.org&path=%2Fdemo#Demo");
        Profile.Batch b=Profile.batch(text.toString());
        b.source="https://feed.example.org/private";app.data.merge(b);
        Profile.Report r=Profile.Report.restore(app.data.reports.get(b.source).json());
        Assert.assertEquals(10,r.saved);Assert.assertEquals(4,r.skipped());Assert.assertEquals(9,r.compatible);
        Assert.assertFalse(r.json().toString().contains("secret"));
        ui.report(r);Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View body=dialog.findViewById(android.R.id.content);
        view("vision-report",body,800,1400);
        Assert.assertTrue(Shadows.shadowOf(body).innerText().toString().contains("Vision"));
        dialog.dismiss();
        Vault.Entry e=app.data.groups().get(0).servers.get(1);
        ui.serverMenu(e);Dialog server=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View menu=server.findViewById(android.R.id.content);
        view("vision-server",menu,800,1450);
        tap(menu,"Режим соединения");
        Dialog pick=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View picker=pick.findViewById(android.R.id.content);
        view("vision-picker",picker,800,1150);
        Assert.assertNotNull(labeled(picker,"Vision по TCP"));
        Assert.assertNotNull(labeled(picker,"TCP + HTTP"));
        Assert.assertFalse(Shadows.shadowOf(picker).innerText().toString().contains("secret"));
        pick.dismiss();
    }
    @Test public void autoAndSkipped()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        app.locked=false;app.busy=false;app.state=App.OFF;app.data=new Vault.Data();
        String base="vless://ecabc912-0d1d-457e-b15f-6cec016a6944@";
        String first=base+"one.example.org:443?security=tls&type=xhttp#Север";
        StringBuilder text=new StringBuilder(first);
        for(int i=1;i<=8;i++)text.append("\n").append(base).append("server").append(i)
            .append(".example.org:443?security=tls&flow=xtls-rprx-vision&headerType=http#Город ").append(i);
        for(int i=1;i<=4;i++)text.append("\n").append(base).append("node").append(i)
            .append(".example.org:443?security=none#Регион ").append(i);
        text.append("\n").append(first);
        Profile.Batch b=Profile.batch(text.toString());
        b.source="https://feed.example.org/private";app.data.merge(b);app.data.renameFeed(b.source,"Моя подписка");app.changed();
        Profile.Report r=app.data.reports.get(b.source);
        Assert.assertEquals(9,r.saved);Assert.assertEquals(5,r.skipped());Assert.assertEquals(8,r.compatible);
        ui.report(r);view("trial-report",dialogBody(),800,1650);
        tap(dialogBody(),"Пропущенные записи");view("trial-skipped",dialogBody(),800,1480);
        String visible=Shadows.shadowOf(dialogBody()).innerText();
        Assert.assertTrue(visible.contains("Регион 4"));
        Assert.assertFalse(visible.contains("private")||visible.contains("ecabc912")||visible.contains("node1."));
        tap(dialogBody(),"Проверить с защитой");view("trial-confirm",dialogBody(),800,1320);
        Assert.assertNotNull(labeled(dialogBody(),"Проверить и добавить"));
        latest().dismiss();idleHome();Assert.assertNull(app.trial);
        ui.page(1);View main=ui.findViewById(android.R.id.content);
        view("trial-servers",main,800,1590);tap(main,"Автовыбор");
        View menu=dialogBody();view("trial-auto",menu,800,1200);
        android.widget.EditText filter=(android.widget.EditText)locate(menu,android.widget.EditText.class);
        filter.setText("ГОРОД");Assert.assertNotNull(labeled(menu,"Серверов для проверки · 8"));
        filter.setText("нет");Assert.assertNotNull(labeled(menu,"Совпадений нет"));
        latest().dismiss();idleHome();
        ui.feedMenu(app.data.groups().get(0));tap(dialogBody(),"Подобрать режимы");
        view("trial-modes",dialogBody(),800,1080);latest().dismiss();idleHome();
        app.state=App.ON;ui.autoSelect(app.data.groups().get(0));Assert.assertNull(app.trial);app.state=App.OFF;
        app.data.reports.put(b.source,Profile.Report.restore(r.json()));
        ui.report(app.data.reports.get(b.source));
        Assert.assertNotNull(labeled(dialogBody(),"Обновить список"));latest().dismiss();
    }
    @Test public void diagnosticReport()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        String key="vless://secret@demo.example.org:443?";
        Profile.Batch b=Profile.batch(key+"type=xhttp&security=tls#Sensitive"+("\n"+key+"security=none").repeat(4)+"\n"+key+"type=unknown&security=tls"+"\n"+key+"security=tls&type=xhttp&extra=%7B%22notSupported%22%3A1%7D");
        b.source="https://feed.example.org/private";app.data.merge(b);
        Profile.Report report=app.data.reports.get(b.source);
        Assert.assertEquals(6,report.skipped());Assert.assertEquals(1,report.saved);
        Assert.assertEquals(4,b.blocked);
        String safe=report.json().toString();
        for(String word:new String[]{"secret","demo.example","Sensitive","private"})Assert.assertFalse(safe.contains(word));
        ui.report(report);Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View body=dialog.findViewById(android.R.id.content);
        view("report",body,800,1300);
        Assert.assertNotNull(labeled(body,"VLESS с отключённой защитой канала"));
        Assert.assertNotNull(labeled(body,"Транспорт не поддерживается"));
        dialog.dismiss();
        String reason=App.probeHint(new IOException("x509: bad certificate secret"));
        Assert.assertFalse(reason.contains("secret"));Assert.assertTrue(reason.contains("сертификат"));
        app.message("Подписка обновлена");view("banner",ui.findViewById(android.R.id.content),800,1640);
        Assert.assertTrue(((android.widget.TextView)field(ui,"banner")).isShown());
        Assert.assertTrue(Design.readable(new int[]{Color.BLACK,Color.BLACK,Color.WHITE,Color.WHITE}));
        Assert.assertFalse(Design.readable(new int[]{Color.BLACK,Color.BLACK,Color.BLACK,Color.WHITE}));
    }
    @Test public void routesEditor()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.data=new Vault.Data();
        Main ui=Robolectric.buildActivity(Main.class).setup().get();idleHome();
        ui.settings();idleHome();tap(ui.findViewById(android.R.id.content),"Правила маршрутов");
        view("routes-simple",dialogBody(),800,1320);
        tap(dialogBody(),"Текстовый редактор");
        View body=dialogBody();
        android.widget.EditText edit=(android.widget.EditText)locate((ViewGroup)body,android.widget.EditText.class);
        edit.setText("block udp:443\ndirect example.org");
        view("routes",body,800,1540);
        edit.setText("direct *");
        tap(body,"Сохранить");idleHome();
        Assert.assertTrue(latest().isShowing());Assert.assertTrue(app.data.routes.isEmpty());
        latest().dismiss();
    }
    private void testingKeys()throws Exception{
        javax.crypto.KeyGenerator gen=javax.crypto.KeyGenerator.getInstance("AES");gen.init(256);
        VaultAuditTest.TestKeys.temporary=gen.generateKey();
        java.security.Provider provider=new java.security.Provider("RouteKeys","1.0","local tests"){};
        provider.put("KeyStore.AndroidKeyStore",VaultAuditTest.TestKeys.class.getName());
        java.security.Security.insertProviderAt(provider,1);
    }
    @After public void cleanupKeys(){
        java.security.Security.removeProvider("RouteKeys");VaultAuditTest.TestKeys.temporary=null;
    }
    @Test public void ruleButtonsAndAccess()throws Exception{
        testingKeys();
        App app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.data=new Vault.Data();
        Main ui=Robolectric.buildActivity(Main.class).setup().get();idleHome();
        ui.routePanel();idleHome();tap(dialogBody(),"Добавить правило");
        View body=dialogBody();
        android.widget.EditText edit=(android.widget.EditText)locate((ViewGroup)body,android.widget.EditText.class);
        edit.setText("example.org");view("route-add",body,800,1540);
        tap(body,"Напрямую");VaultAuditTest.settle(app);idleHome();
        Assert.assertEquals("direct example.org",app.data.routes);
        tap(dialogBody(),"example.org");tap(dialogBody(),"Удалить правило");VaultAuditTest.settle(app);
        Assert.assertEquals("",app.data.routes);
        latest().dismiss();ui.accessPanel();idleHome();view("access",dialogBody(),800,1500);
        tap(dialogBody(),"Включить режим");VaultAuditTest.settle(app);
        Assert.assertTrue(app.data.access);latest().dismiss();
    }
    @Test public void plainConsent()throws Exception{
        testingKeys();
        App app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.data=new Vault.Data();
        Main ui=Robolectric.buildActivity(Main.class).setup().get();idleHome();
        String clear="vless://ecabc912-0d1d-457e-b15f-6cec016a6944@example.org:443?security=none&encryption=none#A";
        String mixed=clear+"\n"+clear.replace("security=none","security=tls");
        ui.accept(mixed);VaultAuditTest.settle(app);idleHome();
        Assert.assertTrue(app.data.entries.isEmpty());
        view("warning",dialogBody(),800,1510);
        tap(dialogBody(),"Отмена");Assert.assertTrue(app.data.entries.isEmpty());
        ui.accept(mixed);VaultAuditTest.settle(app);tap(dialogBody(),"Только защищённые");
        VaultAuditTest.settle(app);Assert.assertEquals(1,app.data.entries.size());
        Assert.assertFalse(app.data.current().p.plain);
        ui.accept(clear);VaultAuditTest.settle(app);tap(dialogBody(),"Добавить без защиты");
        VaultAuditTest.settle(app);Assert.assertEquals(2,app.data.entries.size());
        Assert.assertFalse(app.data.current().p.plain);
        Assert.assertEquals(1,new Trial(app,"",Trial.Goal.FASTEST,"").targets.size());
        Assert.assertEquals(1,new Trial(app,"",Trial.Goal.ACCESS,"").targets.size());
    }
    @Test public void shows()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();
        app.busy=false;
        app.prefs.edit().putString("nickname","Demo").apply();
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(780));
        View main=ui.findViewById(android.R.id.content);
        view("empty",main,800,1760);
        String id="ecabc912-0d1d-457e-b15f-6cec016a6944";
        String demo="vless://"+id+"@example.org:443?security=reality&flow=xtls-rprx-vision&sni=example.com&pbk=F4imZOXKYrJNhZX0ifNCV0iVQLD_TFjsdYY4n3T6dy0&sid=12345678&fp=chrome#🇫🇮 Хельсинки\n"+"trojan://demo@example.org:443?security=tls#🇳🇱 Амстердам\n"+"hy2://demo@example.org:443#🇩🇪 Франкфурт";
        app.data=new Vault.Data();
        app.data.merge(Profile.batch(demo));
        int latency=34;
        for(Vault.Entry e:app.data.entries.values()){app.ping.put(e.p.id,(long)latency);latency+=13;}
        app.changed();
        view("servers",main,800,1680);
        demoMotion(ui,app,main);
        view("narrow",main,640,1230);
        ui.addPanel();
        Dialog add=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        view("import",add.findViewById(android.R.id.content),800,1510);
        add.dismiss();
        ui.settings();
        view("settings",main,800,1870);
        tap(main,"Работа в фоне");
        Dialog background=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View backgroundBody=background.findViewById(android.R.id.content);
        view("background",backgroundBody,800,1510);
        Assert.assertNotNull(labeled(backgroundBody,"Сведения о Vela"));
        background.dismiss();
        tap(main,"Интерфейс");
        Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        view("style",dialog.findViewById(android.R.id.content),800,1660);
        tap(dialog.findViewById(android.R.id.content),"Свои цвета");
        Dialog own=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        view("own-colors",own.findViewById(android.R.id.content),800,1700);
        tap(own.findViewById(android.R.id.content),"Редактор темы");
        Dialog colors=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        view("colors",colors.findViewById(android.R.id.content),800,1440);
        colors.dismiss();ui.page(0);
        ui.guardPanel();
        Dialog guard=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View body=guard.findViewById(android.R.id.content);
        view("guard",body,800,1510);
        View link=labeled(body,"Открыть настройки VPN");
        Assert.assertNotNull(link);
        while(!link.isClickable()&&link.getParent() instanceof View)link=(View)link.getParent();
        Assert.assertTrue(link.performClick());
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(420));
        Assert.assertEquals(android.provider.Settings.ACTION_VPN_SETTINGS,Shadows.shadowOf(ui).getNextStartedActivity().getAction());
        guard.dismiss();
        ui.editNick();
        Dialog nn=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        view("nick",nn.findViewById(android.R.id.content),800,1510);
        ViewGroup nickBody=(ViewGroup)nn.findViewById(android.R.id.content);
        android.widget.EditText edit=(android.widget.EditText)locate(nickBody,android.widget.EditText.class);
        edit.setText("Иван");
        edit.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        Assert.assertEquals("Иван",ui.nick());
        nn.dismiss();
        app.prefs.edit().putString("nickname","Demo").apply();
        app.prefs.edit().putInt("mode",2).commit();
        ui=Robolectric.buildActivity(Main.class).setup().get();
        view("night",ui.findViewById(android.R.id.content),800,1680);
    }
    @Test public void speedGraphSpacingAndAlpha()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();
        VaultAuditTest.settle(app);app.locked=false;app.busy=false;
        app.data=new Vault.Data();
        app.data.merge(Profile.batch("vless://demo@east.example.org:443?security=tls#Стокгольм"));
        app.data.selected=app.data.entries.keySet().iterator().next();
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        View main=ui.findViewById(android.R.id.content);
        app.state=App.ON;app.started=SystemClock.elapsedRealtime();app.checkedAt=app.started;
        app.rx=32187012;app.tx=2205312;app.ping.put(app.data.selected,37L);app.changed();
        idleHome();ui.page(0);
        Charts.Speed graph=ui.graph;Assert.assertNotNull(graph);
        Rate.example(graph.series);
        view("Speed",main,800,1780);
        Assert.assertEquals(View.VISIBLE,graph.getVisibility());
        Assert.assertNull(graph.getBackground());
        ViewGroup parent=(ViewGroup)graph.getParent();int i=parent.indexOfChild(graph);
        Assert.assertEquals(ui.d(12),graph.getTop()-parent.getChildAt(i-1).getBottom());
        Assert.assertEquals("The speed graph is the last block",parent.getChildCount()-1,i);
        ui.stylePanel();idleHome();tap(dialogBody(),"График скорости");
        View panel=dialogBody();view("Transparency",panel,800,1240);
        ArrayList<View> controls=new ArrayList<>();panel.findViewsWithText(controls,"Прозрачность",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        Assert.assertEquals(2,controls.size());
        android.widget.SeekBar bg=(android.widget.SeekBar)controls.get(0),text=(android.widget.SeekBar)controls.get(1);
        Assert.assertEquals(100,bg.getProgress());Assert.assertEquals(0,text.getProgress());
        bg.setProgress(50);text.setProgress(25);tap(panel,"Б/с");tap(panel,"Сохранить");
        Assert.assertEquals(50,app.prefs.getInt(Rate.BACKGROUND,-1));
        Assert.assertEquals(191,graph.contentAlpha);Assert.assertFalse(graph.bits);
        Bitmap bmp=Bitmap.createBitmap(graph.getWidth(),graph.getHeight(),Bitmap.Config.ARGB_8888);
        graph.draw(new Canvas(bmp));
        Assert.assertEquals(128,Color.alpha(bmp.getPixel(bmp.getWidth()/2,4)),1);
        Charts.Speed restored=new Charts.Speed(ui);Assert.assertEquals(191,restored.contentAlpha);
        app.prefs.edit().putInt(Rate.CONTENT,100).apply();ui.changedStyle();
        Assert.assertEquals(View.GONE,graph.getVisibility());
        app.prefs.edit().putInt(Rate.BACKGROUND,100).putInt(Rate.CONTENT,0).putBoolean(Rate.BITS,true).apply();
        ui.changedStyle();Assert.assertNull(graph.getBackground());Assert.assertEquals(View.VISIBLE,graph.getVisibility());
        app.started=0;graph.sample();Assert.assertEquals(View.GONE,graph.getVisibility());
    }
    @Test public void smartModesAndRoutes()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.busy=false;app.data=new Vault.Data();
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        ui.preferences();idleHome();tap(dialogBody(),"Запасной сайт проверки");
        Assert.assertTrue(app.prefs.getBoolean("secondSite",false));
        tap(dialogBody(),"Режим проверок");tap(dialogBody(),"Игры · 30 с, 2 ошибки");
        Assert.assertEquals(2,app.prefs.getInt("missLimit",0));Assert.assertEquals(30000,app.interval());
        latest().dismiss();idleHome();ui.routePanel();idleHome();
        tap(dialogBody(),"Проверить маршрут");Assert.assertNotNull(labeled(dialogBody(),"Проверить"));
    }
    @Test public void simpleHomeAndLaunchGate()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.busy=false;app.data=new Vault.Data();
        app.data.merge(Profile.batch("vless://demo@east.example.org:443?security=tls#Стокгольм"));
        app.data.selected=app.data.entries.keySet().iterator().next();
        app.data.routes="block example.org";String selected=app.data.selected;
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        View main=ui.findViewById(android.R.id.content);
        ui.modePanel();idleHome();tap(dialogBody(),"Простой");
        Assert.assertTrue(ui.simple());Assert.assertFalse(ui.canLaunch());
        Assert.assertNull(ui.graph);Assert.assertNull(labeled(main,"Пинг"));
        view("Simple",main,800,1680);
        ui.modePanel();idleHome();view("Modes",dialogBody(),800,1370);
        tap(dialogBody(),"Включить автоподключение");tap(dialogBody(),"Включить");
        Assert.assertTrue(ui.canLaunch());ui.sealed=true;Assert.assertFalse(ui.canLaunch());ui.sealed=false;
        app.data.selected="";Assert.assertFalse(ui.canLaunch());app.data.selected=selected;
        tap(dialogBody(),"Настроить экран");tap(dialogBody(),"Квадрат");view("Customize",dialogBody(),800,1250);
        tap(dialogBody(),"Сохранить");Assert.assertEquals(2,app.prefs.getInt("easy.shape",0));
        app.state=App.ON;app.started=SystemClock.elapsedRealtime();app.changed();idleHome();
        Assert.assertFalse(ui.canLaunch());view("SimpleActive",main,800,1600);
        ui.modePanel();idleHome();tap(dialogBody(),"Полный");
        Assert.assertFalse(ui.simple());Assert.assertNotNull(ui.graph);
        Assert.assertEquals(selected,app.data.selected);Assert.assertEquals("block example.org",app.data.routes);
        Assert.assertEquals(App.ON,app.state);app.state=App.OFF;app.started=0;Assert.assertTrue(ui.canLaunch());
        app.prefs.edit().remove("launchBoth").apply();Assert.assertFalse(ui.canLaunch());
        app.prefs.edit().putBoolean("simple",true).apply();Assert.assertTrue(ui.canLaunch());
    }
    @Test public void localSunAndStaticReset()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        ui.modePanel();idleHome();tap(dialogBody(),"Живой фон");tap(dialogBody(),"Горы по времени");
        tap(dialogBody(),"Включить");Assert.assertEquals(1,app.prefs.getInt("scene",-1));
        Welcome w=new Welcome(ui.a);
        java.util.Calendar local=java.util.Calendar.getInstance();
        for(int hour:new int[]{6,12,19,23}){
            local.set(11,hour);local.set(12,0);w.update(local,"Demo");idleHome();view("Day"+hour,w,960,384);
        }
        Assert.assertTrue(new Daylight(0,6,19).moon);
        Assert.assertFalse(new Daylight(720,6,19).moon);
        Assert.assertEquals(1f,new Daylight(0,6,19).stars,0);
        Assert.assertArrayEquals(Daylight.DUSK,new Daylight(17*60,7,17).color);
        Assert.assertArrayEquals(Daylight.DAWN,new Daylight(7*60,7,17).color);
        ui.scenePanel();idleHome();tap(dialogBody(),"Статичный фон");
        Assert.assertEquals(0,app.prefs.getInt("scene",-1));Assert.assertNull(w.movie);
    }
    @Test public void automaticAndManualTuning()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        app.prefs.edit().putInt("dns",1).putInt("ipChoice",2).putInt("mtuChoice",3).apply();
        Tuning t=new Tuning(app.prefs,1450,true);
        Assert.assertEquals(1370,t.mtu);Assert.assertEquals(16,t.buffer);Assert.assertEquals("9.9.9.9",t.dns);
        Assert.assertEquals(1280,Tuning.choose(1200));Assert.assertEquals(1400,Tuning.choose(0));
        Assert.assertEquals(1400,Tuning.choose(9000));
        ui.tunnelPanel();idleHome();view("Tuning",dialogBody(),800,1500);
        tap(dialogBody(),"Автонастройка");idleHome();view("Manual",dialogBody(),800,1650);
        t=new Tuning(app.prefs,1450,false);
        Assert.assertEquals(1360,t.mtu);Assert.assertEquals(2,t.ip);
        Assert.assertEquals("2620:fe::fe",t.dns);
        tap(dialogBody(),"Автонастройка");Assert.assertTrue(app.prefs.getBoolean("tuneAuto",false));
        Assert.assertEquals(3,app.prefs.getInt("mtuChoice",0));Assert.assertEquals(1,app.prefs.getInt("dns",0));
        latest().dismiss();idleHome();ui.connection();idleHome();view("Connection",dialogBody(),800,1650);
        tap(dialogBody(),"Скорость в уведомлении");Assert.assertFalse(app.prefs.getBoolean("noticeSpeed",true));
    }
    @Test public void proxyAndRuleSnapshots()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        Vault.Data data=new Vault.Data();
        data.merge(Profile.batch("vless://ecabc912-0d1d-457e-b15f-6cec016a6944@example.org:443?security=tls#Demo"));
        data.routes="block example.org";data.ruleSets.put("Home","direct 192.168.0.0/16");
        Vault.Data copy=Vault.decode(Vault.encode(data));Assert.assertEquals(data.ruleSets,copy.ruleSets);
        Assert.assertEquals(data.routes,copy.routes);
        Share.Session s=new Share.Session("127.0.0.1",data.current(),false);
        String cfg=s.config(data.current().p.config);
        org.json.JSONArray ins=new org.json.JSONObject(cfg).getJSONArray("inbounds");
        Assert.assertEquals(2,ins.length());
        for(int i=0;i<2;i++){
            org.json.JSONObject item=ins.getJSONObject(i);
            Assert.assertEquals(Bridge.HOST,item.getString("listen"));
            Assert.assertEquals(s.password,item.getJSONObject("settings").getJSONArray("accounts").getJSONObject(0).getString("pass"));
        }
        Assert.assertNotEquals(s.password,new Share.Session(Bridge.HOST,data.current(),false).password);
        Assert.assertFalse(cfg.contains("freedom"));
        String tuned=new Tuning(app.prefs,1430,false).apply(data.current().p.config);
        Assert.assertEquals(1350,new org.json.JSONObject(tuned).getJSONArray("inbounds").getJSONObject(0).getJSONObject("settings").getInt("mtu"));
        if(Boolean.getBoolean("vela.exportTestConfig")){
            java.nio.file.Files.writeString(java.nio.file.Path.of("share-test.json"),cfg);
            java.nio.file.Files.writeString(java.nio.file.Path.of("tuned-test.json"),tuned);
        }
    }
}
