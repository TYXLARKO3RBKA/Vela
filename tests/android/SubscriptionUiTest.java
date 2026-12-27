package io.vela.client;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.view.*;
import android.app.*;
import android.os.*;
import android.provider.Settings;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.net.*;
import java.io.*;

/** Run in a separate, offline JUnit JVM. No identifier or subscription leaves the fixture. */
@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SubscriptionUiTest {
    static final String LINK="https://feed.example.org/private-path";
    static final List<String> sent=new ArrayList<>();
    static class Fake extends HttpURLConnection {
        String device;
        boolean queried;
        Fake(URL u){super(u);}
        public void connect(){}
        public void disconnect(){}
        public boolean usingProxy(){return false;}
        public int getResponseCode(){
            if(!queried){device=getRequestProperty("X-HWID");sent.add(device);queried=true;}
            return 200;
        }
        public String getHeaderField(String name){
            if(name.equalsIgnoreCase("x-hwid-not-supported"))return device==null?"true":null;
            return name.equalsIgnoreCase("x-hwid-limit")?"true":null;
        }
        public InputStream getInputStream(){throw new AssertionError("Should not read dummy profile");}
    }
    static void settle(App app)throws Exception{
        app.io.submit(()->{}).get(6,TimeUnit.SECONDS);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(610));
        Assert.assertFalse(app.busy);
    }
    static View button(View v,String name){
        if(name.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){View b=button(g.getChildAt(i),name);if(b!=null)return b;}
        }
        return null;
    }
    @Test public void consentForOneRequest() throws Exception {
        App app=(App)RuntimeEnvironment.getApplication();
        settle(app);
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        Settings.Secure.putString(app.getContentResolver(),Settings.Secure.ANDROID_ID,"a1b2c3d4e5f67890");
        URL.setURLStreamHandlerFactory(protocol->!"https".equals(protocol)?null:new URLStreamHandler(){
            protected URLConnection openConnection(URL u)throws IOException{throw new IOException();}
            protected URLConnection openConnection(URL u,Proxy p)throws IOException{
                if(!LINK.equals(u.toExternalForm()))throw new IOException();
                return new Fake(u);
            }
        });
        Assert.assertTrue(app.privateMode());
        ui.accept("v2raytun://import/"+LINK);settle(app);
        Assert.assertTrue(sent.isEmpty());
        Dialog initial=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        button(initial.findViewById(android.R.id.content),"Загрузить").performClick();settle(app);
        Assert.assertEquals(Arrays.asList((String)null),sent);
        initial=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        Assert.assertNull(button(initial.findViewById(android.R.id.content),"Разрешить и загрузить"));
        initial.dismiss();settle(app);
        app.add(LINK,true,null,null,null);settle(app);
        Assert.assertEquals(1,sent.size());sent.clear();
        Assert.assertTrue(app.setPrivateMode(false));
        String code=Profile.deviceCode(new URL(LINK),"a1b2c3d4e5f67890");
        ui.accept(LINK);
        Dialog d=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        Assert.assertTrue(sent.isEmpty());
        button(d.findViewById(android.R.id.content),"Загрузить").performClick();settle(app);
        Assert.assertEquals(Arrays.asList((String)null),sent);
        d=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View body=d.findViewById(android.R.id.content);
        Assert.assertNotNull(button(body,"Разрешить и загрузить"));
        new LayoutTest().view("hwid",body,800,1250);
        button(body,"Отмена").performClick();settle(app);
        Assert.assertFalse(d.isShowing());Assert.assertEquals(1,sent.size());
        ui.loadSubscription(LINK);settle(app);
        d=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        button(d.findViewById(android.R.id.content),"Разрешить и загрузить").performClick();settle(app);
        Assert.assertEquals(Arrays.asList(null,null,code),sent);
        Assert.assertTrue(Shadows.shadowOf((View)ui.findViewById(android.R.id.content)).innerText().contains("лимит устройств"));
        ui.loadSubscription(LINK);settle(app);
        Assert.assertEquals(Arrays.asList(null,null,code,null),sent);
        Assert.assertTrue(app.data.entries.isEmpty());
        org.robolectric.shadows.ShadowDialog.getLatestDialog().dismiss();
    }
}
