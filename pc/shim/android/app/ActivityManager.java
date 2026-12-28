package android.app;

public class ActivityManager {
    public boolean isBackgroundRestricted(){return false;}
    public boolean isLowRamDevice(){return false;}
    public int getMemoryClass(){return 512;}
    public boolean clearApplicationUserData(){io.vela.client.Desk.wipe();return true;}
}
