package android.app;

import android.content.*;
import android.os.*;
import android.view.*;

public class Dialog implements DialogInterface {
    private final Window window;private final Context context;
    private boolean showing,outside=true,cancelable=true;
    private OnDismissListener dismissed;private OnShowListener shown;private OnCancelListener canceled;
    public Dialog(Context c){this(c,0);}
    public Dialog(Context c,int theme){
        context=c;window=new Window(c,true);window.getAttributes().width=window.getAttributes().height=-2;
        window.outside=()->{if(outside)cancel();};LIVE.put(window,this);
    }
    private static final java.util.Map<Window,Dialog> LIVE=new java.util.WeakHashMap<>();
    /** The sheet this window belongs to. */
    public static Dialog of(Window w){return LIVE.get(w);}
    public Context getContext(){return context;}
    public Window getWindow(){return window;}
    public boolean requestWindowFeature(int f){return true;}
    public void setContentView(View v){window.setContentView(v);}
    public void setCanceledOnTouchOutside(boolean on){outside=on;}
    public void setCancelable(boolean on){cancelable=on;}
    public void setOnDismissListener(OnDismissListener l){dismissed=l;}
    public void setOnShowListener(OnShowListener l){shown=l;}
    public void setOnCancelListener(OnCancelListener l){canceled=l;}
    public boolean isShowing(){return showing;}
    protected void onCreate(Bundle b){}
    public void show(){if(showing){window.show(true);return;}showing=true;window.open();if(shown!=null)shown.onShow(this);}
    public void hide(){window.show(false);}
    @Override public void cancel(){if(canceled!=null)canceled.onCancel(this);dismiss();}
    @Override public void dismiss(){if(!showing)return;showing=false;window.close();if(dismissed!=null)new Handler(Looper.getMainLooper()).post(()->dismissed.onDismiss(this));}
    public void onBackPressed(){if(cancelable)cancel();}
    public <T extends View> T findViewById(int id){return window.getDecorView().findViewById(id);}
}
