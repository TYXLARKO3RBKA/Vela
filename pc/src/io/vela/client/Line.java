package io.vela.client;

import android.os.ParcelFileDescriptor;

/** An open session on a computer: a tunnel of the system or a local proxy. */
interface Line extends ParcelFileDescriptor.Owner {
    /** Starts the reader for this server. The previous one is already gone. */
    void use(Profile p,String config,RemoteEngine owner)throws Exception;
    /** The reader stops, the line stays closed for traffic. */
    void hold();
    boolean active();
    Benchmark test();
    String stats();
    boolean tun();
}
