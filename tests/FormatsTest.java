package io.vela.client;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
public final class FormatsTest {
  static void check(boolean ok){if(!ok)throw new AssertionError();}
  public static void main(String[] args)throws Exception{
    byte[] demo=new byte[32];Arrays.fill(demo,(byte)10);
    String secret=Base64.getEncoder().encodeToString(demo);
    Arrays.fill(demo,(byte)15);
    String pub=Base64.getEncoder().encodeToString(demo);
    String wg="wireguard://"+secret+"@example.org:55555?publickey="+pub+"&address=10.4.4.2/32";
    String source="[Interface]\nPrivateKey = "+secret+"\nAddress = 10.4.4.2/32\n[Peer]\nPublicKey = "+pub+"\nEndpoint = example.org:55555\nAllowedIPs = 0.0.0.0/0, ::/0";
    String v="vless://c32fbcfd-31f1-48d0-96d2-8b5a1121da7b@example.org:443?security=tls&type=xhttp&extra=";
    String[] accepted={wg,source,"https+proxy://alice:demo@example.org:443","socks5s://alice:demo@example.org:443",
      v+"%7B%22scMaxEachPostBytes%22%3A1000000%2C%22noSSEHeader%22%3Atrue%7D"};
    int i=0;
    for(String one:accepted){
      Profile p=Profile.batch(one).items.values().iterator().next();
      check(!p.blocked&&p.id.equals(Profile.fromVault(p.link).id));
      if(args.length>0)Files.write(Paths.get(args[0],"ext"+i+".json"),p.config.getBytes(StandardCharsets.UTF_8));i++;
    }
    String vm="vmess://"+Base64.getEncoder().encodeToString(Profile.obj("add","example.org","port",443,"id","demo","tls","tls","path","bad\nline").toString().getBytes(StandardCharsets.UTF_8));
    for(String bad:new String[]{vm, v+"&security=none",v+"&insecure=yes","vmess://demo@example.org:443?scy=none",wg+"&reserved=1,2,999",wg.replace(pub,"oops"),source+"\nPostUp = id",source+"\n[Peer]\nEndpoint = example.org:55555",
         "socks5s://alice:demo@example.org:443?security=none",v+"%7B%22downloadSettings%22%3A%7B%7D%7D",v+"%7B%22scMaxBufferedPosts%22%3A9999%7D"}){
       try{Profile.batch(bad);throw new AssertionError();}catch(Exception good){}
    }
    System.out.println("OK — five extra configs, eleven rejections.");
  }
}
