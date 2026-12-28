package io.vela.client;

import android.os.ParcelFileDescriptor;

/** Servers for single programs. The guard sorts connections by the name of the process. */
final class AppRouter implements AutoCloseable {
    static final int SINCE=1,MAX=2;
    private RemoteEngine main;
    AppRouter(App app,Vault.Entry primary){}
    void start(ParcelFileDescriptor owner,Tunnel.Engine engine,String config,Routes routes,boolean access,String dns,Tuning tuning)throws Exception{main=(RemoteEngine)engine;engine.start(config,owner.getFd());}
    boolean active(){return main!=null&&main.active();}
    boolean healthy(){return active();}
    String stats(){return "";}
    @Override public void close(){}
}
