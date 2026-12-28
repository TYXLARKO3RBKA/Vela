package io.vela.client;

import java.io.File;
import java.nio.file.*;
import org.json.*;

/** Writes the configurations of the desktop session. The cores then only parse them, nothing is started. */
public final class Configs {
    static Path out;static int n;
    static void write(String name,String text)throws Exception{Files.writeString(out.resolve(name+".json"),text);n++;}
    public static void main(String[] a)throws Exception{
        out=Path.of(a[0]);Files.createDirectories(out);
        String id="3b1f7c5a-0000-4000-8000-000000000001",key="0123456789abcdefghijklmnopqrstuvwxyzABCDEFG";
        JSONObject base=Checks.setup();
        write("box-front-plain",Checks.front(base).toString());
        write("box-front-guard",Checks.front(Checks.setup().put("guard",true).put("rules","direct example.com\nblock 10.0.0.0/8\nvpn tcp:22")).toString());
        write("box-front-apps",Checks.front(Checks.setup().put("access",true).put("mtu",1280).put("ip",1).put("dns","tls://1.1.1.1").put("except",new JSONArray("[\"firefox\",\"Телеграм\"]")).put("apps",new JSONObject("{\"steam\":1,\"mpv\":2}"))).toString());
        write("box-front-lists",Checks.front(Checks.setup().put("rules","direct geosite:category-ru\ndirect geoip:ru\nblock geosite:category-ads-all\ndirect geoip:private")).toString());
        write("box-front-lists-guard",Checks.front(Checks.setup().put("guard",true).put("rules","direct geosite:category-ru\ndirect geoip:ru\nblock geosite:category-ads-all\ndirect geoip:private")).toString());
        write("box-front-only",Checks.front(Checks.setup().put("ip",2).put("only",new JSONArray("[\"chrome.exe\"]"))).toString());
        String[][] links={
            {"reality","vless://"+id+"@s1.example.org:443?type=tcp&security=reality&flow=xtls-rprx-vision&sni=www.example.org&fp=chrome&pbk="+key+"&sid=0123#a"},
            {"ws","vless://"+id+"@s2.example.org:443?type=ws&security=tls&sni=s2.example.org&path=%2Fw&host=s2.example.org#b"},
            {"xhttp","vless://"+id+"@s2.example.org:443?type=xhttp&security=tls&sni=s2.example.org&path=%2Fx#c"},
            {"trojan","trojan://secretsecret@s3.example.org:443?security=tls&sni=s3.example.org#d"},
            {"ss","ss://Y2hhY2hhMjAtaWV0Zi1wb2x5MTMwNTpzZWNyZXRzZWNyZXQ=@s4.example.org:8388#e"},
            {"hy2","hysteria2://secretsecret@s5.example.org:443?sni=s5.example.org#f"},
            {"tuic","tuic://"+id+":secret@s6.example.org:443?sni=s6.example.org&alpn=h3&congestion_control=bbr#g"},
            {"anytls","anytls://secretsecret@s7.example.org:443?sni=s7.example.org#h"}};
        Profile first=Profile.fromVault(links[0][1],false);
        write("xray-proxy-lists",ProxyLine.local(new Routes("direct geosite:category-ru\ndirect geoip:ru\nblock geosite:category-ads-all\ndirect geoip:private").apply(first.config,false,""),new Bridge(),new Benchmark(),"secretsecret"));
        for(String[] l:links){
            Profile p;try{p=Profile.fromVault(l[1],false);}catch(Exception e){System.out.println("SKIP "+l[0]+" "+e.getMessage());continue;}
            Bridge b=new Bridge();String kind=p.tuic==null?"xray":"box";
            write(kind+"-worker-"+l[0],Keeper.worker(p,null,b,"203.0.113.7","lo",true).toString());
            if(p.tuic!=null){write("box-side-"+l[0],new Bridge().tuic(p,"203.0.113.7",true).toString());write("xray-proxy-"+l[0],ProxyLine.local(new Bridge().android(),new Bridge(),new Benchmark()));continue;}
            write("xray-proxy-"+l[0],ProxyLine.local(p.config,new Bridge(),new Benchmark()));
            if(p!=first&&!p.id.equals(first.id)&&l[0].matches("ws|trojan"))write("xray-chain-"+l[0],Keeper.worker(p,first,new Bridge(),"203.0.113.7","lo",true).toString());
        }
        System.out.println("configurations "+n);System.exit(0);
    }
}
