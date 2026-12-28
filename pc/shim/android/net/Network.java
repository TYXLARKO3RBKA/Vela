package android.net;

public class Network {
    private final String id;
    Network(String s){id=s;}
    String id(){return id;}
    @Override public boolean equals(Object o){return o instanceof Network&&((Network)o).id.equals(id);}
    @Override public int hashCode(){return id.hashCode();}
}
