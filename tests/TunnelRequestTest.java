package io.vela.client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.net.ssl.*;
import org.json.*;

/** Local SOCKS and TLS servers only. args: PKCS12 for sub.example.org, password "changeit". */
public final class TunnelRequestTest {
    static final String LINK="vless://ecabc912-0d1d-457e-b15f-6cec016a6944@example.org:443?security=tls#Demo";
    static volatile byte[] reply;
    static volatile String seen="",requested="";
    static final AtomicInteger direct=new AtomicInteger();
    static SSLServerSocket web;
    static void ok(boolean v,String why){if(!v)throw new AssertionError(why);}
    static byte[] ascii(String s){return s.getBytes(StandardCharsets.ISO_8859_1);}
    /** A minimal core: password, CONNECT by name only. */
    static final class Core implements Benchmark.Host {
        ServerSocket server;int starts,stops;boolean fail;
        final Set<String> secrets=new HashSet<>();
        public void start(Benchmark owner)throws Exception{
            starts++;if(fail)throw new IOException();
            ServerSocket s=server=new ServerSocket(owner.port,20,InetAddress.getByName(Bridge.HOST));
            String secret=owner.secret;secrets.add(secret);
            Thread t=new Thread(()->{while(true)try{Socket c=s.accept();new Thread(()->serve(c,secret)).start();}catch(IOException e){return;}});
            t.setDaemon(true);t.start();
        }
        public void stop(){stops++;try{if(server!=null)server.close();}catch(IOException e){throw new AssertionError(e);}}
        static void serve(Socket c,String secret){
            try(Socket client=c;Socket up=new Socket()){
                DataInputStream in=new DataInputStream(client.getInputStream());OutputStream out=client.getOutputStream();
                in.readFully(new byte[3]);out.write(new byte[]{5,2});
                in.readByte();byte[] u=new byte[in.readUnsignedByte()];in.readFully(u);
                byte[] p=new byte[in.readUnsignedByte()];in.readFully(p);
                if(!new String(p,StandardCharsets.US_ASCII).equals(secret)){out.write(new byte[]{1,-1});return;}
                out.write(new byte[]{1,0});in.readFully(new byte[3]);
                ok(in.readByte()==3,"name must reach the server unresolved");
                byte[] h=new byte[in.readUnsignedByte()];in.readFully(h);
                requested=new String(h,StandardCharsets.US_ASCII)+":"+in.readUnsignedShort();
                up.connect(web.getLocalSocketAddress());
                out.write(new byte[]{5,0,0,1,127,0,0,1,0,1});
                Thread back=new Thread(()->{try{up.getInputStream().transferTo(out);client.shutdownOutput();}catch(IOException ignored){}});back.start();
                in.transferTo(up.getOutputStream());up.shutdownOutput();back.join();
            }catch(Exception ignored){}
        }
    }
    static void answer(String head,byte[] body)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();b.write(ascii(head.replace("\n","\r\n")+"\r\n"));b.write(body);reply=b.toByteArray();
    }
    static Profile.Batch load(Benchmark route,String url)throws Exception{
        return Profile.download(url,new TunnelRequest(Profile.subscription(url),route),null,true);
    }
    static void rejects(Benchmark route,String url,String why){
        try{load(route,url);}catch(Exception expected){return;}
        throw new AssertionError(why);
    }
    public static void main(String[] args)throws Exception{
        System.setProperty("javax.net.ssl.trustStore",args[0]);
        System.setProperty("javax.net.ssl.trustStorePassword","changeit");
        java.security.KeyStore ks=java.security.KeyStore.getInstance("PKCS12");
        try(InputStream in=new FileInputStream(args[0])){ks.load(in,"changeit".toCharArray());}
        KeyManagerFactory km=KeyManagerFactory.getInstance("SunX509");km.init(ks,"changeit".toCharArray());
        SSLContext ctx=SSLContext.getInstance("TLS");ctx.init(km.getKeyManagers(),null,null);
        web=(SSLServerSocket)ctx.getServerSocketFactory().createServerSocket(0,20,InetAddress.getByName("127.0.0.1"));
        Thread t=new Thread(()->{while(true)try{
            Socket c=web.accept();new Thread(()->{try(Socket s=c){
                direct.incrementAndGet();seen=Benchmark.headers(s.getInputStream());s.getOutputStream().write(reply);
            }catch(Exception ignored){}}).start();
        }catch(IOException e){return;}});t.setDaemon(true);t.start();

        Core core=new Core();Benchmark route=new Benchmark(core);
        String url="https://sub.example.org:8443/feed/%D0%B0?token=a%2Bb";
        answer("HTTP/1.1 200 OK\nContent-Length: "+LINK.length()+"\nProfile-Title: Demo\n",ascii(LINK));
        ok(core.starts==0&&route.port==0,"no port before a task");
        Profile.Batch b=load(route,url);
        ok(b.items.size()==1&&b.source.equals(url)&&b.feedTitle.equals("Demo"),"content length");
        ok(requested.equals("sub.example.org:8443"),requested);
        ok(seen.startsWith("GET /feed/%D0%B0?token=a%2Bb HTTP/1.1\r\n")&&seen.contains("\r\nHost: sub.example.org:8443\r\n")&&seen.contains("User-Agent: Vela/"),seen);
        ok(core.server.isClosed()&&route.port==0&&route.secret.isEmpty(),"port must close after the task");

        String half=LINK.substring(0,20),rest=LINK.substring(20);
        String chunks=Integer.toHexString(half.length())+"\r\n"+half+"\r\n"+Integer.toHexString(rest.length())+";x=1\r\n"+rest+"\r\n0\r\n\r\n";
        answer("HTTP/1.1 200 OK\nTransfer-Encoding: chunked\n",ascii(chunks));
        ok(load(route,url).items.size()==1,"chunked");
        answer("HTTP/1.1 200 OK\n",ascii(LINK));ok(load(route,url).items.size()==1,"until close");
        ByteArrayOutputStream z=new ByteArrayOutputStream();
        try(java.util.zip.GZIPOutputStream g=new java.util.zip.GZIPOutputStream(z)){g.write(ascii(LINK));}
        answer("HTTP/1.1 200 OK\nContent-Encoding: gzip\nContent-Length: "+z.size()+"\n",z.toByteArray());
        ok(load(route,url).items.size()==1,"gzip");
        ok(core.secrets.size()==4,"new password for every start");

        answer("HTTP/1.1 302 Found\nLocation: https://sub.example.org/x\nContent-Length: 0\n",new byte[0]);rejects(route,url,"redirect");
        answer("HTTP/1.1 200 OK\nContent-Length: 900\n",ascii(LINK));rejects(route,url,"truncated body");
        answer("HTTP/1.1 200 OK\nTransfer-Encoding: chunked\n",ascii("fffffff\r\n"));rejects(route,url,"chunk bomb");
        answer("HTTP/1.1 200 OK\nContent-Length: 999999999\n",new byte[10]);rejects(route,url,"large length");
        answer("HTTP/1.1 200 OK\n",new byte[Profile.LIMIT+10]);rejects(route,url,"large stream");
        answer("garbage\n",new byte[0]);rejects(route,url,"status line");
        answer("HTTP/1.1 200 OK\nContent-Length: "+LINK.length()+"\n",ascii(LINK));
        int before=direct.get();rejects(route,"https://other.example.org/feed","certificate name");
        ok(direct.get()==before||!seen.contains("other.example.org"),"no request after a TLS failure");
        ok(core.server.isClosed(),"port must close after errors");

        // Several tasks share one core. It stays until the last one is done.
        int starts=core.starts;
        Benchmark.Lease one=route.open(),two=route.open();one.close();one.close();
        ok(core.starts==starts+1&&!core.server.isClosed(),"shared lease");
        two.close();ok(core.server.isClosed(),"last lease");
        ExecutorService pool=Executors.newFixedThreadPool(6);List<Future<Integer>> jobs=new ArrayList<>();
        for(int i=0;i<60;i++)jobs.add(pool.submit(()->load(route,url).items.size()));
        for(Future<Integer> f:jobs)ok(f.get(30,TimeUnit.SECONDS)==1,"parallel");
        pool.shutdown();ok(core.server.isClosed()&&route.port==0,"port after parallel tasks");

        TunnelRequest gone=new TunnelRequest(new URL(url),route);gone.disconnect();
        try{gone.connect();throw new AssertionError("cancelled");}catch(InterruptedIOException expected){}
        try{new TunnelRequest(new URL(url),null);throw new AssertionError("no route");}catch(IOException expected){}
        before=direct.get();core.fail=true;rejects(route,url,"failed core");core.fail=false;
        route.shutdown();rejects(route,url,"closed session");
        ok(direct.get()==before,"never falls back to a direct request");

        Profile p=Profile.parse("tuic://ecabc912-0d1d-457e-b15f-6cec016a6944:demo@localhost:443?alpn=h3");
        String ip=Bridge.resolve(p);ok(ip.equals("127.0.0.1")||ip.contains(":"),ip);
        JSONObject out=new Bridge().tuic(p,ip).getJSONArray("outbounds").getJSONObject(0);
        ok(out.getString("server").equals(ip)&&out.getJSONObject("tls").getString("server_name").equals("localhost"),"address and TLS name");
        ok(new JSONObject(p.tuic).getString("server").equals("localhost"),"profile must not change");
        JSONObject alone=new JSONObject(new Benchmark(4000,"x").standalone(Profile.parse(LINK).config));
        ok(alone.getJSONArray("inbounds").length()==1&&alone.getJSONArray("inbounds").getJSONObject(0).getString("protocol").equals("socks"),"helper has no TUN");
        System.out.println("PASS VPN subscription requests, temporary port, server address");
    }
}
