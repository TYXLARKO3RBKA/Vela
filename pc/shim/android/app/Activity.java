package android.app;

import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import java.util.function.Consumer;

public class Activity extends ContextWrapper {
    public static final int RESULT_OK=-1,RESULT_CANCELED=0;
    private final Window window=new Window(this,false);
    private final Handler main=new Handler(Looper.getMainLooper());
    private Intent intent=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    private boolean finishing,destroyed,started,resumed;
    public Activity(){super(null);window.filter=this::before;window.onFocus=this::onWindowFocusChanged;}
    private boolean before(MotionEvent e){return dispatchTouchEvent(e);}
    public Application getApplication(){return application;}
    public Window getWindow(){return window;}
    public WindowManager getWindowManager(){return new WindowManager();}
    public LayoutInflater getLayoutInflater(){return new LayoutInflater();}
    public void setContentView(View v){window.setContentView(v);}
    public void setContentView(View v,ViewGroup.LayoutParams p){window.setContentView(v,p);}
    public <T extends View> T findViewById(int id){return window.getDecorView().findViewById(id);}
    public View getCurrentFocus(){return window.focus();}
    public Intent getIntent(){return intent;}
    public void setIntent(Intent i){intent=i;}
    public void runOnUiThread(Runnable r){if(Looper.myLooper()!=null)r.run();else main.post(r);}
    public boolean isFinishing(){return finishing;}
    /** Set while the same screen is built again. */
    public boolean changing;
    public boolean isChangingConfigurations(){return changing;}
    public boolean isDestroyed(){return destroyed;}
    public void finish(){finishing=true;io.vela.client.Desk.finished();}
    public void recreate(){main.post(io.vela.client.Desk::recreate);}
    public int getTaskId(){return 1;}
    public boolean moveTaskToBack(boolean any){io.vela.client.Desk.hide();return true;}
    protected void onCreate(Bundle b){}
    protected void onStart(){}
    protected void onResume(){}
    protected void onPause(){}
    protected void onStop(){}
    protected void onDestroy(){}
    protected void onNewIntent(Intent i){}
    protected void onUserLeaveHint(){}
    protected void onSaveInstanceState(Bundle b){}
    protected void onActivityResult(int request,int result,Intent i){}
    public void onRequestPermissionsResult(int request,String[] names,int[] results){}
    public void onConfigurationChanged(android.content.res.Configuration c){}
    public void onWindowFocusChanged(boolean on){}
    public void onTrimMemory(int level){}
    public boolean hasWindowFocus(){return window.isActive();}
    public void onBackPressed(){io.vela.client.Desk.back();}
    public boolean dispatchTouchEvent(MotionEvent e){return window.getDecorView().dispatchTouchEvent(e);}
    public boolean dispatchKeyEvent(KeyEvent e){return window.key(e);}
    public void requestPermissions(String[] p,int code){int[] r=new int[p.length];main.post(()->onRequestPermissionsResult(code,p,r));}
    public boolean shouldShowRequestPermissionRationale(String p){return false;}
    public void startActivityForResult(Intent i,int code){
        io.vela.client.Desk.ask(i,(Consumer<Uri>)uri->{if(!destroyed)onActivityResult(code,uri==null?RESULT_CANCELED:RESULT_OK,uri==null?null:new Intent().setData(uri));});
    }
    public void overridePendingTransition(int a,int b){}
    public void setRecentsScreenshotEnabled(boolean on){}
    public void setTitle(CharSequence s){}
    public void setTaskDescription(Object o){}
    public void setRequestedOrientation(int o){}

    // The host moves the activity through its life.
    public final void create(Bundle b){onCreate(b);window.open();}
    public final void visible(boolean on){if(on==started)return;started=on;if(on)onStart();else onStop();}
    public final void active(boolean on){if(on==resumed)return;resumed=on;if(on)onResume();else onPause();}
    public final void save(Bundle b){onSaveInstanceState(b);}
    public final void newIntent(Intent i){active(false);onNewIntent(i);active(true);}
    public final void destroy(){active(false);visible(false);destroyed=true;onDestroy();window.close();}
}
