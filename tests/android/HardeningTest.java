package io.vela.client;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.content.pm.*;
import android.graphics.Bitmap;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.time.LocalDate;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class HardeningTest {
    App app;
    @Before public void init()throws Exception{
        app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.busy=false;app.state=App.OFF;app.data=new Vault.Data();
    }
    static class FakeConnection extends HttpURLConnection {
        final CountDownLatch disconnected=new CountDownLatch(1);
        volatile boolean connectedOnce;
        FakeConnection()throws Exception{super(new URL("https://example.invalid/feed"));}
        public void disconnect(){disconnected.countDown();}
        public void connect(){connectedOnce=true;}
        public boolean usingProxy(){return false;}
    }
    @Test public void stopRefreshAndRejectFurtherSources()throws Exception{
        for(boolean privacy:new boolean[]{true,false}){
            app.prefs.edit().putInt("autoHours",6).commit();
            assertTrue(app.setPrivateMode(false));
            assertEquals(6,app.refreshHours());
            Refresh.Run run=app.refreshRun=new Refresh.Run();
            FakeConnection one=new FakeConnection(),two=new FakeConnection();
            assertTrue(run.start(one));assertFalse(run.start(two));
            if(privacy)assertTrue(app.setPrivateMode(true));
            else{app.prefs.edit().putInt("autoHours",0).commit();Refresh.schedule(app);}
            assertTrue(run.cancelled());assertEquals(0,app.refreshHours());
            assertTrue(one.disconnected.await(3,TimeUnit.SECONDS));
            run.end();run.cancel();
            assertFalse(run.start(two));assertFalse(two.connectedOnce);
            assertThrows(CancellationException.class,()->run.fetch("no network"));
        }
    }
    @Test public void cancellationStopsReadingEvenIfDisconnectIsIgnored()throws Exception{
        Refresh.Run run=new Refresh.Run();
        class Slow extends FakeConnection {
            Slow()throws Exception{super();}
            int reads;byte[] first;boolean closed;
            @Override public int getResponseCode(){connect();return 200;}
            @Override public String getHeaderField(String key){return null;}
            @Override public InputStream getInputStream(){
                return new InputStream(){
                    @Override public int read(){throw new AssertionError();}
                    @Override public int read(byte[] out,int pos,int size){
                        assertEquals(1,++reads);
                        Arrays.fill(out,pos,pos+size,(byte)88);first=out;
                        run.cancel(); // fake connection keeps delivering data
                        return size;
                    }
                    @Override public void close(){closed=true;}
                };
            }
        }
        Slow s=new Slow();
        assertTrue(run.start(s));
        assertThrows(InterruptedIOException.class,
            ()->Profile.download(s.getURL().toString(),s,null,true,run::cancelled));
        assertTrue(s.connectedOnce);assertTrue(s.closed);assertEquals(1,s.reads);
        assertArrayEquals(new byte[8192],s.first);
        Slow next=new Slow();
        assertThrows(InterruptedIOException.class,
            ()->Profile.download(next.getURL().toString(),next,null,true,run::cancelled));
        assertFalse(next.connectedOnce);assertEquals(0,next.reads);
    }
    @Test public void cancellationDuringHeadersSkipsBody()throws Exception{
        Refresh.Run run=new Refresh.Run();
        FakeConnection conn=new FakeConnection(){
            @Override public int getResponseCode(){run.cancel();return 200;}
            @Override public InputStream getInputStream(){throw new AssertionError();}
        };
        assertTrue(run.start(conn));
        assertThrows(InterruptedIOException.class,
            ()->Profile.download(conn.getURL().toString(),conn,null,true,run::cancelled));
        assertTrue(conn.disconnected.await(3,TimeUnit.SECONDS));
    }
    @Test public void boundedReadWipesDiscardedCopies()throws Exception{
        class RecordingStream extends ByteArrayInputStream {
            final Set<byte[]> buffers=Collections.newSetFromMap(new IdentityHashMap<>());
            boolean failClose;
            RecordingStream(int n){super(new byte[n]);Arrays.fill(buf,(byte)31);}
            @Override public int read(byte[] out,int pos,int n){buffers.add(out);return super.read(out,pos,n);}
            @Override public void close()throws IOException{if(failClose)throw new IOException();}
            void assertCleared(){for(byte[] old:buffers)assertArrayEquals(new byte[old.length],old);}
        }
        for(int size:new int[]{0,1,8191,8192,8193,32769}){
            RecordingStream src=new RecordingStream(size);
            byte[] expected=new byte[size];Arrays.fill(expected,(byte)31);
            byte[] result=Profile.read(src,size);
            assertArrayEquals(expected,result);
            src.buffers.remove(result);src.assertCleared();
            RecordingStream over=new RecordingStream(size+1);
            assertThrows(IOException.class,()->Profile.read(over,size));over.assertCleared();
        }
        RecordingStream bad=new RecordingStream(9800);bad.failClose=true;
        assertThrows(IOException.class,()->Profile.read(bad,12000));bad.assertCleared();
    }
    @Test public void galleryHandlesPartialRowsInversionAndAlpha()throws Exception{
        String raw="https://feed.example.org/demo-token";
        int w=277,h=293;
        var bits=new com.google.zxing.qrcode.QRCodeWriter().encode(raw,com.google.zxing.BarcodeFormat.QR_CODE,w,h);
        for(int mode=0;mode<3;mode++){
            int[] pixels=new int[w*h];
            for(int i=0;i<pixels.length;i++)pixels[i]=bits.get(i%w,i/w)^(mode==1)?0xff000000:mode==2?0:0xffffffff;
            Bitmap bmp=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,data));
            assertEquals(raw,Panels.scanBitmap(bmp));assertTrue(bmp.isRecycled());
            assertEquals(raw,Panels.scan(data.toByteArray()));
        }
    }
    @Test public void galleryRejectsInvalidImagesAndBounds()throws Exception{
        assertEquals(1,Panels.qrSample(2200,2200));
        assertEquals(2,Panels.qrSample(2201,1000));
        assertEquals(4,Panels.qrSample(50,4401));
        assertTrue((long)Panels.qrSample(Integer.MAX_VALUE,100)*Panels.QR_SIDE>=Integer.MAX_VALUE);
        assertThrows(Profile.Problem.class,()->Panels.scan(new byte[8]));
        Bitmap bad=Bitmap.createBitmap(2201,2,Bitmap.Config.ARGB_8888);
        assertThrows(Profile.Problem.class,()->Panels.scanBitmap(bad));assertTrue(bad.isRecycled());
    }
    @Test public void coreRefusesCommandsFromOtherUidsEvenWithCorrectToken(){
        android.os.IBinder binder=new CoreService().onBind(null);
        int uid=android.os.Binder.getCallingUid();
        android.os.Parcel in=android.os.Parcel.obtain(),out=android.os.Parcel.obtain();
        try{
            in.writeInterfaceToken(CoreService.TOKEN);in.writeString("");in.writeString("");
            org.robolectric.shadows.ShadowBinder.setCallingUid(android.os.Process.myUid()+1);
            assertThrows(SecurityException.class,()->{
                binder.transact(CoreService.HEALTH,in,out,0);
                out.readException();
            });
        }finally{
            org.robolectric.shadows.ShadowBinder.setCallingUid(uid);
            in.recycle();out.recycle();
        }
    }
    static PackageInfo pkg(long version){
        PackageInfo p=new PackageInfo();p.packageName="io.vela.client.beta";
        p.setLongVersionCode(version);p.applicationInfo=new ApplicationInfo();
        p.applicationInfo.minSdkVersion=28;p.applicationInfo.targetSdkVersion=35;
        p.signingInfo=new SigningInfo();
        Shadows.shadowOf(p.signingInfo).setSignatures(new Signature[]{new Signature(new byte[]{1,2,3})});
        return p;
    }
    @Test public void releaseMetadataMatchesSignedPackage()throws Exception{
        PackageInfo old=pkg(41),next=pkg(42);
        next.versionName="4.8.0";
        String json=UpdatesTest.info(null,null).replace("io.vela.client",old.packageName)
            .replace("b".repeat(64),Features.signerHash(old));
        Ota.Release r=new Ota.Release(json);
        assertTrue(Updates.matchesRelease(old,next,r));
        assertFalse(Updates.matchesRelease(old,null,r));
        for(String changed:new String[]{json.replace("4.8.0","4.8.1"),json.replace(":28,",":27,"),
                json.replace(":42,",":43,"),json.replace(Features.signerHash(old),"c".repeat(64)),
                json.replace(old.packageName,"io.vela.client")})
            assertFalse(Updates.matchesRelease(old,next,new Ota.Release(changed)));
    }
    @Test public void routeStatusMatchesSessionAndResolver()throws Exception{
        for(int ip=0;ip<3;ip++){
            app.prefs.edit().putBoolean("tuneAuto",false).putInt("ipChoice",ip).commit();
            Tuning t=new Tuning(app.prefs,1500,false);
            InetAddress resolver=InetAddress.getByName(t.dns);
            assertTrue(Shield.complete(ip!=2,ip!=1,List.of(resolver),t));
            assertFalse(Shield.complete(ip!=2,ip==1,List.of(resolver),t));
            assertFalse(Shield.complete(ip!=2,ip!=1,List.of(),t));
            assertFalse(Shield.complete(ip!=2,ip!=1,List.of(resolver,InetAddress.getLoopbackAddress()),t));
        }
    }
    @Test public void updateMustPreserveIdentityAndManifestProtections(){
        PackageInfo old=pkg(28),next=pkg(29);
        assertTrue(Features.safeUpdate(old,next));
        assertFalse(Features.safeUpdate(old,pkg(28)));
        assertFalse(Features.safeUpdate(old,pkg(27)));
        for(int flag:new int[]{ApplicationInfo.FLAG_DEBUGGABLE,ApplicationInfo.FLAG_TEST_ONLY,
                ApplicationInfo.FLAG_ALLOW_BACKUP,ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC}){
            next=pkg(29);next.applicationInfo.flags|=flag;assertFalse(Features.safeUpdate(old,next));
        }
        next=pkg(29);next.applicationInfo.targetSdkVersion=34;assertFalse(Features.safeUpdate(old,next));
        next=pkg(29);next.applicationInfo.minSdkVersion=35;assertFalse(Features.safeUpdate(old,next));
        next=pkg(29);next.packageName="other";assertFalse(Features.safeUpdate(old,next));
        next=pkg(29);next.signingInfo=null;assertFalse(Features.safeUpdate(old,next));
        next=pkg(29);Signature a=new Signature(new byte[]{4});
        Shadows.shadowOf(next.signingInfo).setSignatures(new Signature[]{a});assertFalse(Features.safeUpdate(old,next));
        assertFalse(Features.sameSigner(null,null));
        assertFalse(Features.sameSigner(new Signature[]{a},new Signature[]{a,a}));
        assertFalse(Features.sameSigner(new Signature[]{a},new Signature[0]));
    }
    @Test public void trafficHistoryRejectsExpiredRowsAfterClockRollback(){
        TrafficHistory h=app.traffic;
        LocalDate now=LocalDate.now();
        for(int i=0;i<62;i++)h.add(now.minusDays(i).atStartOfDay(),i+1,9);
        h.add(now.minusDays(63).atStartOfDay(),200,300);
        assertEquals(0,h.series(now.minusDays(63),false)[0][0]);
        assertEquals(62,h.series(now.minusDays(61),false)[0][0]);
        h.enable(false);h.sample(100,50);
        assertArrayEquals(new long[24],h.series(now,false)[0]);
    }
    @Test public void repeatedUrlsShareStorageWithinOneVault()throws Exception{
        Profile.Batch b=Profile.batch("trojan://demo@a.example.org:443?security=tls#A\ntrojan://demo@b.example.org:443?security=tls#B");
        b.source="https://feed.example.org/demo-token";app.data.merge(b);
        byte[] raw=Vault.encode(app.data);
        try{
            Vault.Data d=Vault.decode(raw);assertEquals(2,d.entries.size());
            var items=d.entries.values().iterator();
            String source=items.next().source;
            assertEquals(b.source,source);assertSame(source,items.next().source);
            assertArrayEquals(raw,Vault.encode(d));
        }finally{Arrays.fill(raw,(byte)0);}
    }
}
