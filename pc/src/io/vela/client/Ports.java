package io.vela.client;

import java.io.IOException;
import java.net.*;
import java.security.SecureRandom;
import java.util.*;

/**
 * Local ports that are chosen now and used some seconds later. A port that the system itself suggests lies in the range
 * it gives to every program that opens a connection, and Windows gives them out one after another. So a suggested port
 * is often taken before the core starts. These come from below that range on Windows and on Linux.
 */
final class Ports {
    static final int FROM=20000,TO=32000;
    private static final Set<Integer> given=new HashSet<>();
    private Ports(){}
    static synchronized int take()throws IOException{
        SecureRandom any=new SecureRandom();
        for(int i=0;i<400;i++){
            int port=FROM+any.nextInt(TO-FROM);if(given.contains(port))continue;
            try(ServerSocket tcp=new ServerSocket(port,1,InetAddress.getByName(Bridge.HOST));DatagramSocket udp=new DatagramSocket(port,InetAddress.getByName(Bridge.HOST))){given.add(port);return port;}
            catch(IOException taken){}
        }
        throw new IOException("ports");
    }
    static Bridge bridge()throws Exception{return new Bridge(take(),new Bridge().secret);}
}
