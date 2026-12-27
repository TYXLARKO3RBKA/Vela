package io.vela.client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.SSLSocket;

/** One bounded HTTPS GET through the session's VPN server. There is no direct fallback:
 * without a route the request fails. The host name is resolved by the server. */
final class TunnelRequest extends HttpURLConnection {
    static final long DEADLINE=40_000_000_000L;
    private final Benchmark route;
    private final Map<String,String> sent=new LinkedHashMap<>();
    private final Map<String,String> received=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private final long end=System.nanoTime()+DEADLINE;
    private Benchmark.Lease lease;
    private Socket raw;
    private SSLSocket tls;
    private InputStream input;
    private boolean closed;
    private int status;
    TunnelRequest(URL url,Benchmark route)throws IOException{
        super(url);
        if(route==null||!"https".equals(url.getProtocol()))throw new IOException("No VPN route");
        this.route=route;
    }
    @Override public void setRequestProperty(String name,String value){
        if(!name.matches("[A-Za-z0-9-]+")||!value.matches("[ -~]*"))throw new IllegalArgumentException();
        sent.put(name,value);
    }
    @Override public boolean usingProxy(){return true;}
    private int left()throws IOException{
        long ms=(end-System.nanoTime())/1000000L;
        if(ms<=0)throw new SocketTimeoutException("timeout");
        return (int)Math.min(12000,ms);
    }
    @Override public void connect()throws IOException{
        if(connected)return;
        synchronized(this){if(closed)throw new InterruptedIOException();}
        Benchmark.Lease opened=route.open();
        synchronized(this){
            if(closed){opened.close();throw new InterruptedIOException();}
            lease=opened;raw=new Socket(Proxy.NO_PROXY);
        }
        try{
            URI target=URI.create(url.toURI().toASCIIString());
            String name=url.getHost(),bare=name;
            if(bare.startsWith("[")&&bare.endsWith("]"))bare=bare.substring(1,bare.length()-1);
            else name=bare=IDN.toASCII(bare);
            int port=url.getPort()<0?443:url.getPort();
            tls=route.socket(raw,bare,null,port,left());
            String path=target.getRawPath();
            if(path==null||path.isEmpty())path="/";
            if(target.getRawQuery()!=null)path+="?"+target.getRawQuery();
            StringBuilder head=new StringBuilder("GET ").append(path).append(" HTTP/1.1\r\nHost: ").append(name);
            if(port!=443)head.append(':').append(port);
            head.append("\r\nAccept: */*\r\nAccept-Encoding: identity\r\nConnection: close\r\n");
            for(Map.Entry<String,String> row:sent.entrySet())head.append(row.getKey()).append(": ").append(row.getValue()).append("\r\n");
            tls.getOutputStream().write(head.append("\r\n").toString().getBytes(StandardCharsets.US_ASCII));
            tls.getOutputStream().flush();
            input=new BufferedInputStream(tls.getInputStream());
            for(int i=0;;i++){
                tls.setSoTimeout(left());
                parse(Benchmark.headers(input));
                if(status>=200)break;
                Benchmark.check(i<3); // Skip a few interim 1xx responses.
            }
            connected=true;
        }catch(IOException|RuntimeException e){disconnect();throw e;}
        catch(Exception e){disconnect();throw new IOException("Request failed",e);}
    }
    private void parse(String text)throws IOException{
        received.clear();
        String[] rows=text.split("\r\n");
        Benchmark.check(rows[0].matches("HTTP/1\\.[01] [1-5][0-9]{2}(| .*)"));
        status=Integer.parseInt(rows[0].substring(9,12));
        for(int i=1;i<rows.length;i++){
            int colon=rows[i].indexOf(':');Benchmark.check(colon>0);
            received.putIfAbsent(rows[i].substring(0,colon),rows[i].substring(colon+1).trim());
        }
    }
    @Override public int getResponseCode()throws IOException{connect();return status;}
    @Override public String getHeaderField(String name){
        try{connect();}catch(IOException e){return null;}
        return received.get(name);
    }
    private void take(ByteArrayOutputStream out,int size)throws IOException{
        Benchmark.check(size>=0&&size<=Profile.LIMIT-out.size());
        byte[] part=new byte[Math.min(8192,Math.max(1,size))];
        while(size>0){
            tls.setSoTimeout(left());
            int n=input.read(part,0,Math.min(part.length,size));
            if(n<0)throw new EOFException();
            out.write(part,0,n);size-=n;
        }
    }
    private int next()throws IOException{
        int c=input.read();if(c<0)throw new EOFException();return c;
    }
    @Override public InputStream getInputStream()throws IOException{
        connect();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        String encoding=received.get("Transfer-Encoding"),length=received.get("Content-Length");
        if(encoding!=null){
            Benchmark.check(encoding.equalsIgnoreCase("chunked"));
            for(int count=0;;count++){
                Benchmark.check(count<65536);
                tls.setSoTimeout(left());
                int size=0,digits=0,c;
                while((c=next())!='\r'&&c!=';'){
                    int digit=Character.digit(c,16);
                    Benchmark.check(digit>=0&&++digits<=7);size=size*16+digit;
                }
                for(int skipped=0;c!='\r';skipped++){Benchmark.check(skipped<1024);c=next();}
                Benchmark.check(digits>0&&next()=='\n');
                if(size==0)break;
                take(out,size);
                Benchmark.check(next()=='\r'&&next()=='\n');
            }
        }else if(length!=null){
            Benchmark.check(length.matches("[0-9]{1,9}"));take(out,Integer.parseInt(length));
        }else{
            byte[] part=new byte[8192];
            for(;;){
                tls.setSoTimeout(left());
                int n=input.read(part);if(n<0)break;
                Benchmark.check(n<=Profile.LIMIT-out.size());out.write(part,0,n);
            }
        }
        return new ByteArrayInputStream(out.toByteArray());
    }
    /** Body of a known length that is not kept in memory. Every read has a timeout of its own. */
    InputStream stream()throws IOException{
        connect();
        String length=received.get("Content-Length");
        Benchmark.check(received.get("Transfer-Encoding")==null&&length!=null&&length.matches("[0-9]{1,9}"));
        return new InputStream(){
            private long rest=Long.parseLong(length);
            @Override public int read()throws IOException{
                byte[] one=new byte[1];return read(one,0,1)<0?-1:one[0]&255;
            }
            @Override public int read(byte[] b,int off,int len)throws IOException{
                if(rest==0)return -1;
                tls.setSoTimeout(20000);
                int n=input.read(b,off,(int)Math.min(len,rest));
                if(n<0)throw new EOFException();
                rest-=n;return n;
            }
        };
    }
    @Override public void disconnect(){
        Benchmark.Lease used;Socket socket;
        synchronized(this){closed=true;used=lease;socket=raw;lease=null;}
        if(socket!=null)try{socket.close();}catch(IOException ignored){}
        if(used!=null)used.close();
    }
}
