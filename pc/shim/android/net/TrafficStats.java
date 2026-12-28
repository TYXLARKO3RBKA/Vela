package android.net;

import java.nio.file.*;

/** Only the tunnel of Vela is counted. */
public class TrafficStats {
    private static long read(String link,String name){
        if(link==null||!link.matches("[A-Za-z0-9_.-]{1,15}"))return 0;
        try{return Long.parseLong(Files.readString(Path.of("/sys/class/net",link,"statistics",name)).trim());}catch(java.io.IOException|RuntimeException none){return 0;}
    }
    public static long getTxPackets(String link){return read(link,"tx_packets");}
    public static long getUidRxBytes(int uid){return -1;}
    public static long getUidTxBytes(int uid){return -1;}
}
