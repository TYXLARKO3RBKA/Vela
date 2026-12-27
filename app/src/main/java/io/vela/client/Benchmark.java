package io.vela.client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.*;
import org.json.*;
import static io.vela.client.Profile.*;

/** The speed request can only open a socket to the authenticated session proxy. */
final class Benchmark {
    /** Starts the proxy for the duration of a task. Without a host the port is already open. */
    interface Host { void start(Benchmark owner)throws Exception; void stop(); }
    interface Lease extends AutoCloseable { @Override void close(); }
    volatile int port;
    volatile String secret;
    private final Host host;
    private int leases;
    private volatile boolean closed;
    Benchmark()throws Exception{this(new Bridge());}
    Benchmark(int port,String secret){this.port=port;this.secret=secret;host=null;}
    Benchmark(Bridge b){this(b.port,b.secret);}
    Benchmark(Host host){this.host=host;secret="";}
    // The port and password are new for every start. The last finished task closes the port.
    synchronized Lease open()throws IOException{
        if(host==null)return ()->{};
        check(!closed);
        if(leases==0){
            try{
                Bridge b=new Bridge();port=b.port;secret=b.secret;
                host.start(this);
                check(!closed);
            }catch(Exception|LinkageError failure){
                forget();throw new IOException("Startup failed");
            }
        }
        leases++;
        java.util.concurrent.atomic.AtomicBoolean done=new java.util.concurrent.atomic.AtomicBoolean();
        return ()->{if(done.compareAndSet(false,true))release();};
    }
    private void forget(){host.stop();port=0;secret="";}
    private synchronized void release(){if(--leases==0)forget();}
    // Does not wait for a task that is still starting. That task sees the flag and stops itself.
    void shutdown(){closed=true;if(host!=null)host.stop();}
    String standalone(String config)throws Exception{
        return attach(new JSONObject(config).put("inbounds",arr()).toString(),true);
    }
    String attach(String config)throws Exception{return attach(config,false);}
    String attach(String config,boolean diagnostics)throws Exception{
        JSONObject root=new JSONObject(config);
        root.getJSONArray("inbounds").put(obj("protocol","socks","listen",Bridge.HOST,"port",port,"tag","benchmark",
            "settings",obj("auth","password","accounts",arr(obj("user","vela","pass",secret)),"udp",diagnostics,"ip",Bridge.HOST)));
        return root.toString();
    }
    static void check(boolean b)throws IOException{if(!b)throw new IOException();}
    static void field(DataOutputStream out,String v)throws IOException{
        byte[] bytes=v.getBytes(StandardCharsets.US_ASCII);out.writeByte(bytes.length);out.write(bytes);
    }
    static String headers(InputStream in)throws IOException{
        StringBuilder result=new StringBuilder();
        for(int i=0,last=0;i<16384;i++){
            int next=in.read();check(next>=0);last=last<<8|next;result.append((char)next);
            if(last==0x0d0a0d0a)return result.toString();
        }
        throw new IOException();
    }
    // Never use the platform SOCKS implementation: it may resolve domains outside the VPN.
    int request(Socket raw,int command,String domain,byte[] address,int targetPort,int timeout)throws IOException{
        raw.setSoTimeout(timeout);raw.connect(new InetSocketAddress(Bridge.HOST,port),3000);
        DataOutputStream out=new DataOutputStream(raw.getOutputStream());
        DataInputStream in=new DataInputStream(raw.getInputStream());
        out.write(new byte[]{5,1,2});check(in.readUnsignedShort()==0x502);
        out.writeByte(1);field(out,"vela");field(out,secret);check(in.readUnsignedShort()==256);
        out.writeByte(5);out.writeByte(command);out.writeByte(0);
        if(address==null){out.writeByte(3);field(out,domain);}
        else{check(address.length==4||address.length==16);out.writeByte(address.length==4?1:4);out.write(address);}
        out.writeShort(targetPort);
        check(in.readUnsignedShort()==0x500&&in.readByte()==0);
        int type=in.readUnsignedByte(),n=type==1?4:type==4?16:type==3?in.readUnsignedByte():0;
        check(n>0);byte[] bound=new byte[n];in.readFully(bound);
        int boundPort=in.readUnsignedShort();
        if(command==3)check(type==1&&Arrays.equals(bound,new byte[]{127,0,0,1})&&boundPort>0);
        return boundPort;
    }
    SSLSocket socket(Socket raw,String host)throws Exception{return socket(raw,host,null,15000);}
    SSLSocket socket(Socket raw,String host,byte[] address,int timeout)throws Exception{return socket(raw,host,address,443,timeout);}
    SSLSocket socket(Socket raw,String host,byte[] address,int target,int timeout)throws Exception{
        request(raw,1,host,address,target,Math.min(12000,timeout));
        SSLSocket tls=(SSLSocket)((SSLSocketFactory)SSLSocketFactory.getDefault()).createSocket(raw,host,target,true);
        SSLParameters params=tls.getSSLParameters();params.setEndpointIdentificationAlgorithm("HTTPS");
        tls.setSSLParameters(params);tls.setSoTimeout(timeout);tls.startHandshake();return tls;
    }
    double run(boolean up)throws Exception{
        String host="speed.cloudflare.com";
        int size=up?1024*1024:4*1024*1024;
        try(Socket raw=new Socket(Proxy.NO_PROXY);SSLSocket tls=socket(raw,host)){
            String request=(up?"POST /__up":"GET /__down?bytes="+size)+" HTTP/1.1\r\nHost: "+host+
                "\r\nConnection: close\r\nAccept-Encoding: identity\r\n"+(up?"Content-Type: application/octet-stream\r\nContent-Length: "+size+"\r\n":"")+"\r\n";
            OutputStream out=tls.getOutputStream();InputStream in=new BufferedInputStream(tls.getInputStream());
            byte[] body=new byte[16384];long start=System.nanoTime();
            out.write(request.getBytes(StandardCharsets.US_ASCII));
            if(up)for(int i=0;i<size;i+=body.length)out.write(body);
            out.flush();
            String head=headers(in).toLowerCase(Locale.ROOT);
            check(head.startsWith("http/1.1 2")||head.startsWith("http/1.0 2"));
            if(!up){
                boolean chunks=head.contains("transfer-encoding: chunked");
                DataInputStream din=new DataInputStream(in);
                for(int total=0;total<size;){
                    int left=size-total;
                    if(chunks){
                        int c,num=0;
                        while((c=in.read())!='\r'){int digit=Character.digit(c,16);check(digit>=0&&num<=size);num=num*16+digit;}
                        check(in.read()=='\n'&&num>0&&num<=left);left=num;
                    }
                    total+=left;
                    while(left>0){int take=Math.min(body.length,left);din.readFully(body,0,take);left-=take;}
                    if(chunks)check(din.readUnsignedShort()==0x0d0a);
                }
            }
            return size*8000d/(System.nanoTime()-start);
        }
    }
    String measure()throws Exception{try(Lease lease=open()){return result();}}
    private String result()throws Exception{return String.format(Locale.ROOT,"↓ %.2f   ↑ %.2f Mbps",run(false),run(true));}
}
