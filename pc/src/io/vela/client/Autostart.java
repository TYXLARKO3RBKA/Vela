package io.vela.client;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Start together with the system. The entry belongs to this user and exists only after consent. */
final class Autostart {
    private static final String RUN="HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run";
    private static Boolean known;
    private Autostart(){}
    private static Path file(){
        String base=System.getenv("XDG_CONFIG_HOME"),own=System.getProperty("vela.home");
        return Path.of(own!=null?own+"/config":base==null||!base.startsWith("/")?System.getProperty("user.home")+"/.config":base,"autostart","vela.desktop");
    }
    private static int reg(String... a)throws Exception{
        List<String> c=new ArrayList<>(List.of(System.getenv("SystemRoot")+"\\System32\\reg.exe"));c.addAll(List.of(a));
        Process p=new ProcessBuilder(c).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        if(!p.waitFor(10,TimeUnit.SECONDS)){p.destroyForcibly();throw new IOException();}return p.exitValue();
    }
    static boolean on(){
        if(!Session.WINDOWS)return Files.exists(file());
        if(known==null)try{known=reg("query",RUN,"/v","Vela")==0;}catch(Exception e){known=false;}
        return known;
    }
    static void set(boolean on)throws Exception{
        String dir=Session.folder.getCanonicalPath();
        if(Session.WINDOWS){
            known=null;
            if(!on){if(reg("delete",RUN,"/v","Vela","/f")!=0)throw new IOException();return;}
            // The quotes must reach the registry, or a folder with a space in its name breaks the start.
            Process p=new ProcessBuilder(Session.power("$ErrorActionPreference='Stop';Set-ItemProperty 'HKCU:"+RUN.substring(4)+"' Vela '\""+dir.replace("'","''")+"\\Vela.cmd\" --hidden'"))
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if(!p.waitFor(20,TimeUnit.SECONDS)){p.destroyForcibly();throw new IOException();}
            if(p.exitValue()!=0)throw new IOException();
            return;
        }
        Path p=file();
        if(!on){Files.deleteIfExists(p);return;}
        Files.createDirectories(p.getParent());
        Files.writeString(p,entry(dir+"/vela"));
    }
    /** Quoting of the Exec key: a path may hold spaces and signs with a meaning. */
    static String entry(String program){
        String s=program.replace("\\","\\\\\\\\").replace("\"","\\\\\"").replace("$","\\\\$").replace("`","\\\\`").replace("%","%%");
        return "[Desktop Entry]\nType=Application\nName=Vela\nIcon=vela\nExec=\""+s+"\" --hidden\nTerminal=false\n";
    }
}
