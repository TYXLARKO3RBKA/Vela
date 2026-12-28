package io.vela.client;

import java.io.*;
import java.net.*;
import java.util.concurrent.atomic.AtomicLong;

/** The open end of the local proxy. It counts bytes and never goes anywhere but to the core of Vela. */
final class Meter implements Closeable {
    private final ServerSocket door;
    private final java.util.Set<Socket> live=java.util.concurrent.ConcurrentHashMap.newKeySet();
    final AtomicLong up=new AtomicLong(),down=new AtomicLong();
    private volatile int target;private volatile boolean closed;
    Meter(int port)throws IOException{
        door=new ServerSocket();
        try{if(!Session.WINDOWS)door.setReuseAddress(true);door.bind(new InetSocketAddress(InetAddress.getByName(Bridge.HOST),port),128);}catch(IOException e){door.close();throw e;}
        Thread.ofVirtual().start(this::loop);
    }
    int port(){return door.getLocalPort();}
    /** Zero refuses everyone: a program must not mistake a pause for a free way. */
    void target(int port){target=port;for(Socket s:live)shut(s);}
    private static void shut(Socket s){try{s.close();}catch(IOException e){}}
    private void loop(){
        while(!closed)try{
            Socket a=door.accept();int to=target;
            if(to==0){shut(a);continue;}
            Thread.ofVirtual().start(()->pair(a,to));
        }catch(IOException e){if(!closed)try{Thread.sleep(50);}catch(InterruptedException i){return;}}
    }
    private void pair(Socket a,int to){
        Socket b=new Socket(Proxy.NO_PROXY);live.add(a);live.add(b);
        try{
            a.setTcpNoDelay(true);b.setTcpNoDelay(true);b.connect(new InetSocketAddress(Bridge.HOST,to),3000);
            Thread t=Thread.ofVirtual().start(()->pump(a,b,up));pump(b,a,down);t.join();
        }catch(IOException|InterruptedException e){}finally{shut(a);shut(b);live.remove(a);live.remove(b);}
    }
    private static void pump(Socket from,Socket to,AtomicLong sum){
        try{
            InputStream in=from.getInputStream();OutputStream out=to.getOutputStream();byte[] b=new byte[32768];
            for(int n;(n=in.read(b))>0;){out.write(b,0,n);sum.addAndGet(n);}
            to.shutdownOutput();
        }catch(IOException e){shut(from);shut(to);}
    }
    @Override public void close(){closed=true;shut2();target(0);}
    private void shut2(){try{door.close();}catch(IOException e){}}
}
