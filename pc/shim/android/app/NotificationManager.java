package android.app;

public class NotificationManager {
    public static final int IMPORTANCE_NONE=0,IMPORTANCE_LOW=2,IMPORTANCE_DEFAULT=3;
    private final java.util.Map<Integer,Notification> live=new java.util.LinkedHashMap<>();
    public boolean areNotificationsEnabled(){return true;}
    public NotificationChannel getNotificationChannel(String id){return null;}
    public void createNotificationChannel(NotificationChannel c){}
    public synchronized void notify(int id,Notification n){live.put(id,n);io.vela.client.Desk.notice(id,n);}
    public synchronized void cancel(int id){if(live.remove(id)!=null)io.vela.client.Desk.notice(id,null);}
    public synchronized android.service.notification.StatusBarNotification[] getActiveNotifications(){
        return live.keySet().stream().map(android.service.notification.StatusBarNotification::new).toArray(android.service.notification.StatusBarNotification[]::new);
    }
}
