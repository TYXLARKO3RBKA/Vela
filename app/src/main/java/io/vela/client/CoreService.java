package io.vela.client;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import libv2ray.*;

/** Runs in :core. Neither this service nor native code owns the VpnService's TUN. */
public class CoreService extends Service {
    public static final class One extends CoreService {}
    public static final class Two extends CoreService {}
    public static final class Proxy extends CoreService {}
    public static final class Helper extends CoreService {}
    public static final class Probe extends CoreService {}
    static final String TOKEN="io.vela.client.Core";
    static final int START=1, STOP=2, STATS=3, MEASURE=4, PROBE=5, LOCAL_PROXY=6, HEALTH=7;
    private CoreController core;
    @Override public void onCreate(){
        super.onCreate();
        Geo.source=getAssets()::open;
        go.Seq.setContext(getApplication());
        Libv2ray.initCoreEnv(getFilesDir().getAbsolutePath(),"");
        core=Libv2ray.newCoreController(new CoreCallbackHandler(){
            public long onEmitStatus(long code,String text){return 0;}
            public long shutdown(){return 0;}
            public long startup(){return 0;}
        });
    }
    private final Binder binder=new Binder(){
        @Override protected boolean onTransact(int what,Parcel in,Parcel reply,int flags)throws RemoteException{
            if(what<START||what>HEALTH)return super.onTransact(what,in,reply,flags);
            // The core and the VPN controller must belong to this installation.
            if(Binder.getCallingUid()!=android.os.Process.myUid())throw new SecurityException();
            in.enforceInterface(TOKEN);
            try{
                String config=in.readString(),site=in.readString(),result="";
                if(what==START||what==LOCAL_PROXY||what==PROBE)lists(config);
                switch(what){
                    case LOCAL_PROXY:
                        if(!(CoreService.this instanceof Proxy||CoreService.this instanceof Helper))throw new IllegalStateException();
                        core.startLoop(config,0);if(!core.getIsRunning())throw new IllegalStateException();break;
                    case START:
                        try(ParcelFileDescriptor copy=in.readFileDescriptor()){
                            core.startLoop(config,copy.getFd());
                            if(!core.getIsRunning())throw new IllegalStateException();
                        }
                        break;
                    case STOP: core.stopLoop();break;
                    case HEALTH:
                    case STATS:
                        if(!core.getIsRunning())throw new IllegalStateException();
                        if(what==STATS)result=core.queryAllOutboundTrafficStats();
                        break;
                    case MEASURE: result=Long.toString(core.measureDelay(site));break;
                    case PROBE: result=Long.toString(Libv2ray.measureOutboundDelay(config,site));break;
                }
                reply.writeNoException();reply.writeString(result);
            }catch(Exception|LinkageError failure){
                reply.writeException(new IllegalStateException(what==MEASURE||what==PROBE?
                    App.probeHint(failure):"Startup failed"));
            }
            return true;
        }
    };
    private void lists(String config)throws Exception{
        if(config==null)return;
        Geo.unpack(getFilesDir(),config,getPackageManager().getPackageInfo(getPackageName(),0).lastUpdateTime);
    }
    public IBinder onBind(Intent intent){return binder;}
    @Override public void onDestroy(){
        try{core.stopLoop();}catch(Exception ignored){}
        super.onDestroy();
    }
}
