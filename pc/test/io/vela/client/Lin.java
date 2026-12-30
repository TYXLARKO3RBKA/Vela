package io.vela.client;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** The real tunnel of Linux on a throw-away machine where sudo asks nothing. Arguments: folder of the program, folder of the data. */
public final class Lin {
    private static boolean lines()throws Exception{return Win.run(10,"ip","link","show","vela0").contains("vela0:");}
    private static boolean locked()throws Exception{return Win.run(10,"sudo","iptables-nft","-S","OUTPUT").contains(Firewall.CHAIN);}
    public static void main(String[] a)throws Exception{
        if(Session.WINDOWS||!"true".equals(System.getenv("GITHUB_ACTIONS")))throw new IllegalStateException("Only for a throw-away machine");
        File program=new File(a[0]).getCanonicalFile(),home=new File(a[1]);Session.folder=program;
        String link=Win.serve(program,new File(home.getAbsoluteFile().getParentFile(),"vela-server"));
        System.setProperty("vela.helper","sudo|"+program+"/runtime/bin/java|-Xmx96m|-cp|"+program+"/Vela.jar:"+program+"/lib/*|io.vela.client.Root|"+program);
        Shots.boot(home);Shots.window();App app=Desk.app;app.acceptBatch(Profile.review(link),false,null);Checks.until("saved",()->!app.busy&&app.data.current()!=null);
        app.prefs.edit().putStringSet("excluded",new HashSet<>(Set.of("server"))).commit();System.out.println("before: web "+Win.web());
        Checks.check("eight sessions one after another carry the traffic",()->{
            for(int i=1;i<=8;i++){
                Win.step(Tunnel.START);Win.until(60,App.ON);int before=Win.served();String got=Win.web();Checks.yes(got.equals("204"),"session "+i+": "+got);Checks.yes(Win.served()>before,"past the server in session "+i);
                Win.step(Tunnel.STOP);Win.until(40,App.OFF);if(i%2==0)Checks.turn(1200);
            }
            Checks.turn(1500);Checks.yes(!lines(),"adapter left");int before=Win.served();Checks.same("204",Win.web());Checks.same(before,Win.served());
        });
        Checks.check("a killed core is replaced, the tunnel stays",()->{
            Win.step(Tunnel.START);Win.until(60,App.ON);Win.run(10,"sudo","pkill","-9","-x","xray");long end=System.nanoTime()+15_000_000_000L;while(app.state==App.ON&&System.nanoTime()<end)Checks.turn(30);
            Checks.yes(app.state!=App.ON&&lines(),"not noticed");Win.until(60,App.ON);Checks.same("204",Win.web());Win.step(Tunnel.STOP);Win.until(40,App.OFF);
        });
        Checks.check("the lock holds after a crash and is taken away",()->{
            // The test server sends from this machine too, and the lock lets only the cores of Vela out. So it is watched, not used.
            app.prefs.edit().putBoolean(Host.LOCK,true).commit();Win.step(Tunnel.START);Win.until(60,App.ON);Checks.yes(locked(),"no lock");
            Win.run(10,"sudo","pkill","-9","-f","io.vela.client.Root");Win.run(10,"sudo","pkill","-9","-x","sing-box");Win.run(10,"sudo","pkill","-9","-x","xray");
            String open=Win.run(15,"curl","-4","-sS","-m","5","-o","/dev/null","-w","%{http_code}","https://1.0.0.1/cdn-cgi/trace");System.out.println("     while locked: "+open.replaceAll("\\R"," "));boolean held=locked();Win.run(20,"sudo",program+"/unlock-linux");Checks.yes(open.contains("000")&&held,"traffic went out "+open);
           Checks.yes(!locked(),"still locked");
            if(app.state!=App.OFF)Win.step(Tunnel.STOP);Win.until(60,App.OFF);app.prefs.edit().putBoolean(Host.LOCK,false).commit();Win.run(20,"sudo",program+"/unlock-linux");Checks.turn(1000);Checks.same("204",Win.web());
        });
        // A lock that stays would cut this machine off from GitHub.
        if(app.state!=App.OFF)Win.step(Tunnel.STOP);Checks.turn(3000);Win.run(20,"sudo",program+"/unlock-linux");
        Win.server.destroyForcibly();System.out.println("linux checks: "+Checks.passed+" passed, "+Checks.bad.size()+" failed "+Checks.bad);System.exit(Checks.bad.isEmpty()?0:1);
    }
}
