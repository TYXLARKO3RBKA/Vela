package io.vela.client;

import org.json.*;
import java.nio.file.*;
import static io.vela.client.Profile.*;

public class RoutesTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        String raw="tuic://ecabc912-0d1d-457e-b15f-6cec016a6944:p%40ss%3Aword@127.0.0.1:23491?sni=localhost&alpn=h3&congestion_control=bbr#demo";
        Profile p=batch(raw).items.values().iterator().next();
        check(fromVault(raw).id.equals(p.id)&&!p.blocked&&p.protocol.equals("TUIC"));
        check(new JSONObject(p.tuic).getString("password").equals("p@ss:word"));
        for(String bad:new String[]{"&insecure=1","&allowInsecure=true","&version=4","&security=none","&zero_rtt_handshake=true","&udp_relay_mode=other"}){
            try{parse(before(raw,"#")+bad);throw new AssertionError(bad);}catch(Problem correct){}
        }
        for(String bad:new String[]{"direct *","vpn .","block 300.1.1.1","direct ::/129","direct 10.1.1.1/33","block udp:65536","vpn tcp:0","direct hostname/path","direct example.org a"}){
            try{new Routes(bad);throw new AssertionError(bad);}catch(Problem correct){}
        }
        Routes routes=new Routes("vpn api.example.org\ndirect example.org\nblock 203.0.113.0/24\nblock udp:443\nblock 2001:db8::/32\nblock tcp:23495");
        Bridge b=new Bridge();
        JSONObject mobile=new JSONObject(routes.apply(b.android()));
        check(mobile.getJSONArray("outbounds").getJSONObject(0).getString("tag").equals("proxy"));
        check(mobile.getJSONObject("routing").getJSONArray("rules").length()==6);
        Path dir=Path.of(args[0]);
        String list=Routes.change("# saved",-1,Routes.make(1,"https://www.example.org/page"),false);
        check(list.equals("# saved\ndirect www.example.org"));
        list=Routes.change(list,-1,Routes.make(2,"tcp:80"),false);
        check(Routes.rows(list).size()==2&&Routes.change(list,1,"",false).equals("# saved\ndirect www.example.org"));
        check(Routes.change(list,1,"vpn example.org",true).startsWith("vpn example.org"));
        for(String invalid:new String[]{"#bad","www.example.org\nblock example.org","127.0.0.1/99"}){
            try{Routes.make(0,invalid);throw new AssertionError();}catch(Problem correct){}
        }
        String demo="vless://ecabc912-0d1d-457e-b15f-6cec016a6944@127.0.0.1:23492?security=none&encryption=none";
        Profile open=Profile.withConsent(demo);
        check(open.plain&&!open.blocked&&!open.suitableForAccess());
        check(Profile.parse(demo.replace("security=none","security=tls")).suitableForAccess());
        check(Profile.fromVault(demo).blocked);
        Files.writeString(dir.resolve("open.json"),open.config);
        Files.writeString(dir.resolve("access.json"),new Routes("").apply(b.android(),true));
        Files.writeString(dir.resolve("guardAccess.json"),Session.front(b,routes,true).toString());
        Files.writeString(dir.resolve("mobile.json"),mobile.toString());
        Files.writeString(dir.resolve("box.json"),b.tuic(p).toString());
        Files.writeString(dir.resolve("guard.json"),Session.front(b,routes).toString());
        Files.writeString(dir.resolve("tuic.json"),Session.worker(p,b,"127.0.0.1","lo").toString());
        for(String scheme:new String[]{"ss://aes-128-gcm:demo@127.0.0.1:23492","trojan://demo@localhost:443","https+proxy://bob:demo@localhost:443","socks5s://bob:demo@localhost:443"}){
            Profile srv=parse(scheme);
            Files.writeString(dir.resolve(srv.protocol+".json"),Session.worker(srv,b,"127.0.0.1","lo").toString());
        }
        System.out.println("OK — TUIC, policy, invalid input, storage, desktop workers");
    }
}
