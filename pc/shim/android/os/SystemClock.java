package android.os;

public final class SystemClock {
    private static final long START=System.nanoTime();
    /** Tests move the clock by hand. */
    public static volatile long shift;
    public static long uptimeMillis(){return 1000+(System.nanoTime()-START)/1000000+shift;}
    public static long elapsedRealtime(){return uptimeMillis();}
}
