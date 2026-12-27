package io.vela.client;
import com.sun.net.httpserver.*;
import java.util.concurrent.atomic.*;
import java.net.*;
import java.util.*;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import javax.net.ssl.*;
import java.nio.charset.StandardCharsets;

public class LocalTlsCheck {
    private static void ok(boolean b,String label){if(!b)throw new AssertionError(label);System.out.println("PASS "+label);}
    private static final String DEMO_ID="0011aabb2233ccdd";
    private static final String PROFILE="vless://ecabc912-0d1d-457e-b15f-6cec016a6944@example.org:443?security=tls#Demo";
    private static final AtomicInteger followed=new AtomicInteger();
    private static final List<String> sent=new ArrayList<>();
    private static final List<String> path=new ArrayList<>();
    static HttpsServer setup(String store)throws Exception{
        char[] pass=System.getenv("TLS_TEST_PASS").toCharArray();
        KeyStore ks=KeyStore.getInstance("PKCS12");
        try(InputStream f=Files.newInputStream(Paths.get(store))){ks.load(f,pass);}
        KeyManagerFactory k=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        k.init(ks,pass);
        SSLContext ssl=SSLContext.getInstance("TLS");ssl.init(k.getKeyManagers(),null,null);
        HttpsServer s=HttpsServer.create(new InetSocketAddress("127.0.0.1",0),0);
        s.setHttpsConfigurator(new HttpsConfigurator(ssl));
        s.createContext("/",ex->{
            String p=ex.getRequestURI().getPath(),id=ex.getRequestHeaders().getFirst("X-HWID");
            sent.add(id);path.add(p);
            int code=200;
            byte[] data=Base64.getEncoder().encode(PROFILE.getBytes(StandardCharsets.UTF_8));
            if(p.equals("/feed")&&id==null){
                ex.getResponseHeaders().set("X-HWID-Not-Supported","true");
                ex.getResponseHeaders().set("X-HWID-Limit","true");
            }
            if(p.equals("/to")){code=302;ex.getResponseHeaders().set("Location","/end");}
            if(p.equals("/end"))followed.incrementAndGet();
            if(p.equals("/large"))data=new byte[Profile.LIMIT+1];
            ex.sendResponseHeaders(code,data.length);
            try(OutputStream os=ex.getResponseBody()){os.write(data);}finally{ex.close();}
        });s.start();return s;
    }
    static void badCert(String url,String label)throws Exception{
        try{Profile.fetch(url,null);throw new AssertionError(label);}
        catch(SSLException ex){ok(true,label);}
    }
    public static void main(String[] args)throws Exception{
        HttpsServer trusted=setup("good.p12"),untrusted=setup("other.p12");
        int port=trusted.getAddress().getPort();
        String root="https://127.0.0.1:"+port;
        try{
            ok(Profile.fetch(root+"/plain",null).items.size()==1 && sent.get(0)==null,"valid certificate + subscription, no identifier");
            try{Profile.fetch(root+"/feed",null);throw new AssertionError();}
            catch(Profile.DeviceRequired expected){ok(sent.size()==2 && sent.get(1)==null,"consent required for HWID");}
            ok(Profile.fetch(root+"/feed",DEMO_ID).items.size()==1 && sent.get(2).matches("[a-f0-9]{64}")&&!sent.get(2).contains(DEMO_ID),"opt-in per-host derived ID and successful import");
            try{Profile.fetch(root+"/to",DEMO_ID);throw new AssertionError();}
            catch(Profile.Problem expected){ok(expected.getMessage().contains("перенаправляет") && followed.get()==0,"no follow-up request after 302");}
            try{Profile.fetch(root+"/large",null);throw new AssertionError();}
            catch(Profile.Problem expected){ok(expected.getMessage().contains("большой"),"subscription size limit");}
            badCert("https://127.0.0.1:"+untrusted.getAddress().getPort()+"/plain","untrusted TLS certificate rejected");
            badCert("https://localhost:"+port+"/plain","hostname mismatch rejected");
            ok(!path.contains("/end")&&sent.size()==5,"no extra HTTP request or redirected HWID");
        }finally{trusted.stop(0);untrusted.stop(0);}
    }
}
