package io.vela.client;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

public class ProfilesTest {
    static String b64(String text){return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));}
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args) throws Exception {
        String id="ecabc912-0d1d-457e-b15f-6cec016a6944";
        String v="vless://"+id+"@example.org:443?";
        String[] cases={
            v+"security=reality&flow=xtls-rprx-vision&sni=example.com&pbk=F4imZOXKYrJNhZX0ifNCV0iVQLD_TFjsdYY4n3T6dy0&sid=12345678&fp=chrome#North%20Bay",
            v+"type=ws&path=%2Fws%3Fed%3D2048&host=example.com&security=tls&sni=example.com&alpn=http%2F1.1",
            v+"type=grpc&security=tls&serviceName=tunnel&mode=multi",
            v+"type=xhttp&path=%2Fx&mode=auto&security=tls#United+Kingdom",
            v+"type=httpupgrade&security=tls&path=%2Fhello",
            "trojan://p%40ss+word@[2001:db8::1]:443?sni=example.com#Test",
            "vmess://"+b64(Profile.obj("add","example.com","id",id,"port",443,"net","ws","path","/","tls","tls","ps","Тест").toString()),
            "ss://"+b64("aes-256-gcm:password")+"@example.com:8388#Demo",
            "ss://"+b64("chacha20-ietf-poly1305:password@example.com:8388"),
            "hy2://password@example.com?sni=example.com",
            "vless://"+id+"@10.0.2.2:18765?security=tls&type=tcp&encryption=none#Vela",
            v+"security=tls&type=tcp&headerType=http&path=%2Fa%2C%2Fb&host=first.example.org%3A443%2Csecond.example.org&sni=certificate.example.org#TCP",
            v+"type=raw&headerType=HTTP&security=reality&sni=example.com&pbk=F4imZOXKYrJNhZX0ifNCV0iVQLD_TFjsdYY4n3T6dy0&sid=12345678&fp=chrome&host=example.org&path=%2Fservice",
            "vmess://"+b64(Profile.obj("add","example.org","id",id,"port",443,"net","tcp","type","http","host","example.org","path","/","tls","tls").toString()),
            "trojan://demo@example.org:443?security=tls&headerType=http",
            v+"security=tls&flow=xtls-rprx-vision&encryption=none&headerType=http&host=first.example.org%3A443,second.example.org&sni=certificate.example.org&path=%2Fa#Both",
            v+"security=reality&type=raw&flow=xtls-rprx-vision-udp443&headerType=HTTP&sni=example.com&pbk=F4imZOXKYrJNhZX0ifNCV0iVQLD_TFjsdYY4n3T6dy0&sid=12345678&fp=chrome&host=example.org&path=%2Fservice"
        };
        int n=0;
        for(String link:cases){
            Profile p=Profile.parse(link);
            if(n==0)check("North Bay".equals(p.label));
            if(n==15||n==16){
                check(p.mode==Profile.Mode.VISION&&!p.blocked&&p.link.equals(link));
                Profile alt=p.withMode(Profile.Mode.HTTP);
                check(alt.id.equals(p.id)&&alt.link.equals(link)&&alt.mode==Profile.Mode.HTTP&&!alt.blocked);
                JSONObject out=new JSONObject(p.config).getJSONArray("outbounds").getJSONObject(0);
                JSONObject other=new JSONObject(alt.config).getJSONArray("outbounds").getJSONObject(0);
                JSONObject stream=out.getJSONObject("streamSettings"),altStream=other.getJSONObject("streamSettings");
                check(!stream.has("tcpSettings")&&altStream.has("tcpSettings"));
                check(out.getJSONObject("settings").getString("flow").equals(n==15?"xtls-rprx-vision":"xtls-rprx-vision-udp443"));
                check(other.getJSONObject("settings").getString("flow").isEmpty());
                String key=n==15?"tlsSettings":"realitySettings";
                check(stream.getJSONObject(key).similar(altStream.getJSONObject(key)));
                check(stream.getJSONObject(key).getString("serverName").equals(n==15?"certificate.example.org":"example.com"));
                check(!stream.getJSONObject(key).optBoolean("allowInsecure",false));
                check(new JSONObject(Profile.fromVault(link,true).config).similar(new JSONObject(alt.config)));
                check(new JSONObject(alt.withMode(Profile.Mode.VISION).config).similar(new JSONObject(p.config)));
                if(args.length>0)Files.write(Paths.get(args[0],"test"+(n+2)+".json"),alt.config.getBytes(StandardCharsets.UTF_8));
            }else if(n>=11){
                JSONObject stream=new JSONObject(p.config).getJSONArray("outbounds").getJSONObject(0).getJSONObject("streamSettings");
                JSONObject h=stream.getJSONObject("tcpSettings").getJSONObject("header");
                check("http".equals(h.getString("type"))&&p.transport.contains(Profile.HTTP_TCP));
                JSONObject r=h.getJSONObject("request");
                check(Profile.fromVault(p.link).id.equals(p.id)&&!p.blocked);
                if(n==11){
                    check("certificate.example.org".equals(stream.getJSONObject("tlsSettings").getString("serverName")));
                    check(r.getJSONArray("path").getString(1).equals("/b"));
                    check(r.getJSONObject("headers").getJSONArray("Host").getString(0).equals("first.example.org:443"));
                    check(r.getJSONObject("headers").getJSONArray("Host").getString(1).equals("second.example.org"));
                }
                if(n==14)check("/".equals(r.getJSONArray("path").getString(0))&&"example.org".equals(r.getJSONObject("headers").getJSONArray("Host").getString(0)));
            }
            if(n==5) check("p@ss+word".equals(new JSONObject(p.config).getJSONArray("outbounds").getJSONObject(0).getJSONObject("settings").getString("password")));
            if(args.length>0)Files.write(Paths.get(args[0],"test"+n+".json"),p.config.getBytes(StandardCharsets.UTF_8));
            n++;
        }
        check(Profile.batch(b64(String.join("\n",cases)+"\ninvalid\n"+cases[0])).items.size()==n);
        for(String bad:new String[]{"&host=a%0d%0aB%3Ac","&host=broken.host%3A0","&host=wrong%40remote",
          "&host=a%2C%2Cb","&path=%2F%2Fremote","&path=%2F%250aCookie%3A","&path=%2F%0d%0a",
          "&headerType=http","&allowInsecure=true","&path=%2Fa%20b","&flow=bogus",
          "&flow=xtls-rprx-vision&allowInsecure=true","&flow=xtls-rprx-vision&host=abc%0d%0aevil",
          "&flow=xtls-rprx-vision&encryption=unknown"}){
            try{Profile.parse(v+"security=tls&headerType=http"+bad);throw new AssertionError("bad TCP field");}
            catch(Profile.Problem expected){}
        }
        try{Profile.parse(v+"security=tls&headerType=bogus");throw new AssertionError("unknown header");}
        catch(Profile.Problem expected){check(Profile.UNKNOWN_HEADER.equals(expected.getMessage()));}
        for(String sec:new String[]{"tls","none"}){
            StringBuilder feed=new StringBuilder(cases[3]);
            for(int i=0;i<4;i++)feed.append('\n').append(v).append("security=none&type=tcp&path=/raw").append(i);
            for(int i=0;i<9;i++)feed.append('\n').append(v).append("security=").append(sec).append("&type=tcp&headerType=http&path=/local").append(i);
            Profile.Batch b=Profile.batch(b64(feed.toString()));
            Profile.Report report=Profile.Report.restore(b.report(b.items.size()).json());
            check(report.saved+report.skipped()==14);
            if(sec.equals("tls"))check(report.saved==10&&report.acceptedHttp==9&&b.blocked==4);
            else check(report.saved==1&&report.reasons.get(Profile.CLEAR_HTTP)==9&&b.blocked==13);
            System.out.println("14-entry input "+sec+", accepted "+report.saved+", protected TCP + HTTP "+report.acceptedHttp+", refused "+report.skipped());
        }
        String both="&headerType=http&flow=xtls-rprx-vision";
        StringBuilder feed=new StringBuilder(cases[3]);
        for(int i=0;i<4;i++)feed.append('\n').append(v).append("security=none&type=tcp&path=/raw").append(i);
        for(int i=0;i<9;i++)feed.append('\n').append(v).append(i%2==0?"security=tls":"security=reality&sni=example.com&pbk=F4imZOXKYrJNhZX0ifNCV0iVQLD_TFjsdYY4n3T6dy0&sid=1234").append(both).append("&path=/a").append(i);
        Profile.Batch corrected=Profile.batch(b64(feed.toString()));
        Profile.Report r=Profile.Report.restore(corrected.report(corrected.items.size()).json());
        check(r.saved==10&&r.skipped()==4&&r.compatible==9&&r.acceptedHttp==0&&corrected.blocked==4);
        System.out.println("14-entry input Vision + HTTP: accepted "+r.saved+", switchable "+r.compatible+", refused "+r.skipped());
        check(Profile.parse(v+"security=none"+both+"&encryption=mlkem768x25519plus.native.1rtt.F4imZOXKYrJNhZX0ifNCV0iVQLD_TFjsdYY4n3T6dy0").mode==Profile.Mode.ORIGINAL);
        check(Profile.fromVault(v+"security=none"+both,true).blocked);
        check(Profile.fromVault(cases[11],true).mode==Profile.Mode.ORIGINAL);
        String twin=cases[3].replace("United+Kingdom","Other");
        Profile.Batch multi=Profile.batch(cases[3]+"\n"+twin+"\n"+cases[3]+"\n"+twin);
        check(multi.shared==1&&multi.items.size()==2&&multi.skipped==2);
        check(multi.missing.get(0).index==3&&multi.missing.get(1).label.equals("Other"));
        String source=feed.substring(0,feed.lastIndexOf("\n"))+"\n"+cases[3];
        Profile.Batch exact=Profile.batch(b64(source));
        Profile.Report result=exact.report(exact.items.size());
        check(result.saved==9&&result.skipped()==5&&exact.blocked==4&&result.compatible==8);
        check(result.missing.size()==5&&result.missing.get(0).candidate!=null&&result.missing.get(4).candidate==null);
        check(result.missing.get(0).candidate.transport.contains("TLS"));
        check(!result.json().toString().contains(id)&&Profile.Report.restore(result.json()).missing.isEmpty());
        System.out.println("14-entry regression: 9 saved, 8 switchable, 4 blocked, 1 exact duplicate");
        Profile tls=Profile.protectedCandidate(v+"security=none&type=tcp&host=other.example.org#Test");
        Profile real=Profile.protectedCandidate(cases[0].replace("security=reality","security=none"));
        check(tls!=null&&tls.host.equals("example.org")&&tls.port==443&&!tls.blocked&&tls.label.equals("Test"));
        JSONObject protectedStream=new JSONObject(tls.config).getJSONArray("outbounds").getJSONObject(0).getJSONObject("streamSettings");
        check(protectedStream.getJSONObject("tlsSettings").getString("serverName").equals("example.org"));
        check(real!=null&&real.transport.contains("REALITY")&&real.host.equals("example.org"));
        check(Profile.parse(real.link).id.equals(real.id));
        check(Profile.protectedCandidate(v+"security=none&pbk=&sid=&sni=&type=tcp").transport.contains("TLS"));
        for(String bad:new String[]{"&allowInsecure=true","&security=none","&encryption=unknown","&pbk=bad","&sid=1234","&sni=host%0d",
            "&type=unknown","&tls=0","&unknown=1","&sni=one.example.org&serverName=two.example.org"})
            check(Profile.protectedCandidate(v+"security=none"+bad)==null);
        for(String addr:new String[]{"127.0.0.1","127.1","[::1]","[fe80::1]","10.0.0.1","0.0.0.0","192.168.1.1","169.254.169.254","localhost","site.local","100.64.1.1"})
            check(Profile.protectedCandidate(v.replace("example.org",addr)+"security=none")==null);
        check(Profile.protectedCandidate(v.replace(id,"00000000-0000-0000-0000-000000000000")+"security=none")==null);
        if(args.length>0){
            Files.write(Paths.get(args[0],"test19.json"),tls.config.getBytes(StandardCharsets.UTF_8));
            Files.write(Paths.get(args[0],"test20.json"),real.config.getBytes(StandardCharsets.UTF_8));
        }
        for(String wrong:new String[]{"",v+"security=none",v+"security=none"+both,v+"security=reality&pbk=bad"+both,v+"security=tls&allowInsecure=1",v+"security=reality&pbk=bad","hy2://x@example.com:65536","file:///tmp/x","http://example.org","ss://bad","{bad}","vless://key@example.com:0?security=tls"}){
            try {Profile.batch(wrong); throw new AssertionError("Invalid input accepted");}catch(Exception expected){}
        }
        for(String addr:new String[]{"localhost","127.0.0.1","[::1]","10.1.1.1","192.168.10.5","172.16.0.1","demo.example.org"}){
            for(String scheme:new String[]{"vless","trojan"}){
                String plain=scheme+"://demo@"+addr+":443?security=none#Old";
                try{Profile.parse(plain);throw new AssertionError("plain allowed");}catch(Profile.Problem expected){}
                Profile stored=Profile.fromVault(plain);
                check(stored.blocked&&stored.config.isEmpty());
                Profile.Batch mixed=Profile.batch(b64(plain+"\n"+cases[0]));
                check(mixed.blocked==1&&mixed.skipped==1&&mixed.items.size()==1);
                try{Profile.batch(plain);throw new AssertionError("plain batch");}catch(Profile.Problem expected){}
            }
        }
        for(String missing:new String[]{"NONE","other","mlkem768x25519plus.native.1rtt.","mlkem768x25519plus.native.1rtt.12-0-0"}){
            try{Profile.parse(v+"security=none&encryption="+missing);throw new AssertionError("unknown encryption");}
            catch(Profile.Problem expected){}
        }
        check(!Profile.parse(v+"security=none&encryption=mlkem768x25519plus.native.1rtt.F4imZOXKYrJNhZX0ifNCV0iVQLD_TFjsdYY4n3T6dy0").blocked);
        System.out.println("OK — local and public protection checks, old profiles disabled, mixed feeds filtered.");
        System.out.println("OK — "+(n+4)+" generated configurations, rejected invalid samples, deduplicated base64 feed.");
    }
}
