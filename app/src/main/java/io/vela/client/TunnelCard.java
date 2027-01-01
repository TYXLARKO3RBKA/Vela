package io.vela.client;

import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

/** SystemUI owns the timer and the controls. No Activity, media session or audio focus. */
final class TunnelCard {
    private static final String COLOR="noticeColor", ART="noticeArt", WAVE="noticeWave";
    private static final String[] RU={"Material You","Цвета Vela","Мята","Сирень"};
    private static final String[] EN={"Material You","Vela colours","Mint","Lilac"};
    private final int ink,muted,primary,onPrimary,secondary,warning;
    private final boolean en;
    private final App app;
    private static int choice(App app){return Tuning.index(app.prefs,COLOR,RU.length);}
    private static String label(App app){
        int i=choice(app);
        if(i==0&&Build.VERSION.SDK_INT<31)i=1;
        return (app.prefs.getBoolean("en",false)?EN:RU)[i];
    }
    private TunnelCard(App app,boolean night){
        this.app=app;en=app.prefs.getBoolean("en",false);
        int choice=choice(app);
        int color=choice==2?0xff007066:choice==3?0xff7050a1:new Art(app,app).seed;
        if(choice==0&&Build.VERSION.SDK_INT>=31){
            color=app.getColor(night?android.R.color.system_accent1_200:android.R.color.system_accent1_600);
        }
        // Keep custom Vela palettes legible even with black or white accent colours.
        primary=night?(Color.luminance(color)<.41?Art.mix(color,Color.WHITE,.64f):color)
            :(Color.luminance(color)>.18?Art.mix(color,Color.BLACK,.55f):color);
        int surface=Art.mix(night?0xff111318:0xfff9f9ff,color,night?.14f:.105f);
        ink=Art.mix(night?Color.WHITE:Color.BLACK,color,.16f);
        muted=Art.mix(ink,surface,.22f);
        secondary=Art.mix(surface,primary,.17f);
        onPrimary=Art.foreground(primary);
        warning=night?0xffffc987:0xff883e00;
    }
    private static void tint(RemoteViews v,int id,int color){v.setInt(id,"setColorFilter",color);}
    private static void action(RemoteViews v,int id,String label,PendingIntent target){
        v.setContentDescription(id,label);
        if(target!=null)v.setOnClickPendingIntent(id,target);
    }
    private RemoteViews render(boolean big,String title,String detail,boolean caution,long time,boolean paused,
            boolean toggle,boolean policy,boolean retry,boolean connected,PendingIntent open,PendingIntent reconnect,
            PendingIntent middle,PendingIntent end){
        RemoteViews v=new RemoteViews(app.getPackageName(),big?R.layout.notice_card:R.layout.notice_small);
        int accent=caution?warning:primary;
        tint(v,R.id.n_dot,accent);
        v.setTextViewText(R.id.n_status,title);v.setTextColor(R.id.n_status,ink);
        v.setTextViewText(R.id.n_detail,detail);v.setTextColor(R.id.n_detail,caution?warning:muted);
        boolean clock=time!=0&&(paused||app.prefs.getBoolean("noticeTimer",true));
        v.setViewVisibility(R.id.n_time,clock?View.VISIBLE:View.GONE);
        v.setTextColor(R.id.n_time,ink);v.setChronometerCountDown(R.id.n_time,paused);
        v.setChronometer(R.id.n_time,time,null,clock);
        if(!big)return v;
        v.setViewVisibility(R.id.n_art,app.prefs.getBoolean(ART,true)?View.VISIBLE:View.GONE);
        tint(v,R.id.n_art,primary);tint(v,R.id.n_wave,accent);
        // SystemUI drives the vector only while visible. No per-frame notification updates.
        boolean moving=connected&&app.prefs.getBoolean(WAVE,true)&&ValueAnimator.areAnimatorsEnabled();
        if(Build.VERSION.SDK_INT>=31)
            v.setColorStateList(R.id.n_motion,"setIndeterminateTintList",ColorStateList.valueOf(accent));
        v.setViewVisibility(R.id.n_wave,moving?View.GONE:View.VISIBLE);
        v.setViewVisibility(R.id.n_motion,moving?View.VISIBLE:View.GONE);
        tint(v,R.id.n_left_bg,secondary);tint(v,R.id.n_right_bg,secondary);
        tint(v,R.id.n_center_bg,primary);
        v.setImageViewResource(R.id.n_left_icon,retry?R.drawable.notice_restart:R.drawable.sail);
        v.setImageViewResource(R.id.n_right_icon,policy?R.drawable.notice_settings:R.drawable.disconnect);
        v.setImageViewResource(R.id.n_center_icon,paused?R.drawable.notice_play:toggle?R.drawable.notice_pause:R.drawable.sail);
        tint(v,R.id.n_left_icon,ink);tint(v,R.id.n_right_icon,ink);tint(v,R.id.n_center_icon,onPrimary);
        String launch=en?"Open Vela":"Открыть Vela";
        String text=paused?(en?"Resume":"Включить"):toggle?(en?"Pause 5 min":"Пауза 5 мин"):launch;
        v.setTextViewText(R.id.n_label,text);v.setTextColor(R.id.n_label,onPrimary);
        v.setViewVisibility(R.id.n_left,!retry&&!toggle?View.GONE:View.VISIBLE);
        action(v,R.id.n_left,retry?(en?"Reconnect":"Переподключить"):launch,retry?reconnect:open);
        action(v,R.id.n_center,text,toggle?middle:open);
        action(v,R.id.n_right,policy?(en?"VPN settings":"Настройки VPN"):(en?"Disconnect":"Отключить"),end);
        return v;
    }
    static Notification build(App app,Notification.Builder b,String status,String speed,long pauseUntil,
            PendingIntent open,PendingIntent reconnect,PendingIntent middle,PendingIntent end){
        boolean night=(app.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        TunnelCard card=new TunnelCard(app,night);
        boolean en=card.en,paused=app.state==App.PAUSED;
        boolean caution=paused||app.state==App.UNREACHABLE||app.state==App.HOLD||status.contains("VLESS");
        String title=en?Lang.english(status):status;
        if(en){
            switch(status){
                case "Подключение":title="Connecting";break;
                case "Пауза":title="Paused";break;
                case "VPN включён, нет сети":title="Offline";break;
                case "VPN включён, нет ответа":title="No response";break;
                case "Проверка соединения":title="Checking connection";break;
                case "Проверяем новую сеть":title="Checking network";break;
                case "VLESS без защиты":title="Unprotected VLESS";break;
            }
        }
        String detail=app.alwaysOn?(en?"Always-on VPN":"Постоянный VPN"):(en?"VPN in background":"VPN работает в фоне");
        if(paused)detail=en?"Traffic bypasses VPN":"Трафик идёт напрямую";
        else if(app.state==App.HOLD){
            title=en?"Traffic paused":"Трафик остановлен";
            detail=status.startsWith("Включи")?(en?"Enable VPN lockdown":"Включи блокировку Android"):
                (en?"Waiting for connection":"Ждём подключения");
        }else if(!speed.isEmpty())detail=speed;
        else if(app.state==App.STARTING||app.state==App.OFF)detail=en?"Starting VPN":"Запускаем VPN";
        else if(app.state==App.VERIFY)detail=en?"Checking the tunnel":"Проверяем туннель";
        long base=paused?pauseUntil:app.started;
        RemoteViews small=card.render(false,title,detail,caution,base,paused,false,false,false,false,null,null,null,null);
        RemoteViews large=card.render(true,title,detail,caution,base,paused,middle!=null,app.alwaysOn,
            reconnect!=null,app.state==App.ON,open,reconnect,middle,end);
        return b.setStyle(new Notification.DecoratedCustomViewStyle()).setColor(card.primary)
            .setCustomContentView(small).setCustomBigContentView(large)
            .setContentTitle(title).setContentText(detail).build();
    }
    private static void refresh(Panels ui){
        if(ui.app.tunnel!=null)ui.app.tunnel.noticeOptions();
        settings(ui);
    }
    static void settings(Panels ui){
        App app=ui.app;
        boolean en=app.prefs.getBoolean("en",false),player=app.prefs.getBoolean("noticePlayer",true);
        Ui.Sheet s=ui.new Sheet(en?"VPN notification":"Шторка VPN");
        if(player){
            // The transparent preview sits on the settings sheet, which can use a different theme from Android.
            TunnelCard card=new TunnelCard(app,ui.a.dark);
            boolean bits=app.prefs.getBoolean(Rate.BITS,false);
            String speed=app.noticeSpeed()?"↓ "+Rate.label(275000,bits,en)+"   ↑ "+Rate.label(22100,bits,en):
                (en?"VPN in background":"VPN работает в фоне");
            boolean pause=!app.alwaysOn&&!app.guard()&&!app.prefs.getBoolean("strict",false)&&app.prefs.getBoolean("noticePause",true);
            RemoteViews preview=card.render(true,en?"Connected":"Подключено",speed,false,
                SystemClock.elapsedRealtime()-32000,false,pause,app.alwaysOn,true,true,null,null,null,null);
            View sample=preview.apply(ui,s.body);
            sample.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            ui.fill(s.body,sample);
        }
        Runnable redraw=()->refresh(ui);
        ui.option(s,"apps",en?"Player style":"Вид плеера",player?"Material You":(en?"Standard Android":"Стандартный Android"),"noticePlayer",true,redraw);
        if(player){
            s.item("palette",en?"Colour":"Палитра",label(app),()->{
                Ui.Sheet colors=ui.new Sheet(en?"Notification colour":"Цвет шторки");
                for(int i=Build.VERSION.SDK_INT>=31?0:1;i<RU.length;i++){
                    int k=i;
                    colors.item("palette",(en?EN:RU)[i],"",ui.a.primary,
                        label(app).equals((en?EN:RU)[i])?"check":null,()->{
                            app.prefs.edit().putInt(COLOR,k).apply();refresh(ui);
                        });
                }
                colors.show();
            });
            ui.option(s,"refresh",en?"Animate wave":"Движение волны",
                en?"While VPN is connected":"Пока VPN подключён",WAVE,true,redraw);
            ui.option(s,"globe",en?"Illustration":"Иллюстрация",en?"Sailboat":"Парусник",ART,true,redraw);
        }
        ui.option(s,"refresh",en?"Timer":"Таймер",en?"Connection duration":"Время подключения","noticeTimer",true,redraw);
        if(!app.lite())ui.option(s,"ping","Скорость в уведомлении","Загрузка и отдача","noticeSpeed",true,()->settings(ui));
        else s.note(en?"Speed is hidden in lite mode":"Скорость скрыта в лёгком режиме");
        if(!app.alwaysOn&&!app.guard()&&!app.prefs.getBoolean("strict",false))
            ui.option(s,"shield",en?"Pause button":"Кнопка паузы",en?"Traffic bypasses VPN for 5 min":"5 минут напрямую без VPN","noticePause",true,redraw);
        else s.note(en?"Pause unavailable under the current VPN policy":"В этом режиме VPN пауза недоступна");
        s.submit("Готово",ui::backgroundPanel);s.show();
    }
}
