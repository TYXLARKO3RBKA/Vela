package io.vela.client;

import android.content.*;

/** Android sends this to Vela alone, right after an update. */
public final class Renewed extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(intent!=null&&Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction()))
            ((App)context.getApplicationContext()).updates.installed(context);
    }
}
