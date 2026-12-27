package io.vela.client;

import java.nio.file.*;
import org.json.*;
import static io.vela.client.Profile.*;

public final class LinkCheckIT {
    public static void main(String[] args)throws Exception{
        Benchmark b=new Benchmark(26343,"isolated-test");
        if("config".equals(args[0])){
            JSONObject json=obj("log",obj("loglevel","warning"),"inbounds",arr(),
                "outbounds",arr(obj("protocol","freedom","tag","proxy"),
                    obj("protocol","freedom","tag","stun","settings",obj("redirect","127.0.0.1:3478"))),
                "routing",obj("rules",arr(obj("type","field","network","udp","outboundTag","stun"))));
            Files.writeString(Path.of(args[1]),b.attach(json.toString(),true));
            return;
        }
        try(LinkCheck wrong=new LinkCheck(new Benchmark(26343,"wrong-password"))){
            if(wrong.family(false)>=0||wrong.udp(1400,false)!=null)throw new AssertionError("SOCKS auth");
        }
        try(LinkCheck link=new LinkCheck(b)){
            if(link.family(false)<0||link.family(true)<0)throw new AssertionError("TLS family");
            LinkCheck.Sample s=link.udp(1400,false);
            if(s==null||s.received!=15||s.loss!=6.25||s.jitter<0||s.mtu!=1360)
                throw new AssertionError(s==null?"UDP failed":s.received+" / "+s.mtu);
            System.out.println("PASS authenticated SOCKS, TLS IPv4 + IPv6, UDP 15/16, jitter, MTU 1400 -> 1360");
        }
    }
}
