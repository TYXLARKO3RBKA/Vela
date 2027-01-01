package io.vela.client;

import android.content.*;

/** A computer has the tray instead of a widget and a tile. */
final class Quick {
    static final String ACTION="io.vela.QUICK_SWITCH";
    static boolean active(App a){return a.state!=App.OFF&&a.state!=App.STOPPING&&a.state!=App.PAUSED;}
    static void forget(App app){}
    static boolean consume(App app,Intent i){if(i==null||!ACTION.equals(i.getAction()))return false;i.setAction("");return true;}
    static void update(App app){Desk.state();}
    /** Phone screens that a computer never opens. */
    static final class Switch {}
    static void gallery(Panels ui){}
    static android.widget.RemoteViews widget(App app,Art a,int width){return new android.widget.RemoteViews();}
    static String status(App app,boolean en){
        return (en?new String[]{"Offline","Connecting","Checking","Connected","No response","Stopping","On hold","Paused"}:
            new String[]{"Выключен","Подключение","Проверка","Подключён","Нет ответа","Остановка","Удержание","Пауза"})[app.state];
    }
}
