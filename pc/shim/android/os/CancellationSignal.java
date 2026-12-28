package android.os;

public class CancellationSignal {
    private boolean canceled;
    public void cancel(){canceled=true;}
    public boolean isCanceled(){return canceled;}
}
