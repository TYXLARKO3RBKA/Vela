package io.vela.client;

import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import javax.net.ssl.SSLSocket;

/** Short, bounded checks. Only the authenticated session proxy can reach the Internet.
 * The STUN payload and mapped address never leave this method or enter a log. */
final class LinkCheck implements Closeable {
    static final int COUNT=16, PORT=3478, COOKIE=0x2112a442;
    static final String STUN="stun.cloudflare.com";
    private final Benchmark proxy;
    private final SecureRandom rng=new SecureRandom();
    private final List<Closeable> handles=new ArrayList<>();
    private volatile boolean closed;
    LinkCheck(Benchmark proxy){this.proxy=proxy;}
    private synchronized <T extends Closeable> T track(T c)throws IOException{
        if(closed){c.close();throw new InterruptedIOException();}
        handles.add(c);return c;
    }
    public synchronized void close(){
        closed=true;
        for(Closeable c:handles)try{c.close();}catch(IOException ignored){}
        handles.clear();
    }
    // Literal SOCKS ATYP 1/4 forces the requested exit address family. TLS still checks the name.
    long family(boolean v6){
        byte[] address=v6?new byte[]{0x26,6,0x47,0,0x47,0,0,0,0,0,0,0,0,0,0x11,0x11}:new byte[]{1,1,1,1};
        try(Benchmark.Lease lease=proxy.open()){
            long start=System.nanoTime();
            try(Socket raw=track(new Socket(Proxy.NO_PROXY));
                SSLSocket tls=proxy.socket(raw,"one.one.one.one",address,5000)){
                return (System.nanoTime()-start)/1000000;
            }
        }catch(Exception unavailable){return -1;}
    }
    // A separate HTTPS transaction through the same server and REALITY settings. It cannot change
    // the selected profile, reset reconnect counters, or try a direct fallback.
    long https(String site)throws Exception{
        try(Benchmark.Lease lease=proxy.open()){return request(site);}
    }
    private long request(String site)throws Exception{
        URI uri=URI.create(site);String host=uri.getHost();
        long start=System.nanoTime();
        try(Socket raw=track(new Socket(Proxy.NO_PROXY));
            SSLSocket tls=proxy.socket(raw,host,null,5000)){
            String request="GET "+uri.getRawPath()+" HTTP/1.1\r\nHost: "+host+"\r\nConnection: close\r\n\r\n";
            tls.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
            String head=Benchmark.headers(new BufferedInputStream(tls.getInputStream()));
            if(!head.startsWith("HTTP/1.1 2")&&!head.startsWith("HTTP/1.0 2"))
                throw new IOException("invalid status:");
            return (System.nanoTime()-start)/1000000;
        }
    }
    static final class Sample {
        final int count,received,mtu;
        final double jitter,loss;
        Sample(long[] micros,int mtu){
            this.mtu=mtu;count=micros.length;
            long last=-1,total=0;int hits=0;
            for(long t:micros)if(t>=0){
                if(last>=0)total+=Math.abs(t-last);
                last=t;hits++;
            }
            received=hits;
            jitter=hits<2?-1:total/(1000.0*(hits-1));
            loss=hits==0?-1:100.0*(count-hits)/count;
        }
    }
    static byte[] packet(String host,byte[] id,int bytes){
        byte[] name=host.getBytes(StandardCharsets.US_ASCII);
        ByteBuffer b=ByteBuffer.allocate(7+name.length+bytes);
        b.putShort((short)0).put((byte)0).put((byte)3).put((byte)name.length).put(name).putShort((short)PORT);
        b.putShort((short)1).putShort((short)(bytes-20)).putInt(COOKIE).put(id);
        // RFC 5780 PADDING. The STUN length includes alignment padding.
        if(bytes>20)b.putShort((short)0x26).putShort((short)(bytes-24));
        return b.array();
    }
    static int match(byte[] data,int length,byte[][] ids,int sent,boolean sized){
        if(length<30||data[0]!=0||data[1]!=0||data[2]!=0)return -1;
        int atyp=data[3]&255;
        int offset=atyp==1?10:atyp==4?22:atyp==3?7+(data[4]&255):-1;
        if(offset<0||length<offset+20)return -1;
        ByteBuffer b=ByteBuffer.wrap(data,0,length);
        if((b.getShort(offset-2)&65535)!=PORT)return -1;
        int type=b.getShort(offset)&65535;
        // A STUN error (e.g. unknown PADDING attribute) also proves delivery of that
        // padded datagram, but is never counted as a successful quality sample.
        if(type!=0x101&&!(sized&&type==0x111))return -1;
        if((b.getShort(offset+2)&65535)!=length-offset-20||b.getInt(offset+4)!=COOKIE)return -1;
        for(int i=0;i<sent;i++){
            int j=0;while(j<12&&data[offset+8+j]==ids[i][j])j++;
            if(j==12)return i;
        }
        return -1;
    }
    private long[] batch(DatagramSocket socket,String host,int count,int size,int gap,int wait)throws IOException{
        long[] times=new long[count],rtt=new long[count];Arrays.fill(rtt,-1);
        byte[][] ids=new byte[count][12];
        int sent=0,received=0;
        byte[] data=new byte[4096];
        DatagramPacket incoming=new DatagramPacket(data,data.length);
        long next=System.nanoTime();
        while(received<count){
            if(closed||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            long now=System.nanoTime();
            if(now>=next){
                if(sent==count)break;
                rng.nextBytes(ids[sent]);
                byte[] payload=packet(host,ids[sent],size);
                times[sent++]=System.nanoTime();
                socket.send(new DatagramPacket(payload,payload.length));
                next=times[sent-1]+(sent==count?wait:gap)*1000000L;
                continue;
            }
            socket.setSoTimeout((int)Math.max(1,(next-now+999999)/1000000));
            incoming.setLength(data.length);
            try{socket.receive(incoming);}catch(SocketTimeoutException timeout){continue;}
            long end=System.nanoTime();
            int i=match(data,incoming.getLength(),ids,sent,size>20);
            if(i>=0&&rtt[i]<0&&end-times[i]<=wait*1000000L){
                rtt[i]=(end-times[i])/1000;
                received++;
            }
        }
        return rtt;
    }
    private int delivered(DatagramSocket socket,String host,int bytes)throws IOException{
        return new Sample(batch(socket,host,3,bytes,250,1100),0).received;
    }
    Sample udp(int mtu,boolean v6){
        try(Benchmark.Lease lease=proxy.open();
            Socket control=track(new Socket(Proxy.NO_PROXY));
            DatagramSocket local=track(new DatagramSocket(new InetSocketAddress(Bridge.HOST,0)))){
            // Xray opens a temporary loopback relay bound to this exact peer only
            // after password authentication. Closing the TCP association closes it.
            int port=proxy.request(control,3,null,new byte[]{127,0,0,1},local.getLocalPort(),3000);
            local.connect(new InetSocketAddress(Bridge.HOST,port));
            if(delivered(local,STUN,20)==0)return null;
            long[] times=batch(local,STUN,COUNT,20,250,1400);
            Sample baseline=new Sample(times,0);
            if(baseline.received<COUNT-1)return baseline;
            int overhead=v6?48:28;
            int size=mtu;
            // Do not infer a smaller MTU on an isolated loss. Require repeated
            // misses at the original size, successful smaller probes and a control.
            while(true){
                int hits=delivered(local,STUN,(size-overhead)&~3);
                if(hits>=2){
                    if(size<mtu&&(delivered(local,STUN,(mtu-overhead)&~3)>0||
                            delivered(local,STUN,20)<2))return baseline;
                    return new Sample(times,size);
                }
                if(hits>0||size<=1280)return baseline;
                size=size>1360?1360:1280;
            }
        }catch(Exception unavailable){return null;}
    }
}
