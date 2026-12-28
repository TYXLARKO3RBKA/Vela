package android.net;

import android.app.*;
import android.content.*;
import android.os.ParcelFileDescriptor;
import java.util.*;

public class VpnService extends Service {
    public static final String SERVICE_INTERFACE="android.net.VpnService";
    public static Intent prepare(Context c){return null;}
    public boolean isAlwaysOn(){return false;}
    public boolean isLockdownEnabled(){return false;}
    public void onRevoke(){}
    public class Builder {
        public int mtu=1400;public boolean v4,v6;public String dns="";
        public final List<String> only=new ArrayList<>(),except=new ArrayList<>();
        public Builder setSession(String s){return this;}
        public Builder setConfigureIntent(PendingIntent p){return this;}
        public Builder setMtu(int n){mtu=n;return this;}
        public Builder addAddress(String a,int bits){if(a.contains(":"))v6=true;else v4=true;return this;}
        public Builder addRoute(String a,int bits){return this;}
        public Builder addDnsServer(String s){dns=s;return this;}
        public Builder setMetered(boolean on){return this;}
        public Builder addAllowedApplication(String s)throws android.content.pm.PackageManager.NameNotFoundException{only.add(s);return this;}
        public Builder addDisallowedApplication(String s)throws android.content.pm.PackageManager.NameNotFoundException{if(!s.equals(getPackageName()))except.add(s);return this;}
        public ParcelFileDescriptor establish()throws Exception{return io.vela.client.Desk.establish(this);}
    }
}
