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
    private static String seen="";private static Net net=Net.NONE;private static boolean started,asking,mine;
    private Nets(){}
    static boolean on(App app){return app.prefs.getBoolean(ON,false);}
    static Set<String> own(App app){return new TreeSet<>(app.prefs.getStringSet(OWN,Collections.emptySet()));}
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
    /** A network as it was met. A name alone proves nothing: many networks share one, and anybody can copy it. */
    static final class Net {
        static final Net NONE=new Net("","","",false);
        final String name,id,mac;final boolean open;
        Net(String name,String id,String mac,boolean open){this.name=name.replaceAll("\\s+"," ").trim();this.id=id;this.mac=mac.toLowerCase(Locale.ROOT).replace('-',':');this.open=open;}
        /** The saved form: the name and a hash of the saved connection with the card of the router. Empty when it must not be trusted. */
        String key(){
            if(name.isEmpty()||id.isEmpty()||open||!real(mac))return "";
            try{return name+"\n"+UpdateCheck.hex(java.security.MessageDigest.getInstance("SHA-256").digest((id+"|"+mac).getBytes(StandardCharsets.UTF_8)));}
            catch(java.security.GeneralSecurityException e){return "";}
        }
        boolean same(Net n){return name.equals(n.name)&&id.equals(n.id)&&mac.equals(n.mac)&&open==n.open;}
    }
    static boolean real(String mac){return mac.matches("([0-9a-f]{2}:){5}[0-9a-f]{2}")&&!mac.equals("00:00:00:00:00:00")&&!mac.equals("ff:ff:ff:ff:ff:ff");}
    static boolean known(Set<String> own,Net n){String k=n.key();return !k.isEmpty()&&own.contains(k);}
    static String title(String saved){int i=saved.indexOf('\n');return i<0?saved:saved.substring(0,i);}
    /** Windows: name, number of the saved network and card of the router, a line each, for the card that leads to the internet. */
    static String[] command(){
        return Session.WINDOWS?Session.power("[Console]::OutputEncoding=[Text.UTF8Encoding]::new($false);"
            +"$r=Get-NetRoute -DestinationPrefix '0.0.0.0/0' -ErrorAction SilentlyContinue|Where-Object {$_.InterfaceAlias -ne 'vela0' -and $_.NextHop -ne '0.0.0.0'}|Sort-Object {$_.RouteMetric+$_.InterfaceMetric}|Select-Object -First 1;"
            +"$p=$null;if($r){$p=Get-NetConnectionProfile -InterfaceIndex $r.InterfaceIndex -ErrorAction SilentlyContinue|Select-Object -First 1};"
            +"if(!$p){$r=$null;$p=Get-NetConnectionProfile|Where-Object {$_.InterfaceAlias -ne 'vela0'}|Select-Object -First 1};"
            +"$m='';if($r){for($i=0;$i -lt 4 -and !$m;$i++){if($i){Start-Sleep -Milliseconds 700};"
            +"$m=(Get-NetNeighbor -InterfaceIndex $r.InterfaceIndex -IPAddress $r.NextHop -ErrorAction SilentlyContinue|Where-Object {$_.LinkLayerAddress -and $_.LinkLayerAddress -notmatch '^(00-){5}00$'}|Select-Object -First 1).LinkLayerAddress}};"
            +"if($p){$p.Name;[string]$p.InstanceID;[string]$m}").toArray(new String[0])
            :new String[]{"nmcli","-t","-f","TYPE,UUID,DEVICE,NAME","connection","show","--active"};
    }
    static Net windows(String out){
        String[] l=out.strip().split("\\R");return l[0].isBlank()?Net.NONE:new Net(l[0],l.length>1?l[1].trim():"",l.length>2?l[2].trim():"",false);
    }
    /** Card and address of the router on the way to the internet: {"wlan0","192.168.0.1"}. Tunnels have no router. */
    static String[] gateway(List<String> routes){
        String[] best=null;long least=Long.MAX_VALUE;
        for(String line:routes){
            String[] f=line.trim().split("\\s+");
            if(f.length<8||!f[1].equals("00000000")||!f[7].equals("00000000")||!f[2].matches("[0-9A-Fa-f]{8}")||f[2].equals("00000000")||f[0].equals("vela0"))continue;
            long g=Long.parseLong(f[2],16),metric;try{metric=Long.parseLong(f[6]);}catch(NumberFormatException e){continue;}
            if(metric<least){least=metric;best=new String[]{f[0],(g&255)+"."+(g>>8&255)+"."+(g>>16&255)+"."+(g>>24&255)};}
        }
        return best;
    }
    static String mac(List<String> arp,String[] way){
        if(way!=null)for(String line:arp){String[] f=line.trim().split("\\s+");if(f.length>=6&&f[0].equals(way[1])&&f[5].equals(way[0])&&real(f[3].toLowerCase(Locale.ROOT)))return f[3].toLowerCase(Locale.ROOT);}
        return "";
    }
    /** {type, uuid, card, name} of the connection that leads to the internet, or else the first Wi-Fi or cable. */
    static String[] pick(String out,String card){
        String[] wifi=null,cable=null;
        for(String line:out.split("\\R")){
            String[] f=line.trim().split(":",4);if(f.length<4)continue;
            f[3]=f[3].replace("\\:",":").replace("\\\\","\\");
            if(f[2].equals(card))return f;
            if(f[0].contains("wireless")&&wifi==null)wifi=f;if(f[0].contains("ethernet")&&cable==null)cable=f;
        }
        return wifi!=null?wifi:cable;
    }
    /** Only these prove that the other side knows the password. WEP, OWE and open networks do not. */
    static boolean secured(String how){return how.trim().matches("wpa-psk|sae|wpa-eap|wpa-eap-suite-b-192");}
    private static List<String> lines(String file){try{return java.nio.file.Files.readAllLines(java.nio.file.Path.of(file));}catch(IOException|UncheckedIOException e){return List.of();}}
    private static String router(){return Session.WINDOWS?"":mac(lines("/proc/net/arp"),gateway(lines("/proc/net/route")));}
    private static String run(String... command){
        try{
            Process p=new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();p.getOutputStream().close();
            String s=new String(p.getInputStream().readAllBytes(),StandardCharsets.UTF_8);if(!p.waitFor(12,TimeUnit.SECONDS)){p.destroyForcibly();return "";}
            return s;
        }catch(IOException e){return "";}catch(InterruptedException e){Thread.currentThread().interrupt();return "";}
    }
    private static Net ask(){
        if(Session.WINDOWS)return windows(run(command()));
        String[] way=gateway(lines("/proc/net/route")),c=pick(run(command()),way==null?"":way[0]);if(c==null)return Net.NONE;
        String mac="";
        // Right after a change the system may not know the router yet. A packet to it makes the system ask.
        if(way!=null&&way[0].equals(c[2]))for(int i=0;i<4&&mac.isEmpty();i++){
            if(i>0)try{
                try(DatagramSocket s=new DatagramSocket()){s.send(new DatagramPacket(new byte[1],1,InetAddress.getByName(way[1]),9));}catch(IOException e){}
                Thread.sleep(500);
            }catch(InterruptedException e){Thread.currentThread().interrupt();break;}
            mac=mac(lines("/proc/net/arp"),way);
        }
        boolean open=c[0].contains("wireless")&&!secured(run("nmcli","-g","802-11-wireless-security.key-mgmt","connection","show",c[1]));
        return new Net(c[3],c[1],mac,open);
    }
    static void start(App app){if(!started){started=true;app.ui.postDelayed(()->turn(app),1500);}}
    private static void turn(App app){
        if(on(app)&&!asking){
            // Another router behind the same address is another network.
            String now=cards(),mac=router();
            if(!now.equals(seen)||!mac.isEmpty()&&!net.mac.isEmpty()&&!mac.equals(net.mac)){
                seen=now;if(now.isEmpty())net=Net.NONE;
                else{asking=true;Thread t=new Thread(()->{Net n=ask();app.ui.post(()->{asking=false;if(!n.name.isEmpty()&&!n.same(net)){net=n;act(app);}});},"vela-nets");t.setDaemon(true);t.start();}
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
        int what=decide(known(own(app),net),app.state,mine,app.prefs.getBoolean(OFF,true));
        if(what==CONNECT){
            if(app.busy||app.locked||app.vault.decoy||app.data.current()==null||app.data.current().p.plain)return;
            mine=true;Desk.notifyUser("Незнакомая сеть",net.name+" · включаю VPN");Desk.toggle();
        }else if(what==DISCONNECT){mine=false;Desk.notifyUser("Своя сеть",net.name+" · VPN выключен");Desk.toggle();}
    }
    static void panel(Ui ui){
        App app=ui.app;Ui.Sheet s=ui.new Sheet("Незнакомая сеть");boolean on=on(app);
        s.note("Когда компьютер подключается к сети, которой нет в списке своих, Vela сама включает VPN. Если его выключить рукой, до смены сети он не включится. Vela должна работать, хотя бы в фоне.");
        s.item("shield","Включать VPN в незнакомых сетях",Host.tun(app)&&!Session.WINDOWS?"Система может спросить пароль":null,ui.a.primary,on?"check":null,()->{
            app.prefs.edit().putBoolean(ON,!on).apply();seen="";
            if(on){panel(ui);return;}
            Thread t=new Thread(()->{Net n=ask();app.ui.post(()->{
                if(n.name.isEmpty()){app.prefs.edit().putBoolean(ON,false).apply();app.message(Session.WINDOWS?"Windows не сказала имя сети":"Нужен NetworkManager (nmcli)");return;}
                // The network of this moment counts as own: the user sits in it and has just made the rule.
                net=n;seen=cards();if(own(app).isEmpty()&&!n.key().isEmpty())app.prefs.edit().putStringSet(OWN,new HashSet<>(Set.of(n.key()))).apply();panel(ui);
            });},"vela-nets");t.setDaemon(true);t.start();
        });
        if(on){
            boolean off=app.prefs.getBoolean(OFF,true);
            s.item("power","Выключать в своей сети","Только если VPN включился по этому правилу",ui.a.primary,off?"check":null,()->{app.prefs.edit().putBoolean(OFF,!off).apply();panel(ui);});
            s.group("Свои сети");Set<String> own=own(app);
            for(String n:own)s.item("globe",title(n),n.indexOf('\n')<0?"Запомнена только по имени. Убери её и добавь заново":"Нажми, чтобы убрать",()->{Set<String> next=own(app);next.remove(n);app.prefs.edit().putStringSet(OWN,new HashSet<>(next)).apply();panel(ui);});
            String key=net.key();
            if(!key.isEmpty()&&!own.contains(key))s.item("plus",net.name,"Сейчас ты в этой сети. Добавить в свои",()->{Set<String> next=own(app);next.add(key);app.prefs.edit().putStringSet(OWN,new HashSet<>(next)).apply();panel(ui);});
            else if(key.isEmpty()&&!net.name.isEmpty())s.note(net.open?"Сейчас ты в открытой сети. Добавить её в свои нельзя.":"Не удалось узнать роутер этой сети, поэтому добавить её в свои нельзя.");
            s.note("Vela узнаёт свою сеть по имени, сохранённому подключению и роутеру. После замены роутера добавь её заново. Своей считай только сеть с паролем.");
        }
        s.show();
    }
}
