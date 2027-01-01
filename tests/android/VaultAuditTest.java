package io.vela.client;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.view.*;
import android.app.*;
import android.os.*;
import java.util.concurrent.TimeUnit;
import java.util.*;
import java.io.*;
import java.security.*;
import java.security.cert.Certificate;
import javax.crypto.*;
import java.nio.charset.StandardCharsets;

@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
public class VaultAuditTest {
    // Provide a pre-created in-memory AES test key. The Android Keystore hardware is NOT under test.
    public static class TestKeys extends KeyStoreSpi {
        static SecretKey temporary;
        public Key engineGetKey(String a,char[] p){return temporary;}
        public boolean engineContainsAlias(String a){return "io.vela.client.profiles.v1".equals(a);}
        public void engineLoad(InputStream in,char[] p){}
        public void engineStore(OutputStream out,char[] p){throw new UnsupportedOperationException();}
        public String engineGetCertificateAlias(Certificate c){return null;}
        public Certificate engineGetCertificate(String a){return null;}
        public Certificate[] engineGetCertificateChain(String a){return null;}
        public Date engineGetCreationDate(String a){return null;}
        public void engineSetKeyEntry(String a,Key k,char[] p,Certificate[] c){throw new UnsupportedOperationException();}
        public void engineSetKeyEntry(String a,byte[] b,Certificate[] c){throw new UnsupportedOperationException();}
        public void engineSetCertificateEntry(String a,Certificate c){throw new UnsupportedOperationException();}
        public void engineDeleteEntry(String a){throw new UnsupportedOperationException();}
        public Enumeration<String> engineAliases(){return Collections.emptyEnumeration();}
        public int engineSize(){return 1;}
        public boolean engineIsKeyEntry(String a){return engineContainsAlias(a);}
        public boolean engineIsCertificateEntry(String a){return false;}
    }
    static void settle(App app)throws Exception{
        app.io.submit(()->{}).get(8,TimeUnit.SECONDS);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(460));
    }
    @Test public void invalidRecordsNeverReplaced() throws Exception {
        App app=(App)RuntimeEnvironment.getApplication();settle(app);
        KeyGenerator kg=KeyGenerator.getInstance("AES");kg.init(256);
        SecretKey key=kg.generateKey();TestKeys.temporary=key;
        Provider test=new Provider("VelaTestOnly","1.0","in-memory key for offline test only"){};
        test.put("KeyStore.AndroidKeyStore",TestKeys.class.getName());Security.insertProviderAt(test,1);
        Vault v=new Vault(app);
        try{
            Vault.Data d=new Vault.Data();
            Profile.Batch b=Profile.batch("trojan://demo-password@demo.example.org:443#Demo");
            b.source="https://feed.example.org/private-token";d.merge(b);
            v.save(d);
            byte[] intact=v.file.readFully();
            String wire=new String(intact,StandardCharsets.ISO_8859_1);
            Assert.assertFalse(wire.contains("private-token")||wire.contains("demo-password"));
            TestKeys.temporary=null;
            try{v.load();Assert.fail();}catch(IOException expected){}
            try{v.save(d);Assert.fail();}catch(IOException expected){}
            Assert.assertArrayEquals(intact,v.file.readFully());
            TestKeys.temporary=kg.generateKey();
            try{v.save(d);Assert.fail();}catch(BadPaddingException expected){}
            Assert.assertArrayEquals(intact,v.file.readFully());
            TestKeys.temporary=key;
            byte[] tampered=intact.clone();tampered[tampered.length-1]^=1;
            for(byte[] bad:new byte[][]{tampered,new byte[9],new byte[0]}){
                try(FileOutputStream out=new FileOutputStream(v.file.getBaseFile())){out.write(bad);}
                try{new Vault(app).load();Assert.fail();}catch(IOException|BadPaddingException expected){}
                try{v.save(d);Assert.fail();}catch(IOException expected){}
                Assert.assertArrayEquals(bad,v.file.readFully());
            }
            v.file.delete();
            try{v.save(d);Assert.fail();}catch(IOException expected){}
            Assert.assertFalse(v.file.getBaseFile().exists());
        }finally{v.file.delete();Security.removeProvider(test.getName());TestKeys.temporary=null;}
    }
    @Test public void probeErrorsAreNotEchoed(){
        String token="https://example.org/private-token.";
        Assert.assertFalse(App.probeHint(new IllegalStateException(token)).contains("private-token"));
    }
    @Test public void refreshKeepsUserSelections()throws Exception{
        Vault.Data d=new Vault.Data();
        String url="https://feed.example.org/private";
        String first="trojan://demo@one.example.org:443#First",second="trojan://demo@two.example.org:443#Second";
        Profile.Batch b=Profile.batch(first+"\n"+second);b.source=url;d.merge(b);
        String chosen=d.selected;
        Profile.Batch single=Profile.batch(second);single.source=url;
        Assert.assertFalse(d.refresh(single));Assert.assertEquals(chosen,d.selected);
        Assert.assertEquals(2,d.entries.size());
        String other=new ArrayList<>(d.entries.keySet()).get(1);
        d.choose(other);d.apps.put("org.example.app",chosen);
        Assert.assertFalse(d.refresh(single));Assert.assertEquals(chosen,d.apps.get("org.example.app"));
        d.apps.clear();d.favorites.add(chosen);
        Assert.assertFalse(d.refresh(single));Assert.assertTrue(d.favorites.contains(chosen));
        d.favorites.clear();Assert.assertTrue(d.refresh(single));
        Assert.assertEquals(other,d.selected);Assert.assertEquals(1,d.entries.size());
    }
    @Test public void proxyCredentialIsHiddenUntilRequested()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();settle(app);
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        Vault.Data d=new Vault.Data();d.merge(Profile.batch("trojan://demo@one.example.org:443#First"));
        app.share=new Share.Session("127.0.0.1",d.current(),false);app.shareReady=true;
        ui.sharePanel();
        Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        Assert.assertFalse(Shadows.shadowOf((View)dialog.findViewById(android.R.id.content)).innerText().contains(app.share.password));
        dialog.dismiss();ui.showSessionPassword(app.share);
        dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        Assert.assertTrue((dialog.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
        View body=dialog.findViewById(android.R.id.content);
        Assert.assertTrue(Shadows.shadowOf(body).innerText().contains(app.share.password));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(21));
        Assert.assertFalse(Shadows.shadowOf(body).innerText().contains(app.share.password));
    }
    @Test public void profileFile() throws Exception {
        App app=(App)RuntimeEnvironment.getApplication(); settle(app);
        KeyGenerator kg=KeyGenerator.getInstance("AES");
        kg.init(256);TestKeys.temporary=kg.generateKey();
        Provider test=new Provider("VelaTestOnly","1.0","in-memory key for offline test only"){};
        test.put("KeyStore.AndroidKeyStore",TestKeys.class.getName());
        Security.insertProviderAt(test,1);
        Vault vault=new Vault(app);
        String feed="https://feed.example.org/a-demo-subscription",client="ecabc912-0d1d-457e-b15f-6cec016a6944";
        try{
            Vault.Data d=new Vault.Data();
            Profile.Batch b=Profile.batch("vless://"+client+"@example.org:443?security=tls#Demo");
            b.source=feed;d.merge(b);d.routes="block demo.example.org";
            vault.save(d);
            byte[] data=vault.file.readFully();
            String asText=new String(data,StandardCharsets.ISO_8859_1);
            Assert.assertEquals(d.routes,vault.load().routes);
            Assert.assertFalse(asText.contains(d.routes)||asText.contains(feed)||asText.contains(client)||asText.contains("vless://"));
            Assert.assertEquals(feed,vault.load().current().source);
            Assert.assertEquals(d.current().p.link,vault.load().current().p.link);
            vault.save(d);
            byte[] updated=vault.file.readFully();
            Assert.assertFalse(Arrays.equals(Arrays.copyOf(data,12),Arrays.copyOf(updated,12)));
            Vault.Data accepted=new Vault.Data();
            String open="vless://"+client+"@example.org:443?security=none&encryption=none";
            accepted.merge(Profile.review(open));accepted.access=true;
            Assert.assertNull(accepted.current());
            accepted.choose(accepted.entries.keySet().iterator().next());
            vault.save(accepted);
            Vault.Data loaded=vault.load();
            Assert.assertTrue(loaded.access&&loaded.current().p.plain&&!loaded.current().p.blocked);
            Assert.assertTrue(Profile.fromVault(open).blocked);
            // Write the exact 1.3 JSON shape using the in-memory key and a new IV.
            Profile original=d.current().p;
            org.json.JSONArray profiles=Profile.arr(Profile.obj("link",original.link,"source",feed,"alias","Мой сервер"));
            byte[] old=Profile.obj("selected",original.id,"profiles",profiles).toString().getBytes(StandardCharsets.UTF_8);
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,TestKeys.temporary);
            FileOutputStream out=vault.file.startWrite();
            out.write(cipher.getIV());out.write(cipher.doFinal(old));vault.file.finishWrite(out);
            d=vault.load();
            Assert.assertEquals("Мой сервер",d.current().name());
            Assert.assertEquals("feed.example.org",d.groups().get(0).title);
            Assert.assertEquals(feed,d.current().source);
            d.renameFeed(feed,"Рабочая");
            Profile.Batch same=Profile.batch(original.link);
            same.source=feed+"-two";d.merge(same);
            d.choose(d.groups().get(1).servers.get(0).id);
            vault.save(d);
            Vault.Data both=vault.load();
            Assert.assertEquals(2,both.entries.size());
            Assert.assertEquals("Рабочая",both.groups().get(0).title);
            Assert.assertEquals("Мой сервер",both.groups().get(0).servers.get(0).name());
            Assert.assertEquals(same.source,both.current().source);
            Assert.assertEquals("Demo",both.current().name());
            both.entries.remove(both.selected);both.settle();
            vault.save(both);d=vault.load();
            Assert.assertEquals(1,d.feedNames.size());Assert.assertNull(d.current());
            // A selected plaintext LAN profile must be kept but deactivated.
            Profile disabled=Profile.fromVault("trojan://demo@192.168.10.5:443?security=none#Old");
            Vault.Entry blocked=new Vault.Entry(disabled,"Legacy","https://old.example.org/demo");
            d.entries.put(blocked.id,blocked);
            d.selected=blocked.id;
            vault.save(d);
            Vault.Data restored=vault.load();
            Assert.assertEquals(2,restored.entries.size());
            Assert.assertTrue(restored.needsChoice());
            Assert.assertEquals("",restored.selected);
            Assert.assertTrue(restored.entries.get(blocked.id).p.blocked);
            Assert.assertEquals("Legacy",restored.entries.get(blocked.id).name());
            vault.save(restored);restored=vault.load();
            Assert.assertNull(restored.current());
            restored.choose(d.entries.keySet().iterator().next());
            vault.save(restored);Assert.assertEquals(feed,vault.load().current().source);
            Vault.Data mix=new Vault.Data();
            String conflict="vless://"+client+"@example.org:443?security=tls&flow=xtls-rprx-vision&headerType=http#Demo";
            Profile.Batch visionFeed=Profile.batch(conflict);visionFeed.source=feed;mix.merge(visionFeed);
            String chosen=mix.selected;
            Profile.Batch other=Profile.batch(conflict);other.source=feed+"/other";mix.merge(other);
            mix.chooseMode(chosen,Profile.Mode.HTTP);
            vault.save(mix);mix=vault.load();mix.merge(visionFeed);
            Assert.assertEquals(chosen,mix.selected);
            Assert.assertEquals(Profile.Mode.HTTP,mix.current().p.mode);
            Assert.assertEquals(conflict,mix.current().p.link);
            Assert.assertEquals(Profile.Mode.VISION,mix.groups().get(1).servers.get(0).p.mode);
            Assert.assertEquals(1,mix.reports.get(feed).compatible);
            app.vault.load(); // the test wrote through another Vault instance
            app.data=mix; app.busy=false; app.locked=false; app.state=App.OFF;
            app.ping.put(chosen,350L); app.tasks.put(chosen,5); app.pingHints.put(chosen,"old");
            app.update(copy->{copy.chooseMode(chosen,Profile.Mode.VISION);return "";});
            settle(app);
            Assert.assertEquals(Profile.Mode.VISION,vault.load().current().p.mode);
            Assert.assertFalse(app.ping.containsKey(chosen)||app.tasks.containsKey(chosen)||app.pingHints.containsKey(chosen));
            TestKeys.temporary=kg.generateKey();
            try{vault.load();Assert.fail("file must be unreadable with another key");}
            catch(BadPaddingException expected){}
        }finally{
            vault.file.delete();Security.removeProvider(test.getName());TestKeys.temporary=null;
        }
    }
    @Test public void secureTrialsAndNames()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();settle(app);
        KeyGenerator kg=KeyGenerator.getInstance("AES");kg.init(256);TestKeys.temporary=kg.generateKey();
        Provider test=new Provider("VelaTestOnly","1.0","in-memory key for offline test only"){};
        test.put("KeyStore.AndroidKeyStore",TestKeys.class.getName());Security.insertProviderAt(test,1);
        try{
            String feed="https://example.org/a",other="https://example.org/b";
            String v="vless://ecabc912-0d1d-457e-b15f-6cec016a6944@";
            String base=v+"a.example.org:443?security=tls&headerType=http&flow=xtls-rprx-vision#";
            String plain=v+"b.example.org:443?security=none#Beta";
            String list=base+"North\n"+base+"South\n"+plain+"\n"+v+"c.example.org:443?security=none#Gamma";
            Vault.Data d=new Vault.Data();
            Profile.Batch b=Profile.batch(list);b.source=feed;d.merge(b);
            Profile.Batch b2=Profile.batch(list);b2.source=other;d.merge(b2);
            Assert.assertEquals(4,d.entries.size());
            Vault.Entry second=d.groups().get(0).servers.get(1);
            String selected=second.id;d.choose(selected);d.entries.put(selected,second.rename("Юг"));
            Profile.Batch reverse=Profile.batch(base+"South\n"+base+"North\n"+plain);reverse.source=feed;d.merge(reverse);
            Assert.assertEquals("Юг",d.current().name());Assert.assertEquals("South",d.current().p.label);
            Assert.assertEquals(1,d.reports.get(feed).shared);
            app.vault.save(d);d=app.vault.load();Assert.assertEquals(selected,d.selected);
            Assert.assertEquals("South",d.current().p.label);Assert.assertEquals("Юг",d.current().name());
            Assert.assertTrue(d.reports.get(feed).missing.isEmpty());
            b=Profile.batch(list);b.source=feed;d.merge(b);
            app.data=d;app.busy=false;app.state=App.OFF;app.locked=false;
            Trial t=new Trial(app,feed,Trial.Goal.PROTECTED,"");
            Assert.assertEquals(2,t.targets.size());
            awaitTrial(app,t,(p,url)->{
                if(!p.transport.contains("TLS")||!url.startsWith("https://"))throw new AssertionError();
                return p.label.equals("Beta")?54:-1;
            });
            Assert.assertEquals(5,app.data.entries.size());
            Assert.assertEquals(1,app.data.reports.get(feed).recovered);
            Assert.assertEquals(1,app.data.reports.get(feed).skipped());
            Assert.assertEquals(2,app.data.reports.get(other).skipped());
            Assert.assertEquals(selected,app.data.selected);
            Vault.Data loaded=app.vault.load();
            Profile.Batch again=Profile.batch(list);again.source=feed;loaded.merge(again);
            Assert.assertEquals(5,loaded.entries.size());Assert.assertEquals(1,loaded.reports.get(feed).recovered);
            Profile.Batch changed=Profile.batch(list.replace("b.example.org","new.example.org"));changed.source=feed;loaded.merge(changed);
            Assert.assertEquals(4,loaded.entries.size());Assert.assertEquals(0,loaded.reports.get(feed).recovered);
            java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();
            Trial modes=new Trial(app,feed,Trial.Goal.MODES,"");
            awaitTrial(app,modes,(p,url)->{calls.incrementAndGet();return p.mode==Profile.Mode.HTTP?82:-1;});
            Assert.assertEquals(2,calls.get());
            Assert.assertEquals(Profile.Mode.HTTP,app.vault.load().current().p.mode);
            Assert.assertEquals(Profile.Mode.VISION,app.data.groups().get(1).servers.get(0).p.mode);
            Assert.assertEquals("Юг",app.data.current().name());
            Trial filter=new Trial(app,feed,Trial.Goal.FASTEST,"юГ");
            Assert.assertEquals(1,filter.targets.size());
            app.ping.put(app.data.groups().get(1).servers.get(0).id,1L);
            awaitTrial(app,new Trial(app,feed,Trial.Goal.FASTEST,""),(p,url)->p.label.equals("Beta")?42:77);
            Assert.assertEquals("Beta",app.data.current().name());
            Assert.assertEquals(feed,app.data.current().source);
            awaitTrial(app,new Trial(app,feed,Trial.Goal.FASTEST,""),(p,url)->-1);
            Assert.assertEquals("Beta",app.data.current().name());
            Assert.assertEquals(Profile.Mode.HTTP,app.data.entries.get(selected).p.mode);
            Trial stale=new Trial(app,feed,Trial.Goal.MODES,"");app.data=new Vault.Data(app.data);
            Assert.assertFalse(stale.start(n->{},(p,url)->10));
        }finally{
            app.vault.file.delete();Security.removeProvider(test.getName());TestKeys.temporary=null;
        }
    }
    private static void awaitTrial(App app,Trial t,Trial.Measure probe)throws Exception{
        Assert.assertTrue(t.start(n->{},probe));
        for(int tries=0;tries<200&&app.trial!=null;tries++){
            Thread.sleep(6);Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        Assert.assertNull(app.trial);settle(app);
        Assert.assertFalse(app.busy);
    }
    @Test public void trialCancellation()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();settle(app);
        app.data=new Vault.Data();app.locked=false;app.busy=false;app.state=App.OFF;
        String feed="https://example.org/demo";
        Profile.Batch b=Profile.batch("vless://demo@a.example.org:443?security=tls&headerType=http&flow=xtls-rprx-vision#One");
        b.source=feed;app.data.merge(b);
        Trial cancelled=new Trial(app,feed,Trial.Goal.MODES,"");
        java.util.concurrent.CountDownLatch started=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch gate=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger count=new java.util.concurrent.atomic.AtomicInteger();
        Assert.assertTrue(cancelled.start(n->Assert.fail(),(p,u)->{
            count.incrementAndGet();started.countDown();gate.await(2,TimeUnit.SECONDS);return -1;
        }));
        Assert.assertTrue(started.await(2,TimeUnit.SECONDS));cancelled.cancel();gate.countDown();settle(app);
        Assert.assertNull(app.trial);Assert.assertTrue(app.ping.isEmpty());
        Assert.assertEquals(1,count.get());Assert.assertEquals(Profile.Mode.VISION,app.data.current().p.mode);
        Trial interrupted=new Trial(app,feed,Trial.Goal.MODES,"");
        java.util.concurrent.atomic.AtomicInteger status=new java.util.concurrent.atomic.AtomicInteger(0);
        Assert.assertTrue(interrupted.start(status::set,(p,u)->10));
        app.state=App.STARTING;app.changed();Assert.assertNull(app.trial);Assert.assertEquals(-1,status.get());
        app.state=App.ON;
        Assert.assertFalse(new Trial(app,feed,Trial.Goal.MODES,"").start(n->{},(p,u)->10));
        app.state=App.OFF;
    }
    @Test public void stableGroupsOnRefresh()throws Exception{
        Vault.Data data=new Vault.Data();
        String it="trojan://demo@it.example.org:443?security=tls#Италия";
        String fr="trojan://demo@fr.example.org:443?security=tls#Франция";
        Profile.Batch a=Profile.batch(it+"\n"+fr+"\n"+it);
        a.source="https://feed.example.org/sub/a";
        Profile.Batch b=Profile.batch(it);b.source="https://feed.example.org/sub/b";
        data.merge(a);data.merge(Profile.batch(it));data.merge(b);
        Assert.assertEquals(4,data.entries.size());
        Assert.assertEquals("feed.example.org",data.groups().get(0).title);
        Assert.assertEquals("feed.example.org · 2",data.groups().get(1).title);
        Assert.assertEquals("Без подписки",data.groups().get(2).title);
        data.renameFeed(a.source,"VPN");
        data.renameFeed(b.source,"VPN 2");
        String id=data.selected;
        Vault.Entry first=data.current();
        data.entries.put(id,new Vault.Entry(first.p,"Милан",first.source));
        Profile.Batch reordered=Profile.batch(fr+"\n"+it);reordered.source=a.source;
        data.merge(reordered);
        Assert.assertEquals(id,data.selected);
        Assert.assertEquals("Милан",data.current().name());
        Assert.assertEquals("Франция",data.groups().get(0).servers.get(0).name());
        Assert.assertEquals("Италия",data.groups().get(1).servers.get(0).name());
        Assert.assertEquals("VPN",data.groups().get(0).title);
        Profile.Batch fewer=Profile.batch(fr);fewer.source=a.source;
        data.merge(fewer);
        Assert.assertEquals(3,data.entries.size());Assert.assertTrue(data.needsChoice());
        Assert.assertEquals("VPN 2",data.groups().get(1).title);
        Assert.assertEquals("Без подписки",data.groups().get(2).title);
        Assert.assertEquals(1,data.groups().get(0).servers.size());
    }
    @Test public void importScreen() throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();settle(app);
        Main ui=Robolectric.buildActivity(Main.class).setup().get();
        ui.addPanel();
        Dialog d=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        Assert.assertTrue((d.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
        d.dismiss();
        ui.accept("https://feed.example.org/demo-private-path");
        d=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        String content=org.robolectric.Shadows.shadowOf((View)d.findViewById(android.R.id.content)).innerText();
        Assert.assertTrue(content.contains("feed.example.org"));
        Assert.assertFalse(content.contains("demo-private-path"));
        d.dismiss();
    }
}
