package io.vela.client;

import java.io.*;
import java.net.*;
import org.json.*;

/**
 * Sits between the WireGuard client of Xray and an AmneziaWG server. It sees only packets that are
 * already encrypted. If it stops, the tunnel loses its only way out and nothing goes around it.
 */
final class Relay implements Closeable {
    private static final int HEAD=Awg.LONGEST+16,ROOM=HEAD+2048+Awg.TAIL;
    private final DatagramSocket local;
    private final InetSocketAddress server;
    private final Awg.Session codec;
    private final Thread up,down;
    private volatile DatagramSocket remote;
    private volatile SocketAddress engine;
    private volatile boolean closed;
    private long opened;
    Relay(Awg awg,InetAddress address,int port)throws IOException{
        codec=awg.new Session();
        server=new InetSocketAddress(address,port);
        local=new DatagramSocket(new InetSocketAddress(InetAddress.getByName(Bridge.HOST),0));
        try{size(local);remote=open();}catch(IOException|RuntimeException e){local.close();throw e;}
        up=new Thread(this::up,"vela-awg-up");down=new Thread(this::down,"vela-awg-down");
        up.start();down.start();
    }
    private static void size(DatagramSocket s)throws SocketException{s.setReceiveBufferSize(1<<20);s.setSendBufferSize(1<<20);}
    private DatagramSocket open()throws IOException{
        DatagramSocket s=new DatagramSocket();
        try{size(s);s.connect(server);}catch(IOException|RuntimeException e){s.close();throw e;}
        opened=System.nanoTime();
        return s;
    }
    int port(){return local.getLocalPort();}
    boolean alive(){return !closed&&up.isAlive()&&down.isAlive();}
    /** The profile keeps an address that leads nowhere, so a config without a relay cannot connect. */
    String config(String raw)throws JSONException{
        JSONObject root=new JSONObject(raw);
        root.getJSONArray("outbounds").getJSONObject(0).getJSONObject("settings").getJSONArray("peers").getJSONObject(0)
            .put("endpoint",Bridge.HOST+":"+port());
        return root.toString();
    }
    private void up(){
        byte[] b=new byte[ROOM];
        DatagramPacket in=new DatagramPacket(b,0);
        while(!closed){
            try{in.setData(b,HEAD,2048);local.receive(in);}
            catch(IOException e){if(closed||local.isClosed())return;nap();continue;}
            int n=in.getLength();
            SocketAddress from=in.getSocketAddress();
            if(!in.getAddress().isLoopbackAddress())continue;
            if(codec.opens(b,HEAD,n))engine=from;
            else if(!from.equals(engine))continue;
            try{codec.send(b,HEAD,n,(d,off,len)->remote.send(new DatagramPacket(d,off,len)));}
            catch(PortUnreachableException refused){}
            catch(IOException lost){renew();}
        }
    }
    /** The old socket can stay bound to an address of a network that is gone. */
    private void renew(){
        if(closed||System.nanoTime()-opened<500000000L)return;
        try{
            DatagramSocket next=open(),old=remote;
            remote=next;old.close();
            if(closed)next.close();
        }catch(IOException|RuntimeException offline){opened=System.nanoTime();}
    }
    private void down(){
        byte[] b=new byte[4096];
        DatagramPacket in=new DatagramPacket(b,0),out=new DatagramPacket(b,0);
        while(!closed){
            DatagramSocket s=remote;
            try{in.setData(b,0,b.length);s.receive(in);}
            catch(IOException e){if(closed)return;if(s==remote)nap();continue;}
            SocketAddress to=engine;
            int at=codec.receive(b,0,in.getLength());
            if(at<0||to==null)continue;
            try{out.setData(b,at,codec.length);out.setSocketAddress(to);local.send(out);}
            catch(IOException e){if(local.isClosed())return;}
        }
    }
    private static void nap(){try{Thread.sleep(100);}catch(InterruptedException e){Thread.currentThread().interrupt();}}
    @Override public void close(){
        closed=true;local.close();
        DatagramSocket s=remote;if(s!=null)s.close();
    }
}
