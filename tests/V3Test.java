package io.vela.client;
import java.nio.file.*;
import java.util.*;
import org.json.*;
import static io.vela.client.Profile.*;
public class V3Test {
    static Profile one(String s)throws Exception{
        Batch b=batch(s);
        if(b.items.size()!=1||b.skipped!=0)throw new AssertionError();
        Profile p=b.items.values().iterator().next();
        if(!p.id.equals(fromVault(p.link).id))throw new AssertionError("round trip");
        System.out.println("PASS "+p.protocol+" "+p.transport);return p;
    }
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    interface Try{void run()throws Exception;}
    static void rejects(Try t){try{t.run();throw new AssertionError("accepted invalid input");}catch(Exception ok){}}
    public static void main(String[] args)throws Exception{
        Path dir=Path.of(args[0]);
        String id="c32fbcfd-31f1-48d0-96d2-8b5a1121da7b";
        String yaml="proxies:\n  - {name: Demo, type: vless, server: example.org, port: 443, uuid: "+id+", tls: true, network: ws, ws-opts: {path: /ws}}\nrules:\n  - MATCH,DIRECT";
        Profile p=one(yaml);if(p.config.contains("MATCH"))throw new AssertionError();
        one(Base64.getEncoder().encodeToString(yaml.getBytes("UTF-8")));
        one("proxies:\n  - name: demo\n    type: trojan\n    server: example.org\n    port: 443\n    password: testpass");
        one(obj("outbounds",arr(obj("type","vless","server","example.org","server_port",443,"uuid",id,"tls",obj("enabled",true)))).toString());
        one(obj("outbounds",arr(obj("protocol","vless","settings",obj("vnext",arr(obj("address","example.org","port",443,"users",arr(obj("id",id))))),"streamSettings",obj("security","tls","network","tcp")))).toString());
        rejects(()->batch(yaml.replace("Demo","&foo Demo")));
        rejects(()->batch(yaml.replace("Demo","!!str Demo")));
        rejects(()->batch(yaml.replace("443","443, port: 442")));
        rejects(()->batch(yaml.replace("tls: true","tls: true, skip-cert-verify: true")));
        if(review(yaml.replace("tls: true","tls: false")).plainCount()!=1)throw new AssertionError("warning");
        Profile any=one("anytls://testpass@127.0.0.1:23491?sni=localhost");
        Bridge bridge=new Bridge();
        JSONObject guard=Session.front(bridge,new Routes("block tcp:23495"));
        Session.mapApp(guard,guard.getJSONObject("route").getJSONArray("rules"),new Bridge(),new Bridge(),"@manual");
        Files.writeString(dir.resolve("manual.json"),guard.toString());
        Benchmark speed=new Benchmark();Files.writeString(dir.resolve("speed.json"),speed.attach(p.config));
        Files.writeString(dir.resolve("any.json"),bridge.tuic(any).toString());
        String ovpn="client\ndev tun\nproto udp\nremote 127.0.0.1 1194\nremote-cert-tls server\n<ca>\n"+Files.readString(dir.resolve("demo.pem"))+"</ca>\n<auth-user-pass>\nuser\npassword\n</auth-user-pass>";
        Profile vpn=one(ovpn);rejects(()->batch(ovpn.replace(Files.readString(dir.resolve("demo.pem")),"/tmp/local.pem\n")));rejects(()->batch(ovpn+"\nup /tmp/script"));rejects(()->batch(ovpn+"\nca /tmp/file"));
        Files.writeString(dir.resolve("openvpn.json"),bridge.tuic(vpn).toString());
        for(String weak:new String[]{"cipher none","data-ciphers NONE","data-ciphers none\nauth none","data-ciphers BF-CBC","auth MD5","auth none"}){
            String text=ovpn+"\n"+weak;rejects(()->batch(text));
            // A vault written by an older version must still open. The profile stays, but cannot start.
            Profile old=fromVault("ovpn://"+Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes("UTF-8")));
            check(old.blocked&&old.tuic==null&&old.host.equals("127.0.0.1"),"weak OpenVPN is usable: "+weak);
        }
        String[][] good={{"data-ciphers aes-256-gcm:NONE:AES-256-CBC","[\"AES-256-GCM\"]"},{"cipher AES-256-CBC\nauth sha256","[\"AES-256-GCM\",\"AES-128-GCM\",\"CHACHA20-POLY1305\"]"},{"data-ciphers ?CHACHA20-POLY1305","[\"CHACHA20-POLY1305\"]"}};
        for(int i=0;i<good.length;i++){
            Profile p2=one(ovpn+"\n"+good[i][0]);JSONObject end=new JSONObject(p2.tuic);
            check(end.getJSONArray("data_ciphers").toString().equals(good[i][1])&&!end.has("cipher"),"OpenVPN ciphers "+end);
            Files.writeString(dir.resolve("openvpn"+i+".json"),bridge.tuic(p2).toString());
        }
        for(int i=0;i<Options.CODES.length;i++)new Routes(Options.preset(i));
        int i=0;
        String locked=new Routes("direct 0.0.0.0/0\ndirect ::/0\ndirect udp:53\ndirect tcp:853")
            .apply(p.config,false,"tls://1.1.1.1",true,true);
        if(locked.contains("\"direct\"")||!new JSONObject(locked).getJSONObject("dns").getBoolean("disableFallback"))
            throw new AssertionError("guarded routing");
        Files.writeString(dir.resolve("guarded-dot.json"),locked);
        for(String dns:new String[]{Options.DOH,Options.ADS,"tls://1.1.1.1"}){
            Files.writeString(dir.resolve("dns"+i+".json"),new Routes("").apply(p.config,false,dns));
            Files.writeString(dir.resolve("ddns"+i+++".json"),Session.front(bridge,new Routes("")).put("dns",Options.desktopDns(dns)).toString());
        }
        for(String x:new String[]{"http://bad","tls://user@test","tls://host/path","https://test?key=1","tls://server:0"})rejects(()->Options.dns(x));
        if(!Options.usage("upload=536870912; download=536870912; total=2147483648; expire=1800000000").startsWith("1.00 / 2.00"))throw new AssertionError();
        Options.Journal log=new Options.Journal();for(int k=0;k<100;k++)log.add(Options.Event.HOLD);
        if(log.dump().split("\n").length!=64)throw new AssertionError();log.clear();
        String pwd="test example example";byte[] data=yaml.getBytes("UTF-8");
        byte[] sealed=Options.Backup.seal(data,pwd.toCharArray());
        if(!Arrays.equals(data,Options.Backup.open(sealed,pwd.toCharArray())))throw new AssertionError();
        rejects(()->Options.Backup.open(sealed,"somethingelse".toCharArray()));
        sealed[40]^=1;rejects(()->Options.Backup.open(sealed,pwd.toCharArray()));
        System.out.println("PASS import controls, quotas, journal, presets, DNS, encrypted backups");
    }
}
