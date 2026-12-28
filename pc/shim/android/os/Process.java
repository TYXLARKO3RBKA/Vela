package android.os;

public final class Process {
    public static int myPid(){return (int)ProcessHandle.current().pid();}
    public static int myUid(){return 0;}
    public static void killProcess(int pid){if(pid==myPid())Runtime.getRuntime().halt(10);}
}
