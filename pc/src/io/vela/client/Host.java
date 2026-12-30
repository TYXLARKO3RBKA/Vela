package io.vela.client;

import android.text.InputType;
import android.widget.EditText;
import java.util.*;

/** What differs between a phone and a computer. */
final class Host {
    static final boolean PC=true;
    static final String MODE="pcMode",PORT="pcPort",SYSTEM="pcSystemProxy",LOCK="pcLock",TRAY="pcTray";
    /** Why the last start has failed, if that is known. */
    static volatile String failure="";
    private Host(){}
    /** True: the whole computer. False: a local proxy without administrator rights. */
    static String feed(){return Ota.WIDE;}
    static boolean tun(App app){return app.prefs.getInt(MODE,0)==0;}
    static boolean everything(App app){return tun(app);}
    static String failure(String usual){String s=failure;failure="";return s.isEmpty()?usual:s;}
    /** These protocols send their own packets, which the tunnel of a computer would catch. */
    static String refuse(App app,Profile p){
        return tun(app)&&(p.awg!=null||p.tuic!=null&&p.tuic.contains("\"server_ports\""))?"На компьютере этот протокол работает только в режиме прокси. Включи его в настройках":null;
    }
    static String word(String s,boolean english){return Words.pc(s,english);}

    private static final Set<String> PHONE=Set.of("Работа в фоне","Виджет Vela","Вибрация VPN","Блокировать снимки экрана","Сканировать QR-код","Добавить Vela в шторку",
        "Сервер и статус","Защитить вход","Выключить блокировку","Выбрать скачанный APK","Требовать блокировку Android","Держать устройство активным","Настройки VPN",
        "Скорость в уведомлении","После перезагрузки и Kill Switch","Режим туннеля","Энергосбережение включено","Энергосбережение выключено");
    static boolean hides(String title){return PHONE.contains(title);}
    /** A firewall rule can hold the traffic only where the helper may set one. */
    static boolean locked(App app){return tun(app)&&app.prefs.getBoolean(LOCK,false);}
    static String state(App app){
        if(!tun(app))return "Режим прокси не защищает от обрыва";
        return locked(app)?"Туннель и блокировка сети":"Туннель без блокировки сети";
    }

