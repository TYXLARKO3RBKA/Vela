package io.vela.client;

import static org.junit.Assert.*;
import android.content.pm.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadow.api.Shadow;

@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,manifest=Config.NONE)
public class Release531Test {
    private final List<String> asked=Collections.synchronizedList(new ArrayList<>());
    private final Map<String,byte[]> site=new HashMap<>();
    private App app(){return (App)RuntimeEnvironment.getApplication();}
    /** Like GitHub: only the files of the newest release are there. */
    private HttpURLConnection open(URL url){
        String name=url.getPath().substring(url.getPath().lastIndexOf('/')+1);asked.add(name);byte[] body=site.get(name);
        return new HttpURLConnection(url){
            @Override public void disconnect(){}@Override public boolean usingProxy(){return false;}@Override public void connect(){}
            @Override public int getResponseCode(){return body==null?404:200;}
            @Override public String getHeaderField(String n){return n.equals("Content-Length")&&body!=null?""+body.length:null;}
            @Override public InputStream getInputStream(){return new ByteArrayInputStream(body);}
        };
    }
    private String about(String version,int code,byte[] file,String cert){
        return "{\"package\":\""+app().getPackageName()+"\",\"code\":"+code+",\"version\":\""+version+"\",\"minSdk\":28,\"size\":"+file.length+",\"sha256\":\""+UpdateCheck.hex(UpdateCheck.sha256().digest(file))+"\",\"cert\":\""+cert+"\",\"file\":\"Vela-"+version+".apk\",\"notes\":{}}";
    }
    private Updates found(String version,byte[] file)throws Exception{
        processor("arm64-v8a","armeabi-v7a");
        PackageInfo me=Shadows.shadowOf(app().getPackageManager()).getInternalMutablePackageInfo(app().getPackageName());me.setLongVersionCode(10);
        SigningInfo signer=Shadow.newInstanceOf(SigningInfo.class);Signature mark=new Signature("aabbcc");Shadows.shadowOf(signer).setSignatures(new Signature[]{mark});me.signingInfo=signer;
        cert=UpdateCheck.hex(UpdateCheck.sha256().digest(mark.toByteArray()));
        app().prefs.edit().putString(Updates.INFO,about(version,11,file,cert)).commit();app().state=App.OFF;
        Updates u=new Updates(app(),"https://github.com/dev/Vela/releases/latest/download/");u.direct=this::open;u.restore();assertEquals(Updates.FOUND,u.phase);return u;
    }
    private String cert;
    private static void processor(String... abis){org.robolectric.shadows.ShadowBuild.setSupportedAbis(abis);}
    private void end(Updates u)throws Exception{for(int i=0;i<400&&u.phase==Updates.LOADING;i++){Thread.sleep(10);Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();}}
    @Test public void aVersionThatIsGoneGivesWayToTheNewest()throws Exception{
        byte[] fresh="the newest file".getBytes(StandardCharsets.US_ASCII);Updates u=found("5.2.0",new byte[]{1,2,3});
        site.put("update.json",about("5.3.0",12,fresh,cert).getBytes(StandardCharsets.UTF_8));site.put("Vela-5.3.0.apk",fresh);
        u.download();end(u);
        assertEquals("5.3.0",u.release.version);assertTrue(asked.toString(),asked.contains("Vela-5.3.0.apk"));assertFalse(asked.toString(),asked.contains("Vela-5.2.0.apk"));
        assertTrue("the new one is remembered",app().prefs.getString(Updates.INFO,"").contains("5.3.0"));
        // The bytes are no real APK, so the signature check must still refuse them.
        assertEquals(Updates.FAILED,u.phase);assertTrue(u.error,u.error.contains("Подпись"));
    }
    @Test public void anotherSignatureIsStillRefusedBeforeTheDownload()throws Exception{
        Updates u=found("5.2.0",new byte[]{1});site.put("update.json",about("5.3.0",12,new byte[]{9},"c".repeat(64)).getBytes(StandardCharsets.UTF_8));site.put("Vela-5.3.0.apk",new byte[]{9});
        u.download();end(u);assertEquals(Updates.FAILED,u.phase);assertEquals(Collections.singletonList("update.json"),asked);
    }
    @Test public void aNewCheckIsPossibleAfterAFailure()throws Exception{
        Updates u=found("5.2.0",new byte[]{1});u.download();end(u);assertEquals(Updates.FAILED,u.phase);
        site.put("update.json",about("5.3.0",12,new byte[]{9},cert).getBytes(StandardCharsets.UTF_8));u.check(false);for(int i=0;i<400&&u.phase==Updates.CHECKING;i++){Thread.sleep(10);Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();}
        assertEquals(Updates.FOUND,u.phase);assertEquals("5.3.0",u.release.version);
    }
    @Test public void a32BitPhoneAsksForItsOwnFile()throws Exception{
        Updates u=found("5.2.0",new byte[]{1});processor("armeabi-v7a","armeabi");byte[] small={3,2};
        site.put("update.json",about("5.3.0",12,new byte[]{6,4},cert).getBytes(StandardCharsets.UTF_8));site.put("update-arm32.json",about("5.3.0",12,small,cert).getBytes(StandardCharsets.UTF_8));site.put("Vela-5.3.0.apk",small);
        u.download();end(u);assertEquals(Arrays.asList("update-arm32.json","Vela-5.3.0.apk"),asked);assertEquals(UpdateCheck.hex(UpdateCheck.sha256().digest(small)),u.release.sha);
    }
}
