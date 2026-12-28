package android.os;

public class Handler {
    private final Looper looper;
    public Handler(Looper l){looper=l;}
    public boolean post(Runnable r){return looper.put(r,this,0);}
    public boolean postDelayed(Runnable r,long delay){return looper.put(r,this,delay);}
    public void removeCallbacks(Runnable r){looper.remove(this,r);}
    public void removeCallbacksAndMessages(Object token){looper.remove(this,null);}
    public Looper getLooper(){return looper;}
}
