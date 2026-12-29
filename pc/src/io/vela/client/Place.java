package io.vela.client;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Tells whether other programs of this user could change the files of Vela, which later get the rights of an administrator. */
final class Place {
    private static Boolean safe;
    private Place(){}
    static boolean safe(){if(safe==null)safe=closed(Session.folder);return safe;}
    static boolean closed(File folder){
        try{
            Path dir=folder.getCanonicalFile().toPath();
            for(Path p=dir;p!=null;p=p.getParent())if(p.getParent()!=null&&open(p))return false;
            for(String s:new String[]{"Vela.jar","lib","runtime","runtime/bin","runtime/lib",Session.WINDOWS?"xray.exe":"xray",Session.WINDOWS?"sing-box.exe":"sing-box",Session.WINDOWS?"runtime/bin/javaw.exe":"runtime/bin/java"})
                if(!Files.exists(dir.resolve(s))||open(dir.resolve(s)))return false;
            return true;
        }catch(IOException e){return false;}
    }
    /** On Windows only a try tells the truth: the rights of a folder come from many rules. */
    private static boolean open(Path p){
        if(!Session.WINDOWS)return Files.isWritable(p);
        if(!Files.isDirectory(p)){try(var c=java.nio.channels.FileChannel.open(p,StandardOpenOption.WRITE)){return true;}catch(IOException e){return !(e instanceof AccessDeniedException);}}
        // Anybody may make a folder in the root of a disk, but not change Program Files there.
        if(p.getNameCount()==0)return false;
        try{Path t=Files.createTempFile(p,"vela",".tmp");Files.deleteIfExists(t);return true;}catch(IOException e){return false;}
    }
    static void panel(Ui ui){
        App app=ui.app;Ui.Sheet s=ui.new Sheet("Установка Vela");
        if(safe()){s.note("Vela стоит в системной папке. Другие программы без прав администратора не могут изменить её файлы.");s.show();return;}
        s.note("Сейчас Vela лежит в обычной папке. Вредная программа под твоей учётной записью может подменить её файлы и получить права администратора, когда ты включишь VPN.");
        s.note(Session.WINDOWS?"Установщик скопирует Vela в «Program Files», куда обычные программы писать не могут. Серверы и настройки останутся.":"Установщик скопирует Vela в /opt/vela, куда обычные программы писать не могут. Серверы и настройки останутся.");
        s.submit("Установить в систему",()->{
            if(app.state!=App.OFF){app.message("Сначала отключи VPN");return;}
            app.message("Подтверди права администратора");
            Thread t=new Thread(()->{
                boolean ok;
                try{
                    ProcessBuilder b=Session.WINDOWS?new ProcessBuilder(System.getenv("SystemRoot")+"\\System32\\WindowsPowerShell\\v1.0\\powershell.exe","-NoLogo","-NoProfile","-ExecutionPolicy","Bypass","-File",new File(Session.folder,"install.ps1").getCanonicalPath(),"-Quiet")
                        :new ProcessBuilder("bash",new File(Session.folder,"install.sh").getCanonicalPath(),"system");
                    Process p=b.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();p.getOutputStream().close();ok=p.waitFor()==0;
                }catch(IOException e){ok=false;}catch(InterruptedException e){return;}
                boolean done=ok;app.ui.post(()->{if(done)done(ui);else app.message("Установка не завершилась");});
            },"vela-install");t.setDaemon(true);t.start();
        });s.show();
    }
    private static void done(Ui ui){
        Ui.Sheet s=ui.new Sheet("Vela установлена");s.note("Закрой эту Vela и открой новую из меню программ. Старую папку потом можно удалить.");
        s.submit("Закрыть Vela",Desk::quit);s.show();
    }
}
