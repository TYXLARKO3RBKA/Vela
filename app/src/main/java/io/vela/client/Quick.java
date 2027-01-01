package io.vela.client;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.os.SystemClock;
import android.view.*;
import android.net.VpnService;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.*;

public class Quick extends AppWidgetProvider {
    // Keep the original Quick provider so already pinned switches survive upgrades.
    public static final class Mini extends Quick {}
    public static final class Timer extends Quick {}
    public static final class Voyage extends Quick {}
    private static final Class<?>[] PROVIDERS={Mini.class,Quick.class,Timer.class,Voyage.class};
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
        AppWidgetManager manager=null;
        try{manager=AppWidgetManager.getInstance(app);}catch(RuntimeException ignored){}
        if(manager!=null)for(Class<?> provider:PROVIDERS){
            try{
                for(int id:manager.getAppWidgetIds(new ComponentName(app,provider)))
                    publish(app,manager,provider,id,null);
            }catch(RuntimeException unavailable){/* The launcher may be restarting. */}
        }
        try{TileService.requestListeningState(app,new ComponentName(app,Switch.class));}
        catch(RuntimeException ignored){}
    }
    private static void publish(App app,AppWidgetManager manager,Class<?> provider,int id,android.os.Bundle options){
        try{
            if(options==null)options=manager.getAppWidgetOptions(id);
            int width=options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH);
            manager.updateAppWidget(id,render(app,provider,width,false));
        }catch(RuntimeException removed){/* A widget may be removed during an update. */}
    }
    static String status(App app,boolean en){
        String[] statuses=en?new String[]{"Offline","Connecting","Checking","Connected","No response","Stopping","On hold","Paused"}:
            new String[]{"Выключен","Подключение","Проверка","Подключён","Нет ответа","Остановка","Удержание","Пауза"};
        return statuses[app.state];
    }
    static RemoteViews widget(App app,Art a,int width){return render(app,Quick.class,width,false);}
    static RemoteViews render(App app,Class<?> provider,int width,boolean preview){
        boolean mini=provider==Mini.class,timer=provider==Timer.class,voyage=provider==Voyage.class;
        int layout=mini?R.layout.widget_mini:timer?R.layout.widget_timer:voyage?R.layout.widget_voyage:R.layout.quick;
        RemoteViews v=new RemoteViews(app.getPackageName(),layout);
        boolean en=app.prefs.getBoolean("en",false);
        int root=mini?R.id.quick_power:R.id.quick_area;
        int power;
        switch(app.state){
            case App.ON:power=R.drawable.widget_power;break;
            case App.OFF:power=R.drawable.widget_idle;break;
            case App.HOLD:case App.UNREACHABLE:power=R.drawable.widget_warning;break;
            case App.PAUSED:power=R.drawable.widget_pause;break;
            default:power=R.drawable.widget_pending;
        }
        v.setImageViewResource(R.id.quick_power,power);
        String state=status(app,en);
        if(!mini){
            String[] compact=en?new String[]{"Off","Start","Test","On","Error","Stop","Hold","Pause"}:
                new String[]{"Выкл.","Старт","Тест","Вкл.","Сбой","Стоп","Ждём","Пауза"};
            int limit=timer?120:voyage?225:149;
            v.setTextViewText(R.id.quick_status,width>0&&width<limit?compact[app.state]:state);
        }
        if(timer||voyage){
            // The launcher ticks the clock locally. Never schedule per-second wakeups.
            boolean running=app.started>0&&(app.state==App.ON||app.state==App.VERIFY||app.state==App.UNREACHABLE);
            long now=SystemClock.elapsedRealtime();
            v.setChronometer(R.id.quick_time,running?app.started:now,null,running);
            // A launcher can reapply cached RemoteViews long after disconnection.
            if(!running)v.setTextViewText(R.id.quick_time,"00:00");
        }
        if(!preview){
            String label=active(app)?(en?"Disconnect":"Отключить"):(en?"Connect":"Подключить");
            if(app.alwaysOn)label=en?"VPN settings":"Настройки VPN";
            else if(app.state==App.PAUSED)label=en?"Resume":"Возобновить";
            v.setContentDescription(root,"Vela · "+state+" · "+label);
            v.setOnClickPendingIntent(root,launch(app));
        }
        return v;
    }
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager w,int id,android.os.Bundle options){
        publish((App)c.getApplicationContext(),w,getClass(),id,options);
    }
    @Override public void onUpdate(Context c,AppWidgetManager w,int[] ids){
        for(int id:ids)publish((App)c.getApplicationContext(),w,getClass(),id,null);
    }
    static void gallery(Panels ui){
        boolean en=ui.app.prefs.getBoolean("en",false);
        Ui.Sheet s=ui.new Sheet(en?"Vela widgets":"Виджеты Vela");
        boolean pin=false;
        try{
            AppWidgetManager manager=AppWidgetManager.getInstance(ui);
            pin=manager!=null&&manager.isRequestPinAppWidgetSupported();
        }catch(RuntimeException ignored){}
        String help="Удерживай свободное место на рабочем столе и выбери «Виджеты» → Vela.";
        s.note(pin?(en?"Tap a widget to add it to your home screen.":"Нажми, чтобы добавить на рабочий стол."):help);
        LinearLayout row=ui.row();
        ui.add(row,choice(ui,Mini.class,en?"Button":"Кнопка","1×1",68,68,pin),112,Ui.W);
        ui.space(row,12);
        ui.add(row,choice(ui,Quick.class,en?"Status":"Статус","3×1",196,68,pin),0,Ui.W,1);
        ui.fill(s.body,row);ui.space(s.body,12);
        row=ui.row();
        ui.add(row,choice(ui,Timer.class,en?"Timer":"Таймер","2×2",146,136,pin),0,Ui.W,1);
        ui.space(row,16);
        LinearLayout details=ui.col();
        ui.add(details,ui.a.icon("shield",ui.a.primary,23),24,24);
        ui.space(details,6);
        ui.fill(details,ui.text(en?"VPN switch":"Управление VPN",15,ui.a.ink,true));
        ui.space(details,5);
        TextView info=ui.text(en?"Tap to connect or disconnect. App lock still applies. Server names stay hidden.":
            "Нажатие переключает VPN с учётом блокировки входа. Имя сервера скрыто.",13,ui.a.muted,false);
        info.setLineSpacing(ui.d(2),1);ui.fill(details,info);ui.pad(details,0,0,0,28);
        ui.add(row,details,0,Ui.W,1);
        ui.fill(s.body,row);ui.space(s.body,12);
        ui.fill(s.body,choice(ui,Voyage.class,en?"Sail":"Парус","4×2",320,146,pin));
        s.show();
    }
    private static View choice(Panels ui,Class<?> type,String title,String size,int width,int height,boolean pin){
        LinearLayout column=ui.col();column.setGravity(Gravity.CENTER_HORIZONTAL);
        try{
            View sample=render(ui.app,type,width,true).apply(ui,column);
            sample.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            ui.add(column,sample,type==Mini.class?width:Ui.F,height);
        }catch(RuntimeException unavailable){/* Keep pinning available even on a host without previews. */}
        LinearLayout caption=ui.row();caption.setGravity(Gravity.CENTER);
        TextView name=ui.label(title+"  "+size,13,ui.a.ink,true);name.setGravity(Gravity.CENTER);
        name.setMaxWidth(ui.d(type==Mini.class?86:132));
        ui.add(caption,name,Ui.W,Ui.W);
        if(pin){ui.space(caption,3);ui.add(caption,ui.a.icon("plus",ui.a.primary,16),17,17);}
        ui.add(column,caption,Ui.F,40);
        if(pin)ui.action(column,ui.tr("Добавить на рабочий стол")+" · "+title+" "+size,()->{
            try{
                AppWidgetManager manager=AppWidgetManager.getInstance(ui);
                if(manager.requestPinAppWidget(new ComponentName(ui,type),null,null))return;
            }catch(RuntimeException unavailable){}
            Toast.makeText(ui,ui.tr("Удерживай свободное место на рабочем столе и выбери «Виджеты» → Vela."),Toast.LENGTH_LONG).show();
        });
        return column;
    }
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
