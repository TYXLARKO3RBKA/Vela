package android.app;

import android.content.Context;
import android.graphics.drawable.Icon;
import java.util.*;

/** What the tray shows. The buttons become items of its menu. */
public class Notification {
    public static final int VISIBILITY_SECRET=-1,FOREGROUND_SERVICE_IMMEDIATE=1;public static final String CATEGORY_SERVICE="service";
    public String title="",text="";public final List<Action> actions=new ArrayList<>();public PendingIntent open;public boolean ongoing;
    public static class Action {
        public final String title;public final PendingIntent intent;
        Action(String t,PendingIntent p){title=t;intent=p;}
        public static class Builder {private final Action a;public Builder(Icon i,CharSequence t,PendingIntent p){a=new Action(t.toString(),p);}public Action build(){return a;}}
    }
    public static class Builder {
        private final Notification n=new Notification();
        public Builder(Context c,String channel){}
        public Builder setContentTitle(CharSequence s){n.title=s.toString();return this;}
        public Builder setContentText(CharSequence s){n.text=s.toString();return this;}
        public Builder setContentIntent(PendingIntent p){n.open=p;return this;}
        public Builder addAction(Action a){n.actions.add(a);return this;}
        public Builder setOngoing(boolean on){n.ongoing=on;return this;}
        public Builder setSmallIcon(int id){return this;}
        public Builder setOnlyAlertOnce(boolean on){return this;}
        public Builder setShowWhen(boolean on){return this;}
        public Builder setVisibility(int v){return this;}
        public Builder setCategory(String s){return this;}
        public Builder setLocalOnly(boolean on){return this;}
        public Builder setForegroundServiceBehavior(int b){return this;}
        public Builder setWhen(long t){return this;}
        public Builder setUsesChronometer(boolean on){return this;}
        public Builder setChronometerCountDown(boolean on){return this;}
        public Builder setAutoCancel(boolean on){return this;}
        public Notification build(){return n;}
    }
}
