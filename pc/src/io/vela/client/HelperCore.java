package io.vela.client;

/** Diagnostics and subscriptions through the running session. The guard already has a port for them. */
final class HelperCore implements Benchmark.Host {
    private final App app;private final Profile profile;private volatile RemoteEngine engine;
    HelperCore(App app,Profile p){this.app=app;profile=p;}
    static boolean supports(Profile p){return true;}
    @Override public void start(Benchmark owner)throws Exception{
        Tunnel t=app.tunnel;Benchmark ready=t==null?null:Desk.port(t);
        if(ready!=null){owner.port=ready.port;owner.secret=ready.secret;return;}
        if(profile.single())throw new java.io.IOException("Startup failed");
        RemoteEngine next=new RemoteEngine(app,CoreService.Helper.class);engine=next;
        try{next.start(owner.standalone(next.prepare(profile)),-1);if(engine!=next)throw new java.io.InterruptedIOException();}
        catch(Exception|LinkageError failure){next.close();throw failure;}
    }
    @Override public void stop(){RemoteEngine old=engine;engine=null;if(old!=null)old.close();}
}
