package io.vela.client;

import static org.junit.Assert.*;
import android.graphics.drawable.*;
import android.widget.LinearLayout;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.ZipFile;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Release504Test {
    /** The lists as they are inside the built package. */
    private Geo.Source before;
    @Before public void lists(){before=Geo.source;Geo.source=name->{
        try(ZipFile z=new ZipFile(System.getProperty("vela.apk"))){return new ByteArrayInputStream(z.getInputStream(z.getEntry("assets/"+name)).readAllBytes());}
    };}
    @After public void back(){Geo.source=before;}
    private static final String BASE="{\"inbounds\":[{\"tag\":\"tun\"}],\"outbounds\":[{\"tag\":\"proxy\",\"protocol\":\"freedom\"}]}";
    @Test public void listsAreReadFromTheApp()throws Exception{
        assertTrue(Geo.known("geoip","ru"));assertTrue(Geo.known("geoip","private"));assertTrue(Geo.known("geosite","youtube"));assertFalse(Geo.known("geosite","no-such-list"));
        assertTrue(Geo.ranges("ru").size()>5000);assertTrue(Geo.ranges("private").contains("192.168.0.0/16"));
        assertTrue(Geo.match("geoip","ru","77.88.8.8"));assertFalse(Geo.match("geoip","ru","8.8.8.8"));assertTrue(Geo.match("geoip","us","8.8.8.8"));
        assertTrue(Geo.match("geoip","ru","2a02:6b8::1"));
        assertTrue(Geo.match("geosite","youtube","www.youtube.com"));assertFalse(Geo.match("geosite","youtube","notyoutube.org"));
        assertTrue(Geo.match("geosite","category-ru","gosuslugi.ru"));
        for(String[] l:Features.LISTS)Routes.checked(l[1]);Routes.checked(Features.ADS);
    }
    @Test public void unknownListsAreRefusedOnInputAndSkippedLater()throws Exception{
        for(String bad:new String[]{"direct geoip:russia","direct geosite:a/b","direct geoip:","block geosite:../x"})
            try{new Routes(bad);fail(bad);}catch(Profile.Problem expected){}
        String gone="direct geosite:no-such-list";
        try{Routes.checked(gone);fail();}catch(Profile.Problem expected){}
        try{Routes.make(1,"geosite:no-such-list");fail();}catch(Profile.Problem expected){}
        // An older list name in the storage must neither lock the profiles nor stop the core.
        String config=new Routes(gone+"\nblock udp:443").apply(BASE);
        assertFalse(config.contains("no-such-list"));assertTrue(config.contains("443"));
    }
    @Test public void rulesReachTheCoreAndThePreview()throws Exception{
        Routes r=Routes.checked("direct geosite:category-ru\ndirect geoip:ru\nblock geosite:category-ads-all");
        JSONArray rules=new JSONObject(r.apply(BASE)).getJSONObject("routing").getJSONArray("rules");
        assertEquals("geosite:category-ru",rules.getJSONObject(0).getJSONArray("domain").getString(0));
        assertEquals("geoip:ru",rules.getJSONObject(1).getJSONArray("ip").getString(0));
        assertEquals("block",rules.getJSONObject(2).getString("outboundTag"));
        String guarded=r.apply(BASE,false,Options.DOH,true,true);assertFalse(guarded.contains("\"outboundTag\":\"direct\""));
        assertTrue(r.preview("yandex.ru").contains("geosite:category-ru"));assertTrue(r.preview("77.88.8.8").contains("geoip:ru"));
        assertTrue(r.preview("example.com").contains("Нет совпадения"));
        assertEquals("direct geoip:de",Routes.make(1,"GEOIP:DE"));
    }
    @Test public void theCoreGetsWholeFilesOnlyWhenNeeded()throws Exception{
        File dir=Files.createTempDirectory("geo").toFile(),ip=new File(dir,Geo.IP),site=new File(dir,Geo.SITE);
        Geo.unpack(dir,"{\"ip\":[\"10.0.0.0/8\"]}",0);assertEquals(0,dir.list().length);
        Geo.unpack(dir,"{\"ip\":[\"geoip:ru\"]}",0);assertTrue(ip.length()>1000000);assertFalse(site.exists());assertEquals(1,dir.list().length);
        long size=ip.length();Files.write(ip.toPath(),new byte[]{1});
        Geo.unpack(dir,"[\"geoip:ru\"]",0);assertEquals("kept while the app is the same",1,ip.length());
        Geo.unpack(dir,"[\"geoip:ru\"]",System.currentTimeMillis()+60000);assertEquals("renewed after an update",size,ip.length());
    }
    @Test public void theRemoteSeesTheFocus(){
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        LinearLayout b=ui.button("Проверить",null,true,()->{});assertTrue(b.isFocusable());
        Drawable ring=b.getForeground();assertTrue(ring instanceof StateListDrawable);
        ring.setState(new int[]{});assertNull(ring.getCurrent());
        ring.setState(new int[]{android.R.attr.state_focused});assertTrue(ring.getCurrent() instanceof GradientDrawable);
    }
}
