package io.vela.client;

import android.app.Notification;
import android.app.PendingIntent;

// Desktop notifications use native tray actions.
final class TunnelCard {
    static Notification build(App app,Notification.Builder b,String status,String speed,long pauseUntil,
            PendingIntent open,PendingIntent reconnect,PendingIntent middle,PendingIntent end){return b.build();}
    static void settings(Panels ui){}
}
