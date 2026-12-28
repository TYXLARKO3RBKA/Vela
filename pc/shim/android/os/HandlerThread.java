package android.os;

public class HandlerThread extends Thread {
    private final Looper looper=new Looper0().make();
    private static final class Looper0 {Looper make(){try{java.lang.reflect.Constructor<Looper> c=Looper.class.getDeclaredConstructor();c.setAccessible(true);return c.newInstance();}catch(ReflectiveOperationException e){throw new IllegalStateException(e);}}}
    public HandlerThread(String name){super(name);setDaemon(true);}
    public Looper getLooper(){return looper;}
    @Override public void run(){looper.loop();}
    public boolean quitSafely(){looper.quit();return true;}
}
