package io.vela.client;

import android.content.*;
import android.content.pm.*;
import android.net.VpnService;
import android.os.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** State of the update inside the app. Everything except the network work runs on the main thread. */
final class Updates {
    static final int IDLE=0,CHECKING=1,LATEST=2,FOUND=3,LOADING=4,READY=5,FAILED=6;
    static final int UNASKED=-1,NO=0,YES=1;
    static final String ASK="updateDaily",INFO="updateInfo",AT="updateAt",SKIP="updateSkip",RESUME="updateResume";
    private static final long DAY=86400000L;
    final Set<Runnable> listeners=new LinkedHashSet<>();
    final String home;
    int phase;
    Ota.Release release;
    long done;
    String error="";
    File apk;
    boolean viaVpn;
    private final App app;
    private Ota job;
    /** The usual network. Tests put their own site here. */
    Ota.Opener direct=url->(HttpURLConnection)url.openConnection(Proxy.NO_PROXY);
    Updates(App app){this(app,address(app));}
    Updates(App app,String home){this.app=app;this.home=home;}
    private static String address(App app){
        try{return Ota.home(new String(Profile.read(app.getAssets().open("updates.txt"),4096),StandardCharsets.UTF_8));}
        catch(Exception none){return "";}
    }
    boolean configured(){return !home.isEmpty();}
    private File dir(){return new File(app.getCacheDir(),"update");}
    private void tell(){for(Runnable r:new ArrayList<>(listeners))r.run();}
    PackageInfo installed()throws PackageManager.NameNotFoundException{
        return app.getPackageManager().getPackageInfo(app.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
    }
    /** After a restart the known version stays on the screen. After an update the leftovers are deleted. */
    void restore(){
        String text=app.prefs.getString(INFO,"");
        if(text.isEmpty())return;
        try{
            Ota.Release r=new Ota.Release(text);
            long now=installed().getLongVersionCode();
            if(r.code>now&&configured()){release=r;phase=FOUND;return;}
            if(r.code==now)app.message("Vela обновлена");
        }catch(Exception old){}
        app.prefs.edit().remove(INFO).remove(SKIP).apply();
        app.io.execute(this::clean);
    }
    private void clean(){
        File[] files=dir().listFiles();
        if(files!=null)for(File f:files)f.delete();
    }

    /** Null when an update may be downloaded now. With the VPN on there is no way around it. */
    String obstacle(){
        if(app.state==App.OFF)return Shield.feeds(app.prefs)?"Включи VPN. В настройках запрещены загрузки мимо него":null;
        if(app.state!=App.ON)return "Дождись подключения VPN или отключи его";
        return route()==null?"Через этот VPN обновление не скачать. Смени сервер или отключи VPN":null;
    }
    private Benchmark route(){
        Tunnel t=app.tunnel;
        return app.state==App.ON&&t!=null&&t.canCheck()?t.speed:null;
    }
    private Ota connect()throws IOException{
        String block=obstacle();
        if(block!=null)throw new Ota.Failure(block);
        Benchmark tunnel=route();
        viaVpn=app.state!=App.OFF;
        // The choice is made once. A download that began inside the tunnel never continues outside.
        if(viaVpn&&tunnel==null)throw new IOException();
        return new Ota(home,viaVpn?url->new TunnelRequest(url,tunnel):direct);
    }
    private boolean running(){return phase==CHECKING||phase==LOADING;}

    int daily(){return app.prefs.contains(ASK)?app.prefs.getInt(ASK,NO):UNASKED;}
    void daily(boolean on){app.prefs.edit().putInt(ASK,on?YES:NO).apply();tell();}
    /** Once a day, only with consent and only through the VPN. */
    void auto(){
        if(!configured()||daily()!=YES||running()||phase==READY||app.state!=App.ON||app.locked||app.busy||route()==null)return;
        long now=System.currentTimeMillis(),last=app.prefs.getLong(AT,0);
        if(now>=last&&now-last<DAY)return;
        app.prefs.edit().putLong(AT,now).apply();
        check(true);
    }
    void check(boolean quiet){
        if(!configured()||running())return;
        int before=phase;
        Ota ota;
        try{ota=connect();}catch(IOException e){if(!quiet)fail(e);return;}
        job=ota;phase=CHECKING;error="";tell();
        new Thread(()->{
            Ota.Release found=null;IOException problem=null;
            try{found=accept(ota.check());}
            catch(IOException e){problem=e;}
            catch(Exception e){problem=new IOException(e);}
            Ota.Release next=found;IOException failure=problem;
            app.ui.post(()->{
                if(job!=ota)return;
                job=null;
                if(failure!=null){
                    if(quiet){phase=before;tell();}else fail(failure);
                    return;
                }
                app.prefs.edit().putLong(AT,System.currentTimeMillis()).apply();
                if(next==null){
                    release=null;phase=quiet?IDLE:LATEST;app.prefs.edit().remove(INFO).apply();
                }else{
                    release=next;phase=FOUND;app.prefs.edit().putString(INFO,next.raw).apply();
                }
                tell();
            });
        },"vela-update").start();
    }
    /** Says no before the download when Android would say no after it. */
    private Ota.Release accept(Ota.Release r)throws Exception{
        PackageInfo old=installed();
        if(!r.pack.equals(app.getPackageName()))throw new Ota.Failure("На сайте лежит другая сборка. Vela и Vela Beta обновляются отдельно");
        if(r.code<=old.getLongVersionCode())return null;
        // A computer only learns about the version and opens the page. Nothing is downloaded or run.
        if(Host.PC)return r;
        if(!r.cert.equals(Features.signerHash(old)))throw new Ota.Failure("У твоей Vela другая подпись. Обновить её отсюда нельзя, поставь APK от разработчика заново");
        if(r.minSdk>Build.VERSION.SDK_INT)throw new Ota.Failure("Новая версия не поддерживает этот Android");
        return r;
    }
    static boolean matchesRelease(PackageInfo old,PackageInfo next,Ota.Release r){
        return Features.safeUpdate(old,next)&&r.pack.equals(next.packageName)
            &&r.code==next.getLongVersionCode()&&r.version.equals(next.versionName)
            &&r.minSdk==next.applicationInfo.minSdkVersion&&r.cert.equals(Features.signerHash(next));
    }
    void download(){
        if(Host.PC||release==null||running())return;
        Ota ota;
        try{ota=connect();}catch(IOException e){fail(e);return;}
        Ota.Release known=release;
        job=ota;phase=LOADING;done=0;error="";tell();
        long[] shown={0};
        new Thread(()->{
            File file=null;IOException problem=null;
            try{
                // The site keeps only the newest file. What was found days ago may be gone, so it is asked again first.
                Ota.Release newest=accept(ota.check());
                if(newest==null)throw new Ota.Failure("На сайте нет версии новее твоей");
                Ota.Release r=newest;
                if(!r.raw.equals(known.raw)){
                    app.prefs.edit().putString(INFO,r.raw).apply();
                    app.ui.post(()->{if(job==ota){release=r;tell();}});
                }
                file=ota.download(r,dir(),n->{
                    long now=SystemClock.elapsedRealtime();
                    if(n<r.size&&now-shown[0]<250)return;
                    shown[0]=now;
                    app.ui.post(()->{if(job==ota){done=n;tell();}});
                });
                PackageInfo next=Features.archive(app.getPackageManager(),file);
                if(!matchesRelease(installed(),next,r)){
                    file.delete();throw new Ota.Failure("Подпись или данные APK не совпали с обновлением. Установка отменена");
                }
            }catch(IOException e){problem=e;}
            catch(Exception e){problem=new IOException(e);}
            File result=file;IOException failure=problem;
            app.ui.post(()->{
                if(job!=ota)return;
                job=null;
                if(failure!=null){fail(failure);return;}
                apk=result;done=release.size;phase=READY;tell();
            });
        },"vela-update").start();
    }
    void cancel(){
        Ota active=job;
        if(active==null)return;
        job=null;active.cancel();
        phase=release==null?IDLE:FOUND;tell();
    }
    private void fail(IOException e){
        error=e instanceof Ota.Failure?e.getMessage():release==null?"Нет связи с сайтом обновлений. Проверь интернет":"Загрузка прервалась. Скачанное сохранено";
        phase=FAILED;tell();
    }
    void dismiss(){
        if(release!=null)app.prefs.edit().putLong(SKIP,release.code).apply();
        tell();
    }
    boolean dismissed(){return release!=null&&app.prefs.getLong(SKIP,0)==release.code;}

    /** Android stops the app while it replaces the file, and the VPN stops with it. */
    void installing(){
        if(app.state==App.ON||app.state==App.UNREACHABLE||app.state==App.VERIFY)
            app.prefs.edit().putLong(RESUME,System.currentTimeMillis()).commit();
        else app.prefs.edit().remove(RESUME).commit();
    }
    void installStopped(){app.prefs.edit().remove(RESUME).apply();}
    /** The VPN comes back only if it was on when the user agreed to the update. */
    void installed(Context context){
        long at=app.prefs.getLong(RESUME,0),now=System.currentTimeMillis();
        installStopped();
        if(at<=0||now<at||now-at>900000L||app.state!=App.OFF)return;
        try{
            if(VpnService.prepare(context)==null)
                context.startForegroundService(new Intent(context,Tunnel.class).setAction(Tunnel.START));
        }catch(RuntimeException refused){}
    }
}