    static void settings(Ui ui,Ui.Sheet p){
        App app=ui.app;
        p.group("Компьютер");
        p.item("globe","Что идёт через Vela",tun(app)?"Весь компьютер":"Прокси · 127.0.0.1:"+ProxyLine.port(app),()->mode(ui));
        p.item("gear","Запуск и фон",Autostart.on()?"Открывается вместе с системой":"Автозапуск, фон и горячие клавиши",()->start(ui));
        p.item("globe","Незнакомая сеть",Nets.on(app)?"VPN включается сам":"Включать VPN вне своих сетей",()->Nets.panel(ui));
        p.item("shield","Установка Vela",Place.safe()?"В системной папке, файлы защищены":"В обычной папке. Установить надёжнее",Place.safe()?ui.a.primary:ui.a.bad,"next",()->Place.panel(ui));
        boolean wide=Deck.on(app);
        p.item("tiles","Панель в широком окне","Часы, серверы и скорость на одном экране",ui.a.primary,wide?"check":null,()->{app.prefs.edit().putBoolean(Deck.KEY,!wide).apply();ui.recreate();});
    }
    private static boolean off(App app){
        if(app.state==App.OFF)return true;
        app.message("Сначала отключи VPN");return false;
    }
    static void mode(Ui ui){
        App app=ui.app;boolean tun=tun(app);Ui.Sheet s=ui.new Sheet("Что идёт через Vela");
        s.item("shield","Весь компьютер","Все программы идут через VPN. При подключении система спросит пароль",ui.a.primary,tun?"check":null,()->{if(off(app))app.prefs.edit().putInt(MODE,0).apply();again(ui,()->mode(ui));});
        s.item("globe","Только прокси","Без прав администратора. Через VPN идут программы, где указан этот прокси",ui.a.primary,tun?null:"check",()->{if(off(app))app.prefs.edit().putInt(MODE,1).apply();again(ui,()->mode(ui));});
        if(!tun){
            s.group("Прокси");
            s.item("copy","Скопировать адрес","SOCKS5 и HTTP · 127.0.0.1:"+ProxyLine.port(app),()->{copy("127.0.0.1:"+ProxyLine.port(app));app.message("Скопировано");});
            boolean auth=ProxyLine.guarded(app);
            if(auth){
                s.item("copy","Скопировать логин и пароль",ProxyLine.USER+" · ••••••••",()->{copy(ProxyLine.USER+":"+ProxyLine.password(app));app.message("Скопировано");});
                s.item("copy","Скопировать ссылку с паролем","socks5h://"+ProxyLine.USER+":…@127.0.0.1:"+ProxyLine.port(app),()->{copy("socks5h://"+ProxyLine.USER+":"+ProxyLine.password(app)+"@127.0.0.1:"+ProxyLine.port(app));app.message("Скопировано");});
                s.item("refresh","Новый пароль","Старый перестанет работать",()->{if(off(app)){app.prefs.edit().putString(ProxyLine.PASS,ProxyLine.fresh()).commit();app.message("Пароль изменён");}mode(ui);});
            }
            s.item("shield","Пароль для прокси",auth?"Чужая программа не узнает адрес твоего сервера через этот прокси":app.prefs.getBoolean(SYSTEM,false)?"Не работает вместе с системным прокси":"Прокси открыт для всех программ на компьютере",ui.a.primary,auth?"check":null,()->{
                if(app.prefs.getBoolean(SYSTEM,false))app.message("Сначала выключи системный прокси");
                else if(off(app))app.prefs.edit().putBoolean(ProxyLine.AUTH,!auth).apply();
                mode(ui);
            });
            s.item("edit","Порт",String.valueOf(ProxyLine.port(app)),()->port(ui));
            boolean on=app.prefs.getBoolean(SYSTEM,false);
            s.item("gear","Включать в системе","Браузер и многие программы пойдут через Vela сами. При отключении прежняя настройка вернётся. Пароль для прокси в этом режиме не действует",ui.a.primary,on?"check":null,()->{if(off(app))app.prefs.edit().putBoolean(SYSTEM,!on).apply();mode(ui);});
            s.note("Программы без прокси работают напрямую и видят твой обычный IP. UDP работает только через SOCKS5.");
        }
        s.show();
    }
    private static void copy(String s){android.content.ClipboardManager.write.accept(s);}
    private static void again(Ui ui,Runnable next){((Main)ui).refreshPrivacyUi();next.run();}
    private static void port(Ui ui){
        App app=ui.app;Ui.Sheet s=ui.new Sheet("Порт прокси");
        EditText e=ui.input(String.valueOf(ProxyLine.PORT),false);e.setInputType(InputType.TYPE_CLASS_NUMBER);e.setText(String.valueOf(ProxyLine.port(app)));ui.fill(s.body,e);
        s.note("От 1024 до 65535. Меняй, если порт занят другой программой.");
        s.submit("Сохранить",()->{
            int n;try{n=Integer.parseInt(e.getText().toString().trim());}catch(NumberFormatException x){n=0;}
            if(n<1024||n>65535){app.message("Порт от 1024 до 65535");port(ui);return;}
            if(off(app))app.prefs.edit().putInt(PORT,n).apply();again(ui,()->mode(ui));
        });s.show();
    }
    static void start(Ui ui){
        App app=ui.app;Ui.Sheet s=ui.new Sheet("Запуск и фон");
        boolean auto=Autostart.on(),tray=app.prefs.getBoolean(TRAY,true);
        s.item("bolt","Открывать вместе с системой","Без окна, VPN сам не включается",ui.a.primary,auto?"check":null,()->{
            try{Autostart.set(!auto);}catch(Exception e){app.message("Не удалось изменить автозапуск");}again(ui,()->start(ui));
        });
        s.item("moon","Не выключать VPN при закрытии окна","Vela останется в фоне",ui.a.primary,tray?"check":null,()->{app.prefs.edit().putBoolean(TRAY,!tray).apply();start(ui);});
        s.group("Горячие клавиши");
        s.note("Ctrl + Enter · включить или выключить VPN\nCtrl + 1, 2, 3 · вкладки\nCtrl + V · добавить сервер из буфера\nEsc · назад\nCtrl + W · закрыть окно\nCtrl + Q · выйти");
        s.group("Командная строка");
        s.note("vela --on\nvela --off\nvela --toggle\nvela --status");
        s.show();
    }
    static void guard(Ui ui){
        App app=ui.app;Ui.Sheet s=ui.new Sheet("Защита при обрыве");
        s.group("При смене сервера");
        s.note("Ядро работает в отдельном процессе. Если оно остановится, туннель удерживает трафик до повторного подключения.");
        if(!tun(app))s.note("Сейчас включён режим прокси. Он не удерживает трафик программ, которые работают напрямую.");
        s.group("Если остановится сама Vela");
        {
            boolean on=app.prefs.getBoolean(LOCK,false);
            s.item("shield","Блокировать сеть без туннеля",Session.WINDOWS?"Фильтры Windows на время работы VPN. Если Vela аварийно закроется, интернета не будет до перезагрузки, нового подключения или Unlock.cmd из папки Vela":"Правило nftables на время работы VPN. Если Vela аварийно закроется, интернета не будет до перезагрузки или нового подключения. Исключения и прямые правила при этом не работают",ui.a.primary,on?"check":null,()->{if(off(app))app.prefs.edit().putBoolean(LOCK,!on).apply();again(ui,()->guard(ui));});
        }
        s.show();
    }
    /** A home screen that only a computer has. */
    interface Panel {void tick();void resized();}
    static boolean deck(Main m){return Desk.small||Deck.fits(m);}
    static Object deck(Main m,android.widget.LinearLayout body){return Desk.small?new Mini(m,body):new Deck(m,body);}
    static void tick(Object deck){((Panel)deck).tick();}
    static void resized(Object deck){((Panel)deck).resized();}
    static void focus(android.view.View v,Art a){}
}
