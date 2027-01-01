package io.vela.client;

import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.net.Uri;
import android.provider.Settings;
import android.os.Build;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

abstract class Panels extends Features {
    private static final int FILE=40, QR=41;
    private Sheet running;
    @Override protected void onDestroy(){
        if(running!=null)running.dialog.dismiss();
        super.onDestroy();
    }
    void paste(){
        if(!app.importable())return;
        ClipboardManager cb=getSystemService(ClipboardManager.class);
        ClipData data=cb.getPrimaryClip();
        CharSequence s=data!=null && data.getItemCount()>0 ? data.getItemAt(0).getText():null;
        if(s==null||s.toString().trim().isEmpty()){app.message("Сначала скопируй ссылку");return;}
        if(!ThemeCode.matches(s.toString())&&app.prefs.getBoolean("clipWipe",true)){
            app.clipStamp=stamp(cb);app.clipUsed=false;
        }
        accept(s.toString());
    }
    // The description does not contain the text and does not count as reading the clipboard.
    private static long stamp(ClipboardManager cb){
        ClipDescription d=cb.getPrimaryClipDescription();return d==null?0:d.getTimestamp();
    }
    /** Clear an imported key once. Leave the clipboard alone if something else was copied since. */
    void wipeClip(){
        if(!app.clipUsed||!hasWindowFocus()&&sheets.isEmpty())return;
        try{
            ClipboardManager cb=getSystemService(ClipboardManager.class);
            long now=stamp(cb);
            if(now==0)return; // Not readable without focus. Try again on the next focus change.
            boolean same=now==app.clipStamp;
            app.clipStamp=0;app.clipUsed=false;
            if(same)cb.clearPrimaryClip();
        }catch(RuntimeException unavailable){app.clipStamp=0;app.clipUsed=false;}
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)wipeClip();}
    abstract void importTheme(String code);
    abstract void importLook(String code);
    void reviewFeed(FeedDiff d,Profile.Batch batch){
        if(isFinishing()||isDestroyed())return;
        whenUnlocked(()->{
            Sheet s=new Sheet("Что изменится в подписке");protectSecret(s.dialog.getWindow());
            s.note(app.data.feedNames.getOrDefault(batch.source,Vault.Group.host(batch.source)));
            if(!d.changed.isEmpty()){
                s.group(tr("Изменятся")+" · "+d.changed.size());
                for(FeedDiff.Change c:d.changed.subList(0,Math.min(8,d.changed.size())))
                    s.item("server",c.name,c.address?c.from+" → "+c.to:tr("Адрес прежний, изменились ключ или настройки"),a.primary,null,null);
                more(s,d.changed.size());
            }
            names(s,"Пропадут","trash",a.bad,d.removed);
            names(s,"Добавятся","plus",a.primary,d.added);
            s.note("Провайдеры иногда меняют адреса. Если ты этого не ждёшь, уточни у провайдера и пока не обновляй.");
            s.submit("Обновить",()->app.acceptBatch(batch,true,this::report));
            space(s.body,8);add(s.body,button("Оставить как есть",null,false,s.dialog::dismiss),F,48);s.show();
        });
    }
    private void names(Sheet s,String title,String icon,int color,List<String> list){
        if(list.isEmpty())return;
        s.group(tr(title)+" · "+list.size());
        for(String name:list.subList(0,Math.min(8,list.size())))s.item(icon,name,null,color,null,null);
        more(s,list.size());
    }
    private void more(Sheet s,int count){if(count>8)s.note(tr("И ещё")+" · "+(count-8));}
    void pausePanel(){
        Sheet s=new Sheet("Пауза VPN");
        Tunnel t=app.tunnel;
        if(t!=null)t.refreshPolicy();
        if(t!=null&&app.state==App.PAUSED){
            long sec=(t.pauseLeft()+999)/1000;
            s.group(tr("Осталось")+" · "+String.format(Locale.ROOT,"%d:%02d",sec/60,sec%60));
            s.note("Трафик идёт напрямую, сайты видят твой IP. VPN включится сам.");
            s.item("close","Отключить VPN","Без автоматического включения",()->{
                if(app.tunnel==t)startService(new Intent(this,Tunnel.class).setAction(Tunnel.STOP));
            });
            s.submit("Включить VPN",t::resume);
        }else if(app.guard())s.note("Пауза недоступна в режиме «Без обхода VPN».");
        else if(app.alwaysOn)s.note("Постоянным VPN управляет Android. Пауза с ним не работает.");
        else if(t==null||!t.canPause())s.note("Сначала подключи VPN");
        else{
            s.note("На 5 минут трафик пойдёт напрямую, и сайты увидят твой IP. Потом VPN включится сам. Включить его раньше можно в Vela или в уведомлении.");
            s.submit("Пауза на 5 минут",()->{if(app.tunnel!=t||!t.pause())app.message("Пауза сейчас недоступна");});
        }
        s.show();
    }
    void accept(String s){
        if(ThemeCode.matches(s)){importTheme(s);return;}
        if(Looks.matches(s)){importLook(s);return;}
        try{s=Profile.importTarget(s);}
        catch(Profile.Problem invalid){app.message(invalid.getMessage());return;}
        if(s.startsWith("https://")&&!s.contains("\n")){
            String host;
            try {host=Profile.subscription(s).getAuthority();}
            catch(Profile.Problem ex){app.message(ex.getMessage());return;}
            Sheet p=new Sheet("Добавить подписку?");protectSecret(p.dialog.getWindow());
            p.note("Загрузить список серверов с "+host+"? Добавляй только подписки, которым доверяешь.");
            if(app.state!=App.OFF)p.note("Загрузка пойдёт через VPN по HTTPS. Сервис увидит IP VPN-сервера. Если связь прервётся, Vela не станет загружать подписку напрямую.");
            else if(app.privateMode())p.note("Загрузка по HTTPS при отключённой Vela. Сервис увидит IP подключения. Vela не отправит HWID.");
            else p.note("Загрузка идёт по HTTPS при отключённой Vela. Сервис увидит IP подключения. Разрешение на идентификатор устройства запрашивается отдельно.");
            String link=s;
            p.submit("Загрузить",()->loadSubscription(link));p.show();return;
        }
        app.add(s,false,null,this::report,this::plainWarning);
    }
    /** A link that another program opened. Nothing is saved until the user has seen the server. */
    void offer(String link){
        if(!app.importable())return;
        Profile.Batch batch;
        try{
            // A subscription has its own question.
            if(Profile.importTarget(link).startsWith("https://")){accept(link);return;}
            batch=Profile.review(link);
        }catch(Exception invalid){app.message(invalid instanceof Profile.Problem?invalid.getMessage():"Не удалось распознать формат");return;}
        Sheet s=new Sheet("Добавить сервер?");protectSecret(s.dialog.getWindow());
        s.note("Ссылку открыла другая программа или сайт. Сервер видит, куда ты подключаешься. Добавляй только те, которым доверяешь.");
        List<Profile> found=new ArrayList<>(batch.items.values());
        for(Profile p:found.subList(0,Math.min(8,found.size())))s.item("server",p.label,p.protocol+" · "+p.host+":"+p.port,a.primary,null,null);
        more(s,found.size());
        s.submit("Добавить",()->{if(app.importable())accept(link);});
        space(s.body,8);add(s.body,button("Отмена",null,false,s.dialog::dismiss),F,48);s.show();
    }
    void loadSubscription(String link){
        app.add(link,false,()->askDevice(link),this::report,this::plainWarning);
    }
    void plainWarning(Profile.Batch batch){
        if(isFinishing()||isDestroyed())return;
        Sheet s=new Sheet("VLESS без защиты");
        int count=batch.plainCount(),safe=batch.items.size()-count;
        s.group("Без защиты · "+count+"     Остальные · "+safe);
        s.note(Profile.PLAIN_WARNING);
        s.note("Решение касается только этой загрузки. Эти серверы не участвуют в автовыборе. При обновлении снова спросим.");
        if(safe>0)s.item("shield","Только защищённые","Пропустить VLESS без защиты",()->app.acceptBatch(batch,false,this::report));
        s.item("info","Добавить без защиты",safe==0?"Выбери сервер вручную":"Добавить и защищённые, и открытые",a.bad,null,
            ()->app.acceptBatch(batch,true,this::report));
        s.submit("Отмена",()->{});s.show();
    }
    private String sourceOf(Profile.Report report){
        for(Map.Entry<String,Profile.Report> item:app.data.reports.entrySet())
            if(item.getValue()==report)return item.getKey();
        return null;
    }
    void report(Profile.Report report){
        if(isFinishing()||isDestroyed())return;
        Sheet p=new Sheet("Отчёт об импорте");
        if(report==null){
            p.note("У этой подписки ещё нет отчёта. Обнови список, чтобы увидеть результат.");p.show();return;
        }
        String date=new java.text.SimpleDateFormat("dd MMMM · HH:mm",Locale.forLanguageTag("ru")).format(new Date(report.time));
        p.note((report.saved==0?"Список не изменён":"Результат загрузки")+"  ·  "+date);
        LinearLayout summary=row();summary.setBackground(a.round(a.tint,22));pad(summary,4,16,4,16);
        String[] names={"Записей","Принято","Пропущено"};
        int[] counts={report.skipped()+report.saved,report.saved,report.skipped()};
        for(int i=0;i<3;i++){
            LinearLayout box=col();box.setGravity(CENTER);
            add(box,label(String.valueOf(counts[i]),25,i==1?a.good:a.ink,true),W,W);
            TextView word=label(names[i],12,a.muted,false);word.setGravity(CENTER);fit(word,10,12);
            add(box,word,F,23);add(summary,box,0,W,1);
        }
        fill(p.body,summary);
        String source=sourceOf(report);
        if(report.shared>0){space(p.body,10);p.note("Дополнительных названий у одинаковых подключений · "+report.shared);}
        if(report.recovered>0){space(p.body,10);p.note("Добавлено после защищённой проверки · "+report.recovered);}
        if(report.acceptedHttp>0){
            space(p.body,12);p.note("Из них принято с TCP + HTTP · "+report.acceptedHttp);
        }
        if(report.compatible>0){
            p.group("Два режима подключения · "+report.compatible);
            p.note("В ссылках указаны Vision и TCP + HTTP. Если текущий режим не отвечает, Vela может проверить второй и сохранить рабочий вариант.");
            if(source!=null)p.item("ping","Подобрать режимы","Проверить серверы этой подписки",()->modes(source));
            else p.note("Изменить режим вручную можно через меню ⋮ у сервера.");
        }
        if(report.skipped()>0){
            p.group("Почему пропущены записи");
            for(Map.Entry<String,Integer> reason:report.reasons.entrySet()){
                LinearLayout r=row();pad(r,7,9,7,9);
                add(r,text(reason.getKey(),15,a.ink,false),0,W,1);space(r,10);
                TextView n=label(String.valueOf(reason.getValue()),14,a.primary,true);n.setGravity(CENTER);
                n.setBackground(a.round(a.tint,18));pad(n,8,0,8,0);n.setMinWidth(d(32));add(r,n,W,31);fill(p.body,r);
            }
            space(p.body,11);
            if(report.reasons.containsKey("Маскировка заголовков TCP не поддерживается")||
                    report.reasons.containsKey("Vision несовместим с TCP + HTTP без VLESS Encryption")){
                p.note("Это старый отчёт. В меню подписки нажми «Обновить список», чтобы добавить совместимые профили.");
            }else if(report.reasons.containsKey(Profile.UNKNOWN_HEADER)){
                p.note("Для TCP поддерживаются обычное соединение и формат HTTP. Проверь тип заголовка у поставщика.");
            }
            if(!report.missing.isEmpty()){
                p.item("file","Пропущенные записи","Названия и причины",()->missing(report));
                if(source!=null&&report.missing.stream().anyMatch(m->m.candidate!=null))
                    p.item("shield","Проверить с защитой","Только TLS или REALITY",()->protectedTest(source));
            }else if(source!=null){
                p.item("refresh","Обновить список","Чтобы увидеть пропущенные записи",()->loadSubscription(source));
            }
            if(report.reasons.keySet().stream().anyMatch(reason->reason.startsWith("VLESS")||reason.startsWith("Trojan"))){
                if(report.reasons.containsKey(Profile.CLEAR_HTTP))
                    p.note("Заголовок HTTP распознан. Сам по себе он не шифрует соединение.");
                p.note("Если защищённое соединение недоступно, запроси у провайдера профиль с TLS, REALITY или VLESS Encryption.");
            }
        }else{space(p.body,14);p.note("Все записи приняты.");}
        p.submit("Готово",()->{});p.show();
    }
    void missing(Profile.Report report){
        Sheet s=new Sheet("Пропущенные записи");
        s.note("Порядок записей и названия взяты из подписки.");
        for(Profile.Missing row:report.missing){
            LinearLayout block=col();block.setBackground(a.round(a.tint,18));pad(block,15,12,15,12);
            TextView title=label(row.index+"  ·  "+row.label,16,a.ink,true);fill(block,title);
            space(block,4);fill(block,text(row.reason,13,a.muted,false));
            if(row.candidate!=null){
                space(block,5);fill(block,text("Вариант для проверки · "+row.candidate.transport,13,a.primary,true));
            }
            fill(s.body,block);space(s.body,7);
        }
        if(report.skipped()>report.missing.size())s.note("Показаны первые "+report.missing.size()+" записей.");
        String source=sourceOf(report);
        if(source!=null&&report.missing.stream().anyMatch(m->m.candidate!=null))
            s.submit("Проверить с защитой",()->protectedTest(source));
        s.item("file","К отчёту",null,()->report(report));s.show();
    }
    void modes(String source){
        if(!app.editable())return;
        Trial t=new Trial(app,source,Trial.Goal.MODES,"");
        Sheet s=new Sheet("Подобрать режимы");
        s.note(app.data.feedNames.get(source)+"  ·  Профилей с двумя режимами · "+t.targets.size());
        s.note("Сначала проверим текущий режим. Если HTTPS не пройдёт, попробуем второй. Адрес, ключ и защита останутся прежними.");
        s.note("Сохранится только работающий вариант. Выбранный сервер не изменится.");
        s.submit("Начать проверку",()->runTrial(t));s.show();
    }
    void protectedTest(String source){
        if(!app.editable())return;
        Trial t=new Trial(app,source,Trial.Goal.PROTECTED,"");
        if(t.targets.isEmpty()){app.message("Нет новых профилей для защищённой проверки");return;}
        Sheet s=new Sheet("Проверить с защитой");
        s.note("Vela проверит TLS или REALITY по исходным адресам и портам. Незашифрованных подключений не будет.");
        s.group("Подходящие записи · "+t.targets.size());
        for(Profile.Missing row:t.candidates.values()){
            TextView name=label(row.label+"  ·  "+(row.candidate.transport.contains("REALITY")?"REALITY":"TLS"),15,a.ink,true);
            pad(name,7,5,7,5);fill(s.body,name);
        }
        space(s.body,12);
        s.note("Серверы увидят твой IP. В список попадут только профили, через которые откроется проверочный сайт. Если сервер не поддерживает защиту, запись останется пропущенной.");
        s.submit("Проверить и добавить",()->runTrial(t));s.show();
    }
    void autoSelect(Vault.Group g){
        if(!app.editable())return;
        Sheet s=new Sheet("Автовыбор");
        s.note(g.title);
        s.note("Vela проверит отклик защищённых серверов до трёх раз и выберет лучший с учётом задержки, её разброса и ошибок. Серверы увидят твой IP. VPN подключается отдельно.");
        s.group("Какие серверы проверить");
        EditText filter=input("Все серверы · фильтр по названию",false);
        filter.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
        fill(s.body,filter);
        TextView count=text("",14,a.primary,true);pad(count,8,11,8,13);fill(s.body,count);
        s.note("Для профилей с Vision и HTTP при ошибке проверим второй режим. Рабочий вариант сохранится.");
        LinearLayout go=button("Проверить и выбрать","bolt",true,()->s.dispatch(()->runTrial(
                new Trial(app,g.source,Trial.Goal.FASTEST,filter.getText().toString()))));
        add(s.body,go,F,52);
        Runnable update=()->{
            int n=new Trial(app,g.source,Trial.Goal.FASTEST,filter.getText().toString()).targets.size();
            count.setText(n==0?"Совпадений нет":"Серверов для проверки · "+n);
            go.setEnabled(n>0);go.setAlpha(n>0?1f:.5f);
        };
        filter.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){update.run();}
            public void afterTextChanged(android.text.Editable s){}
        });
        update.run();s.show();
    }
    private void runTrial(Trial t){
        if(isFinishing()||isDestroyed())return;
        Sheet s=new Sheet("Проверка соединений");
        TextView count=text("",24,a.primary,true);count.setGravity(CENTER);add(s.body,count,F,50);
        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(t.targets.size());bar.setProgressTintList(android.content.res.ColorStateList.valueOf(a.primary));
        add(s.body,bar,F,16);space(s.body,12);
        s.note("Сайт проверки HTTPS — "+App.CHECKS[app.probeIndex()]+". Если остановить проверку, настройки останутся прежними.");
        s.submit("Остановить",()->{});
        s.beforeClose=()->{t.cancel();if(running==s)running=null;};
        java.util.function.IntConsumer progress=done->{
            if(done<0||done>=t.targets.size()){s.dialog.dismiss();return;}
            count.setText(done+" из "+t.targets.size());bar.setProgress(done,true);
        };
        if(t.start(progress,app::measure)){running=s;progress.accept(0);s.show();}
    }
    void askDevice(String link){
        if(isFinishing()||isDestroyed())return;
        String host;
        try {host=Profile.subscription(link).getAuthority();}
        catch(Profile.Problem ex){app.message(ex.getMessage());return;}
        if(app.privateMode()){
            Sheet safe=new Sheet("Подписка требует HWID");
            protectSecret(safe.dialog.getWindow());
            safe.note("Vela не отправила идентификатор устройства. Для этой подписки провайдер требует привязку. Можно запросить у него ссылку без HWID.");
            safe.item("shield","Строгая приватность",privacySummary(),this::privacyMode);
            safe.show();return;
        }
        Sheet p=new Sheet("Привязать устройство?");protectSecret(p.dialog.getWindow());
        p.note("Сервис "+host+" запрашивает идентификатор устройства (HWID). Vela создаст для этого сайта постоянный код на основе Android ID.");
        p.note("Провайдер может засчитать Vela как отдельное устройство. Разрешение действует только на эту загрузку.");
        p.submit("Разрешить и загрузить",()->app.add(link,true,null,this::report,this::plainWarning));
        space(p.body,8);
        add(p.body,button("Отмена",null,false,p.dialog::dismiss),F,48);
        p.show();
    }
    void addPanel(){
        if(!app.importable())return;
        Sheet p=new Sheet("Добавить сервер");
        protectSecret(p.dialog.getWindow());
        p.note("Вставь ключ или HTTPS-ссылку на подписку. Для VLESS без защиты потребуется подтверждение.");
        EditText e=input("vless://…  или  https://…",true);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD|
            android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
        protectField(e);fill(p.body,e);
        p.afterClose=()->clearField(e);
        p.submit("Добавить",()->{String raw=e.getText().toString();e.getText().clear();accept(raw);});space(p.body,10);
        p.item("paste","Из буфера обмена",null,this::paste);
        p.item("qr","Сканировать QR-код","Камера",this::cameraScan);
        p.item("qr","QR-код из галереи",null,()->pick(true));
        p.item("file","Открыть файл","Clash, JSON, .conf, .ovpn, .vpn · до 1 МБ",()->pick(false));
        space(p.body,9);p.note("VLESS, VMess, Trojan, Shadowsocks, ShadowTLS, Hysteria 1 и 2, TUIC v5, AnyTLS, Snell, SSH, OpenVPN, WireGuard, AmneziaWG и прокси с TLS. Ключи Amnezia (vpn://) тоже подходят.");p.show();
    }
    QrScanner scanner;
    private static final int CAMERA_QR=146, EXPIRY_NOTICE=147;
    void cameraScan(){
        if(scanner!=null||sealed||!app.importable())return;
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{android.Manifest.permission.CAMERA},CAMERA_QR);return;
        }
        scanner=new QrScanner(this);scanner.show();
    }
    void cameraFallback(){
        Sheet s=new Sheet("Камера недоступна");
        s.note("Разреши доступ к камере в настройках Android или выбери изображение.");
        s.item("qr","QR-код из галереи",null,()->pick(true));
        s.item("gear","Настройки Android",null,()->{
            try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
            catch(ActivityNotFoundException ignored){}
        });
        s.show();
    }
    void confirmScan(String value){
        Sheet s=new Sheet("QR-код распознан");protectSecret(s.dialog.getWindow());
        s.note("Продолжай, только если доверяешь источнику кода.");
        s.submit("Продолжить",()->{if(app.importable())accept(value);});
        s.show();
    }
    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] result){
        super.onRequestPermissionsResult(code,perms,result);
        boolean granted=result.length>0&&result[0]==PackageManager.PERMISSION_GRANTED;
        if(code==CAMERA_QR)whenUnlocked(()->{
            if(granted&&checkSelfPermission(android.Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)cameraScan();
            else cameraFallback();
        });
        if(code==EXPIRY_NOTICE)whenUnlocked(()->{if(granted)Expiry.enable(app,true);expiryPanel();});
    }
    void pick(boolean qr){
        if(!app.importable())return;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(qr?"image/*":"*/*");
        try{startActivityForResult(i,qr?QR:FILE);}catch(ActivityNotFoundException ex){app.message("Не удалось открыть приложение «Файлы»");}
    }
    static final int QR_SIDE=2200, QR_ROWS=8;
    static int qrSample(int w,int h)throws Profile.Problem{
        Profile.need(w>0&&h>0,"Не удалось открыть фото");
        int sample=1;
        while(Math.max(w,h)>(long)QR_SIDE*sample)sample*=2;
        return sample;
    }
    static String scan(byte[] b)throws Exception{
        BitmapFactory.Options opt=new BitmapFactory.Options();
        opt.inJustDecodeBounds=true;opt.inScaled=false;
        BitmapFactory.decodeByteArray(b,0,b.length,opt);
        opt.inSampleSize=qrSample(opt.outWidth,opt.outHeight);
        opt.inJustDecodeBounds=false;
        Bitmap bmp=BitmapFactory.decodeByteArray(b,0,b.length,opt);
        Profile.need(bmp!=null,"Проверь формат изображения");
        return scanBitmap(bmp);
    }
    // Takes ownership of the bitmap. ZXing needs luminance, not an ARGB copy.
    static String scanBitmap(Bitmap bmp)throws Profile.Problem{
        int[] strip=null;byte[] y=null;
        int w=bmp.getWidth(),h=bmp.getHeight();
        try{
            try{
                Profile.need(w>0&&h>0&&w<=QR_SIDE&&h<=QR_SIDE,"Слишком большой файл");
                strip=new int[w*Math.min(h,QR_ROWS)];y=new byte[w*h];
                for(int top=0;top<h;top+=QR_ROWS){
                    int rows=Math.min(QR_ROWS,h-top);
                    bmp.getPixels(strip,0,w,0,top,w,rows);
                    for(int i=0;i<rows*w;i++){
                        int pixel=strip[i];
                        int grey=(((pixel>>>16)&255)+2*((pixel>>>8)&255)+(pixel&255))>>>2;
                        // Treat transparent QR backgrounds as white.
                        int alpha=pixel>>>24;
                        y[w*top+i]=(byte)(255-((255-grey)*alpha+127)/255);
                    }
                }
            }finally{
                if(strip!=null)Arrays.fill(strip,0);
                bmp.recycle();
            }
            String text=QrScanner.decode(y,w,h);
            if(text!=null)return text;
            throw new Profile.Problem("QR-код не найден. Выбери изображение покрупнее");
        }finally{if(y!=null)Arrays.fill(y,(byte)0);}
    }
    @Override protected void onActivityResult(int request,int result,Intent intent){
        super.onActivityResult(request,result,intent);
        if((request!=FILE && request!=QR)||result!=RESULT_OK||intent==null||intent.getData()==null)return;
        Uri uri=intent.getData();
        if(!"content".equals(uri.getScheme())){app.message("Выбери файл через системное меню");return;}
        whenUnlocked(()->app.io.execute(()->{
            byte[] b=null;
            try{
                b=Profile.read(getContentResolver().openInputStream(uri),request==QR?16*Profile.LIMIT:Profile.LIMIT);
                String s=request==QR?scan(b):new String(b,StandardCharsets.UTF_8);
                app.ui.post(()->whenUnlocked(()->accept(s)));
            }catch(OutOfMemoryError low){
                app.ui.post(()->app.message("Не получилось прочитать файл"));
            }catch(Exception ex){
                String safe=ex instanceof Profile.Problem?ex.getMessage():"Не получилось прочитать файл";
                app.ui.post(()->app.message(safe));
            }finally{if(b!=null)Arrays.fill(b,(byte)0);}
        }));
    }
    void serverMenu(Vault.Entry e){
        Sheet p=new Sheet(e.name());
        p.item("bolt",app.data.favorites.contains(e.id)?"Убрать из избранного":"В избранное",null,
            ()->app.update(d->{if(!d.favorites.add(e.id))d.favorites.remove(e.id);return "";}));
        p.note(e.p.protocol+"  ·  "+e.p.transport+"\n"+e.p.host+"  ·  "+e.p.port);
        String report=app.quality.report(e.id);if(!report.isEmpty())p.note(report);
        if(e.p.plain)p.note(Profile.PLAIN_WARNING);
        if(e.p.tcpOnly)p.note("Этот сервер передаёт только TCP. Сайты и сообщения работают, звонки и часть игр нет.");
        String warning=app.shownHint(e.id);
        if(warning!=null&&!app.tasks.containsKey(e.id)){
            p.group("Последняя проверка · "+(app.direct(e.id)?!Ping.udp(e.p)&&Ping.method(app)==Ping.TCP?"TCP":"ICMP":App.CHECKS[app.probeIndex()]));
            p.note(warning);
        }
        if(e.p.blocked){
            p.note("У этого профиля нет защиты канала. Подключение и пинг заблокированы. Обнови подписку или добавь защищённый профиль.");
        }else {
            int way=Ping.method(app);
            p.item("ping","Проверить пинг",way==Ping.HTTPS?"HTTPS через этот сервер":way==Ping.TCP&&!Ping.udp(e.p)?"TCP до порта сервера":"ICMP до адреса сервера",()->checkOne(e));
        }
        if(e.p.mode!=Profile.Mode.ORIGINAL)
            p.item("link","Режим соединения",e.p.mode==Profile.Mode.HTTP?"TCP + HTTP":"Vision по TCP",()->connectionMode(e));
        p.item("edit","Переименовать",null,()->rename(e));
        if(!e.source.isEmpty())p.item("refresh","Обновить подписку",Uri.parse(e.source).getHost(),()->loadSubscription(e.source));
        p.item("trash","Удалить сервер",null,a.bad,null,()->remove(e,false));
        p.show();
    }
    void connectionMode(Vault.Entry e){
        if(!app.editable()||e.p.mode==Profile.Mode.ORIGINAL)return;
        Sheet s=new Sheet("Режим соединения");
        s.note("Ссылка содержит две несовместимые настройки. Выбери ту, которую использует сервер. Защита TLS или REALITY сохранится.");
        boolean http=e.p.mode==Profile.Mode.HTTP;
        s.item("shield","Vision по TCP","Без HTTP-заголовка",a.primary,http?null:"check",()->applyMode(e,Profile.Mode.VISION));
        s.item("link","TCP + HTTP","С HTTP-заголовком, без Vision",a.primary,http?"check":null,()->applyMode(e,Profile.Mode.HTTP));
        s.note("После смены режима проверь пинг. Выбор действует только для этого сервера.");
        s.show();
    }
    private void applyMode(Vault.Entry e,Profile.Mode mode){
        if(e.p.mode==mode)return;
        app.update(copy->{copy.chooseMode(e.id,mode);return "Режим сохранён";},()->{
            Vault.Entry current=app.data.entries.get(e.id);
            if(!isFinishing()&&!isDestroyed()&&current!=null)serverMenu(current);
        });
    }
    void rename(Vault.Entry e){
        if(!app.editable())return;
        Sheet p=new Sheet("Название сервера");
        EditText field=input(e.p.label,false);field.setText(e.name());field.selectAll();fill(p.body,field);
        p.submit("Сохранить",()->{
            String name=Profile.clean(field.getText().toString());
            app.update(copy->{copy.entries.put(e.id,e.rename(name));return "";});
        });p.show();
    }
    void remove(Vault.Entry e,boolean feed){
        if(!app.editable())return;
        Sheet p=new Sheet(feed?"Удалить подписку?":"Удалить сервер?");
        p.note(feed?"Все серверы из подписки «"+app.data.feedNames.get(e.source)+"» будут удалены с устройства.":"Профиль «"+e.name()+"» будет удалён с устройства."
                +(e.source.isEmpty()?"":" Он может вернуться при обновлении подписки."));
        p.submit("Удалить",()->app.update(copy->{
            if(feed)copy.entries.values().removeIf(x->x.source.equals(e.source));else copy.entries.remove(e.id);
            return "Удалено";
        }));p.show();
    }
    void checkOne(Vault.Entry e){
        if(e==null||e.p.blocked)return;
        // A tunnel without an answer is always checked by HTTPS: only that can bring it back.
        if(app.state!=App.OFF&&e.id.equals(app.data.selected)&&(app.state!=App.ON||Ping.method(app)==Ping.HTTPS)){
            if(app.state==App.ON||app.state==App.UNREACHABLE)
                startService(new Intent(this,Tunnel.class).setAction(Tunnel.TEST));
        }else app.check(Collections.singleton(e));
    }
    void expiryPanel(){
        Sheet s=new Sheet("Срок подписки");protectSecret(s.dialog.getWindow());
        s.note("Напоминания за 3 дня, за сутки и после окончания. Дата берётся из последнего обновления подписки. Android может задержать доставку.");
        int n=0;
        for(String source:app.data.feedNames.keySet()){
            long expiry=Expiry.seconds(app.data.usage.get(source));
            if(expiry<=0)continue;
            n++;
            s.item("link",app.data.feedNames.get(source),java.text.DateFormat.getDateTimeInstance(
                java.text.DateFormat.MEDIUM,java.text.DateFormat.SHORT).format(new Date(expiry*1000L)),a.primary,null,null);
        }
        if(n==0)s.note("Провайдер пока не передал дату окончания.");
        boolean active=Expiry.enabled(app);
        if(!Expiry.allowed(app))s.item("info","Разрешить уведомления","Настройки Android",()->{
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},EXPIRY_NOTICE);
                return;
            }
            Intent settings=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName());
            if(getSystemService(android.app.NotificationManager.class).getNotificationChannel(Expiry.CHANNEL)!=null)
                settings.setAction(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_CHANNEL_ID,Expiry.CHANNEL);
            try{startActivity(settings);}catch(ActivityNotFoundException ignored){}
        });
        s.submit(active?"Отключить напоминания":"Включить напоминания",()->{
            if(!active&&Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},EXPIRY_NOTICE);return;
            }
            Expiry.enable(app,!active);expiryPanel();
        });
        s.show();
    }
    void feeds(){
        Sheet p=new Sheet("Подписки");protectSecret(p.dialog.getWindow());
        p.note("Обновление заменит старый список серверов из этой подписки. При ошибке старый список сохранится. Если выбранный сервер исчезнет, понадобится выбрать другой вручную.");
        for(Vault.Group g:app.data.groups())if(!g.source.isEmpty())
            p.item("link",g.title,"Серверов: "+g.servers.size(),()->feedMenu(g));
        p.item("bolt","Срок подписки","Даты и напоминания",this::expiryPanel);
        p.item("info","Совместимость подписок","Форматы, привязка и обновление",this::providerHelp);
        p.submit("Добавить подписку",this::addPanel);p.show();
    }
    void providerHelp(){
        Sheet s=new Sheet("Совместимость подписок");
        protectSecret(s.dialog.getWindow());
        s.item("link","Ссылка от провайдера","Подойдёт прямая HTTPS-ссылка. При вставке ссылки для другого клиента Vela покажет домен перед загрузкой.",a.primary,null,null);
        s.item("file","Открытые форматы","Happ add, v2rayNG, V2RayTun, Hiddify, Clash и sing-box с HTTPS внутри. Для зашифрованной ссылки попроси провайдера выдать прямую.",a.primary,null,null);
        s.item("server","Список серверов","Ссылки, Base64, Clash и Mihomo YAML, совместимые узлы Xray и sing-box JSON. До 1 МиБ и 256 серверов.",a.primary,null,null);
        s.item("refresh","Лимит и срок","Появятся, если провайдер передаёт эти данные. Твоё название подписки сохранится после обновления.",a.primary,null,null);
        s.item("shield","Строгая приватность",privacySummary(),this::privacyMode);
        s.submit("Добавить подписку",this::addPanel);s.show();
    }
    void feedMenu(Vault.Group g){
        Sheet s=new Sheet(g.title);protectSecret(s.dialog.getWindow());
        String usage=Options.usage(app.data.usage.get(g.source));
        if(!usage.isEmpty())s.note(tr("Остаток и срок")+" · "+usage);
        s.note(Vault.Group.host(g.source)+"  ·  Серверов: "+g.servers.size());
        Profile.Report info=app.data.reports.get(g.source);
        s.item("bolt","Автовыбор","Задержка и стабильность",()->autoSelect(g));
        if(g.servers.stream().anyMatch(e->e.p.mode!=Profile.Mode.ORIGINAL))
            s.item("ping","Подобрать режимы","Vision и TCP + HTTP",()->modes(g.source));
        s.item("file","Отчёт об импорте",info==null?"Появится после обновления":"Принято "+info.saved+"  ·  Пропущено "+info.skipped(),()->report(info));
        s.item("edit","Переименовать подписку",null,()->renameFeed(g));
        s.item("refresh","Обновить список",null,()->loadSubscription(g.source));
        s.item("trash","Удалить подписку",null,a.bad,null,()->remove(g.servers.get(0),true));s.show();
    }
    private void renameFeed(Vault.Group g){
        if(!app.editable())return;
        Sheet s=new Sheet("Название подписки");
        EditText field=input(Vault.Group.host(g.source),false);
        field.setText(g.title);field.selectAll();fill(s.body,field);
        s.submit("Сохранить",()->{
            String name=field.getText().toString();
            app.update(copy->{copy.renameFeed(g.source,name);return "";});
        });s.show();
    }
    void choices(String title,String key,String[] names,String icon){
        Sheet p=new Sheet(title);
        if(key.equals("dns"))p.note("Android отправляет DNS-запросы через туннель. Выбор применится при следующем подключении.");
        for(int i=0;i<names.length;i++){
            int v=i;if(key.equals("palette")&&(i==3&&Build.VERSION.SDK_INT<31||i==Art.PAPER&&!app.prefs.contains(Art.SEED)))continue;
            p.item(icon,names[i],key.equals("dns")?App.DNS[i]:null,a.primary,
                    Tuning.number(app.prefs,key,0,names.length-1,key.equals("palette")?4:0)==v?"check":null,()->{
                app.prefs.edit().putInt(key,v).apply();
                if(key.equals("checkSite")){
                    app.clearMeasurements();
                    if(app.tunnel!=null)app.tunnel.probeSiteChanged();
                }
                recreate();
            });
        }
        p.show();
    }
    void appServers(){
        if(!app.editable())return;
        Sheet p=new Sheet("Сервер для приложения");
        if(app.guard())p.note("При разных серверах для приложений пакеты без определённого владельца будут отброшены. Это может помешать работе отдельных приложений.");
        else p.note("Экспериментально. Можно назначить два отдельных сервера для приложений внутри VPN. Если Android не определит владельца пакета, используется основной сервер. Исключения VPN и прямые правила имеют приоритет.");
        for(Map.Entry<String,String> row:app.data.apps.entrySet()){
            Vault.Entry server=app.data.entries.get(row.getValue());
            if(server!=null)p.item("trash",row.getKey(),server.name(),()->app.update(d->{d.apps.remove(row.getKey());return "";},this::appServers));
        }
        EditText filter=input("Найти приложение",false);fill(p.body,filter);
        LinearLayout list=col();fill(p.body,list);p.show();
        app.io.execute(()->{
            PackageManager pm=getPackageManager();Map<String,String> names=new LinkedHashMap<>();
            for(ResolveInfo info:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
                String pkg=info.activityInfo.packageName;
                if(!pkg.equals(getPackageName()))names.put(pkg,info.loadLabel(pm).toString());
            }
            app.ui.post(()->{
                if(!p.dialog.isShowing())return;
                Runnable render=()->{
                    list.removeAllViews();String q=filter.getText().toString().toLowerCase(Locale.ROOT);
                    for(String pkg:names.keySet()){
                        if(!(names.get(pkg)+" "+pkg).toLowerCase(Locale.ROOT).contains(q))continue;
                        TextView t=label(names.get(pkg)+" · "+pkg,14,a.ink,true);pad(t,8,14,8,14);fill(list,t);
                        action(t,null,()->p.dispatch(()->appTarget(pkg)));
                        if(list.getChildCount()>=60)break;
                    }
                };
                filter.addTextChangedListener(new android.text.TextWatcher(){
                    public void beforeTextChanged(CharSequence s,int a,int b,int c){}
                    public void onTextChanged(CharSequence s,int a,int b,int c){render.run();}
                    public void afterTextChanged(android.text.Editable e){}
                });render.run();
            });
        });
    }
    void appTarget(String pkg){
        Sheet panel=new Sheet(pkg);
        panel.note("Выбери защищённый сервер");
        for(Vault.Entry e:app.data.entries.values())if(!e.p.plain&&!e.p.blocked)panel.item("server",e.name(),e.p.protocol,()->app.update(d->{
            d.apps.put(pkg,e.id);
            Profile.need(new HashSet<>(d.apps.values()).size()<=AppRouter.MAX,"Максимум два отдельных сервера");
            return "Настройки сохранены";
        },this::appServers));
        panel.show();
    }
    void exclusions(boolean only){
        String pref=only?"included":"excluded";
        Sheet p=new Sheet(only?"Только через VPN":"Исключения");
        p.note(only?"Через VPN пойдут только выбранные приложения. Остальные используют обычную сеть или останутся без доступа при системной блокировке. Список применяется при следующем подключении.":"Отмеченные приложения будут работать напрямую после следующего подключения. При системной блокировке Android исключения могут остаться без сети. Сама Vela подключается к серверам напрямую.");
        Set<String> excluded=new HashSet<>(app.prefs.getStringSet(pref,Collections.emptySet()));
        EditText filter=input("Найти приложение",false);fill(p.body,filter);space(p.body,8);
        LinearLayout items=col();fill(p.body,items);
        TextView loading=text("Загрузка…",15,a.muted,false);fill(items,loading);
        space(p.body,12);
        add(p.body,button("Сохранить",null,true,()->{
            if(only&&excluded.isEmpty()){
                filter.setError("Выбери хотя бы одно приложение");filter.requestFocus();return;
            }
            p.dispatch(()->{
                app.prefs.edit().putBoolean("onlyApps",only).putStringSet(pref,new HashSet<>(excluded)).apply();
                app.message("Настройки сохранены");recreate();
            });
        }),F,52);
        p.show();
        app.io.execute(()->{
            PackageManager pm=getPackageManager();
            List<ResolveInfo> list=pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0);
            Map<String,String> labels=new HashMap<>();
            for(ResolveInfo r:list)if(!getPackageName().equals(r.activityInfo.packageName))labels.put(r.activityInfo.packageName,r.loadLabel(pm).toString());
            List<String> names=new ArrayList<>(labels.keySet());names.sort(Comparator.comparing(labels::get,String.CASE_INSENSITIVE_ORDER));
            app.ui.post(()->{
                if(!p.dialog.isShowing())return;
                items.removeAllViews();
                for(String id:names){
                    CheckBox box=Fonts.on(new CheckBox(this));box.setText(labels.get(id));box.setTextSize(15);box.setTextColor(a.ink);
                    box.setButtonTintList(android.content.res.ColorStateList.valueOf(a.primary));box.setChecked(excluded.contains(id));
                    box.setOnCheckedChangeListener((btn,checked)->{if(checked)excluded.add(id);else excluded.remove(id);});
                    pad(box,12,4,0,4);box.setMinimumHeight(d(48));fill(items,box);
                }
                filter.addTextChangedListener(new android.text.TextWatcher(){
                    public void beforeTextChanged(CharSequence s,int start,int count,int after){}
                    public void onTextChanged(CharSequence s,int start,int before,int count){}
                    public void afterTextChanged(android.text.Editable s){
                        String q=s.toString().toLowerCase(Locale.ROOT);
                        for(int i=0;i<names.size();i++){
                            String id=names.get(i);
                            items.getChildAt(i).setVisibility((labels.get(id)+" "+id).toLowerCase(Locale.ROOT).contains(q)?View.VISIBLE:View.GONE);
                        }
                    }
                });
            });
        });
    }
    void about(){
        Sheet p=new Sheet("О Vela");
        p.note("Версия 5.3.5 · Android · Xray-core 26.12.22 · sing-box 1.14.11-vela.1\n\nVela работает с твоими серверами. Ключи и подписки хранятся на устройстве в зашифрованном виде. Приложение не содержит рекламы и аналитики.");
        fill(p.body,new SupportCard(this));space(p.body,16);
        p.note("Пинг показывает время HTTPS-запроса через сервер или, по выбору, ответ сервера по TCP или ICMP. В режиме строгой приватности проверка запускается вручную. Ошибка проверки не всегда означает, что VPN не работает.");
        p.note("Счётчики за сеанс приблизительные. Они включают запросы проверки. Чтобы блокировать трафик даже при остановке приложения, включи системную защиту в разделе «Защита при обрыве».");
        p.note("Компоненты с открытым кодом");
        for(String file:new String[]{"NOTICE.txt","sing-box.txt","LGPL-3","GPL-3","MPL-2.0","Apache-2.0","OFL-nunito.txt","OFL-pixel.txt","OFL-mono.txt"})p.item("file",file,null,()->{
            try{
                String s=new String(Profile.read(getAssets().open("notices/"+file),Profile.LIMIT),StandardCharsets.UTF_8);
                Sheet q=new Sheet(file);q.note(s);q.show();
            }catch(Exception ex){app.message("Файл недоступен");}
        });
        p.show();
    }
    String nick(){return Welcome.nickname(app.prefs.getString("nickname",""));}
    void editNick(){
        Sheet p=new Sheet("Твой ник");
        p.note("Ник виден в приветствии на этом устройстве. До 24 символов.");
        EditText name=input("Guest",false);
        name.setText(app.prefs.getString("nickname",""));
        name.setSelection(name.length());
        name.setSingleLine(true);
        name.setFilters(new android.text.InputFilter[]{(src,start,end,dst,lo,hi)->{
            int free=24-Character.codePointCount(dst,0,lo)-Character.codePointCount(dst,hi,dst.length());
            if(free<=0)return "";
            if(Character.codePointCount(src,start,end)<=free)return null;
            return src.subSequence(start,Character.offsetByCodePoints(src,start,free));
        }});
        name.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE|android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        fill(p.body,name);
        Runnable save=()->{
            String clean=Welcome.nickname(name.getText().toString());
            app.prefs.edit().putString("nickname",clean.equals("Guest")?"":clean).apply();
            app.changed();recreate();
        };
        p.submit("Сохранить",save);
        name.setOnEditorActionListener((v,id,event)->{
            if(id!=android.view.inputmethod.EditorInfo.IME_ACTION_DONE)return false;
            p.dialog.dismiss();save.run();return true;
        });
        p.show();name.requestFocus();
        p.dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
    private Intent applicationInfo(){
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package",getPackageName(),null));
    }
    private void openSystem(Intent screen){
        try{startActivity(screen);}
        catch(RuntimeException e){
            try{startActivity(applicationInfo());}
            catch(RuntimeException ignored){app.message("Открой сведения о Vela в настройках Android");}
        }
    }
    void backgroundPanel(){
        Sheet panel=new Sheet("Работа в фоне");
        boolean enabled=Tunnel.notificationsAllowed(this);
        panel.note("Можно свернуть Vela или смахнуть её из недавних приложений. Подключение обслуживает фоновая служба Android.");
        panel.group("Управление из шторки");
        if(!Host.PC)panel.item("palette",app.prefs.getBoolean("en",false)?"VPN notification":"Шторка VPN",
            app.prefs.getBoolean("noticePlayer",true)?"Material You":"Android",()->TunnelCard.settings(this));
        if(app.alwaysOn)panel.note("Включён постоянный VPN. В уведомлении доступна кнопка «Настройки VPN». Отключением управляет Android.");
        else panel.note("Разверни уведомление Vela и нажми «Отключить». Открывать приложение для этого не нужно.");
        panel.item("apps",enabled?"Уведомления разрешены":"Разрешить уведомления",
                enabled?"Настроить уведомление VPN":"Без разрешения кнопки в шторке не будет",
                ()->openSystem(Tunnel.notificationSettings(this)));
        panel.group("Если VPN пропадает");
        if(getSystemService(android.app.ActivityManager.class).isBackgroundRestricted())
            panel.note("Android ограничивает фоновую работу Vela.");
        boolean xiaomi="Xiaomi".equalsIgnoreCase(Build.MANUFACTURER)
                ||"Redmi".equalsIgnoreCase(Build.BRAND)||"POCO".equalsIgnoreCase(Build.BRAND);
        panel.note(xiaomi?"В HyperOS открой настройки батареи для Vela и выбери «Нет ограничений». Это может увеличить расход заряда."
                :"В сведениях о приложении открой настройки батареи и проверь, разрешена ли работа в фоне.");
        panel.item("bolt","Сведения о Vela","Батарея и фоновые ограничения",()->openSystem(applicationInfo()));
        panel.note("Принудительная остановка Vela в Android завершает сеанс.");
        panel.submit("Готово",()->{});
        panel.show();
    }
    private String protectionStatus(){
        if(Host.PC)return Host.state(app);
        if(app.tunnel!=null)app.tunnel.refreshPolicy();
        if(!app.policyKnown)return "Туннель и настройки Android";
        if(app.lockdown)return "Блокировка Android включена";
        return app.alwaysOn?"Постоянный VPN без блокировки":"Системная блокировка выключена";
    }
    void routePanel(){
        if(!app.editable())return;
        Sheet panel=new Sheet("Правила маршрутов");
        if(app.guard())panel.note("Прямые правила заблокированы. Проверка ниже показывает сохранённые правила без учёта этой защиты.");
        panel.note("По умолчанию всё идёт через VPN. Для исключения добавь сайт или IP. Первое совпадение важнее остальных.");
        panel.item("plus","Добавить правило","Сайт, IP или порт",()->ruleForm(-1,""));
        java.util.List<String> lines=Routes.rows(app.data.routes);
        if(!lines.isEmpty())panel.group("Мои правила · "+lines.size());
        for(int i=0;i<lines.size();i++){
            int pos=i;
            String row=lines.get(i);
            panel.item("globe",Routes.target(row),Routes.caption(row),()->ruleForm(pos,row));
        }
        panel.item("search","Проверить маршрут","Домен, IP или порт",()->{
            Sheet s=new Sheet("Проверить маршрут");s.note(Routes.SCOPE);
            EditText input=input("example.org, 192.168.1.1, udp:443",false);fill(s.body,input);
            TextView result=text("",16,a.ink,true);fill(s.body,result);
            add(s.body,button("Проверить",null,true,()->{
                try{result.setText(new Routes(app.data.routes).preview(input.getText().toString()));}
                catch(Profile.Problem bad){result.setText(bad.getMessage());}
            }),F,52);s.show();
        });
        panel.item("globe","Готовые правила","Локальная сеть, реклама и другие",()->{
            Sheet s=new Sheet("Готовые правила");
            s.note("Добавляются в конец. Прямой маршрут открывает твой IP. Блокировка UDP 443 может нарушить работу приложений.");
            for(int i=0;i<Routes.PACKS.length;i++){
                int k=i;s.item("plus",Routes.PACKS[k],Routes.SETS[k],()->{
                    try{savePolicy(Routes.appendPack(app.data.routes,k));}catch(Profile.Problem e){app.message(e.getMessage());}
                });
            }s.show();
        });
        panel.item("globe","Страны и списки","Россия и другие страны, реклама",this::lists);
        panel.item("globe","Доменные зоны","Напрямую для выбранной страны",this::presets);
        panel.item("edit","Текстовый редактор","Все правила и примеры",this::routeText);
        panel.show();
    }
    void lists(){
        Sheet s=new Sheet("Страны и списки");
        s.note("Списки лежат внутри Vela, из сети ничего не загружается. Страна IP берётся из реестров и может не совпадать с местом сервера.");
        s.group("Страна напрямую");
        for(String[] l:LISTS)s.item("globe",l[0],l[1].replace("direct ","").replace("\n"," · "),()->zoneWarning(l[1]));
        s.group("Заблокировать");
        s.item("close","Реклама и трекеры","geosite:category-ads-all",()->app.update(d->{d.routes=Routes.append(d.routes,ADS);return "Правила сохранены";},this::routePanel));
        s.group("Другой список");
        s.item("plus","Добавить по названию","geosite:youtube, geoip:de",()->ruleForm(-1,""));
        s.show();
    }
    void savePolicy(String value){
        app.update(copy->{Routes.checked(value);copy.routes=value;return "Правила сохранены";},this::routePanel);
    }
    void ruleForm(int index,String old){
        Sheet s=new Sheet(index<0?"Новое правило":"Изменить правило");
        s.note("Введи адрес сайта, IP, сеть или порт. Поддомены сайта тоже попадут под правило.");
        EditText dest=input("example.org, 10.0.0.0/8, udp:443, geoip:de",false);
        if(index>=0)dest.setText(Routes.target(old));
        fill(s.body,dest);
        TextView error=text("",13,a.bad,false);fill(s.body,error);
        s.group("Выбери действие, чтобы сохранить");
        String[] icon={"shield","globe","close"};
        for(int i=0;i<3;i++){
            int pick=i;
            String label=Routes.CAPTIONS[i];
            LinearLayout button=button(label,icon[i],i==0,()->{
                try{
                    String rule=Routes.make(pick,dest.getText().toString());
                    String value=Routes.change(app.data.routes,index,rule,false);
                    s.dialog.dismiss();savePolicy(value);
                }catch(Profile.Problem bad){error.setText(bad.getMessage());}
            });
            space(s.body,6);add(s.body,button,F,50);
        }
        space(s.body,9);s.note("При прямом подключении сайт увидит твой обычный IP.");
        if(index>0)s.item("refresh","На первое место",null,()->editRow(index,old,true));
        if(index>=0)s.item("trash","Удалить правило",null,a.bad,null,()->editRow(index,"",false));
        s.show();
    }
    void editRow(int index,String row,boolean first){
        try{savePolicy(Routes.change(app.data.routes,index,row,first));}
        catch(Profile.Problem error){app.message(error.getMessage());}
    }
    void accessPanel(){
        if(!app.editable())return;
        Sheet s=new Sheet("Обход блокировок");
        boolean enabled=app.data.access;
        s.note("Для России и других стран. Нужен доступный VPN-сервер. Провайдер сети может блокировать отдельные протоколы.");
        s.item("shield",enabled?"Режим включён":"Включить режим",enabled?"Нажми, чтобы выключить":"DNS через HTTPS и переход на TCP",
            a.primary,enabled?"check":"next",()->app.update(copy->{
                copy.access=!enabled;
                return enabled?"Режим выключен":"Режим включён";
            },enabled?this::accessPanel:()->localApps(true)));
        s.note("Обычные DNS-запросы идут через VPN к выбранному резолверу. По умолчанию используется Cloudflare. Для сайтов отключается UDP на порту 443, чтобы браузер мог перейти на TCP. Некоторые приложения без UDP не заработают. Прямые исключения сохраняются.");
        s.group("Местные приложения");
        LocalApps.Country country=localCountry();
        s.item("globe","Страна приложений",country==null?"Не выбрана":country.name,()->pickCountry(this::accessPanel));
        int direct=Tuning.only(app.prefs)||app.guard()?0:country==null?0:country.count(Tuning.appList(app.prefs));
        s.item("apps","Госприложения и банки",direct==0?"Работают через VPN":"Напрямую · "+direct,()->localApps(false));
        boolean sites=country!=null&&Routes.has(app.data.routes,country.sites);
        s.item("globe","Госсайты и банки в браузере",app.guard()?"Без обхода VPN":sites?"Напрямую":"Через VPN",this::localSites);
        Trial trial=new Trial(app,"",Trial.Goal.ACCESS,"");
        s.group("Подбор сервера");
        s.note("Проверим защищённые TCP-профили из всех групп по HTTPS и выберем самый быстрый из ответивших. Проверка не гарантирует доступ к конкретному сайту. VPN включается отдельно.");
        if(trial.targets.isEmpty())s.note("Добавь сервер с TLS или REALITY, например VLESS с Vision, WebSocket или gRPC.");
        else s.submit(tr("Проверить и выбрать")+" · "+trial.targets.size(),()->runTrial(trial));
        s.show();
    }
    /** offer: opened right after the mode was enabled, so skip it when there is nothing to suggest. */
    static final String[] SHIELDS={"Шифрование сервера","Без обхода VPN","Строгая приватность","Только надёжное шифрование","Подписки только через VPN",
            "Блокировка без VPN в Android","Вход по биометрии","Цепочка из двух серверов"};
    private boolean[] shieldSeen;
    boolean[] shields(){
        Vault.Entry current=app.data.current(),entry=app.data.entries.get(app.data.hop);
        boolean chain=!app.data.hop.isEmpty()&&(current==null?entry!=null:Chain.problem(app.data,current.p)==null);
        return new boolean[]{(current==null?Shield.NONE:Shield.level(current.p))>=Shield.TLS,app.guard(),app.privateMode(),Shield.strong(app.prefs),
            Shield.feeds(app.prefs),Host.locked(app),Host.PC?app.prefs.getBoolean("clipWipe",true):app.prefs.getBoolean("gate",false),chain};
    }
    ShieldMap shieldMap(boolean compact,boolean[] before){
        String[] names=new String[SHIELDS.length];for(int i=0;i<names.length;i++)names[i]=tr(SHIELDS[i]);
        ShieldMap map=new ShieldMap(a,names,shields(),before,compact);map.yes=tr("Включено");map.no=tr("Выключено");map.of=tr("из");return map;
    }
    void shieldPanel(){
        Sheet s=new Sheet("Максимальная защита");
        protectSecret(s.dialog.getWindow());
        if(app.tunnel!=null)app.tunnel.refreshPolicy();
        Vault.Entry current=app.data.current(),entry=app.data.entries.get(app.data.hop);
        boolean gate=app.prefs.getBoolean("gate",false),on=app.state==App.ON||app.state==App.UNREACHABLE;
        int level=current==null?Shield.NONE:Shield.level(current.p);
        boolean strong=Shield.strong(app.prefs),feeds=Shield.feeds(app.prefs);
        boolean[] done=shields();boolean chain=done[7];
        int count=0;for(boolean x:done)if(x)count++;
        ShieldMap map=shieldMap(false,shieldSeen);shieldSeen=done;
        s.group(tr("Включено")+" · "+count+" / "+done.length);
        String[] tips={current==null?"Сервер не выбран":Shield.describe(current.p),"Весь трафик идёт в туннель, без исключений","DNS через VPN, без фоновых запросов и HWID",
            "Слабые и открытые серверы не запустятся","Провайдер подписки не увидит твой IP",
            Host.PC?Host.state(app):app.policyKnown?(app.lockdown?"Включена":"Включи в настройках VPN"):"Проверяется при включённом VPN",done[6]?"Включён":"Включи в «Конфиденциальности»",
            chain&&entry!=null?tr("Вход")+" · "+entry.name():"Никто один не видит и тебя, и сайты"};
        Runnable[] jobs={null,this::guardSettings,this::privacyMode,()->toggleShield(Shield.STRONG,!strong),()->toggleShield(Shield.FEEDS,!feeds),
            this::guardPanel,this::vaultMenu,this::chainPanel};
        map.onChoose(i->{if(jobs[i]!=null)s.dispatch(jobs[i]);});
        LinearLayout.LayoutParams place=new LinearLayout.LayoutParams(F,d(296));s.body.addView(map,0,place);
        for(int i=0;i<done.length;i++)s.item(i==7?"server":"shield",SHIELDS[i],tips[i],i==0&&level<Shield.TLS&&current!=null?a.bad:a.primary,
            done[i]?"check":jobs[i]==null?null:"next",jobs[i]);
        if(level==Shield.WEAK)s.note("У этого сервера один постоянный ключ. Если его украдут, записанный раньше трафик можно будет расшифровать.");
        if(on){
            int routes=Shield.routes(getSystemService(android.net.ConnectivityManager.class),app.tunnel==null?null:app.tunnel.tuning);
            s.group("Проверка туннеля");
            s.note(routes==Shield.FULL?"Маршруты по умолчанию и DNS соответствуют настройкам туннеля.":routes==Shield.PARTIAL?
                "Маршруты или DNS отличаются от настроек туннеля. Проверь подключение.":"Android не показал маршруты VPN.");
            s.item("shield","Проверка на утечки","IP, IPv6 и DNS одной кнопкой",this::leakPanel);
            s.item("globe","Проверить в браузере","Сторонний сайт ipleak.net",()->{
                try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://ipleak.net/")));}
                catch(RuntimeException e){app.message("Не удалось открыть браузер");}
            });
        }
        s.note("Vela скрывает твой IP от сайтов, но не делает анонимным. Сайты узнают тебя по входу в аккаунт, а сервер видит, куда ты подключаешься.");
        boolean ready=true;for(String key:Shield.KEYS)ready&=Shield.on(app.prefs,key);
        if(!ready){
            if(!Tuning.appList(app.prefs).isEmpty()||app.data.routes.toLowerCase(Locale.ROOT).contains("direct"))
                s.note("Исключения для приложений и сайтов перестанут действовать. Банки и госсервисы тоже пойдут через VPN.");
            if(current!=null&&level<Shield.TLS)s.note("Выбранный сервер в этом режиме не запустится. Понадобится другой.");
            s.submit("Включить всё, что можно",()->{
                if(sealed||!app.editable())return;
                if(!Shield.enable(app.prefs)){app.message("Не удалось сохранить настройку");return;}
                app.setPrivateMode(true);refreshPrivacyUi();shieldPanel();
            });
        }else if(!app.prefs.getStringSet(Shield.BEFORE,Collections.emptySet()).isEmpty())
            s.item("refresh","Вернуть прежние настройки",null,()->{
                if(sealed||!app.editable())return;
                Shield.restore(app.prefs);app.setPrivateMode(app.privateMode());refreshPrivacyUi();shieldPanel();
            });
        s.show();
    }
    private void toggleShield(String key,boolean value){
        if(sealed||!app.editable())return;
        app.prefs.edit().putBoolean(key,value).apply();Refresh.schedule(app);shieldPanel();
    }
    void chainPanel(){
        if(!app.editable())return;
        Sheet s=new Sheet("Цепочка из двух серверов");
        protectSecret(s.dialog.getWindow());
        Vault.Entry current=app.data.current(),entry=app.data.entries.get(app.data.hop);
        s.note("Трафик пройдёт через два сервера. Входной видит твой IP, но не сайты. Выходной видит сайты, но не твой IP. Скорость будет ниже.");
        s.note("Смысл есть, если серверы принадлежат разным людям. Иначе владелец сопоставит вход и выход.");
        if(current!=null)s.item("globe",tr("Выход")+" · "+current.name(),"Это выбранный сервер",a.primary,null,null);
        String reason=current==null?null:Chain.problem(app.data,current.p);
        if(reason!=null)s.note(reason);
        if(entry!=null&&current!=null&&!entry.source.isEmpty()&&entry.source.equals(current.source))
            s.note("Оба сервера из одной подписки. Скорее всего, у них один владелец.");
        s.group("Входной сервер");
        s.item("close","Без цепочки",null,a.primary,app.data.hop.isEmpty()?"check":null,()->app.update(d->{d.hop="";return "Цепочка выключена";},this::chainPanel));
        int n=0;
        for(Vault.Entry e:app.data.entries.values()){
            if(!Chain.fits(e.p)||current!=null&&Chain.same(e.p,current.p))continue;
            if(++n>60)break;
            s.item("server",e.name(),e.p.protocol+"  ·  "+e.p.transport,a.primary,e.id.equals(app.data.hop)?"check":null,()->app.update(d->{
                d.hop=e.id;String bad=d.current()==null?null:Chain.problem(d,d.current().p);Profile.need(bad==null,bad==null?"":bad);
                return "Цепочка включена";
            },this::chainPanel));
        }
        if(n==0)s.note("Нужны ещё серверы VLESS, VMess или Trojan с TLS или REALITY.");
        s.show();
    }
    LocalApps.Country localCountry(){
        String sim=null;
        try{
            android.telephony.TelephonyManager phone=getSystemService(android.telephony.TelephonyManager.class);
            if(phone!=null)sim=phone.getSimCountryIso();
        }catch(RuntimeException ignored){}
        return LocalApps.choose(app.prefs.getString("localCountry",null),sim,Locale.getDefault().getCountry());
    }
    void pickCountry(Runnable next){
        Sheet s=new Sheet("Страна приложений");
        LocalApps.Country now=localCountry();
        s.note("Выбери страну, чьими банками и госсервисами пользуешься. Списки могут быть неполными.");
        for(LocalApps.Country c:LocalApps.COUNTRIES)s.item("globe",c.name,null,a.primary,c==now?"check":null,()->{
            app.prefs.edit().putString("localCountry",c.code).apply();next.run();
        });
        s.item("apps","Другая страна","Отметь приложения вручную",()->exclusions(false));
        s.show();
    }
    void localApps(boolean offer){
        boolean only=Tuning.only(app.prefs);
        if(app.guard()||only){
            if(offer){accessPanel();return;}
            Sheet s=new Sheet("Госприложения и банки");
            s.note(only?"Включён режим «Только выбранные». Приложения вне этого списка уже работают напрямую.":
                    "Включён режим «Без обхода VPN», поэтому исключения не действуют.");
            if(only)s.item("apps","Только выбранные",null,()->exclusions(true));
            else s.item("shield","Без обхода VPN","Включён",this::guardSettings);
            s.show();return;
        }
        LocalApps.Country country=localCountry();
        if(country==null){if(offer)accessPanel();else pickCountry(()->localApps(false));return;}
        app.io.execute(()->{
            PackageManager pm=getPackageManager();
            Map<String,String> labels=new HashMap<>();
            for(ResolveInfo r:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0))
                if(!getPackageName().equals(r.activityInfo.packageName)&&country.group(r.activityInfo.packageName)>=0)labels.put(r.activityInfo.packageName,r.loadLabel(pm).toString());
            List<String> found=new ArrayList<>(labels.keySet());found.sort(Comparator.comparing(labels::get,String.CASE_INSENSITIVE_ORDER));
            app.ui.post(()->{if(!isFinishing()&&!isDestroyed()&&!sealed)localList(country,offer,found,labels);});
        });
    }
    private void localList(LocalApps.Country country,boolean offer,List<String> found,Map<String,String> labels){
        Set<String> excluded=new HashSet<>(app.prefs.getStringSet("excluded",Collections.emptySet()));
        Set<String> seen=new HashSet<>(app.prefs.getStringSet("localSeen",Collections.emptySet()));
        Set<String> ticked=country.initial(found,excluded,seen);
        if(offer&&excluded.containsAll(ticked)){accessPanel();return;}
        Sheet s=new Sheet("Госприложения и банки");
        s.item("globe","Страна приложений",country.name,()->pickCountry(()->localApps(false)));
        s.note("Отмеченные приложения пойдут мимо VPN и увидят твой обычный IP. Остальные останутся под защитой.");
        if(found.isEmpty())s.note("Знакомых приложений не нашлось. Добавь нужные вручную.");
        for(int g=0;g<LocalApps.GROUPS.length;g++){
            boolean title=false;
            for(String id:found){
                if(country.group(id)!=g)continue;
                if(!title){s.group(LocalApps.GROUPS[g]);title=true;}
                CheckBox box=Fonts.on(new CheckBox(this));box.setText(labels.get(id));box.setTextSize(15);box.setTextColor(a.ink);
                box.setButtonTintList(android.content.res.ColorStateList.valueOf(a.primary));box.setChecked(ticked.contains(id));
                box.setOnCheckedChangeListener((btn,checked)->{if(checked)ticked.add(id);else ticked.remove(id);});
                pad(box,12,4,0,4);box.setMinimumHeight(d(48));fill(s.body,box);
            }
        }
        s.item("plus","Выбрать другие","Все установленные приложения",()->exclusions(false));
        s.note("Если в Android включено «Блокировать соединения без VPN», эти приложения останутся без интернета.");
        s.note("Некоторые приложения проверяют сам телефон и всё равно заметят VPN. Тогда выключай его на время.");
        if(!found.isEmpty())s.submit("Сохранить",()->{
            seen.addAll(found);
            app.prefs.edit().putStringSet("excluded",LocalApps.merge(excluded,found,ticked)).putStringSet("localSeen",seen).apply();
            app.message("Сохранено. Заработает при следующем подключении");accessPanel();
        });
        s.show();
    }
    void localSites(){
        if(!app.editable())return;
        LocalApps.Country country=localCountry();
        if(country==null){pickCountry(this::localSites);return;}
        boolean on=Routes.has(app.data.routes,country.sites);
        Sheet s=new Sheet("Госсайты и банки в браузере");
        if(app.guard())s.note("Включён режим «Без обхода VPN», поэтому исключения не действуют.");
        s.note("Эти сайты откроются напрямую и увидят твой обычный IP. Остальной браузер останется в VPN.");
        s.item("globe","Страна приложений",country.name,()->pickCountry(this::localSites));
        s.note(country.sites.replace("direct ","").replace("\n"," · "));
        s.submit(on?"Вернуть в VPN":"Открывать напрямую",()->app.update(copy->{
            copy.routes=on?Routes.remove(copy.routes,country.sites):Routes.append(copy.routes,country.sites);
            return "Правила сохранены";
        },this::accessPanel));s.show();
    }
    void routeText(){
        if(!app.editable())return;
        Sheet panel=new Sheet("Правила маршрутов");
        panel.note(Routes.HELP);
        EditText rules=input("block example.org",true);
        rules.setMinLines(5);rules.setMaxLines(10);
        rules.setText(app.data.routes);fill(panel.body,rules);
        TextView error=text("",13,a.ink,false);fill(panel.body,error);
        panel.note("Чтобы вернуть весь трафик в VPN, очисти поле и сохрани.");
        add(panel.body,button("Сохранить",null,true,()->{
            String value=rules.getText().toString().trim();
            try{Routes.checked(value);}catch(Profile.Problem e){error.setText(e.getMessage());return;}
            panel.dialog.dismiss();
            app.update(copy->{copy.routes=value;return "Правила сохранены";});
        }),F,52);
        panel.show();
    }
    void guardPanel(){
        if(Host.PC){Host.guard(this);return;}
        Sheet panel=new Sheet("Защита при обрыве");
        String status=protectionStatus();
        panel.group("При смене сервера");
        panel.note("Ядро работает в отдельном процессе. Vela сохраняет туннель. Если сетевое ядро остановится, передача через VPN приостановится до повторного подключения.");
        panel.group("Если Android остановит Vela");
        if(app.policyKnown)panel.note(status);
        panel.note("Открой системные настройки VPN, нажми на шестерёнку рядом с Vela и включи «Постоянный VPN» и «Блокировать соединения без VPN».");
        panel.note("Без VPN интернет станет недоступен. Приложения из исключений тоже могут потерять доступ. Здесь же можно отключить постоянный VPN.");
        if(app.data.needsChoice())panel.note("Сначала выбери защищённый сервер в списке.");
        else if(app.data.current()==null)panel.note("Сначала добавь сервер и подключись один раз, чтобы Vela появилась в списке VPN.");
        panel.submit("Открыть настройки VPN",()->{
            try{startActivity(new Intent(android.provider.Settings.ACTION_VPN_SETTINGS));}
            catch(RuntimeException e){
                try{startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}
                catch(RuntimeException ignored){app.message("Найди VPN в системных настройках Android");}
            }
        });
        panel.show();
    }
    abstract void launchOptions(Sheet s);
    abstract void modePanel();
    abstract void arrange();
    abstract void stylePanel();
    abstract void looksPanel();
    abstract void page(int next);
    abstract boolean minimalMode();
    abstract void settings();
    void option(Sheet s,String icon,String title,String desc,String key,boolean fallback,Runnable next){
        boolean on=app.prefs.getBoolean(key,fallback);
        s.item(icon,title,tr(on?"Вкл.":"Выкл.")+" · "+tr(desc),a.primary,on?"check":null,()->{
            app.prefs.edit().putBoolean(key,!on).apply();
            if(key.equals("tileDetails"))Quick.update(app);
            if(app.tunnel!=null&&(key.equals("noticeSpeed")||key.equals("keepCpu")))app.tunnel.noticeOptions();
            next.run();
        });
    }
    String dnsSummary(Tuning t){
        String type=t.resolver.isEmpty()?tr("DNS Android"):t.resolver.startsWith("tls:")?"DoT":"DoH";
        return t.strict?tr("Строгий DNS")+" · "+type:type;
    }
    void reportCard(Sheet s,Tunnel t,boolean onlyReality){
        if(t==null)return;
        TextView card=text("",15,a.ink,true);
        card.setBackground(a.round(a.tint,20));pad(card,16,14,16,14);
        card.setLineSpacing(d(5),1);card.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        fill(s.body,card);space(s.body,9);
        boolean en=app.prefs.getBoolean("en",false);
        Runnable paint=()->{
            Diagnostics r=t.report;
            String value;
            if(app.tunnel!=t||t.tuning==null||app.state==App.STOPPING)
                value=tr("Подключение завершено.");
            else if(onlyReality){
                if(r==null||r.reality==Diagnostics.SKIP)value=tr("Отдельная проверка ещё не запускалась.");
                else if(r.reality==Diagnostics.WAIT)value=tr("Проверяем HTTPS через REALITY…");
                else if(r.reality>=0)value=tr("HTTPS через REALITY работает")+" · "+Diagnostics.time(r.reality,en);
                else value=tr(r.failure);
            }else{
                Tuning u=t.tuning;
                String mode=u.fast?tr("Низкая задержка"):tr("Обычный");
                value=dnsSummary(u)+"  ·  "+mode+"\n";
                if(r==null||!r.full)value+="MTU "+u.mtu+"  ·  "+Tuning.IP[u.ip]+(app.state==App.ON&&app.checkedAt>=0?"\n"+tr("HTTPS доступен"):"");
                else{
                    value+=r.result(u,en);
                    if(r.sample!=null&&r.sample.mtu>0&&r.sample.mtu<u.mtu&&u.adaptive)
                        value+="\n"+tr("При следующем подключении к этой сети Vela учтёт меньший размер.");
                }
            }
            if(!value.contentEquals(card.getText()))card.setText(value);
        };
        s.afterClose=()->app.listeners.remove(paint);
        app.listeners.add(paint);paint.run();
    }
    void realityPanel(){
        Sheet s=new Sheet("Диагностика REALITY");
        Vault.Entry current=app.data.current();
        if(current==null||!Diagnostics.reality(current.p)){s.note("Этот профиль не использует REALITY.");s.show();return;}
        s.note(Diagnostics.describe(current.p));
        Tunnel t=app.tunnel;
        reportCard(s,t,true);
        if(t!=null&&t.canCheck()){
            s.item("refresh","Проверить REALITY","Новый запрос HTTPS через активный профиль",()->{
                if(t==app.tunnel&&!t.checking())t.diagnose(true);
                realityPanel();
            });
            if(app.state==App.UNREACHABLE)s.note(app.pingHints.getOrDefault(current.id,App.probeHint(null)));
        }else s.note("Подключись к этому серверу для проверки.");
        s.note("При ошибке проверь автоматическую дату и время, обнови подписку и сверь SNI и Short ID с провайдером. Сбой проверочного сайта тоже может прервать тест.");
        s.show();
    }
    void linkOptions(Sheet s,Tunnel t,Vault.Entry current){
        reportCard(s,t,false);
        if(t!=null&&t.canCheck()){
            s.item("ping","Проверить сеть","IPv4, IPv6, потери UDP, джиттер и MTU",()->{
                if(t==app.tunnel&&!t.checking())t.diagnose(false);
                diagnostics();
            });
            s.note("Проверка идёт через VPN до Cloudflare. Потери считаем по ответам на 16 UDP-пакетов, джиттер — по изменению времени ответа.");
        }
        if(Diagnostics.reality(current.p))
            s.item("shield","Диагностика REALITY","Параметры профиля и проверка HTTPS",this::realityPanel);
        if(app.privateMode())s.item("shield","Строгая приватность",privacySummary(),this::privacyMode);
        else option(s,"refresh","Проверять сеть при подключении","Cloudflare · TLS и UDP через VPN","linkOnStart",false,this::diagnostics);
    }
    void diagnostics(){
        Sheet s=new Sheet("Диагностика сети");
        Vault.Entry current=app.data.current();
        Tunnel t=app.tunnel;
        if(t!=null)t.refreshPolicy();
        if(app.locked)s.note("Не удалось открыть хранилище. Разблокируй устройство и повтори вход. Не очищай данные приложения.");
        else if(app.busy)s.note("Дождись завершения операции.");
        else if(current==null)s.note(app.data.hasUsable()?"Выбери сервер в списке.":"Импортируй защищённый сервер или подписку.");
        else{
            if(t!=null)s.item("ping","Текущий сеанс","Трафик, потери сети и восстановление",this::sessionPanel);
            linkOptions(s,t,current);
            if(t!=null&&t.offline())s.note(app.privateMode()?"Нет сети. Внешние проверки выключены.":"Нет сети. После подключения к Wi-Fi или мобильной сети Vela повторит проверку.");
            else if(app.state==App.HOLD)s.note("Ядро остановилось. Туннель удерживается, идёт восстановление.");
            else if(app.state==App.UNREACHABLE){
                s.note(app.pingHints.getOrDefault(current.id,"Нет ответа от проверочного сайта."));
                s.note("Попробуй другой проверочный сайт или резервный сервер.");
            }else if(app.state==App.ON&&app.checkedAt<0)s.note("Туннель включён. Доступ в интернет не проверялся. Можно выполнить разовую проверку HTTPS.");
            else if(app.state==App.ON)s.note("Последняя проверка HTTPS прошла. Если не работает отдельное приложение, проверь правила маршрутов и исключения.");
            else if(app.state==App.OFF)s.note("VPN отключён. Проверь доступ к сети, срок подписки и разрешение Android на подключение.");
            else s.note("Дождись изменения состояния VPN.");
            if(current.p.plain)s.note("У выбранного VLESS нет защиты канала. Выбери защищённый профиль.");
            if(t!=null&&!t.offline()&&(app.state==App.ON||app.state==App.UNREACHABLE||app.state==App.HOLD))
                s.item("refresh",app.state==App.HOLD?"Повторить подключение":app.checkedAt<0?"Проверить HTTPS":"Повторить проверку HTTPS",app.state==App.HOLD?"Через выбранный сервер":App.CHECKS[app.probeIndex()]+" · HTTPS",()->{
                    if(app.tunnel==t)startService(new Intent(this,Tunnel.class).setAction(Tunnel.TEST));
                });
        }
        s.group("Защита");
        s.item("shield","Блокировка без VPN",protectionStatus(),this::guardPanel);
        s.note(dnsSummary(t!=null&&t.tuning!=null?t.tuning:Tuning.read(app)));
        boolean only=app.prefs.getBoolean("onlyApps",false);
        int n=app.prefs.getStringSet(only?"included":"excluded",Collections.emptySet()).size();
        if(app.guard())s.note("Без обхода VPN");else s.note(tr(only?"Выбранных приложений для VPN":"Исключений приложений")+" · "+n);
        s.note("Здесь показаны настройки и результат последней проверки. Это не тест утечек IP и DNS.");
        s.show();
    }
    void connection(){
        Sheet s=new Sheet("Соединение");
        s.item("ping","Диагностика сети","IPv4, IPv6, потери UDP, джиттер и MTU",this::diagnostics);
        s.item("bolt","Пауза на 5 минут","VPN включится сам",this::pausePanel);
        s.item("bolt","Добавить Vela в шторку","Быстрое подключение и отключение",()->{
            if(Build.VERSION.SDK_INT>=33)try{
                getSystemService(android.app.StatusBarManager.class).requestAddTileService(
                    new ComponentName(this,Quick.Switch.class),"Vela",android.graphics.drawable.Icon.createWithResource(this,R.drawable.sail),
                    getMainExecutor(),r->app.message(r==2?"Плитка добавлена":r==1?"Плитка уже добавлена":"Добавь Vela через редактор шторки"));
                return;
            }catch(RuntimeException ignored){}
            app.message("Открой шторку → Изменить → Vela");
        });
        if(Build.VERSION.SDK_INT>=29&&!app.privateMode())option(s,"server","Сервер и статус","Скрыты при защите входа","tileDetails",false,this::connection);
        option(s,"bolt","Автовыбор при подключении","По стабильности","stableConnect",false,this::connection);
        option(s,"server","Умный выбор","По прошлым проверкам в это время и в такой сети",Habit.ON,false,this::connection);
        if(app.prefs.getBoolean(Habit.ON,false)){
            s.note("Vela учится на обычных проверках пинга: чем чаще ты их запускаешь, тем точнее выбор. Память хранится только на этом устройстве.");
            if(app.habit.count()>0)s.item("trash","Забыть, что запомнено",null,()->{app.habit.clear();app.message("Готово");});
        }
        s.note("Кнопка подключения выбирает сервер из текущей группы по трём и более замерам. Последний должен быть успешным и не старше 15 минут. Новые проверки не запускаются.");
        if(app.lite())s.item("ping","Скорость в уведомлении","Скрыта в лёгком режиме",this::memoryPanel);
        else option(s,"ping","Скорость в уведомлении","Загрузка и отдача","noticeSpeed",true,this::connection);
        launchOptions(s);
        s.item("shield","После перезагрузки и Kill Switch","Постоянный VPN в настройках Android",this::guardPanel);
        s.item("refresh","Восстановление связи","Повтор подключения и резерв",this::preferences);
        s.item("globe","Локальная сеть напрямую","Добавить правила LAN",()->{
            if(!app.editable())return;
            Sheet a=new Sheet("Локальная сеть напрямую");
            a.note("Эти адреса будут доступны напрямую. Более ранние правила имеют приоритет.\n"+Routes.SETS[0]);
            a.submit("Добавить",()->{try{savePolicy(Routes.appendPack(app.data.routes,0));}catch(Exception e){app.message("Проверь правила");}});a.show();
        });
        s.item("server","Прокси и хотспот","SOCKS5 и HTTP с паролем",this::sharePanel);
        s.show();
    }
    void pingPanel(){
        Sheet s=new Sheet("Пинг");
        int way=Ping.chosen(app);String barrier=Ping.barrier(app);
        if(way!=Ping.HTTPS&&barrier!=null)s.note(barrier);
        for(int i=0;i<Ping.NAMES.length;i++){int v=i;s.item(i==0?"shield":"ping",Ping.NAMES[i],Ping.ABOUT[i],a.primary,way==i?"check":null,()->pingSet(Ping.METHOD,v));}
        if(way!=Ping.HTTPS){
            s.group("Для TCP и ICMP");
            s.item("gear","Ждать ответа",Ping.WAITS[Tuning.number(app.prefs,Ping.WAIT,0,Ping.WAITS.length-1,1)],()->pingPick("Ждать ответа",Ping.WAIT,Ping.WAITS));
            s.item("refresh","Повторов",Ping.COUNTS[Tuning.number(app.prefs,Ping.TRIES,0,Ping.COUNTS.length-1,1)],()->pingPick("Повторов",Ping.TRIES,Ping.COUNTS));
            s.note("Из нескольких ответов Vela показывает средний по величине. TCP и ICMP идут напрямую: сервер увидит твой IP. Они показывают только путь до сервера, а не работу VPN. У серверов на UDP вместо TCP проверяется ICMP.");
        }
        s.note("Автовыбор, резервный сервер и проверка подключения всегда используют HTTPS.");
        s.show();
    }
    private void pingPick(String name,String key,String[] values){
        Sheet s=new Sheet(name);
        for(int i=0;i<values.length;i++){int v=i;s.item("gear",values[i],null,a.primary,Tuning.number(app.prefs,key,0,values.length-1,1)==v?"check":null,()->pingSet(key,v));}
        s.show();
    }
    private void pingSet(String key,int value){
        app.prefs.edit().putInt(key,value).apply();
        // Numbers of two kinds must not stand in one list. The HTTPS history stays for auto-select.
        app.cancelPings();app.quick.clear();app.quickHints.clear();app.changed();pingPanel();
    }
    void tunePick(String name,String key,String[] values){
        Sheet s=new Sheet(name);
        if(key.equals("delayMode"))s.note("Авто выбирает низкую задержку для VLESS REALITY TCP. Буфер 16 КиБ и более раннее восстановление могут помочь при нагрузке. Ручные параметры имеют приоритет.");
        for(int i=0;i<values.length;i++){
            int ix=i;
            s.item("gear",values[i],null,a.primary,Tuning.index(app.prefs,key,values.length)==ix?"check":null,()->{
                app.prefs.edit().putInt(key,ix).apply();tunnelPanel();
            });
        }
        s.show();
    }
    void tunnelPanel(){
        Sheet s=new Sheet("Туннель");
        boolean auto=app.prefs.getBoolean("tuneAuto",true);
        Tuning t=Tuning.read(app);
        option(s,"bolt","Автонастройка","MTU, тип IP и буферы","tuneAuto",true,this::tunnelPanel);
        s.note(tr("При следующем подключении")+" · MTU "+t.mtu+" · "+Tuning.IP[t.ip]+" · "+dnsSummary(t));
        s.item("ping","Режим задержки",tr(Tuning.MODES[t.mode])+(t.mode==0?" · "+tr(t.fast?"Низкая задержка":"Обычный"):""),
            ()->tunePick("Режим задержки","delayMode",Tuning.MODES));
        if(!auto){
            String[] sizes={"Авто","1280","1320","1360","1400","1420","1500"};
            String[] buffers={"Авто","16 КиБ","64 КиБ","256 КиБ","По умолчанию в ядре"};
            s.item("globe","Тип IP",Tuning.IP[t.ip],()->tunePick("Тип IP","ipChoice",Tuning.IP));
            s.note("Отключённое семейство IP блокируется в VPN. На соединение с сервером этот выбор не влияет.");
            s.item("edit","MTU туннеля",sizes[Tuning.index(app.prefs,"mtuChoice",sizes.length)],()->tunePick("MTU туннеля","mtuChoice",sizes));
            s.item("gear","Буфер соединения",buffers[Tuning.index(app.prefs,"bufferChoice",buffers.length)],()->tunePick("Буфер соединения","bufferChoice",buffers));
            s.note("Меньше буфер — меньше расход памяти. Это не предел памяти всего приложения.");
        }
        s.item("server","Режим туннеля","TUN · TUN + Proxy · Proxy",this::sharePanel);
        s.item("globe","Профили маршрутизации","Сохранить или применить правила",this::ruleProfiles);
        s.item("shield","Защищённый DNS",dnsSummary(t),this::dnsMenu);
        option(s,"bolt","Держать устройство активным","WakeLock · расход батареи выше","keepCpu",false,this::tunnelPanel);
        s.show();
    }
    void ruleProfiles(){
        if(!app.editable())return;
        Sheet s=new Sheet("Профили маршрутизации");
        s.note("Профиль хранит только правила сайтов, IP и портов. Сохрани текущие правила перед заменой.");
        s.item("plus","Сохранить текущие правила",null,()->{
            Sheet form=new Sheet("Название профиля");
            EditText field=input("Имя",false);fill(form.body,field);
            form.submit("Сохранить",()->{
                String name=Profile.clean(field.getText().toString()).trim();
                app.update(copy->{
                    Profile.need(!name.isEmpty()&&name.length()<=40,"Введи имя до 40 символов");
                    Profile.need(copy.ruleSets.size()<12&&!copy.ruleSets.containsKey(name),"До 12 профилей с разными именами");
                    copy.ruleSets.put(name,copy.routes);return "Правила сохранены";
                },this::ruleProfiles);
            });form.show();
        });
        s.item("edit","Правила маршрутов","Редактировать текущие правила",this::routePanel);
        for(Map.Entry<String,String> pair:app.data.ruleSets.entrySet()){
            String name=pair.getKey(),value=pair.getValue();
            s.item("globe",name,value.equals(app.data.routes)?"Правила совпадают":null,()->{
                Sheet p=new Sheet(name);
                p.note(value.isEmpty()?"Всё через VPN":value);
                p.note("Применение заменит текущие правила. Прямые маршруты раскрывают твой IP.");
                p.submit("Применить",()->savePolicy(value));
                p.item("close","Удалить профиль","Текущие правила останутся",()->app.update(copy->{copy.ruleSets.remove(name);return "Профиль удалён";},this::ruleProfiles));p.show();
            });
        }
        s.show();
    }
    private android.app.Dialog revealed;
    @Override protected void onPause(){
        if(scanner!=null)scanner.dismiss();
        if(revealed!=null)revealed.dismiss();
        super.onPause();
    }
    void showSessionPassword(Share.Session session){
        if(session==null||session!=app.share||!app.shareReady||sealed){app.message("Прокси неактивен");return;}
        Sheet s=new Sheet("Пароль прокси");
        protectSecret(s.dialog.getWindow());
        TextView value=text(session.password,19,a.ink,true);
        value.setSaveEnabled(false);value.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        noCapture(value,false);
        fill(s.body,value);
        s.note("Только для текущего сеанса. Не передавай пароль посторонним.");
        Runnable hide=s.dialog::dismiss;
        Runnable listener=()->{if(session!=app.share||!app.shareReady)hide.run();};
        s.beforeClose=()->value.setText("");
        s.afterClose=()->{
            app.ui.removeCallbacks(hide);app.listeners.remove(listener);
            if(revealed==s.dialog)revealed=null;
        };
        s.show();revealed=s.dialog;app.listeners.add(listener);app.ui.postDelayed(hide,20000L);
    }
    void sharePanel(){
        Sheet s=new Sheet("Прокси и хотспот");
        Share.Session session=app.share;
        if(session!=null){
            protectSecret(s.dialog.getWindow());
            s.note((app.shareReady?"Прокси запущен":"Параметры прокси")+" · "+session.name+"\n"+session.host+
                "\nSOCKS5 · "+session.socks+"\nHTTP · "+session.http+"\nЛогин · vela");
            s.item("shield","Показать пароль","Скроется через 20 секунд",()->sensitiveAction(()->showSessionPassword(session)));
            s.note("Не передавай пароль посторонним. При остановке он перестанет действовать.");
            s.submit("Остановить прокси",()->{if(app.share==session)app.stopShare();});
        }else{
            s.note("Обычная кнопка запускает TUN. Для TUN + Proxy сначала подключи VPN. Отдельный прокси работает только для настроенных вручную клиентов и не защищает весь телефон.");
            s.note("Используется выбранный сервер, без прямых маршрутов и исключений приложений. Только TCP. Для раздачи включи хотспот и выбери его адрес.");
            for(String host:Share.addresses()){
                boolean local=host.equals(Bridge.HOST);
                s.item("server",local?"Только на устройстве":"Доступ через хотспот / LAN",host,()->{
                    Vault.Entry e=app.data.current();
                    if(e==null||e.p.plain||app.locked||app.busy||app.trial!=null){app.message("Выбери защищённый сервер");return;}
                    String reason=Shield.refuse(app,e.p);
                    if(reason!=null){app.message(reason);return;}
                    if(app.state!=App.ON&&app.state!=App.OFF){app.message("Дождись завершения подключения");return;}
                    if(!local&&!Tunnel.notificationsAllowed(this)){
                        app.message("Разреши уведомления для управления раздачей");backgroundPanel();return;
                    }
                    boolean vpn=app.state==App.ON;
                    Sheet confirm=new Sheet(vpn?"TUN + Proxy":"Только прокси");
                    confirm.note(e.name()+" · "+host+"\n"+(vpn?"Прокси остановится при перезапуске туннеля.":"Трафик остальных приложений идёт без защиты Vela."));
                    if(!local)confirm.note("Только для доверенной сети. HTTP и SOCKS5 передают пароль без шифрования. Другие устройства с паролем смогут использовать твою подписку.");
                    confirm.submit("Запустить прокси",()->{
                        if(app.share!=null||app.data.current()!=e||app.busy||app.locked||app.state!=(vpn?App.ON:App.OFF))return;
                        app.share=new Share.Session(host,e,vpn);app.changed();
                        try{startForegroundService(new Intent(this,Share.class));sharePanel();}
                        catch(RuntimeException failure){app.share=null;app.changed();app.message("Не удалось запустить прокси");}
                    });confirm.show();
                });
            }
        }
        s.show();
    }
    // Snapshot fields contain counters only. No subscription names, addresses or logs.
    private final class SessionCard extends LinearLayout implements Runnable {
        final Tunnel owner;
        final TextView elapsed,status,down,up,losses,held,restored;
        final LinearLayout reconnect;
        private TextView figure(LinearLayout line,String title){
            LinearLayout cell=col();pad(cell,5,7,5,7);
            TextView value=label("—",18,a.ink,true);fit(value,11,18);
            add(cell,value,F,29);fill(cell,text(title,13,a.muted,false));add(line,cell,0,W,1);
            return value;
        }
        SessionCard(Tunnel t,LinearLayout action){
            super(Panels.this);owner=t;reconnect=action;
            setOrientation(VERTICAL);setBackground(a.round(a.tint,24));pad(this,14,14,14,14);
            status=text("",15,a.primary,true);pad(status,5,0,5,0);fill(this,status);
            elapsed=label("",31,a.ink,true);pad(elapsed,5,0,5,0);fit(elapsed,18,31);add(this,elapsed,F,50);
            LinearLayout bytes=row();down=figure(bytes,"Принято");up=figure(bytes,"Отдано");fill(this,bytes);
            LinearLayout events=row();losses=figure(events,"Потери сети");held=figure(events,"Без сети");fill(this,events);
            restored=text("",14,a.muted,false);pad(restored,5,5,5,0);fill(this,restored);
            render();
        }
        private void render(){
            boolean current=app.tunnel==owner&&app.state!=App.OFF&&app.state!=App.STOPPING;
            reconnect.setEnabled(current&&owner.canReconnect());
            reconnect.setAlpha(reconnect.isEnabled()?1f:.45f);
            String state=!current?"Сеанс завершён":app.state==App.PAUSED?"Пауза":app.state==App.HOLD?"Трафик приостановлен":
                owner.offline()?"Нет сети":app.state==App.STARTING?"Подключение…":
                app.state==App.UNREACHABLE?"Нет ответа":app.state==App.VERIFY?"Проверка…":"Туннель включён";
            status.setText(tr(state));
            if(!current){
                elapsed.setText("—");down.setText("—");up.setText("—");losses.setText("—");
                held.setText("—");restored.setText("");return;
            }
            SessionStats stats=owner.summary;
            long now=android.os.SystemClock.elapsedRealtime();
            elapsed.setText(stats.since<0?"—":App.duration(now-stats.since));
            boolean en=app.prefs.getBoolean("en",false);
            down.setText(App.bytes(app.rx,en));up.setText(App.bytes(app.tx,en));
            losses.setText(String.valueOf(stats.losses));held.setText(App.duration(stats.offlineTime(now)));
            restored.setText(tr("Восстановлений после сбоя")+"  ·  "+stats.recoveries);
        }
        @Override public void run(){
            removeCallbacks(this);
            if(!isShown()||getWindowVisibility()!=VISIBLE||sealed)return;
            render();
            if(app.tunnel==owner)postDelayed(this,1000);
        }
        @Override protected void onWindowVisibilityChanged(int visibility){
            super.onWindowVisibilityChanged(visibility);removeCallbacks(this);
            if(visibility==VISIBLE)post(this);
        }
        @Override protected void onDetachedFromWindow(){removeCallbacks(this);super.onDetachedFromWindow();}
    }
    void sessionPanel(){
        Sheet s=new Sheet("Текущий сеанс");
        Tunnel owner=app.tunnel;
        if(owner==null){
            s.note("Подключи VPN, чтобы увидеть время сеанса, трафик и перерывы сети.");
        }else{
            LinearLayout restart=button("Перезапустить ядро","refresh",true,()->{
                if(app.tunnel!=owner||!owner.reconnectHere()){
                    app.message("Сейчас перезапуск недоступен");return;
                }
                s.dialog.dismiss();
            });
            fill(s.body,new SessionCard(owner,restart));space(s.body,12);
            s.note("Время с первого подключения, включая паузы. Потери сети учитываются по сигналам Android. Трафик приблизительный. Данные хранятся до отключения VPN.");
            s.note("Если связь зависла, перезапусти ядро. Трафик ненадолго остановится. Туннель и выбранный сервер сохранятся.");
            add(s.body,restart,F,52);space(s.body,10);
        }
        s.item("bolt","Пауза на 5 минут","VPN включится сам",this::pausePanel);
        s.item("down","Расход трафика","Графики за день и месяц",()->new TrafficPanel(this));
        s.item("info","Память Vela","Замер ОЗУ и энергосбережение",this::memoryPanel);
        s.show();
    }
    abstract void applyLite();
    void memoryPanel(){
        Sheet s=new Sheet("Память Vela");
        TextView total=text("Измеряем…",30,a.primary,true);pad(total,7,10,7,8);fill(s.body,total);
        TextView detail=text("",15,a.ink,false);pad(detail,7,0,7,14);fill(s.body,detail);
        s.note("Показан расход ОЗУ по данным Android (PSS). Общая память делится между приложениями. Android может показать прошлый замер или пропустить отдельные процессы, включая sing-box.");
        android.os.PowerManager pm=getSystemService(android.os.PowerManager.class);
        boolean saving=pm!=null&&pm.isPowerSaveMode();
        s.item("bolt",saving?"Энергосбережение включено":"Энергосбережение выключено",
                "В режиме энергосбережения Vela ставит видео и анимацию гор на паузу.",a.primary,null,null);
        boolean lite=app.lite();
        s.item("moon",lite?"Лёгкий режим включён":"Лёгкий режим выключен",
            lite?"Вернуть оформление и скорость":"Снизить нагрузку",a.primary,lite?"check":"next",()->{
                app.prefs.edit().putBoolean("lite316",!lite).apply();
                applyLite();memoryPanel();
            });
        s.note("Лёгкий режим скрывает фон и график на главной, отключает скорость в уведомлении и освобождает закрытые вкладки. Настройки сохраняются.");
        s.submit("Измерить снова",this::memoryPanel);
        s.show();
        boolean en=app.prefs.getBoolean("en",false);
        app.io.execute(()->{
            MemorySample data=MemorySample.read(app);
            app.ui.post(()->{
                if(isDestroyed()||s.closing||!s.dialog.isShowing())return;
                long sum=data.mainKiB+data.otherKiB;
                total.setText(sum==0?tr("Нет данных ОЗУ"):MemorySample.size(sum,en));
                String breakdown=tr("Основной процесс")+"  ·  "+MemorySample.size(data.mainKiB,en);
                if(data.others>0)breakdown+="\n"+tr("Фоновые процессы")+" ("+data.others+")  ·  "+MemorySample.size(data.otherKiB,en);
                if(data.incomplete||data.mainKiB==0||(app.started!=0&&data.others==0))
                    breakdown+="\n"+tr("Часть данных недоступна");
                detail.setText(breakdown);
            });
        });
    }
    void firstSteps(){
        Sheet s=new Sheet("Как подключиться");
        s.group("1 · Получи доступ");
        s.note("Vela работает с твоим сервером или подпиской провайдера. Ссылка и QR-код дают доступ к аккаунту. Храни их в секрете.");
        s.group("2 · Импортируй профиль");
        s.note("Выбери способ ниже. Перед сохранением проверь источник и предупреждения о защите канала.");
        s.item("paste","Из буфера","Ссылка на сервер или подписку",this::paste);
        s.item("qr","Сканировать QR-код","Камера",this::cameraScan);
        s.item("file","Файл","Профиль или список серверов",()->pick(false));
        s.group("3 · Подключись");
        s.note("Выбери сервер, нажми «Подключить» и разреши Android создать VPN. Дождись проверки связи. Начни с автоматических настроек.");
        s.item("info","Не получается подключиться?",null,this::connectionHelp);
        s.show();
    }
    void connectionHelp(){
        Sheet s=new Sheet("Помощь с подключением");
        s.group("Нет серверов");
        s.note("Проверь срок подписки и обнови её в списке серверов. Если импорт пустой, запроси у провайдера ссылку для VPN-клиента.");
        s.group("Android не запускает VPN");
        s.note("Проверь разрешение на VPN и настройки постоянного VPN. Если Android закрепил другой клиент, выбери Vela в настройках системы.");
        s.group("Сервер не отвечает");
        s.note("Проверь дату и время устройства. Попробуй другой сервер и сравни Wi-Fi с мобильной сетью. Оставь проверку сертификата включённой.");
        s.group("Связь прервалась");
        s.note("Если Vela удерживает трафик, дождись переподключения. При выключении VPN без системной блокировки трафик может пойти напрямую.");
        if(app.state==App.ON||app.state==App.HOLD||app.state==App.UNREACHABLE)
            s.submit("Диагностика",this::diagnostics);
        s.show();
    }
    /** The number of enabled protections is visible without opening anything. */
    private void shieldCard(LinearLayout page){
        LinearLayout card=row();card.setBackground(a.ripple(a.tint,26));pad(card,12,12,14,12);
        add(card,shieldMap(true,shields()),76,76);space(card,14);
        LinearLayout words=col();fill(words,label("Максимальная защита",16,a.ink,true));space(words,4);
        TextView tip=text("Шифрование, утечки и цепочка серверов",13,a.muted,false);tip.setMaxLines(2);fill(words,tip);
        add(card,words,0,W,1);add(card,a.icon("next",a.primary,20),24,24);
        action(card,"Максимальная защита",this::shieldPanel);space(page,4);fill(page,card);space(page,6);
    }
    void settingsPage(LinearLayout page){
        Sheet p=new Sheet(page);
        p.item("palette","Режим Vela",minimalMode()?"Одна кнопка":app.prefs.getBoolean("simple",false)?"Простой":"Полный",this::modePanel);
        p.item("person","Ник",nick(),this::editNick);
        p.item("link","Подписки","Импорт, обновление и отчёты",this::feeds);
        Host.settings(this,p);
        p.group("Подключение");
        p.item("bolt","Соединение","Автоподключение, шторка и LAN",this::connection);
        p.item("gear","Туннель","Автонастройка, DNS и прокси",this::tunnelPanel);
        shieldCard(page);
        p.item("shield","Обход блокировок",app.data.access?(app.data.resolver.startsWith("tls:")?"Включён · DNS через TLS":"Включён · DNS через HTTPS"):"Россия и другие страны",this::accessPanel);
        p.item("globe","Правила маршрутов",app.guard()?"Без обхода VPN":app.data.routes.isEmpty()?"Всё через VPN":"Свои правила",this::routePanel);
        p.item("shield","Kill switch · Защита при обрыве",protectionStatus(),this::guardPanel);
        p.item("ping","Текущий сеанс","Трафик, потери сети и восстановление",this::sessionPanel);
        p.item("down","Расход трафика","Графики за день и месяц",()->new TrafficPanel(this));
        p.item("info","Память Vela","Замер ОЗУ и энергосбережение",this::memoryPanel);
        if(!Host.PC)p.item("palette",app.prefs.getBoolean("en",false)?"VPN notification":"Шторка VPN",
                app.prefs.getBoolean("noticePlayer",true)?"Material You":"Android",()->TunnelCard.settings(this));
        if(!Host.PC)p.item("tiles",app.prefs.getBoolean("en",false)?"Vela widgets":"Виджеты Vela",
                "Управление с рабочего стола",()->Quick.gallery(this));
        p.item("bolt","Работа в фоне",Tunnel.notificationsAllowed(this)?
                "Уведомление VPN и батарея":"Разрешить уведомление VPN",this::backgroundPanel);
        p.item("globe","DNS",app.data.resolver.isEmpty()&&(Tuning.requireDns(app.prefs)||!app.data.access)?App.RESOLVERS[Tuning.index(app.prefs,"dns",App.RESOLVERS.length)]:"Android · "+App.RESOLVERS[Tuning.index(app.prefs,"dns",App.RESOLVERS.length)],()->choices("DNS-сервер","dns",App.RESOLVERS,"globe"));
        boolean only=app.prefs.getBoolean("onlyApps",false);
        int n=app.prefs.getStringSet(only?"included":"excluded",Collections.emptySet()).size();
        p.item("apps","Приложения",app.guard()?"Без обхода VPN":only?"Только выбранные · "+n:n==0?"Все через VPN":"Исключено · "+n,()->{
            Sheet list=new Sheet("Приложения");
            if(app.guard())list.note("Без обхода VPN · сохранённые исключения приостановлены");
            list.note("Настройки действуют со следующего подключения. В режиме «Только выбранные» остальные приложения работают напрямую, если Android это разрешает.");
            if(Build.VERSION.SDK_INT>=AppRouter.SINCE)list.item("server","Сервер для приложения","TCP / UDP · "+app.data.apps.size(),this::appServers);
            list.item("apps","Все, кроме исключений",null,a.primary,only?null:"check",()->exclusions(false));
            list.item("shield","Только выбранные",null,a.primary,only?"check":null,()->exclusions(true));
            list.show();
        });
        p.item("shield","Защищённый DNS",dnsSummary(Tuning.read(app)),this::dnsMenu);
        p.item("refresh","Восстановление связи","Переподключение и резервный сервер",this::preferences);
        p.item("link","Автообновление подписок",app.privateMode()?"Приостановлено":null,this::schedule);
        p.group("Проверка связи");
        p.item("ping","Пинг",Ping.NAMES[Ping.chosen(app)],this::pingPanel);
        p.item("globe","Сайт проверки",App.CHECKS[app.probeIndex()],()->choices("Сайт проверки","checkSite",App.CHECKS,"ping"));
        String[] times={"30 секунд","1 минута","2 минуты","5 минут"};
        if(app.privateMode())p.item("shield","Строгая приватность",privacySummary(),this::privacyMode);
        else p.item("refresh","Интервал",times[app.intervalIndex()],()->choices("Интервал проверки","checkTime",times,"refresh"));
        p.group("Другое");
        p.item("info","Как подключиться","Импорт и помощь с подключением",this::firstSteps);
        p.item("down","Обновление Vela",app.updates.release!=null&&app.updates.phase>=Updates.FOUND?tr("Вышла новая версия")+" · "+app.updates.release.version:"Новые версии и ядра",this::updateCenter);
        p.item("shield","Конфиденциальность","Блокировка, копии и журнал",this::vaultMenu);
        p.item("globe","Язык · Language",app.prefs.getBoolean("en",false)?"English":"Русский",()->{
            app.prefs.edit().putBoolean("en",!app.prefs.getBoolean("en",false)).apply();Quick.update(app);recreate();
        });
        p.item("info","О приложении","Vela 5.3.5 · Данные и лицензии",this::about);
        p.item("palette","Интерфейс","Тема, обои, часы и кнопки",this::stylePanel);
        p.item("ping","Тест скорости","Cloudflare · 5 MiB",this::speedMenu);
        gather(page,a.card);
    }
}
