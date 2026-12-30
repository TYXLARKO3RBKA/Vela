package io.vela.client;

import android.content.*;
import android.os.*;
import java.lang.Process;
import java.util.concurrent.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** All blocking IPC is off the UI thread. A dead binder never silently reconnects a session. */
final class RemoteEngine implements Tunnel.Engine,ServiceConnection,AutoCloseable {
    private final App app;
    private final CountDownLatch connected=new CountDownLatch(1);
    private volatile IBinder remote;
    private volatile boolean dead;
    private boolean bound,started;
    private Process sidecar;
    private Relay relay;
    final Class<? extends CoreService> serviceClass;
    RemoteEngine(App app){this(app,CoreService.class);}
    RemoteEngine(App app,Class<? extends CoreService> cls){this.app=app;serviceClass=cls;}
    public void onServiceConnected(ComponentName name,IBinder service){remote=service;connected.countDown();}
    public void onServiceDisconnected(ComponentName name){dead=true;connected.countDown();}
    public void onBindingDied(ComponentName name){onServiceDisconnected(name);}
    public void onNullBinding(ComponentName name){onServiceDisconnected(name);}
    private void connect()throws Exception{
        bound=app.bindService(new Intent(app,serviceClass),this,Context.BIND_AUTO_CREATE);
        if(!bound||!connected.await(8,TimeUnit.SECONDS)||!active())throw new IOException("Startup failed");
    }
    private String call(int code,String config,String site,int fd)throws Exception{
        IBinder service=remote;
        if(service==null||code!=CoreService.STOP&&!active())throw new DeadObjectException();
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(CoreService.TOKEN);in.writeString(config);in.writeString(site);
            if(fd>=0)try(ParcelFileDescriptor dup=ParcelFileDescriptor.fromFd(fd)){
                // writeFileDescriptor duplicates the fd into the parcel.
                in.writeFileDescriptor(dup.getFileDescriptor());
            }
            if(!service.transact(code,in,out,0))throw new IOException();
            out.readException();return out.readString();
        }finally{in.recycle();out.recycle();}
    }
    /** The only place that turns a profile into a config, so every connection respects the chain. */
    String prepare(Profile profile)throws Exception{return prepare(profile,false);}
    private String prepare(Profile profile,boolean probe)throws Exception{
        Vault.Data data=app.live();
        Vault.Entry entry=data.entries.get(data.hop);
        // The entry itself is always contacted directly. That is what it is for.
        boolean first=probe&&entry!=null&&entry.p.id.equals(profile.id);
        if(!first){
            String reason=Chain.problem(data,profile);
            if(reason!=null){if(probe)throw new IllegalStateException(Chain.HINT);throw new Profile.Problem(reason);}
            if(!data.hop.isEmpty())return Chain.build(profile.config,entry.p);
        }
        if(profile.awg!=null){
            relay=new Relay(profile.awg,java.net.InetAddress.getByName(Bridge.resolve(profile)),profile.port);
            return relay.config(profile.config);
        }
        if(profile.tuic==null)return profile.config;
        // The standalone core has no access to Android DNS and looks for a resolver on
        // 127.0.0.1. Resolve the server here, as the desktop build does.
        String address=Bridge.resolve(profile);
        Bridge bridge=new Bridge();
        File box=new File(app.getApplicationInfo().nativeLibraryDir,"libvelabox.so");
        sidecar=new ProcessBuilder(box.getAbsolutePath(),"run","-c","stdin")
            .directory(app.getCacheDir()).redirectOutput(new File("/dev/null")).redirectErrorStream(true).start();
        byte[] config=bridge.tuic(profile,address,Shield.strong(app.prefs)).toString().getBytes(StandardCharsets.UTF_8);
        try(OutputStream stream=sidecar.getOutputStream()){
            stream.write(config);
        }finally{java.util.Arrays.fill(config,(byte)0);}
        bridge.ready(sidecar);
        return bridge.android();
    }
    long probe(Profile p,String site)throws Exception{
        String config=prepare(p,true);
        connect();
        return Long.parseLong(call(CoreService.PROBE,config,site,-1));
    }
    public void start(String config,int fd)throws Exception{
        connect();started=true;
        call(fd<0?CoreService.LOCAL_PROXY:CoreService.START,config,null,fd);
    }
    public boolean active(){return !dead&&remote!=null&&remote.isBinderAlive()&&(sidecar==null||sidecar.isAlive())&&(relay==null||relay.alive());}
    public void stop(){close();}
    public void close(){
        try{
            if(started&&remote!=null&&remote.isBinderAlive()){
                call(CoreService.STOP,null,null,-1);
            }
        }catch(Exception ignored){}
        finally{
            started=false;
            if(sidecar!=null){sidecar.destroyForcibly();sidecar=null;}
            if(relay!=null){relay.close();relay=null;}
            if(bound){
                bound=false;
                try{app.unbindService(this);}catch(IllegalArgumentException alreadyUnbound){}
            }
        }
    }
    public long measure()throws Exception{
        int first=app.probeIndex();
        boolean backup=app.prefs.getBoolean("secondSite",false);
        try{
            long value=Long.parseLong(call(CoreService.MEASURE,null,App.TEST_URLS[first],-1));
            if(value>=0||!backup)return value;
        }catch(Exception failed){if(!backup||!active()||Thread.currentThread().isInterrupted())throw failed;}
        return Long.parseLong(call(CoreService.MEASURE,null,App.TEST_URLS[(first+1)%App.TEST_URLS.length],-1));
    }
    public boolean healthy(){
        try{call(CoreService.HEALTH,null,null,-1);return true;}
        catch(Exception e){dead=true;return false;}
    }
    public String stats(){
        try{return call(CoreService.STATS,null,null,-1);}
        catch(Exception e){dead=true;return "";}
    }
}
