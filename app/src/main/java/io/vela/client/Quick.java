package io.vela.client;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.*;
import android.net.VpnService;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.RemoteViews;

public final class Quick extends AppWidgetProvider {
    static final String ACTION="io.vela.QUICK_SWITCH";
    static boolean active(App a){return a.state!=App.OFF&&a.state!=App.STOPPING&&a.state!=App.PAUSED;}
    // Android holds a capability for the non-exported entry point. The relay to
    // Main carries a short-lived, single-use value that exists only in this process.
    public static final class Entry extends Activity {
        @Override public void onCreate(android.os.Bundle state){
            super.onCreate(state);
            try{if(state==null)startActivity(action(this).setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));}
            finally{finish();}
        }
    }
    static Intent action(Context c){
        App app=(App)c.getApplicationContext();
        app.widgetTicket=java.util.UUID.randomUUID().toString();
        app.widgetDeadline=android.os.SystemClock.elapsedRealtime()+15000;
        return new Intent(c,Main.class).setAction(ACTION).putExtra("token",app.widgetTicket)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }
    static void forget(App app){app.widgetTicket=null;app.widgetDeadline=0;}
    static boolean consume(App app,Intent intent){
        if(intent==null||!ACTION.equals(intent.getAction())||app.widgetTicket==null)return false;
        if(android.os.SystemClock.elapsedRealtime()>=app.widgetDeadline){app.widgetTicket=null;return false;}
        try{if(!app.widgetTicket.equals(intent.getStringExtra("token")))return false;}
        catch(RuntimeException invalid){return false;}
        app.widgetTicket=null;app.widgetDeadline=0;intent.removeExtra("token");return true;
    }
    static PendingIntent launch(Context context){
        Intent home=new Intent(context,Entry.class).setAction(ACTION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(context,44,home,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    static void update(App app){
        try{
            AppWidgetManager manager=AppWidgetManager.getInstance(app);
            ComponentName name=new ComponentName(app,Quick.class);
            if(manager.getAppWidgetIds(name).length>0){
                Art palette=new Art(app,app);
                for(int id:manager.getAppWidgetIds(name)){
                    int width=manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH);
                    manager.updateAppWidget(id,widget(app,palette,width));
                }
            }
            TileService.requestListeningState(app,new ComponentName(app,Switch.class));
        }catch(RuntimeException ignored){}
    }
    static String status(App app,boolean en){
        String[] statuses=en?new String[]{"Offline","Connecting","Checking","Connected","No response","Stopping","On hold","Paused"}:
            new String[]{"Выключен","Подключение","Проверка","Подключён","Нет ответа","Остановка","Удержание","Пауза"};
        return statuses[app.state];
    }
    static RemoteViews widget(App app,Art a,int width){
        RemoteViews v=new RemoteViews(app.getPackageName(),R.layout.quick);
        boolean en=app.prefs.getBoolean("en",false);
        String label=active(app)?(en?"Disconnect":"Отключить"):(en?"Connect":"Подключить");
        if(app.alwaysOn)label=en?"VPN settings":"Настройки VPN";
        String state=status(app,en);
        int color=app.state==App.ON?0xff86edc1:app.state==App.HOLD||app.state==App.UNREACHABLE?
            0xffffb3ac:Art.mix(a.primary,Color.WHITE,.64f);
        v.setTextViewText(R.id.quick_text,"Vela");
        String[] compact=en?new String[]{"Off","Start","Test","On","Error","Stop","Hold","Pause"}:
            new String[]{"Выкл.","Старт","Тест","Вкл.","Сбой","Стоп","Ждём","Пауза"};
        v.setTextViewText(R.id.quick_status,width>0&&width<145?compact[app.state]:state);
        v.setTextColor(R.id.quick_status,color);
        v.setContentDescription(R.id.quick_area,"Vela · "+state+" · "+label);
        Bitmap button=Bitmap.createBitmap(120,120,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(button);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);canvas.drawCircle(60,60,59,p);
        p.setColor(0xff102738);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(8);p.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawArc(31,32,89,90,-49,278,false,p);canvas.drawLine(60,28,60,57,p);
        v.setImageViewBitmap(R.id.quick_power,button);
        v.setOnClickPendingIntent(R.id.quick_area,launch(app));
        return v;
    }
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager w,int id,android.os.Bundle options){
        update((App)c.getApplicationContext());
    }
    public void onUpdate(Context c,AppWidgetManager w,int[] ids){update((App)c.getApplicationContext());}
    public static final class Switch extends TileService {
        @Override public void onStartListening(){
            App app=(App)getApplication();
            Tile t=getQsTile();
            if(t!=null){t.setLabel("Vela");
                if(Build.VERSION.SDK_INT>=29){
                    Vault.Entry e=app.data.current();
                    boolean details=!app.privateMode()&&app.prefs.getBoolean("tileDetails",false)&&!app.locked&&!app.gated();
                    String state=new String[]{"Выкл.","Запуск","Проверка","Вкл.","Нет ответа","Остановка","Удержание","Пауза"}[app.state];
                    t.setSubtitle(details?state+(e==null?"":" · "+e.name()):"");
                }
                t.setState(active(app)?Tile.STATE_ACTIVE:Tile.STATE_INACTIVE);t.updateTile();}
        }
        @Override public void onClick(){
            App a=(App)getApplication();
            if(!isLocked()&&a.share==null&&!a.busy&&!a.locked&&!a.alwaysOn&&!a.gated()){
                if(a.state==App.PAUSED&&a.tunnel!=null){a.tunnel.resume();return;}
                if(active(a)){startService(new Intent(a,Tunnel.class).setAction(Tunnel.STOP));return;}
                Vault.Entry e=a.data.current();
                if(e!=null&&!e.p.plain&&a.trial==null&&VpnService.prepare(a)==null){
                    startForegroundService(new Intent(a,Tunnel.class).setAction(Tunnel.START));return;
                }
            }
            if(Build.VERSION.SDK_INT>=34)startActivityAndCollapse(launch(this));
            else startActivityAndCollapse(action(this));
        }
    }
}
