package android.os;

public class PowerManager {
    public static final String ACTION_POWER_SAVE_MODE_CHANGED="android.os.action.POWER_SAVE_MODE_CHANGED";
    public static final int PARTIAL_WAKE_LOCK=1;
    public static class WakeLock {private boolean held;public void acquire(){held=true;}public void acquire(long ms){held=true;}public void release(){held=false;}public boolean isHeld(){return held;}public void setReferenceCounted(boolean on){}}
    public boolean isPowerSaveMode(){return false;}
    public boolean isInteractive(){return true;}
    public WakeLock newWakeLock(int kind,String tag){return new WakeLock();}
}
