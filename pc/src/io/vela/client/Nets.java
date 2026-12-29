package io.vela.client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * Turns the VPN on in a network that the user has not called his own. The system tells the name of the saved network,
 * no place of the computer is asked for. It acts once for every new network, so a hand on the button always wins.
 */
final class Nets {
    static final String ON="netRule",OFF="netHomeOff",OWN="netOwn";
    private static final long PAUSE=4000;
    private static String seen="",name="";private static boolean started,asking,mine;
    private Nets(){}
    static boolean on(App app){return app.prefs.getBoolean(ON,false);}
    static Set<String> own(App app){return new TreeSet<>(app.prefs.getStringSet(OWN,Collections.emptySet()));}
    static String now(){return name;}
    /** Addresses of the real cards. A change of them is the cheap sign that the network may be another one. */
    private static String cards(){
        StringBuilder s=new StringBuilder();
        try{
            for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces())){
                if(n.isLoopback()||!n.isUp()||n.getName().matches("(vela|tun|tap|wg|docker|veth|virbr|happ).*")||String.valueOf(n.getDisplayName()).matches("(?i).*(sing-tun|wintun|virtual|hyper-v).*"))continue;
                for(InetAddress a:Collections.list(n.getInetAddresses()))if(a instanceof Inet4Address)s.append(n.getName()).append(a.getHostAddress()).append(' ');
            }
        }catch(SocketException e){}
        return s.toString();
    }
    static String[] command(){
        return Session.WINDOWS?Session.power("[Console]::OutputEncoding=[Text.UTF8Encoding]::new($false);Get-NetConnectionProfile|Where-Object {$_.InterfaceAlias -ne 'vela0'}|ForEach-Object {$_.Name}").toArray(new String[0])
            :new String[]{"nmcli","-t","-f","TYPE,NAME","connection","show","--active"};
    }
    /** The first Wi-Fi, or else the first cable. Empty when the system does not tell. */
    static String pick(String out,boolean windows){
        String cable="";
        for(String line:out.split("\\R")){
            line=line.trim();if(line.isEmpty())continue;if(windows)return line;
            int i=line.indexOf(':');if(i<0)continue;String type=line.substring(0,i),n=line.substring(i+1).replace("\\:",":").replace("\\\\","\\");
            if(type.contains("wireless"))return n;if(type.contains("ethernet")&&cable.isEmpty())cable=n;
        }
        return cable;
    }
    private static String ask(){
        try{
            Process p=new ProcessBuilder(command()).redirectError(ProcessBuilder.Redirect.DISCARD).start();p.getOutputStream().close();
            String s=new String(p.getInputStream().readAllBytes(),StandardCharsets.UTF_8);if(!p.waitFor(12,TimeUnit.SECONDS)){p.destroyForcibly();return "";}
            return pick(s,Session.WINDOWS);
        }catch(IOException e){return "";}catch(InterruptedException e){Thread.currentThread().interrupt();return "";}
    }
    static void start(App app){if(!started){started=true;app.ui.postDelayed(()->turn(app),1500);}}
    private static void turn(App app){
        if(on(app)&&!asking){
            String now=cards();
            if(!now.equals(seen)){
                seen=now;if(now.isEmpty())name="";
                else{asking=true;Thread t=new Thread(()->{String n=ask();app.ui.post(()->{asking=false;if(!n.isEmpty()&&!n.equals(name)){name=n;act(app);}});},"vela-nets");t.setDaemon(true);t.start();}
            }
        }
        app.ui.postDelayed(()->turn(app),PAUSE);
    }
    static final int NOTHING=0,CONNECT=1,DISCONNECT=2;
    static int decide(boolean known,int state,boolean byRule,boolean homeOff){
        if(!known)return state==App.OFF?CONNECT:NOTHING;
        return homeOff&&byRule&&state!=App.OFF&&state!=App.STOPPING?DISCONNECT:NOTHING;
    }
    private static void act(App app){
        if(app.state==App.OFF)mine=false;
        int what=decide(own(app).contains(name),app.state,mine,app.prefs.getBoolean(OFF,true));
        if(what==CONNECT){
            if(app.busy||app.locked||app.vault.decoy||app.data.current()==null||app.data.current().p.plain)return;
            mine=true;Desk.notifyUser("Незнакомая сеть",name+" · включаю VPN");Desk.toggle();
        }else if(what==DISCONNECT){mine=false;Desk.notifyUser("Своя сеть",name+" · VPN выключен");Desk.toggle();}
    }
    static void panel(Ui ui){
        App app=ui.app;Ui.Sheet s=ui.new Sheet("Незнакомая сеть");boolean on=on(app);
        s.note("Когда компьютер подключается к сети, которой нет в списке своих, Vela сама включает VPN. Если его выключить рукой, до смены сети он не включится. Vela должна работать, хотя бы в фоне.");
        s.item("shield","Включать VPN в незнакомых сетях",Host.tun(app)&&!Session.WINDOWS?"Система может спросить пароль":null,ui.a.primary,on?"check":null,()->{
            app.prefs.edit().putBoolean(ON,!on).apply();seen="";
            if(on){panel(ui);return;}
            Thread t=new Thread(()->{String n=ask();app.ui.post(()->{
                if(n.isEmpty()){app.prefs.edit().putBoolean(ON,false).apply();app.message(Session.WINDOWS?"Windows не сказала имя сети":"Нужен NetworkManager (nmcli)");return;}
                // The network of this moment counts as own: the user sits in it and has just made the rule.
                name=n;seen=cards();if(own(app).isEmpty())app.prefs.edit().putStringSet(OWN,new HashSet<>(Set.of(n))).apply();panel(ui);
            });},"vela-nets");t.setDaemon(true);t.start();
        });
        if(on){
            boolean off=app.prefs.getBoolean(OFF,true);
            s.item("power","Выключать в своей сети","Только если VPN включился по этому правилу",ui.a.primary,off?"check":null,()->{app.prefs.edit().putBoolean(OFF,!off).apply();panel(ui);});
            s.group("Свои сети");Set<String> own=own(app);
            for(String n:own)s.item("globe",n,"Нажми, чтобы убрать",()->{Set<String> next=own(app);next.remove(n);app.prefs.edit().putStringSet(OWN,new HashSet<>(next)).apply();panel(ui);});
            if(!name.isEmpty()&&!own.contains(name))s.item("plus",name,"Сейчас ты в этой сети. Добавить в свои",()->{Set<String> next=own(app);next.add(name);app.prefs.edit().putStringSet(OWN,new HashSet<>(next)).apply();panel(ui);});
            s.note("Своей считай только сеть с паролем: открытую с таким же именем может создать кто угодно.");
        }
        s.show();
    }
}
