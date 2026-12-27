package io.vela.client;

/** A short-lived core for diagnostics and subscription requests. It uses the same server as
 * the session, never touches the TUN, and its loopback port exists only while a task runs. */
final class HelperCore implements Benchmark.Host {
    private final App app;
    private final Profile profile;
    private volatile RemoteEngine engine;
    HelperCore(App app,Profile profile){this.app=app;this.profile=profile;}
    // A second session with the same key would disconnect the main tunnel.
    static boolean supports(Profile p){return !p.single();}
    @Override public void start(Benchmark owner)throws Exception{
        RemoteEngine next=new RemoteEngine(app,CoreService.Helper.class);
        engine=next;
        try{
            next.start(owner.standalone(next.prepare(profile)),-1);
            if(engine!=next)throw new java.io.InterruptedIOException();
        }catch(Exception|LinkageError failure){next.close();throw failure;}
    }
    @Override public void stop(){
        RemoteEngine old=engine;engine=null;
        if(old!=null)old.close();
    }
}
