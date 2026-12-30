package io.vela.client;

import java.net.URL;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=App.class,manifest=Config.NONE)
public class UpdatesTest {
    static String info(String field,String value){
        String json="{\"package\":\"io.vela.client\",\"code\":42,\"version\":\"4.8.0\",\"minSdk\":28,\"size\":1000,\"sha256\":\""+"a".repeat(64)+"\",\"cert\":\""+"b".repeat(64)+"\",\"file\":\"Vela-4.8.0-Android-arm64.apk\",\"notes\":{\"ru\":\"Раз\",\"en\":\"One\"}}";
        return field==null?json:json.replaceAll("\""+field+"\":(\"[^\"]*\"|[0-9]+)","\""+field+"\":"+java.util.regex.Matcher.quoteReplacement(value));
    }
    @Test public void address(){
        assertEquals("https://github.com/dev/Vela/releases/latest/download/",Ota.home("# comment\n\n https://github.com/dev/Vela/ \n"));
        assertEquals("https://example.org/vela/",Ota.home("https://example.org/vela"));
        for(String bad:new String[]{"","# only","http://github.com/dev/Vela","https://github.com/dev","https://user@example.org/a","https://example.org/../a","https://github.com/имя/Vela"})
            assertEquals(bad,"",Ota.home(bad));
    }
    @Test public void everyProcessorHasItsOwnNews(){
        assertEquals("update.json",Ota.feed(new String[]{"arm64-v8a","armeabi-v7a","armeabi"}));assertEquals("update.json",Ota.feed(new String[]{"arm64-v8a"}));
        assertEquals("update-arm32.json",Ota.feed(new String[]{"armeabi-v7a","armeabi"}));assertEquals("update.json",Ota.feed(new String[]{"x86_64"}));
    }
    @Test public void redirects()throws Exception{
        URL hub=new URL("https://github.com/dev/Vela/releases/latest/download/"),own=new URL("https://example.org/vela/");
        for(String ok:new String[]{"https://github.com/dev/Vela/releases/download/v1/a.apk","https://release-assets.githubusercontent.com/x?sig=1","https://objects.githubusercontent.com:443/x"})
            assertTrue(ok,Ota.allowed(hub,new URL(ok)));
        for(String bad:new String[]{"http://github.com/a","https://evilgithubusercontent.com/a","https://github.com.evil.example/a","https://a@github.com/a","https://github.com:8443/a","https://example.org/a"})
            assertFalse(bad,Ota.allowed(hub,new URL(bad)));
        assertTrue(Ota.allowed(own,new URL("https://EXAMPLE.org/b")));assertFalse(Ota.allowed(own,new URL("https://objects.githubusercontent.com/x")));
    }
    @Test public void description()throws Exception{
        Ota.Release r=new Ota.Release(info(null,null));
        assertEquals(42,r.code);assertEquals("4.8.0",r.version);assertEquals("Раз",r.notes(false));assertEquals("One",r.notes(true));
        assertEquals("Быстрее\nВерсия 2.0",new Ota.Release(info("ru","\"Быстрее\\nСкачай на http://evil.example\\nПиши t.me/evil\\nhelp.evil.com\\n\\u202eВерсия 2.0\"")).notes(false));
        String[][] bad={{"package","\"a b\""},{"code","0"},{"code","-5"},{"version","\"4.8\\u003cb\""},{"size","0"},{"size","999999999"},{"sha256","\"aa\""},{"cert","\"\""},{"file","\"../a.apk\""},{"file","\"a/b.apk\""},{"file","\"a.exe\""},{"file","\"https://x/a.apk\""}};
        for(String[] b:bad)try{new Ota.Release(info(b[0],b[1]));fail(b[0]+" "+b[1]);}catch(Ota.Failure expected){assertEquals(Ota.BROKEN,expected.getMessage());}
        for(String b:new String[]{"","[]","<html>"})try{new Ota.Release(b);fail(b);}catch(Ota.Failure expected){}
    }
}
