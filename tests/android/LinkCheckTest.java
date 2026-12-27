package io.vela.client;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.json.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,manifest=Config.NONE)
public class LinkCheckTest {
    private App app;
    private Profile profile;
    @Before public void setup()throws Exception{
        app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        profile=Profile.parse("vless://ecabc912-0d1d-457e-b15f-6cec016a6944@example.org:443?type=tcp&security=reality&sni=demo.example.org&pbk=F4imZOXKYrJNhZX0ifNCV0iVQLD_TFjsdYY4n3T6dy0&sid=12345678&fp=chrome");
    }
    @Test public void strictDnsAndLowLatency()throws Exception{
        Tuning t=new Tuning(app.prefs,1500,false,profile,"",false,null,1360);
        assertTrue(t.fast&&t.strict);assertEquals(16,t.buffer);assertEquals(1360,t.mtu);
        JSONObject config=new JSONObject(t.apply(new Routes("direct tcp:853\ndirect udp:53").apply(profile.config,false,t.resolver,t.strict)));
        assertTrue(config.getJSONObject("dns").getBoolean("disableFallback"));
        assertEquals(Options.DOH,config.getJSONObject("dns").getJSONArray("servers").getString(0));
        JSONArray rules=config.getJSONObject("routing").getJSONArray("rules");
        assertEquals("dns-out",rules.getJSONObject(1).getString("outboundTag"));
        assertEquals(853,rules.getJSONObject(2).getInt("port"));
        assertEquals("proxy",rules.getJSONObject(2).getString("outboundTag"));
    }
    @Test public void manualOverridesAndSafeErrors(){
        app.prefs.edit().putBoolean("tuneAuto",false).putInt("mtuChoice",5).putInt("delayMode",2).apply();
        Tuning t=new Tuning(app.prefs,1400,false,profile,Options.ADS,false,null,1280);
        assertFalse(t.fast);assertEquals(1420,t.mtu);assertEquals(Options.ADS,t.resolver);
        String description=Diagnostics.describe(profile);
        assertTrue(description.contains("REALITY"));assertFalse(description.contains("example.org"));assertFalse(description.contains("12345678"));
        String hint=App.probeHint(new Exception("REALITY: failed example.org"));
        assertFalse(hint.contains("example.org"));assertTrue(hint.contains("REALITY"));
        assertEquals(hint,App.probeHint(new IllegalStateException(hint)));
    }
    @Test public void jitterAndMissingReplies(){
        LinkCheck.Sample s=new LinkCheck.Sample(new long[]{10000,30000,-1,20000},0);
        assertEquals(15,s.jitter,0.01);assertEquals(25,s.loss,0.01);
        s=new LinkCheck.Sample(new long[]{-1,-1},0);
        assertTrue(s.jitter<0&&s.loss<0);
    }
}
