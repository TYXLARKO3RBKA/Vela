package io.vela.client;
import java.nio.file.*;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
public class SmartTest {
    static void check(boolean test){if(!test)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        Routes r=new Routes("vpn api.example.org\ndirect example.org\nblock 10.1.0.0/16\nblock udp:443\ndirect fc00::/7");
        check(r.preview("API.example.org").startsWith("№ 1"));
        check(r.preview("b.example.org").startsWith("№ 2"));
        check(!r.preview("badexample.org").startsWith("№"));
        check(r.preview("10.1.255.255").startsWith("№ 3"));
        check(!r.preview("10.2.0.0").startsWith("№"));
        check(r.preview("udp:443").startsWith("№ 4"));
        check(r.preview("fd00::7").startsWith("№ 5"));
        for(int i=0;i<Routes.PACKS.length;i++){String v=Routes.appendPack("",i);check(v.equals(Routes.appendPack(v,i)));}
        Options.Quality q=new Options.Quality();q.add("a",10);q.add("a",-1);q.add("a",10);
        check(q.score("a",10)>q.score("b",60));
        for(int i=0;i<15;i++)q.add("a",11);
        check(q.score("a",11)==11&&q.samples.get("a").size()==12);
        check(Options.usage("total=100;download=95;expire=1").contains("≤10%"));
        String url="vless://demo@east.example.org:443?security=tls&type=xhttp&extra=";
        String valid="{\"xmux\":{\"maxConcurrency\":\"4-8\",\"hKeepAlivePeriod\":45}}";
        Profile profile=Profile.parse(url+URLEncoder.encode(valid,StandardCharsets.UTF_8));
        check(profile.config.contains("maxConcurrency"));
        Files.writeString(Path.of(args[0]),profile.config);
        for(String bad:new String[]{"0-8","4-2","8-129"})try{
            Profile.parse(url+URLEncoder.encode(valid.replace("4-8",bad),StandardCharsets.UTF_8));throw new AssertionError();
        }catch(Profile.Problem expected){}
        System.out.println("PASS routes, packs, quality, quota and XMUX");
    }
}
