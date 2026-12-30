package android.provider;

public final class Settings {
    public static final String ACTION_SETTINGS="settings",ACTION_VPN_SETTINGS="settings.vpn",ACTION_APPLICATION_DETAILS_SETTINGS="settings.app",ACTION_APP_NOTIFICATION_SETTINGS="settings.notice",
        ACTION_CHANNEL_NOTIFICATION_SETTINGS="settings.channel",ACTION_MANAGE_UNKNOWN_APP_SOURCES="settings.sources",EXTRA_APP_PACKAGE="app",EXTRA_CHANNEL_ID="channel";
    public static final class Secure {
        public static final String ANDROID_ID="android_id";
        /** A random number of this installation. Nothing about the computer is read. */
        public static String getString(android.content.ContentResolver r,String name){
            android.content.SharedPreferences p=android.content.Context.application.getSharedPreferences("device",0);String id=p.getString("id","");
            if(id.isEmpty()){byte[] b=new byte[8];new java.security.SecureRandom().nextBytes(b);StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format("%02x",x&255));id=s.toString();if(!p.edit().putString("id",id).commit())return null;}
            return id;
        }
    }
    public static final class Global {public static int getInt(android.content.ContentResolver r,String name,int usual){return usual;}}
}
