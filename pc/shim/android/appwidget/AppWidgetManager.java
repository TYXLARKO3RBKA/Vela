package android.appwidget;

public class AppWidgetManager {
    public static AppWidgetManager getInstance(android.content.Context c){return null;}
    public boolean isRequestPinAppWidgetSupported(){return false;}
    public boolean requestPinAppWidget(android.content.ComponentName c,android.os.Bundle b,android.app.PendingIntent p){return false;}
}
