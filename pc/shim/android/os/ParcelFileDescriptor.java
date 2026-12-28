package android.os;

import java.io.*;

/** On a computer the open tunnel is a helper process, not a file. */
public class ParcelFileDescriptor implements Closeable {
    public interface Owner {void close();boolean alive();int number();}
    public static final class Handle {private final Owner o;Handle(Owner o){this.o=o;}public boolean valid(){return o.alive();}}
    private final Owner owner;
    public ParcelFileDescriptor(Owner o){owner=o;}
    public Owner owner(){return owner;}
    public int getFd(){return owner.number();}
    public Handle getFileDescriptor(){return new Handle(owner);}
    @Override public void close(){owner.close();}
}
