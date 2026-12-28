package android.net;

public class LinkAddress {
    private final java.net.InetAddress a;
    LinkAddress(java.net.InetAddress a){this.a=a;}
    public java.net.InetAddress getAddress(){return a;}
}
