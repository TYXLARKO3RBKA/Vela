package io.vela.client;

import java.io.File;
import java.nio.file.*;
import java.util.*;

/** Pictures of the menus that only show something. The list is written by hand. */
public final class Panes {
    public static void main(String[] a)throws Exception{
        Shots.out=Path.of(a[0]);Files.createDirectories(Shots.out);
        Shots.scale=1;Shots.boot(new File(a[1]));Shots.window();Tour.servers();
        Main m=Desk.main;Map<String,Runnable> all=new LinkedHashMap<>();
        all.put("pc-mode",()->Host.mode(m));all.put("pc-proxy",()->{m.app.prefs.edit().putInt(Host.MODE,1).commit();Host.mode(m);m.app.prefs.edit().putInt(Host.MODE,0).commit();});all.put("lists",m::lists);all.put("pc-start",()->Host.start(m));all.put("guard",m::guardPanel);
        all.put("mode",m::modePanel);all.put("scene",m::scenePanel);all.put("paper",m::paperPanel);all.put("glass",m::glassPanel);all.put("effects",m::effectsPanel);
        all.put("color",m::colorPanel);all.put("snow",m::snowPanel);all.put("icon",m::iconPanel);all.put("motion",m::motionPanel);all.put("style",m::stylePanel);
        all.put("looks",m::looksPanel);all.put("chart",m::chartSettings);all.put("feeds",m::feeds);all.put("about",m::about);all.put("nick",m::editNick);
        all.put("shield",m::shieldPanel);all.put("diagnostics",m::diagnostics);all.put("connection",m::connection);all.put("tunnel",m::tunnelPanel);
        all.put("share",m::sharePanel);all.put("memory",m::memoryPanel);all.put("steps",m::firstSteps);all.put("help",m::connectionHelp);
        all.put("privacy",m::privacyMode);all.put("status",m::privacyStatus);all.put("vault",m::vaultMenu);all.put("update",m::updateCenter);
        all.put("restore",m::preferences);all.put("access",m::accessPanel);all.put("routes",m::routePanel);all.put("add",m::addPanel);
        all.put("dns",m::dnsMenu);all.put("chain",m::chainPanel);all.put("apps",m::appServers);all.put("atlas",m::atlas);
        List<String> bad=new ArrayList<>();
        for(Map.Entry<String,Runnable> e:all.entrySet()){
            try{e.getValue().run();Shots.shot(e.getKey());}catch(Throwable t){bad.add(e.getKey()+" "+t);t.printStackTrace(System.out);}
            Shots.closeSheets();
        }
        System.out.println("menus "+all.size()+" broken "+bad);System.exit(bad.isEmpty()?0:1);
    }
}
