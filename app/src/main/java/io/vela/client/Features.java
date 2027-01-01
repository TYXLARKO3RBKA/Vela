package io.vela.client;

import android.app.*;
import android.os.*;
import android.net.Uri;
import android.hardware.biometrics.BiometricPrompt;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

abstract class Features extends Ui {
    static final int SAVE=90,RESTORE=91,UPGRADE=92;
    private CancellationSignal prompt;
    private Runnable deferred;
    private boolean foreground;
    boolean sealed;
    void whenUnlocked(Runnable next){
        if(isFinishing()||isDestroyed())return;
        if(sealed||!foreground&&app.gated())deferred=next;
        else next.run();
    }
    void lock(){
        if(!app.gated()||app.pass&&!app.prefs.getBoolean("gate",false))return;
        sealed=true;
        protectSecret(getWindow());
        findViewById(android.R.id.content).setVisibility(View.INVISIBLE);
        for(Dialog d:new ArrayList<>(sheets))d.hide();
    }
    void unlock(){
        if(!sealed)return;
        if(Pin.on(app.prefs)){askPin();return;}
        auth(this::opened,this::finish);
    }
    private void opened(){
            sealed=false;app.pass=true;
            findViewById(android.R.id.content).setVisibility(View.VISIBLE);
            for(Dialog d:new ArrayList<>(sheets))d.show();
            Runnable next=deferred;deferred=null;
            if(next!=null)next.run();
            afterUnlock();
    }
    private Dialog gate;
    /** A window of its own: everything else of Vela is hidden and deaf while it is locked. */
    private void askPin(){
        if(gate!=null||!foreground||isFinishing()||isDestroyed())return;
        Dialog d=gate=new Dialog(this,android.R.style.Theme_Material_Light_NoActionBar);Window w=d.getWindow();
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(a.bg));w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout all=col();all.setGravity(CENTER);all.setBackgroundColor(a.bg);pad(all,28,28,28,28);all.setFilterTouchesWhenObscured(true);noCapture(all,true);
        add(all,a.icon("logo",a.primary,64),72,72);space(all,14);TextView title=label("Введи код",23,a.ink,true);title.setGravity(CENTER);add(all,title,F,34);space(all,12);
        EditText field=codeField("Код");field.setGravity(CENTER);LinearLayout box=col();fill(box,field);space(box,10);
        TextView say=text("",14,a.bad,false);say.setGravity(CENTER);fill(box,say);space(box,6);
        boolean[] busy={false};
        LinearLayout go=button("Открыть",null,true,()->{});add(box,go,F,52);add(all,box,Math.min(320,getResources().getConfiguration().screenWidthDp-56),W);
        Runnable tryIt=()->{
            if(busy[0])return;
            long left=Pin.wait(app.prefs,Pin.now(),Pin.boot(this));if(left>0){say.setText(tr("Подожди")+" · "+left+" "+tr("с"));return;}
            String code=field.getText().toString();field.getText().clear();if(!Pin.fits(code)){say.setText(tr("Код из 4–12 цифр"));return;}
            busy[0]=true;say.setText("…");
            new Thread(()->{
                int got;try{got=Pin.check(app.prefs,code,Pin.now(),Pin.boot(this));}catch(java.security.GeneralSecurityException e){got=Pin.WRONG;}
                int result=got;
                app.ui.post(()->{
                    busy[0]=false;if(gate!=d||isDestroyed())return;
                    if(result==Pin.WRONG){long wait=Pin.wait(app.prefs,Pin.now(),Pin.boot(this));say.setText(wait>0?tr("Подожди")+" · "+wait+" "+tr("с"):tr("Неверный код"));return;}
                    boolean empty=result==Pin.EMPTY,other=empty||app.vault.decoy;
                    // Windows and plans of one side must not open on the other: they show and change its servers.
                    if(other){deferred=null;for(Dialog x:new ArrayList<>(sheets))x.dismiss();sheets.clear();forgetPlans();}
                    gate=null;d.dismiss();
                    if(empty||!app.prefs.getBoolean("gate",false)){app.decoy(empty);opened();}
                    // Both locks are on: the main code alone is not enough.
                    else auth(()->{app.decoy(false);opened();},this::finish);
                });
            },"vela-pin").start();
        };
        // The usual helper ignores touches while Vela is locked, so this button has its own listener.
        go.setOnClickListener(v->tryIt.run());field.setOnEditorActionListener((v,id,e)->{tryIt.run();return true;});
        d.setCancelable(false);d.setContentView(all);d.show();w.setLayout(F,F);field.requestFocus();
    }
    private void forgetGate(){Dialog d=gate;gate=null;if(d!=null)d.dismiss();}
    EditText codeField(String hint){
        EditText e=secretField(hint);e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);e.setSingleLine();return e;
    }
    void pinPanel(){
        Sheet s=new Sheet("Код входа");protectSecret(s.dialog.getWindow());
        if(Pin.on(app.prefs)){
            s.note("Vela спрашивает код при каждом открытии. Второй код открывает пустую Vela без серверов и выключает VPN.");
            if(app.vault.decoy){s.note("Сначала открой Vela основным кодом");s.show();return;}
            EditText now=codeField("Основной код");fill(s.body,now);space(s.body,10);s.beforeClose=()->clearField(now);
            add(s.body,button("Выключить код",null,true,()->{
                String code=now.getText().toString();now.getText().clear();long left=Pin.wait(app.prefs,Pin.now(),Pin.boot(this));
                if(left>0){now.setError(tr("Подожди")+" · "+left+" "+tr("с"));return;}
                new Thread(()->{
                    boolean ok;try{ok=Pin.check(app.prefs,code,Pin.now(),Pin.boot(this))==Pin.OPEN&&Pin.remove(app.prefs);}catch(java.security.GeneralSecurityException e){ok=false;}
                    boolean done=ok;app.ui.post(()->{if(s.closing)return;if(!done){now.setError(tr("Неверный код"));return;}s.dialog.dismiss();Quick.update(app);app.message("Код выключен");});
                },"vela-pin").start();
            }),F,52);s.show();return;
        }
        s.note("Основной код открывает твою Vela. Второй открывает пустую, как будто серверов в ней нет. Пригодится, если попросят показать телефон.");
        s.note("Это защита от чужих глаз, а не от проверки устройства специалистом. Забытый код не восстановить: придётся стереть данные Vela.");
        EditText real=codeField("Основной код, 4–12 цифр"),again=codeField("Повтори основной код"),other=codeField("Второй код для пустой Vela");
        fill(s.body,real);space(s.body,8);fill(s.body,again);space(s.body,8);fill(s.body,other);space(s.body,12);
        s.beforeClose=()->{clearField(real);clearField(again);clearField(other);};
        add(s.body,button("Включить",null,true,()->{
            String x=real.getText().toString(),y=other.getText().toString();
            if(!Pin.fits(x)){real.setError(tr("Код из 4–12 цифр"));return;}
            if(!x.equals(again.getText().toString())){again.setError(tr("Коды не совпадают"));return;}
            if(!Pin.fits(y)||x.equals(y)){other.setError(tr(x.equals(y)?"Коды должны отличаться":"Код из 4–12 цифр"));return;}
            s.dialog.dismiss();
            new Thread(()->{
                boolean ok;try{ok=Pin.save(app.prefs,x,y);}catch(java.security.GeneralSecurityException e){ok=false;}
                boolean done=ok;app.ui.post(()->{app.pass=true;Quick.update(app);app.message(done?"Код включён":"Не удалось сохранить настройку");});
            },"vela-pin").start();
        }),F,52);s.show();
    }
    // ---- To another device of the same network -------------------------------------
    void sendPanel(){
        if(!app.editable())return;
        if(app.data.entries.values().stream().noneMatch(e->!e.p.plain&&!e.p.blocked)){app.message("Нет защищённых профилей");return;}
        Sheet s=new Sheet("Отправить на другое устройство");protectSecret(s.dialog.getWindow());
        s.note("Оба устройства должны быть в одной сети Wi-Fi, VPN на них выключен. На другом устройстве открой Vela → «Конфиденциальность» → «Получить по коду».");
        s.note("Передаются серверы с ключами и правила. Они зашифрованы ключом из кода и не идут через интернет. Код действует 5 минут и один раз.");
        Switch feeds=Fonts.on(new Switch(this));feeds.setText(tr("Вместе со ссылками подписок"));feeds.setTextSize(15);feeds.setTextColor(a.ink);feeds.setMinHeight(d(52));feeds.setSaveEnabled(false);fill(s.body,feeds);
        s.submit("Показать код",()->{boolean links=feeds.isChecked();sensitiveAction(()->showCode(links));});s.show();
    }
    private void showCode(boolean links){
        List<String> mine=Share.addresses();String at=mine.size()<2?null:mine.get(1);
        if(at==null){app.message("Подключись к Wi-Fi");return;}
        Pair pair;byte[] plain;
        try{plain=Vault.encode(Transfer.portable(new Vault.Data(app.data),links));}catch(Exception e){app.message("Нет защищённых профилей");return;}
        try{pair=new Pair(java.net.InetAddress.getByName(at));}catch(IOException e){Arrays.fill(plain,(byte)0);app.message("Не удалось открыть порт в этой сети");return;}
        Sheet s=new Sheet("Код для другого устройства");protectSecret(s.dialog.getWindow());
        TextView big=text(pair.code,25,a.ink,true);big.setTypeface(Typeface.MONOSPACE);big.setGravity(CENTER);big.setLineSpacing(d(6),1);pad(big,10,18,10,18);big.setBackground(a.round(a.tint,22));fill(s.body,big);space(s.body,10);
        TextView say=text("Жду другое устройство…",15,a.primary,true);say.setGravity(CENTER);fill(s.body,say);space(s.body,8);
        s.note("Никому не показывай код: с ним получают твои серверы. Закрой окно, чтобы отменить.");
        if(Host.PC)s.note("Если компьютер закрыт брандмауэром, отправляй с телефона на компьютер, а не наоборот.");
        s.afterClose=pair::close;
        new Thread(()->{
            boolean ok;try{pair.send(plain);ok=true;}catch(Exception e){ok=false;}
            boolean done=ok;app.ui.post(()->{if(!s.closing&&s.dialog.isShowing())say.setText(tr(done?"Передано ✓":"Время вышло. Покажи новый код"));if(done)app.message("Серверы переданы");});
        },"vela-pair").start();
        s.show();
    }
    void receivePanel(){
        if(!app.editable())return;
        Sheet s=new Sheet("Получить по коду");protectSecret(s.dialog.getWindow());
        s.note("На другом устройстве: «Конфиденциальность» → «Отправить на другое устройство». Текущие серверы и правила здесь будут заменены.");
        EditText field=input("XXXX-XXXX-XXXX-XXXX-XXXX-XXXX",false);protectField(field);field.setSingleLine();fill(s.body,field);
        Switch rules=Fonts.on(new Switch(this));rules.setText(tr("Применить DNS и маршруты"));rules.setTextSize(15);rules.setTextColor(a.ink);rules.setMinHeight(d(52));rules.setSaveEnabled(false);fill(s.body,rules);
        s.beforeClose=()->clearField(field);space(s.body,8);
        add(s.body,button("Получить",null,true,()->{
            byte[] code=Pair.read(field.getText().toString());if(code==null){field.setError(tr("Проверь код"));return;}
            boolean routes=rules.isChecked();s.dialog.dismiss();
            sensitiveAction(()->app.update(copy->{
                byte[] plain;
                try{plain=Pair.receive(code);}catch(javax.crypto.AEADBadTagException e){throw new Profile.Problem("Проверь код");}
                catch(Exception e){throw new Profile.Problem("Другое устройство не ответило. Проверь код и сеть, выключи VPN на обоих");}
                finally{Arrays.fill(code,(byte)0);}
                Vault.Data got;
                try{got=Transfer.restore(plain,routes);}catch(Exception e){throw new Profile.Problem("Не удалось прочитать серверы");}finally{Arrays.fill(plain,(byte)0);}
                if(!app.prefs.edit().putInt("autoHours",0).remove("launchEntry").remove("launchProfile").remove("launchBoth").commit())throw new IOException();
                copy.replace(got);return "Серверы получены";
            },()->Refresh.schedule(app)));
        }),F,52);s.show();
    }
    // ---- What others see -------------------------------------------------------------
    void leakPanel(){
        if(app.state!=App.ON&&app.state!=App.UNREACHABLE||app.tunnel==null||app.tunnel.speed==null){app.message("Сначала включи VPN");return;}
        Sheet s=new Sheet("Проверка на утечки");protectSecret(s.dialog.getWindow());
        s.note("Vela спросит у Cloudflare, какой адрес он видит через VPN и мимо него. Запрос уходит только сейчас, по твоему нажатию.");
        LinearLayout out=col();fill(s.body,out);TextView wait=text("Проверяю…",15,a.primary,true);pad(wait,7,8,7,8);fill(out,wait);s.show();
        Benchmark b=app.tunnel.speed;boolean all=Host.everything(app);Leaks l=new Leaks();
        new Thread(()->{
            l.run(b);
            app.ui.post(()->{
                if(s.closing||!s.dialog.isShowing())return;
                out.removeAllViews();Sheet p=new Sheet(out);int bad=0;
                for(Leaks.Line x:l.judge(Host.PC,all)){if(x.state==Leaks.BAD)bad++;p.item(x.state==Leaks.GOOD?"check":x.state==Leaks.BAD?"close":"info",x.title,tr(x.text),x.state==Leaks.BAD?a.bad:a.primary,null,null);}
                p.group(bad==0?"Утечек не видно":"Есть проблема");
                if(!Host.PC)p.note("Сама Vela на Android работает мимо VPN, поэтому видит твой обычный IP. Для проверки браузера открой ipleak.net.");
                else if(all)p.note("DNS должен принадлежать твоему VPN или сервису из настроек, а не домашнему провайдеру.");
                gather(out,a.tint);
            });
        },"vela-leaks").start();
    }
    abstract void afterUnlock();
    /** Drops everything that waits for the unlocked screen. */
    abstract void forgetPlans();
    private void forgetPrompt(){
        CancellationSignal old=prompt;prompt=null;
        if(old!=null)old.cancel();
    }
    private void answer(CancellationSignal ticket,Runnable result){
        if(prompt!=ticket)return;
        prompt=null;
        if(!ticket.isCanceled()&&foreground&&!isDestroyed()&&!isFinishing())result.run();
    }
    private void auth(Runnable ok,Runnable cancel){
        if(prompt!=null||!foreground||isFinishing()||isDestroyed())return;
        final CancellationSignal ticket=new CancellationSignal();
        prompt=ticket;
        try{
            BiometricPrompt.Builder builder=new BiometricPrompt.Builder(this).setTitle("Vela");
            if(Build.VERSION.SDK_INT>=30)builder.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG|android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL);
            else if(Build.VERSION.SDK_INT==29)builder.setDeviceCredentialAllowed(true);
            else builder.setNegativeButton(tr("Отмена"),getMainExecutor(),(d,i)->answer(ticket,cancel));
            builder.build().authenticate(ticket,getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r){answer(ticket,ok);}
                public void onAuthenticationError(int code,CharSequence error){answer(ticket,cancel);}
            });
        }catch(Exception e){answer(ticket,cancel);}
    }
    @Override protected void onStart(){super.onStart();foreground=true;}
    @Override protected void onStop(){
        foreground=false;forgetPrompt();forgetGate();super.onStop();
    }
    @Override protected void onDestroy(){deferred=null;forgetPrompt();forgetGate();super.onDestroy();}
    void sensitiveAction(Runnable ok){
        if(!foreground||sealed||isFinishing()||isDestroyed())return;
        if(!app.prefs.getBoolean("gate",false)){ok.run();return;}
        auth(()->{if(!sealed)ok.run();},()->app.message("Проверка отменена"));
    }
    private String storageText(Vault.KeyStorage result){
        switch(result){
            case EMPTY:return tr("Ключ появится при первом сохранении");
            case HARDWARE:return tr("Аппаратная защита ключа");
            case STRONGBOX:return "StrongBox";
            case SOFTWARE:return tr("Программное хранилище ключа");
            default:return tr("Тип защиты ключа не определён");
        }
    }
    abstract void refreshPrivacyUi();
    abstract void shieldPanel();
    abstract void chainPanel();
    String privacySummary(){return app.privateMode()?"Включена · проверки вручную":"Выключена · проверки по расписанию";}
    void privacyMode(){
        Sheet s=new Sheet("Строгая приватность");
        protectSecret(s.dialog.getWindow());
        boolean active=app.privateMode();
        s.note(privacySummary());
        s.group("Когда режим включён");
        s.item("shield","Строгий DNS","DNS через VPN, без запасного сервера",a.primary,null,null);
        s.item("ping","Проверки только вручную","Без фоновых запросов к Google, Microsoft и Cloudflare. Сбой ядра Vela отслеживает на телефоне.",a.primary,null,null);
        s.item("link","Подписки без HWID","Обновляй вручную. Провайдер увидит IP при загрузке. Подписка с обязательным HWID может не открыться.",a.primary,null,null);
        s.item("down","Обновления Vela",app.updates.daily()==Updates.YES?"Раз в день через VPN. Ты разрешил это отдельно.":"Проверяются только вручную",a.primary,null,null);
        s.item("globe","Погода вручную","Без запросов к Open-Meteo. Освещение гор меняется по часам телефона.",a.primary,null,null);
        if(!app.guard())s.note("VPN-сервер, DNS и правила прямого доступа продолжают работать. Для защиты при остановке приложения включи блокировку без VPN в Android.");
        if(active)s.note("После отключения возобновятся проверки интернета и ранее настроенные обновления подписок и погоды. Для HWID потребуется отдельное согласие.");
        s.submit(active?"Отключить строгую приватность":"Включить строгую приватность",()->{
            if(!sealed&&app.privateMode()==active&&app.setPrivateMode(!active)){
                refreshPrivacyUi();privacyStatus();
            }
        });
        s.show();
    }
    void guardSettings(){
        Sheet s=new Sheet("Без обхода VPN");
        protectSecret(s.dialog.getWindow());
        boolean before=app.guard();
        s.note("Vela направит приложения через VPN, включит строгий DNS и заблокирует прямые маршруты, включая локальную сеть. Сохранённые исключения снова заработают после отключения режима.");
        s.note("При разных серверах для приложений пакеты без определённого владельца будут отброшены. Это может помешать работе отдельных приложений.");
        s.note("Режим действует при работающем туннеле. Сама Vela устанавливает подключение к серверу вне туннеля. Блокировку без VPN включай отдельно в Android.");
        if(!before&&app.prefs.getBoolean("onlyApps",false))
            s.note("Трафик других приложений тоже пойдёт через выбранный VPN-сервер.");
        s.submit(before?"Разрешить свои исключения":"Включить без обхода",()->{
            if(sealed||!app.editable()||before!=app.guard())return;
            if(!app.prefs.edit().putBoolean(Tuning.GUARD,!before).commit()){
                app.prefs.edit().putBoolean(Tuning.GUARD,before).apply();
                app.message("Не удалось сохранить настройку");return;
            }
            refreshPrivacyUi();privacyStatus();
        });s.show();
    }
    void privacyStatus(){
        Sheet s=new Sheet("Проверка защиты");
        protectSecret(s.dialog.getWindow());
        s.item("shield","Строгая приватность",privacySummary(),this::privacyMode);
        s.item("shield","Без обхода VPN",app.guard()?"Включён":"Выключен",this::guardSettings);
        if(!app.guard()&&(app.prefs.getBoolean("onlyApps",false)||!Tuning.appList(app.prefs).isEmpty()||
                app.data.routes.toLowerCase(Locale.ROOT).matches("(?s).*\\bdirect\\s+.*")))
            s.note("Есть исключения или прямые правила. Часть трафика может идти вне VPN.");
        s.group("Данные на телефоне");
        if(app.locked)s.note("Не удалось открыть хранилище. Не удаляй данные приложения.");
        else if(app.busy)s.note("Дождись завершения операции.");
        else{
            TextView key=text("Проверяем Android Keystore…",15,a.ink,true);
            pad(key,7,5,7,12);fill(s.body,key);
            app.io.execute(()->{
                Vault.KeyStorage result=app.vault.keyStorage();
                app.ui.post(()->{if(!isDestroyed()&&s.dialog.isShowing())key.setText(storageText(result));});
            });
        }
        s.note("Профили и подписки шифруются в хранилище Vela. Для переноса нужна копия с паролем.");
        if(Host.PC){s.show();return;}
        s.group("Доступ к приложению");
        boolean gate=app.prefs.getBoolean("gate",false);
        s.item("shield",gate?"Вход защищён":"Защитить вход",gate?"Системная проверка при входе":"Блокировка входа выключена",this::vaultMenu);
        s.note(noPhotos()?"Блокировка снимков включена.":"Снимки разрешены. Поля с ключами и паролями защищены отдельно.");
        s.group("Подключения");
        if(app.tunnel!=null)app.tunnel.refreshPolicy();
        s.note(app.lockdown?"Android блокирует соединения без VPN.":"Проверить системную блокировку трафика без VPN можно в настройках Android.");
        s.item("shield","Настройки VPN","Постоянный VPN и блокировка без VPN",()->{
            try{startActivity(new Intent(android.provider.Settings.ACTION_VPN_SETTINGS));}
            catch(ActivityNotFoundException e){app.message("Открой настройки VPN в Android");}
        });
        int count=0;
        for(Vault.Entry e:app.data.entries.values())if(e.p.plain||e.p.blocked)count++;
        if(count>0)s.note(tr("Профили без защиты канала")+" · "+count);
        if(app.refreshHours()>0)s.note("Автообновление подписок работает вне VPN через HTTPS.");
        if(!app.privateMode()&&app.prefs.getBoolean("linkOnStart",false))s.note("Автоматические замеры отправляют тестовые запросы через VPN в Cloudflare.");
        if(!app.privateMode()&&app.prefs.getInt("sky",Weather.CLOUD)==Weather.CITY)s.note("Для погоды выбрана загрузка данных Open-Meteo через VPN.");
        s.note("Здесь показаны настройки телефона и Vela. Отдельно проверь утечки IP и DNS.");
        s.show();
    }
    void vaultMenu(){
        Sheet s=new Sheet("Конфиденциальность");
        protectSecret(s.dialog.getWindow());
        s.item("shield","Максимальная защита","Что включено и чего не хватает",this::shieldPanel);
        s.item("shield","Строгая приватность",privacySummary(),this::privacyMode);
        s.item("shield","Проверка защиты","Хранилище, блокировка и подключения",this::privacyStatus);
        s.item("trash","Экстренная очистка","Стереть серверы, ключи и настройки",a.bad,"next",this::wipePanel);
        boolean gate=app.prefs.getBoolean("gate",false);
        s.item("shield",gate?"Выключить блокировку":"Защитить вход","Биометрия или блокировка устройства",()->auth(()->{
            if(!app.prefs.edit().putBoolean("gate",!gate).commit()){app.message("Не удалось сохранить настройку");return;}
            if(!gate)lock();
            Quick.update(app);recreate();
        },()->app.message("Проверка отменена")));
        s.item("shield","Код входа",Pin.on(app.prefs)?"Включён · второй код открывает пустую Vela":"Свой код и второй, который покажет пустую Vela",()->sensitiveAction(this::pinPanel));
        if(!gate){
            boolean screenshots=noPhotos();
            s.item("shield","Блокировать снимки экрана",screenshots?"Включён":"Выключен",a.primary,screenshots?"check":null,()->{
                app.prefs.edit().putBoolean("shieldScreen",!screenshots).apply();
                if(!screenshots)getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
                vaultMenu();
            });
        }
        boolean wipe=app.prefs.getBoolean("clipWipe",true);
        s.item("paste","Очищать буфер после импорта","Когда ссылка вставлена кнопкой «Из буфера»",a.primary,wipe?"check":null,()->{
            app.prefs.edit().putBoolean("clipWipe",!wipe).apply();vaultMenu();
        });
        s.item("file","Сохранить копию","Зашифрованный файл · ссылки по выбору",()->{
            if(app.data.entries.values().stream().noneMatch(e->!e.p.plain&&!e.p.blocked)){app.message("Нет защищённых профилей");return;}
            sensitiveAction(()->picker(SAVE));
        });
        s.item("shield","Как хранятся данные","Android Keystore · AES-256-GCM",()->{
            Sheet info=new Sheet("Хранилище Vela");
            info.note("Ссылки, пароли серверов и правила зашифрованы в закрытом каталоге приложения. Ключ хранится в Android Keystore. При удалении приложения данные будут потеряны.");
            info.note("Блокировка входа защищает интерфейс. Она не останавливает VPN и фоновое обновление подписок.");
            info.note("Для переноса создай копию .vela с отдельным паролем. По умолчанию ссылки подписок исключены. В копии остаются ключи серверов. Храни пароль отдельно.");
            info.show();
        });
        s.item("refresh","Восстановить копию","Заменит текущие профили и правила",()->sensitiveAction(()->picker(RESTORE)));
        s.item("up","Отправить на другое устройство","По коду, через свою сеть Wi-Fi",this::sendPanel);
        s.item("down","Получить по коду","Серверы с другого устройства рядом",this::receivePanel);
        s.item("info","Журнал событий","Только в памяти, без адресов и ключей",()->{
            Sheet log=new Sheet("Журнал событий");log.note(app.journal.dump());
            log.submit("Очистить",app.journal::clear);log.show();
        });
        s.item("shield","Обновить приложение и ядра","Проверка подписи и новая версия",this::updateCenter);
        s.show();
    }
    void wipePanel(){
        Sheet s=new Sheet("Экстренная очистка");
        s.note("Vela удалит ключ шифрования, серверы, подписки, правила, журнал и настройки, затем закроется. VPN отключится. Отменить это нельзя.");
        s.note("Сохранённые копии .vela, снимки экрана и данные у провайдера останутся. Удали их отдельно.");
        s.item("trash","Стереть всё сейчас","Без возможности восстановления",a.bad,null,this::wipe);
        s.show();
    }
    private void wipe(){
        // Destroy the key first: it makes the encrypted file useless even if the rest is interrupted.
        new Thread(()->{
            app.vault.destroy();
            boolean cleared=false;
            try{cleared=getSystemService(ActivityManager.class).clearApplicationUserData();}catch(RuntimeException ignored){}
            if(!cleared)app.ui.post(()->app.message("Ключи и серверы удалены. Настройки сотри в Android: «Приложения» → Vela → «Хранилище»"));
        },"vela-wipe").start();
    }
    void picker(int which){
        if(!app.editable())return;
        Intent i=new Intent(which==SAVE?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType(which==UPGRADE?"application/vnd.android.package-archive":which==SAVE?"application/octet-stream":"*/*");
        if(which==SAVE)i.putExtra(Intent.EXTRA_TITLE,"Vela.vela");
        try{startActivityForResult(i,which);}catch(Exception e){app.message("Файловый менеджер недоступен");}
    }
    @Override protected void onActivityResult(int code,int result,Intent intent){
        super.onActivityResult(code,result,intent);
        if(code<SAVE||code>UPGRADE||result!=RESULT_OK||intent==null)return;
        Uri uri=intent.getData();
        if(uri==null||!"content".equals(uri.getScheme()))return;
        Runnable next=()->{if(code==UPGRADE)upgrade(uri);else backup(uri,code==SAVE);};
        whenUnlocked(next);
    }
    EditText secretField(String hint){
        EditText e=input(hint,false);
        protectField(e);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        return e;
    }
    static char[] takeSecret(EditText field){
        char[] result=new char[field.length()];
        field.getText().getChars(0,result.length,result,0);field.getText().clear();return result;
    }
    void backup(Uri uri,boolean save){
        if(!app.editable()||sealed)return;
        if(save&&app.data.entries.values().stream().noneMatch(e->!e.p.plain&&!e.p.blocked)){
            app.message("Нет защищённых профилей");return;
        }
        Sheet s=new Sheet(save?"Сохранить копию":"Восстановить копию");
        protectSecret(s.dialog.getWindow());
        s.note(save?"В копии будут ключи защищённых серверов, DNS и правила. Храни пароль отдельно. Без него копию не открыть.":"Текущие профили и правила будут заменены. Автоподключение и автообновление будут выключены. Выбирай только свою копию.");
        Switch extra=Fonts.on(new Switch(this));
        extra.setText(tr(save?"Включить ссылки подписок":"Применить DNS и маршруты из копии"));
        extra.setTextSize(15);extra.setTextColor(a.ink);extra.setChecked(false);
        extra.setSaveEnabled(false);extra.setFilterTouchesWhenObscured(true);extra.setMinHeight(d(52));
        fill(s.body,extra);
        s.note(save?"Без ссылок профили сохранятся отдельным списком. Совпадающие серверы объединятся. Для обновлений понадобится исходная ссылка.":"По умолчанию правила и DNS из файла не применяются. Правила из копии могут направлять трафик в обход VPN.");
        EditText field=secretField("Пароль от 12 до 256 символов");
        EditText repeat=save?secretField("Повтори пароль"):null;
        fill(s.body,field);
        if(save){space(s.body,10);fill(s.body,repeat);}
        s.beforeClose=()->{clearField(field);clearField(repeat);};
        space(s.body,12);
        add(s.body,button(save?"Зашифровать":"Заменить данные",null,true,()->{
            if(sealed||s.closing||!app.editable())return;
            if(field.length()<12||field.length()>256){field.setError("От 12 до 256 символов");return;}
            if(save&&!android.text.TextUtils.equals(field.getText(),repeat.getText())){
                repeat.getText().clear();repeat.setError("Пароли не совпадают");return;
            }
            boolean include=extra.isChecked();
            char[] secret=takeSecret(field);
            if(save)repeat.getText().clear();
            s.dialog.dismiss();
            if(save){
                Vault.Data copy=new Vault.Data(app.data);
                app.io.execute(()->{
                    try{
                        byte[] plain=Vault.encode(Transfer.portable(copy,include)),bytes;
                        try{bytes=Options.Backup.seal(plain,secret);}
                        finally{Arrays.fill(plain,(byte)0);}
                        try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){out.write(bytes);}
                        finally{Arrays.fill(bytes,(byte)0);}
                        app.ui.post(()->app.message("Копия сохранена"));
                    }catch(Exception ex){app.ui.post(()->app.message("Ошибка записи копии"));}
                    finally{Arrays.fill(secret,'\0');}
                });
            }else app.update(copy->{
                try{
                    byte[] raw=Profile.read(getContentResolver().openInputStream(uri),Options.Backup.MAX);
                    byte[] plain;
                    try{plain=Options.Backup.open(raw,secret);}
                    finally{Arrays.fill(raw,(byte)0);}
                    Vault.Data imported;
                    try{imported=Transfer.restore(plain,include);}
                    finally{Arrays.fill(plain,(byte)0);}
                    // Consent for network requests belongs to the old data set.
                    if(!app.prefs.edit().putInt("autoHours",0).remove("launchEntry")
                            .remove("launchProfile").remove("launchBoth").commit())throw new IOException();
                    copy.replace(imported);return "Данные восстановлены";
                }catch(Exception e){throw new Profile.Problem("Проверь пароль и файл копии");}
                finally{Arrays.fill(secret,'\0');}
            },()->Refresh.schedule(app));
        }),F,52);s.show();
    }
    static boolean safeUpdate(PackageInfo old,PackageInfo next){
        if(old==null||next==null||next.applicationInfo==null||old.applicationInfo==null
            ||old.packageName==null||!old.packageName.equals(next.packageName)
            ||next.getLongVersionCode()<=old.getLongVersionCode()
            ||next.applicationInfo.minSdkVersion>Build.VERSION.SDK_INT
            ||next.applicationInfo.targetSdkVersion<old.applicationInfo.targetSdkVersion
            ||(next.applicationInfo.flags&(ApplicationInfo.FLAG_DEBUGGABLE|ApplicationInfo.FLAG_TEST_ONLY|
                    ApplicationInfo.FLAG_ALLOW_BACKUP|ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC))!=0
            ||old.signingInfo==null||next.signingInfo==null)return false;
        return sameSigner(old.signingInfo.getApkContentsSigners(),next.signingInfo.getApkContentsSigners());
    }
    /** Android 9 reads the certificate of a file only with the older flag. Later versions accept both. */
    @SuppressWarnings("deprecation")
    static PackageInfo archive(PackageManager manager,File file){
        return manager.getPackageArchiveInfo(file.getPath(),PackageManager.GET_SIGNING_CERTIFICATES|PackageManager.GET_SIGNATURES);
    }
    static boolean sameSigner(Signature[] old,Signature[] next){
        return old!=null&&next!=null&&old.length==1&&next.length==1&&old[0]!=null
                &&old[0].toByteArray().length>0&&old[0].equals(next[0]);
    }
    static String signerHash(PackageInfo info){
        if(info==null||info.signingInfo==null)return "";
        Signature[] certs=info.signingInfo.getApkContentsSigners();
        if(!sameSigner(certs,certs))return "";
        return UpdateCheck.hex(UpdateCheck.sha256().digest(certs[0].toByteArray()));
    }
    private PackageInfo installed()throws PackageManager.NameNotFoundException{
        return getPackageManager().getPackageInfo(getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
    }
    /** Where the bytes of an APK come from: a file chosen by the user or a finished download. */
    interface Source{InputStream open()throws IOException;}
    void updateCenter(){
        Sheet s=new Sheet("Обновление Vela");
        LinearLayout live=col();fill(s.body,live);
        Updates u=app.updates;
        View[] bar={null};TextView[] count={null};int[] drawn={-1};Ota.Release[] shown={null};
        Runnable draw=()->{
            if(s.closing)return;
            if(u.phase==Updates.LOADING&&drawn[0]==Updates.LOADING&&bar[0]!=null&&shown[0]==u.release){loaded(u,bar[0],count[0]);return;}
            if(u.phase==drawn[0]&&u.phase!=Updates.FAILED&&shown[0]==u.release)return;
            drawn[0]=u.phase;bar[0]=null;shown[0]=u.release;live.removeAllViews();updateBody(s,new Sheet(live),live,bar,count);
        };
        u.listeners.add(draw);s.afterClose=()->u.listeners.remove(draw);draw.run();
        if(u.configured()){
            boolean daily=u.daily()==Updates.YES;
            s.item("refresh","Сообщать о новых версиях","Раз в день, только через VPN",a.primary,daily?"check":null,()->{u.daily(!daily);updateCenter();});
        }
        s.item("file","Выбрать скачанный APK","Без интернета",this::manualUpdate);
        s.show();
    }
    private String size(long bytes){return App.bytes(bytes,app.prefs.getBoolean("en",false));}
    private void loaded(Updates u,View bar,TextView count){
        bar.setPivotX(0);bar.setScaleX(u.release==null?0:Math.min(1f,u.done/(float)u.release.size));
        count.setText(size(u.done)+" / "+size(u.release==null?0:u.release.size));
    }
    private void updateBody(Sheet s,Sheet p,LinearLayout live,View[] bar,TextView[] count){
        Updates u=app.updates;Ota.Release r=u.release;
        String mine="";
        try{PackageInfo local=u.installed();mine="Vela "+local.versionName+" · "+local.getLongVersionCode();}catch(Exception ignored){}
        if(!u.configured()){
            p.group(mine);p.note("В этой сборке не указан сайт обновлений. Новую версию можно поставить из скачанного APK.");return;
        }
        boolean known=r!=null&&u.phase!=Updates.LATEST;
        p.group(known?"Vela "+r.version+" · "+size(r.size):mine);
        if(known){
            String notes=r.notes(app.prefs.getBoolean("en",false));
            if(!notes.isEmpty())p.note(notes);
        }
        if(u.phase==Updates.CHECKING){p.note("Ищем новую версию…");p.submit("Остановить",u::cancel);return;}
        if(u.phase==Updates.LOADING){
            FrameLayout track=new FrameLayout(this);track.setBackground(a.round(a.soft,6));track.setClipToOutline(true);
            bar[0]=new View(this);bar[0].setBackground(a.round(a.primary,6));track.addView(bar[0],new FrameLayout.LayoutParams(F,F));
            LinearLayout.LayoutParams place=new LinearLayout.LayoutParams(F,d(12));place.setMargins(d(7),d(6),d(7),d(8));live.addView(track,place);
            count[0]=label("",14,a.muted,true);count[0].setGravity(CENTER);add(live,count[0],F,28);
            loaded(u,bar[0],count[0]);
            p.note(u.viaVpn?"Загрузка идёт через VPN. Не закрывай Vela.":"Не закрывай Vela.");
            p.submit("Остановить",u::cancel);return;
        }
        if(u.phase==Updates.READY){
            p.note("Скачано. Подпись совпала с твоей Vela.");
            p.note(app.state==App.OFF?"Серверы и настройки останутся на месте.":"Серверы и настройки останутся на месте. VPN прервётся на несколько секунд и включится сам. Если выключена «Блокировка без VPN», в это время трафик пойдёт напрямую.");
            p.submit("Установить",()->s.dispatch(()->sensitiveAction(this::installDownloaded)));return;
        }
        if(u.phase==Updates.FAILED)p.note(u.error);
        if(u.phase==Updates.LATEST)p.note("У тебя последняя версия");
        String block=u.obstacle();
        if(u.phase!=Updates.FAILED||block==null)
            p.note(block!=null?block:app.state==App.OFF?"VPN выключен, поэтому сайт обновлений увидит твой обычный IP-адрес.":"Запрос пойдёт через VPN. Сайт обновлений не увидит твой IP-адрес.");
        if(known&&Host.PC)p.submit("Открыть страницу загрузки",()->{
            try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/TYXLARKO3RBKA/Vela/releases")));}
            catch(RuntimeException e){app.message("Не удалось открыть браузер");}
        });
        else if(known){
            live.addView(button(u.phase==Updates.FAILED?"Продолжить загрузку":"Скачать",null,true,u::download),new LinearLayout.LayoutParams(F,d(52)));
            p.item("refresh","Проверить ещё раз","Вдруг вышла версия новее",()->u.check(false));
        }
        else p.submit("Проверить обновления",()->u.check(false));
    }
    private void installDownloaded(){
        Updates u=app.updates;Ota.Release r=u.release;File file=u.apk;
        if(u.phase!=Updates.READY||r==null||file==null)return;
        byte[] sum=new byte[32];
        for(int i=0;i<32;i++)sum[i]=(byte)Integer.parseInt(r.sha.substring(i*2,i*2+2),16);
        installChecked(()->new FileInputStream(file),r.size,sum);
    }
    void manualUpdate(){
        Sheet s=new Sheet("Обновление Vela");
        try{
            PackageInfo local=installed();
            s.group("Vela "+local.versionName+" · "+local.getLongVersionCode());
            s.note(getPackageName());
            String hash=signerHash(local);
            if(!hash.isEmpty()){s.group("SHA-256 сертификата");s.note(hash);}
        }catch(Exception ignored){}
        s.note("Выбери скачанный APK. Vela проверит версию и сертификат на устройстве. Для установки потребуется подтверждение Android.");
        s.submit("Выбрать APK",()->sensitiveAction(()->picker(UPGRADE)));s.show();
    }
    void upgrade(Uri uri){
        app.message("Проверяем APK…");
        app.io.execute(()->{
            File temp=null;
            try{
                temp=File.createTempFile("vela",".apk",getCacheDir());
                final byte[] digest;
                try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(temp)){
                    digest=UpdateCheck.copy(in,out,UpdateCheck.MAX);
                }
                PackageInfo next=archive(getPackageManager(),temp);
                PackageInfo old=installed();
                if(!safeUpdate(old,next)){
                    app.ui.post(()->whenUnlocked(()->{
                        Sheet s=new Sheet("Обновление отклонено");
                        s.note("Нужна более новая совместимая версия Vela с тем же именем пакета и сертификатом. Beta и основная версия обновляются отдельно.");
                        s.submit("Выбрать другой APK",this::manualUpdate);s.show();
                    }));return;
                }
                int bytes=(int)temp.length();
                app.ui.post(()->whenUnlocked(()->confirmUpdate(uri,old,next,bytes,digest)));
            }catch(Exception e){
                app.ui.post(()->app.message("Не удалось прочитать APK. Выбери файл до 160 МиБ."));
            }finally{if(temp!=null)temp.delete();}
        });
    }
    void confirmUpdate(Uri uri,PackageInfo old,PackageInfo next,int bytes,byte[] digest){
        Sheet s=new Sheet("Сертификат совпадает");
        s.group("Vela · "+old.getLongVersionCode()+" → "+next.getLongVersionCode());
        s.note(getPackageName());
        s.group("SHA-256 файла");s.note(UpdateCheck.hex(digest));
        s.group("SHA-256 сертификата");s.note(signerHash(old));
        s.note("Сверь сумму файла с публикацией разработчика. Android дополнительно проверит подпись при установке.");
        s.submit("Продолжить установку",()->sensitiveAction(()->installChecked(()->getContentResolver().openInputStream(uri),bytes,digest)));s.show();
    }
    private void installChecked(Source source,int bytes,byte[] digest){
        if(!app.editable())return;
        if(!getPackageManager().canRequestPackageInstalls()){
            Sheet s=new Sheet("Установка обновлений");
            s.note("Разреши установку для Vela, вернись сюда и нажми «Установить» ещё раз. После обновления разрешение можно отозвать.");
            s.submit("Открыть настройки",()->{
                try{startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}
                catch(RuntimeException e){app.message("Не удалось открыть настройки Android");}
            });
            s.show();return;
        }
        app.io.execute(()->{
            PackageInstaller installer=null;int id=-1;
            try{
                installer=getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(getPackageName());
                if(Build.VERSION.SDK_INT>=31)params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
                id=installer.createSession(params);
                try(PackageInstaller.Session session=installer.openSession(id)){
                    try(InputStream in=source.open();OutputStream out=session.openWrite("base.apk",0,bytes)){
                        UpdateCheck.copyVerified(in,out,bytes,digest);
                        session.fsync(out);
                    }
                    app.updates.installing();
                    Intent notify=new Intent(this,Install.class);
                    session.commit(PendingIntent.getBroadcast(this,id,notify,PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0)).getIntentSender());
                }
            }catch(Exception e){
                if(id>=0&&installer!=null)try{installer.abandonSession(id);}catch(Exception ignored){}
                app.updates.installStopped();
                app.ui.post(()->app.message("Установка прервана. Проверь, что APK доступен и не изменился."));
            }
        });
    }
    void speedMenu(){
        Benchmark test=app.tunnel==null?null:app.tunnel.speed;
        if(test==null||app.state!=App.ON){app.message("Сначала подключи VPN");return;}
        Sheet s=new Sheet("Тест скорости");
        s.note("Cloudflare получит запрос через основной сервер VPN. Будет загружено 4 МиБ и отправлен 1 МиБ тестовых данных.");
        s.submit("Начать",()->{
            if(!app.measuring.compareAndSet(false,true))return;
            app.message("Измеряем скорость…");
            app.probes.execute(()->{
                try{
                    String result=test.measure();
                    app.ui.post(()->{if(app.tunnel!=null&&app.tunnel.speed==test)app.message(result);});
                }catch(Exception ignored){app.ui.post(()->app.message("Тест скорости недоступен"));}
                finally{app.measuring.set(false);}
            });
        });s.show();
    }
    void preferences(){
        Sheet p=new Sheet("Восстановление связи");
        p.note("При сбое ядра туннель удерживается до восстановления или ручной остановки.");
        if(app.privateMode())p.item("shield","Строгая приватность","Автоматические проверки и выбор резерва приостановлены",this::privacyMode);
        if(app.privateMode()&&app.prefs.getBoolean("reconnect",true))
            p.note("При смене Wi-Fi и мобильной сети Vela заново подключится к тому же серверу без внешней проверки связи.");
        if(app.prefs.getBoolean("reconnect",true))
            p.note("Если трафик уходит, а ответа нет, Vela сама обновит соединение внутри туннеля. Для этого она смотрит только на счётчики и ничего не отправляет.");
        boolean second=app.prefs.getBoolean("secondSite",false);
        p.item("ping","Запасной сайт проверки","Если первый недоступен, проверить ещё один из Google, Cloudflare и Microsoft через VPN",a.primary,second?"check":null,()->{
            app.prefs.edit().putBoolean("secondSite",!second).apply();preferences();
        });
        p.item("refresh","Режим проверок","Интервал и порог переподключения",()->{
            Sheet modes=new Sheet("Режим проверок");
            String[] labels={"Игры · 30 с, 2 ошибки","Обычный · 1 мин, 3 ошибки","Видео · 2 мин, 3 ошибки","Экономия заряда · 5 мин, 4 ошибки"};
            for(int i=0;i<4;i++){int k=i;modes.item("refresh",labels[i],"",()->{
                app.prefs.edit().putInt("checkTime",k).putInt("missLimit",new int[]{2,3,3,4}[k]).apply();preferences();
            });}modes.show();
        });
        String[] keys={"reconnect","failover","strict"};
        String[] names={"Повторять после потери связи","Резервный сервер","Требовать блокировку Android"};
        String[] tips={"Порог ошибок · "+Tuning.number(app.prefs,"missLimit",1,4,3),"Из той же группы, сначала избранные","Android 10+ · Требует системной блокировки без VPN и включает строгий DNS"};
        for(int i=0;i<keys.length;i++){
            String key=keys[i];boolean enabled=app.prefs.getBoolean(key,i==0);
            if(i==2&&Build.VERSION.SDK_INT<29)continue;
            p.item("shield",names[i],tips[i],a.primary,enabled?"check":null,()->{
                if(key.equals("strict")&&!app.editable())return;
                app.prefs.edit().putBoolean(key,!enabled).apply();preferences();
            });
        }
        p.show();
    }
    void schedule(){
        if(app.privateMode()){privacyMode();return;}
        Sheet p=new Sheet("Автообновление подписок");
        p.note("При отключённом VPN и прокси. Пропускаем подписки с ошибками, запросом HWID или VLESS без TLS. Если исчезнет выбранный, переименованный, избранный или назначенный приложению сервер, обнови список вручную.");
        for(int h:new int[]{0,1,6,12,24})p.item("refresh",h==0?"Выкл.":h+" h",null,a.primary,app.prefs.getInt("autoHours",0)==h?"check":null,()->{
            app.prefs.edit().putInt("autoHours",h).apply();Refresh.schedule(app);
        });
        p.show();
    }
    void dnsMenu(){
        if(!app.editable())return;
        Sheet s=new Sheet("Защищённый DNS");
        protectSecret(s.dialog.getWindow());
        boolean strict=Tuning.requireDns(app.prefs);
        s.item("shield","Строгий DNS",strict?"Включён":"Выключен",a.primary,strict?"check":null,()->{
            if(app.guard()){guardSettings();return;}
            if(app.privateMode()){privacyMode();return;}
            if(app.prefs.getBoolean("strict",false)){preferences();return;}
            if(!app.editable())return;
            app.prefs.edit().putBoolean("strictDns",!strict).apply();dnsMenu();
        });
        s.note("Строгий режим направляет обычный DNS через один DoH или DoT без запасного сервера. Порт 853 остаётся в VPN. Собственный DoH приложений и исключения действуют отдельно.");
        s.item("globe","По умолчанию",strict?App.RESOLVERS[Tuning.index(app.prefs,"dns",App.RESOLVERS.length)]+" · DoH":app.data.access?"Cloudflare · DoH":"DNS Android",()->resolver(""));
        s.item("globe","Cloudflare · DoH",Options.DOH,()->resolver(Options.DOH));
        s.item("globe","Cloudflare · DoT","tls://1.1.1.1",()->resolver("tls://1.1.1.1"));
        s.item("shield","AdGuard DNS","Блокировка рекламы",()->resolver(Options.ADS));
        EditText address=input("https://… / tls://…",false);protectField(address);address.setText(app.data.resolver);fill(s.body,address);s.afterClose=()->clearField(address);
        s.submit("Сохранить",()->resolver(address.getText().toString().trim()));s.show();
    }
    void resolver(String value){
        app.update(d->{if(!value.isEmpty())Options.dns(value);d.resolver=value;return "DNS сохранён";});
    }
    void zoneWarning(String rules){
        Sheet s=new Sheet("Эти сайты увидят твой IP");
        s.group(rules.trim().replace('\n',' '));
        s.note("Любой сайт или приложение может обратиться к своему адресу в этой зоне и узнать твой настоящий IP, даже если VPN включён.");
        s.note("Безопаснее добавить только нужные сайты в «Правилах маршрутов».");
        if(app.guard())s.note("Прямые правила заблокированы. Проверка ниже показывает сохранённые правила без учёта этой защиты.");
        s.submit("Всё равно добавить",()->app.update(d->{
            d.routes=Routes.append(d.routes,rules);return "Правила сохранены";
        }));s.show();
    }
    static final String[][] LISTS={
        {"Россия","direct geosite:category-ru\ndirect geoip:ru"},{"Беларусь","direct geoip:by"},{"Казахстан","direct geoip:kz"},
        {"Узбекистан","direct geoip:uz"},{"Турция","direct geoip:tr"},{"Иран","direct geosite:category-ir\ndirect geoip:ir"},{"Китай","direct geosite:cn\ndirect geoip:cn"}
    };
    static final String ADS="block geosite:category-ads-all";
    void presets(){
        Sheet s=new Sheet("Доменные зоны");
        s.note("Сайты в выбранных зонах пойдут напрямую. Их увидит провайдер. Страна определяется по окончанию домена.");
        for(int i=0;i<Options.COUNTRIES.length;i++){
            String rules=Options.preset(i);
            s.item("globe",Options.COUNTRIES[i],rules.trim().replace('\n',' '),()->zoneWarning(rules));
        }
        s.show();
    }
}
