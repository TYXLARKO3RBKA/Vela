package io.vela.client;
import android.content.*;
import android.content.pm.PackageInstaller;
public final class Install extends BroadcastReceiver {
    public void onReceive(Context context,Intent intent){
        App app=(App)context.getApplicationContext();
        int status=intent.getIntExtra(PackageInstaller.EXTRA_STATUS,-1);
        if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
            Intent confirm=intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if(confirm!=null)try{context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return;}
            catch(RuntimeException ignored){}
            app.updates.installStopped();app.message("Установка отменена");
        }else if(status!=PackageInstaller.STATUS_SUCCESS){
            app.updates.installStopped();
            app.message(status==PackageInstaller.STATUS_FAILURE_STORAGE?"Мало места для установки":status==PackageInstaller.STATUS_FAILURE_CONFLICT||status==PackageInstaller.STATUS_FAILURE_INCOMPATIBLE?"Android не принял это обновление":"Установка отменена");
        }
    }
}
