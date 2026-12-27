package io.vela.client;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.content.*;
import android.content.pm.*;
import android.content.res.XmlResourceParser;
import android.view.*;
import android.widget.*;
import android.app.*;
import android.os.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.io.*;
import static io.vela.client.LayoutTest.*;
import static org.junit.Assert.*;

/** Offline privacy regressions. All accounts, links and passwords are synthetic. */
@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PrivacyTest {
    private App app;
    static final String LINK="https://feed.example.org/private-path?token=sample-subscription-777";
    static final String PROFILE="trojan://demo-pass@one.example.org:443?security=tls#Demo";
    @Before public void init()throws Exception{
        app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.busy=false;app.state=App.OFF;
        app.data=new Vault.Data();
        Profile.Batch b=Profile.batch(PROFILE);b.source=LINK;app.data.merge(b);
        app.data.favorites.add(app.data.selected);app.data.routes="direct example.org";
        app.data.ruleSets.put("manual","block demo.example.org");app.data.resolver=Options.ADS;app.data.access=true;
        app.data.apps.put("org.example.app",app.data.selected);
    }
    private static boolean secure(Window w){
        return (w.getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0;
    }
    private Main open(){return Robolectric.buildActivity(Main.class).setup().get();}
    @Test public void exportProjectionKeepsOriginalPrivate()throws Exception{
        byte[] before=Vault.encode(app.data);
        Vault.Data result=Transfer.portable(app.data,false);
        assertTrue(result.feedNames.isEmpty());assertTrue(result.reports.isEmpty());
        assertTrue(result.usage.isEmpty());assertTrue(result.apps.isEmpty());
        String raw=new String(Vault.encode(result),StandardCharsets.UTF_8);
        for(String word:new String[]{"feed.example","private-path","sample-subscription-777"})assertFalse(raw.contains(word));
        assertEquals("",result.current().source);assertTrue(result.favorites.contains(result.selected));
        assertEquals(PROFILE,result.current().p.link);
        assertArrayEquals(before,Vault.encode(app.data));
        assertEquals(LINK,Transfer.portable(app.data,true).current().source);
    }
    @Test public void duplicateFeedsAndNoSilentSelection()throws Exception{
        Profile.Batch b=Profile.batch(PROFILE);b.source="https://second.example.org/other-fixture";
        app.data.merge(b);
        assertEquals(2,app.data.entries.size());
        app.data.selected="";Vault.Data result=Transfer.portable(app.data,false);
        assertEquals(1,result.entries.size());assertNull(result.current());
        assertEquals(2,Transfer.portable(app.data,true).entries.size());
    }
    @Test public void oldBackupRestoresWithoutNetworkOverridesByDefault()throws Exception{
        byte[] old=Vault.encode(app.data);
        Vault.Data result=Transfer.restore(old,false);
        assertEquals("",result.routes);assertEquals("",result.resolver);assertFalse(result.access);
        assertTrue(result.ruleSets.isEmpty());assertTrue(result.apps.isEmpty());
        assertEquals(LINK,result.current().source);
        Vault.Data full=Transfer.restore(old,true);
        assertEquals(app.data.resolver,full.resolver);assertEquals(app.data.routes,full.routes);
        assertTrue(full.apps.isEmpty());assertTrue(full.access);
    }
    @Test public void portableCopiesAreEncryptedAndPasswordsCleared()throws Exception{
        char[] chars="local test passphrase".toCharArray();
        byte[] encoded=Vault.encode(Transfer.portable(app.data,true));
        byte[] encrypted=Options.Backup.seal(encoded,chars);
        assertArrayEquals(new char[chars.length],chars);
        String wire=new String(encrypted,StandardCharsets.ISO_8859_1);
        assertFalse(wire.contains("demo-pass"));assertFalse(wire.contains("sample-subscription-777"));
        char[] read="local test passphrase".toCharArray();
        assertArrayEquals(encoded,Options.Backup.open(encrypted,read));
        assertArrayEquals(new char[read.length],read);
        char[] wrong="another sample password".toCharArray();
        try{Options.Backup.open(encrypted,wrong);fail();}catch(javax.crypto.BadPaddingException expected){}
        assertArrayEquals(new char[wrong.length],wrong);
    }
    @Test public void noPlaintextProfileTransferred()throws Exception{
        String raw="vless://ecabc912-0d1d-457e-b15f-6cec016a6944@two.example.org:443?security=none#Legacy";
        Profile profile=Profile.withConsent(raw);
        Vault.Entry legacy=new Vault.Entry(profile,"Legacy","");
        app.data.entries.put(legacy.id,legacy);app.data.selected=legacy.id;
        for(boolean links:new boolean[]{false,true}){
            Vault.Data result=Transfer.portable(app.data,links);
            assertFalse(result.entries.containsKey(legacy.id));assertNull(result.current());
        }
        assertFalse(Transfer.restore(Vault.encode(app.data),true).entries.containsKey(legacy.id));
    }
    @Test public void importingIsMaskedEvenWithScreenshotsAllowed()throws Exception{
        app.prefs.edit().putBoolean("shieldScreen",false).apply();
        Main main=open();assertFalse(secure(main.getWindow()));main.addPanel();idleHome();
        assertTrue(secure(latest().getWindow()));assertEquals(1,main.privateFields.size());
        EditText input=main.privateFields.iterator().next();input.setText(LINK);
        assertNotNull(input.getTransformationMethod());assertTrue(input.getFilterTouchesWhenObscured());
        assertFalse(input.isSaveEnabled());
        assertEquals(View.IMPORTANT_FOR_AUTOFILL_NO,input.getImportantForAutofill());
        assertFalse(input.getTransformationMethod().getTransformation(input.getText(),input).toString().contains("private-path"));
        latest().dismiss();idleHome();assertEquals(0,input.length());assertTrue(main.privateFields.isEmpty());
    }
    @Test public void passwordEntryClearedOnStop()throws Exception{
        var activity=Robolectric.buildActivity(Main.class).setup();
        Main main=activity.get();assertTrue(secure(main.getWindow()));
        main.backup(android.net.Uri.parse("content://example.org/copy"),true);idleHome();
        assertTrue(secure(latest().getWindow()));assertEquals(2,main.privateFields.size());
        Switch include=(Switch)labeled(dialogBody(),"Включить ссылки подписок");
        assertNotNull(include);assertFalse(include.isChecked());
        new LayoutTest().view("Backup312",dialogBody(),800,1560);
        for(EditText pwd:main.privateFields)pwd.setText("test password");
        activity.pause().stop();
        for(EditText pwd:main.privateFields)assertEquals(0,pwd.length());
        activity.destroy();
    }
    @Test public void statusDoesNotCreateHardwareKeyOrShowSecrets()throws Exception{
        assertEquals(Vault.KeyStorage.EMPTY,app.vault.keyStorage());
        Main main=open();main.vaultMenu();idleHome();tap(dialogBody(),"Проверка защиты");
        VaultAuditTest.settle(app);idleHome();
        String contents=Shadows.shadowOf(dialogBody()).innerText();
        for(String word:new String[]{"one.example","sample-subscription-777","demo-pass"})assertFalse(contents.contains(word));
        assertFalse(app.vault.file.getBaseFile().exists());
        assertTrue(secure(latest().getWindow()));
        new LayoutTest().view("Privacy312",dialogBody(),800,1690);
    }
    @Test public void lockedUiDefersSensitiveWork(){
        Main main=open();app.prefs.edit().putBoolean("gate",true).apply();
        main.lock();assertTrue(main.sealed);
        assertEquals(View.INVISIBLE,main.findViewById(android.R.id.content).getVisibility());
        int[] calls={0};main.whenUnlocked(()->calls[0]++);main.sensitiveAction(()->calls[0]++);
        assertEquals(0,calls[0]);assertTrue(secure(main.getWindow()));
    }
    @Test public void widgetTicketsExpireAndCannotBeReused(){
        Intent first=Quick.action(app),second=new Intent(first);
        assertTrue(Quick.consume(app,first));assertFalse(first.hasExtra("token"));
        assertFalse(Quick.consume(app,second));assertFalse(app.prefs.contains("widgetKey"));
        Intent stale=Quick.action(app);app.widgetDeadline=SystemClock.elapsedRealtime();
        assertFalse(Quick.consume(app,stale));
        Intent valid=Quick.action(app);assertFalse(Quick.consume(app,new Intent(Quick.ACTION)));
        assertTrue(Quick.consume(app,valid));
        PendingIntent widget=Quick.launch(app);
        assertTrue(widget.isImmutable());
        assertEquals(Quick.Entry.class.getName(),Shadows.shadowOf(widget).getSavedIntent().getComponent().getClassName());
    }
    @Test public void androidTransferRulesExcludePrivateStorage()throws Exception{
        Context signed=SheetTest.fromApk();
        Map<String,Set<String>> excluded=new HashMap<>();
        try(XmlResourceParser xml=signed.getResources().getXml(R.xml.private_data)){
            String section=null;
            while(xml.next()!=XmlResourceParser.END_DOCUMENT){
                if(xml.getEventType()!=XmlResourceParser.START_TAG)continue;
                if(xml.getDepth()==2){section=xml.getName();excluded.put(section,new HashSet<>());}
                if(xml.getDepth()==3){
                    assertEquals("exclude",xml.getName());assertEquals(".",xml.getAttributeValue(null,"path"));
                    excluded.get(section).add(xml.getAttributeValue(null,"domain"));
                }
            }
        }
        for(String key:new String[]{"cloud-backup","device-transfer"})
            assertTrue(excluded.get(key).containsAll(Arrays.asList("file","database","root","sharedpref","external","device_root","device_sharedpref","device_file","device_database")));
    }
    @Test public void signedManifestProtectsServicesAndWidgetEntry()throws Exception{
        int flags=PackageManager.GET_ACTIVITIES|PackageManager.GET_SERVICES|PackageManager.GET_RECEIVERS|PackageManager.GET_PERMISSIONS;
        PackageInfo apk=app.getPackageManager().getPackageArchiveInfo(new File(System.getProperty("vela.apk")).getAbsolutePath(),flags);
        assertNotNull(apk);assertEquals(0,apk.applicationInfo.flags&(ApplicationInfo.FLAG_DEBUGGABLE|ApplicationInfo.FLAG_ALLOW_BACKUP|ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC));
        boolean found=false;
        for(ActivityInfo a:apk.activities)if(a.name.equals(Quick.Entry.class.getName())){found=true;assertFalse(a.exported);}
        assertTrue(found);
        for(ActivityInfo r:apk.receivers)assertFalse(r.exported);
        for(ServiceInfo s:apk.services)if(s.exported)
            assertTrue("android.permission.BIND_JOB_SERVICE".equals(s.permission)||"android.permission.BIND_QUICK_SETTINGS_TILE".equals(s.permission));
        for(String p:apk.requestedPermissions)assertFalse(p.contains("LOCATION")||p.contains("READ_EXTERNAL_STORAGE")||p.contains("MANAGE_EXTERNAL_STORAGE"));
    }

    @Test public void privateSettingsAndJobCancellation()throws Exception{
        app.prefs.edit().putInt("autoHours",1).commit();
        android.app.job.JobScheduler jobs=app.getSystemService(android.app.job.JobScheduler.class);
        Refresh.schedule(app);assertNull(jobs.getPendingJob(Refresh.ID));
        Main main=open();main.vaultMenu();idleHome();tap(dialogBody(),"Строгая приватность");
        assertTrue(secure(latest().getWindow()));
        new LayoutTest().view("Privacy314",dialogBody(),800,1690);
        tap(dialogBody(),"Отключить строгую приватность");idleHome();
        assertFalse(app.privateMode());assertEquals(1,app.refreshHours());
        assertNotNull(jobs.getPendingJob(Refresh.ID));
        tap(dialogBody(),"Строгая приватность");tap(dialogBody(),"Включить строгую приватность");
        assertTrue(app.privateMode());assertNull(jobs.getPendingJob(Refresh.ID));
        assertEquals(1,app.prefs.getInt("autoHours",0));
    }
    @Test public void feedRenameSurvivesUpdateAndReload()throws Exception{
        Vault.Data data=new Vault.Data();
        Profile.Batch batch=Profile.batch("#profile-title: Alpine\n"+PROFILE);
        batch.source=LINK;data.merge(batch);assertEquals("Alpine",data.feedNames.get(LINK));
        data.renameFeed(LINK,"Мои серверы");
        Profile.Batch update=Profile.batch("#profile-title: New\n#subscription-userinfo: total=100;download=90\n"+PROFILE);
        update.source=LINK;assertTrue(data.refresh(update));
        Vault.Data restored=Vault.decode(Vault.encode(data));
        assertEquals("Мои серверы",restored.feedNames.get(LINK));
        assertTrue(restored.usage.get(LINK).contains("total=100"));
        assertEquals(data.selected,restored.selected);
        assertFalse(new String(Vault.encode(Transfer.portable(data,false)),StandardCharsets.UTF_8).contains("Мои серверы"));
    }

    @Test public void providerHelpAndConfirmShowNoUrlSecrets()throws Exception{
        Main main=open();main.feeds();idleHome();
        tap(dialogBody(),"Совместимость подписок");
        assertTrue(secure(latest().getWindow()));
        new LayoutTest().view("Providers314",dialogBody(),800,1690);
        latest().dismiss();idleHome();
        main.accept("hiddify://import/"+LINK);idleHome();
        String contents=Shadows.shadowOf(dialogBody()).innerText();
        assertTrue(contents.contains("feed.example.org"));
        assertTrue(contents.contains("HWID"));
        assertFalse(contents.contains("private-path"));assertFalse(contents.contains("sample-subscription-777"));
        assertTrue(secure(latest().getWindow()));
    }
}
