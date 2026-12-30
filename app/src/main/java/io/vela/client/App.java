package io.vela.client;

import android.app.Application;
import android.content.SharedPreferences;
import android.os.*;
import android.graphics.Bitmap;
import android.net.ConnectivityManager;
import android.net.Network;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;


public final class App extends Application {
    static final String[] DNS={"1.1.1.1","9.9.9.9","8.8.8.8"};
    static final String[] RESOLVERS={"Cloudflare","Quad9","Google"};
    static final String PROBE="https://connectivitycheck.gstatic.com/generate_204";
    static final String[] THEMES={"Как в системе","Светлая","Тёмная"};
    static final String[] PALETTES={"Лёд","Мята","Сирень","Из обоев","Пион","Свои цвета","Хвоя","Янтарь","Океан","Коралл","Графит","Индиго","Под фото"};
    static final int OFF=0, STARTING=1, VERIFY=2, ON=3, UNREACHABLE=4, STOPPING=5, HOLD=6, PAUSED=7;
    final Weather weather=new Weather();
    final CityStore city=new CityStore();
    final Tuning.Hint mtuHint=new Tuning.Hint();
    final Options.Journal journal=new Options.Journal();
    final java.util.concurrent.atomic.AtomicBoolean measuring=new java.util.concurrent.atomic.AtomicBoolean();
    int lastState=-1;
    Share.Session share;
    Share sharing;
    boolean shareReady;
    String widgetTicket;
    long widgetDeadline;
    void stopShare(){if(sharing!=null)sharing.end("");else share=null;}
    Tunnel tunnel; // Accessed only from the main thread.
    boolean alwaysOn,lockdown,policyKnown;
    final Handler ui=new Handler(Looper.getMainLooper());
    final ExecutorService io=Executors.newSingleThreadExecutor();
    static final int PROBE_LIMIT=3;
    final ExecutorService probes=Executors.newFixedThreadPool(PROBE_LIMIT);
    // Direct checks start no core, so more of them run together. The threads end when they are idle.
    private final ThreadPoolExecutor taps=new ThreadPoolExecutor(Ping.LIMIT,Ping.LIMIT,5,TimeUnit.SECONDS,new LinkedBlockingQueue<>());
    {taps.allowCoreThreadTimeOut(true);}
    final Map<String,Long> ping=new HashMap<>();
    final Map<String,String> pingHints=new HashMap<>();
    // Answers to TCP and ICMP. They are only shown: everything that chooses a server reads "ping".
    final Map<String,Long> quick=new HashMap<>();
    final Map<String,String> quickHints=new HashMap<>();
    /** The number for the screen. Two kinds never stand in one list, only the running server keeps its HTTPS answer. */
    Long shown(String id){
        if(Ping.method(this)==Ping.HTTPS)return ping.get(id);
        Long ms=quick.get(id);return ms!=null||state==OFF||!id.equals(data.selected)?ms:ping.get(id);
    }
    /** Why the shown check failed. */
    String shownHint(String id){return direct(id)?quickHints.get(id):pingHints.get(id);}
    boolean direct(String id){return Ping.method(this)!=Ping.HTTPS&&quick.containsKey(id);}
    final Map<String,Integer> tasks=new ConcurrentHashMap<>();
    final Set<Runnable> listeners=new HashSet<>();
    SharedPreferences prefs;
    Vault vault;
    TrafficHistory traffic;
    Habit habit;
    /** The code was entered and Vela has not left the screen since. */
    boolean pass;
    boolean gated(){return prefs.getBoolean("gate",false)||Pin.on(prefs);}
    /** Opens an empty Vela or returns to the real one. A running VPN would show that there is a server. */
    void decoy(boolean on){
        if(vault.decoy==on)return;
        // A proxy without the VPN is a session of its own. Its panel tells the server and the password.
        if(on&&share!=null)stopShare();
        if(on&&state!=OFF&&kept==null)kept=data;
        if(on&&state!=OFF)startService(new android.content.Intent(this,Tunnel.class).setAction(Tunnel.STOP));
        vault.side(on);busy=false;pendingMessage=null;Refresh.Run asked=deviceRequest;if(asked!=null)asked.cancel();clearMeasurements();lastError="";
        if(on){data=new Vault.Data();locked=false;changed();}else load();
    }
    /** Wi-Fi, mobile or another network. The name of the network is not read. */
    String network(){
        try{
            ConnectivityManager cm=getSystemService(ConnectivityManager.class);boolean wifi=false,cell=false;
            for(Network n:cm.getAllNetworks()){
                android.net.NetworkCapabilities c=cm.getNetworkCapabilities(n);if(c==null||c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN))continue;
                wifi|=c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI);cell|=c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR);
            }
            return wifi?"w":cell?"c":"e";
        }catch(RuntimeException e){return "e";}
    }
    static int hour(){return java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);}
    Refresh.Run refreshRun;
    volatile Refresh.Run deviceRequest;
    Vault.Data data=new Vault.Data();
    /**
     * What a tunnel works with that outlives the change to the empty Vela: Android does not let an always-on VPN stop.
     * With the empty data it would lose its chain and its rules and go to the exit server directly.
     */
    volatile Vault.Data kept;
    Vault.Data live(){Vault.Data d=kept;return d==null?data:d;}
    boolean busy=true,locked=false;
    Trial trial;
    int state=OFF,serial;
    long started,checkedAt=-1;
    volatile long rx,tx;
    final Flow flow=new Flow();
    String lastError="";
    @Override public void onCreate() {
        super.onCreate();
        if(getProcessName().startsWith(getPackageName()+":core")||getProcessName().equals(getPackageName()+":crash"))return;
        Crash.watch(this);
        Geo.source=getAssets()::open;
        prefs=getSharedPreferences("appearance",MODE_PRIVATE);
        if(prefs.contains("widgetKey"))prefs.edit().remove("widgetKey").apply();
        vault=new Vault(this);
        habit=new Habit(prefs);
        traffic=new TrafficHistory(this);io.execute(traffic::load);
        updates=new Updates(this);updates.restore();
        load();city.load(this);
        Refresh.schedule(this);
    }
    // Fail closed on upgrade as well as on a fresh install. Do not silently resume
    // service requests merely because older preferences have been restored.
    static final String PRIVATE="privateMode314";
    boolean lite(){return prefs.getBoolean("lite316",false);}
    boolean noticeSpeed(){return !lite()&&prefs.getBoolean("noticeSpeed",true);}
    boolean guard(){return prefs.getBoolean(Tuning.GUARD,false);}
    boolean privateMode(){return prefs.getBoolean(PRIVATE,true);}
    int refreshHours(){return privateMode()||Shield.feeds(prefs)?0:prefs.getInt("autoHours",0);}
    boolean setPrivateMode(boolean enabled){
        if(!prefs.edit().putBoolean(PRIVATE,enabled).commit()){
            prefs.edit().putBoolean(PRIVATE,true).apply();
            message("Не удалось сохранить настройку");
        }
        weather.reset();
        Refresh.Run active=deviceRequest;
        if(privateMode()&&active!=null)active.cancel();
        Refresh.schedule(this);
        if(tunnel!=null)tunnel.privacyChanged();
        Quick.update(this);
        changed();
        return privateMode()==enabled;
    }
    void load(){
        busy=true;int side=vault.epoch;
        io.execute(()->{
            try {
                Vault.Data read=vault.load();
                ui.post(()->{if(side!=vault.epoch)return;data=read;kept=null;busy=false;locked=false;changed();Expiry.sync(this);});
            } catch(Exception ex) {
                ui.post(()->{if(side!=vault.epoch)return;locked=true;busy=false;changed();});
            }
        });
    }
    void changed(){
        if(lastState!=state){
            int previous=lastState;lastState=state;
            if(state==ON&&!vault.decoy){
                int day=Voyage.sail(prefs,java.time.LocalDate.now().toEpochDay());String gift=day==0?null:Voyage.gift(day);
                if(gift!=null&&!lite()){String told=prefs.getBoolean("en",false)?"The sailor has been at sea for "+day+" days. New: "+Lang.english(gift):"Морячок ходит в море уже "+day+" дн. Открылось: "+gift;ui.postDelayed(()->message(told),2500);}
            }
            Options.Event event=new Options.Event[]{Options.Event.STOP,Options.Event.START,Options.Event.RETRY,
                Options.Event.CONNECTED,Options.Event.LOST,Options.Event.STOP,Options.Event.HOLD,Options.Event.PAUSE}[state];
            Pulse.play(this,previous,state);
            journal.add(event);Quick.update(this);
        }
        for(Runnable listener:new HashSet<>(listeners)) listener.run();}
    // Set by the visible screen. Without it a changed subscription is never applied.
    java.util.function.BiConsumer<FeedDiff,Profile.Batch> review;
    Updates updates;
    // Clipboard entry used for an import, and whether that import has succeeded.
    long clipStamp;
    boolean clipUsed;
    Consumer<String> banner;
    String pendingMessage;
    Bitmap wallpaper;
    volatile boolean showingTraffic;
    void message(String text){
        if(banner!=null)banner.accept(text);else pendingMessage=text;
    }
    static final String[] CHECKS={"Google","Cloudflare","Microsoft"};
    static final String[] TEST_URLS={PROBE,"https://cp.cloudflare.com/generate_204","https://www.msftconnecttest.com/connecttest.txt"};
    static final long[] INTERVALS={30000,60000,120000,300000};
    int probeIndex(){return Tuning.index(prefs,"checkSite",TEST_URLS.length);}
    int intervalIndex(){return Tuning.index(prefs,"checkTime",INTERVALS.length);}
    String probe(){return TEST_URLS[probeIndex()];}
    long interval(){return INTERVALS[intervalIndex()];}
    boolean editable(){
        if(share!=null){message("Сначала останови прокси в разделе «Соединение»");return false;}
        if(trial!=null){message("Сначала заверши проверку подписки");return false;}
        if(busy){message("Дождись завершения операции");return false;}
        if(locked){message("Хранилище недоступно");return false;}
        if(state!=OFF){message("Сначала отключи VPN");return false;}
        return true;
    }
    // A subscription can be loaded through the running VPN. Any other state must not
    // turn into a direct request.
    Benchmark importRoute(){
        Tunnel t=tunnel;
        return t!=null&&!t.offline()&&(state==ON||state==UNREACHABLE)?t.speed:null;
    }
    boolean importable(){
        if(state==OFF)return editable();
        if(share!=null){message("Сначала останови прокси в разделе «Соединение»");return false;}
        if(busy){message("Дождись завершения операции");return false;}
        if(locked){message("Хранилище недоступно");return false;}
        if(importRoute()==null){message("Дождись подключения VPN или отключи его");return false;}
        return true;
    }
    // The running session keeps its own server. Never replace it under a live tunnel.
    private static void keepSession(Vault.Data old,Vault.Data next)throws Profile.Problem{
        next.settle();
        Profile.need(old.selected.equals(next.selected)&&old.apps.equals(next.apps)&&
                (next.hop.isEmpty()||next.entries.containsKey(next.hop)),
            "Сервер, который сейчас используется, пропал из подписки. Список не изменён.");
    }
    interface Change {String apply(Vault.Data copy) throws Exception;}
    void update(Change change){update(change,null);}
    void update(Change change,Runnable onSuccess){update(change,onSuccess,null,null,false);}
    private void update(Change change,Runnable onSuccess,Runnable askDevice,Consumer<Profile.Report> showReport,boolean live){
        if(!(live?importable():editable()))return;
        Vault.Data copy=new Vault.Data(data);
        busy=true;int side=vault.epoch;changed();
        io.execute(()->{
            try {
                String msg=change.apply(copy);
                copy.settle();vault.save(copy,side);
                ui.post(()->{if(side!=vault.epoch)return;
                    if(!data.selected.equals(copy.selected))rx=tx=0;
                    for(Vault.Entry e:copy.entries.values()){
                        Vault.Entry old=data.entries.get(e.id);
                        if(old!=null&&old.p.mode!=e.p.mode){
                            pingAt.remove(e.id);quality.samples.remove(e.id);tasks.remove(e.id);ping.remove(e.id);pingHints.remove(e.id);quick.remove(e.id);quickHints.remove(e.id);
                        }
                    }
                    if(copy.entries.size()>data.entries.size())journal.add(Options.Event.IMPORT);
                    data=copy;busy=false;lastError="";Quick.update(this);Expiry.sync(this);
                    pingAt.keySet().retainAll(copy.entries.keySet());
                    quality.samples.keySet().retainAll(copy.entries.keySet());ping.keySet().retainAll(copy.entries.keySet());tasks.keySet().retainAll(copy.entries.keySet());
                    pingHints.keySet().retainAll(copy.entries.keySet());quick.keySet().retainAll(copy.entries.keySet());quickHints.keySet().retainAll(copy.entries.keySet());
                    if(!msg.isEmpty())message(msg);
                    changed();
                    if(onSuccess!=null)ui.post(()->{if(side==vault.epoch)onSuccess.run();});
                });
            }catch(CancellationException cancelled){
                ui.post(()->{if(side!=vault.epoch)return;busy=false;changed();});
            }catch(ConsentNeeded pending){
                ui.post(()->{if(side!=vault.epoch)return;busy=false;changed();pending.prompt.run();});
            }catch(Profile.Rejected ex){
                ui.post(()->{if(side!=vault.epoch)return;
                    busy=false;changed();
                    if(showReport!=null)showReport.accept(ex.report);else message(ex.getMessage());
                });
            }catch(Profile.DeviceRequired ex){
                ui.post(()->{if(side!=vault.epoch)return;
                    busy=false;changed();
                    if(askDevice!=null)askDevice.run();else message(ex.getMessage());
                });
            }catch(Exception ex){
                journal.add(Options.Event.ERROR);
                String msg=ex instanceof Profile.Problem?ex.getMessage():ex instanceof java.net.UnknownHostException||ex instanceof java.net.SocketTimeoutException?"Сервер не отвечает. Проверь интернет и ссылку":"Не удалось сохранить данные. Проверь ссылку и доступ к сети";
                ui.post(()->{if(side!=vault.epoch)return;busy=false;message(msg);changed();});
            }
        });
    }
    private static final class ConsentNeeded extends Exception{
        final Runnable prompt;
        ConsentNeeded(Runnable prompt){this.prompt=prompt;}
    }
    void add(String raw,boolean withDevice,Runnable askDevice,Consumer<Profile.Report> showReport,Consumer<Profile.Batch> warning) {
        String s=raw.trim();
        boolean online=state!=OFF;
        Benchmark route=online?importRoute():null;
        Vault.Data before=data;
        update(copy->{
            Profile.need(!online||route!=null,"Дождись подключения VPN или отключи его");
            // The very first subscription has no VPN to go through yet. A lost selection is
            // different: usable servers remain, so the user can choose one and connect.
            Profile.need(online||!s.startsWith("https://")||!Shield.feeds(prefs)||!before.hasUsable(),
                "Сначала подключи VPN. Загрузка подписок без него выключена");
            Profile.Batch b;
            if(s.startsWith("https://")&&!s.contains("\n")){
                if(withDevice){
                    // A consented manual request must not outlive a switch to private mode.
                    Refresh.Run request=new Refresh.Run();
                    deviceRequest=request;
                    try{
                        Profile.need(!privateMode(),"Строгая приватность запрещает передачу HWID");
                        String id=android.provider.Settings.Secure.getString(getContentResolver(),android.provider.Settings.Secure.ANDROID_ID);
                        Profile.need(id!=null && !id.isEmpty(),"Android не предоставил идентификатор устройства");
                        b=request.fetch(s,id,route);
                        if(privateMode()||request.cancelled())throw new CancellationException();
                    }finally{deviceRequest=null;}
                }else b=online?new Refresh.Run().fetch(s,null,route):Profile.fetch(s,null);
            }else b=Profile.review(s);
            if(b.plainCount()>0)throw new ConsentNeeded(()->warning.accept(b));
            String result=mergeMessage(copy,b,showReport);
            if(online)keepSession(before,copy);
            copy.settle();
            FeedDiff diff=FeedDiff.of(before,copy,b.source);
            if(diff.risky())throw new ConsentNeeded(()->{
                if(review!=null)review.accept(diff,b);
                else message("Подписка изменилась. Обнови её ещё раз, чтобы посмотреть изменения.");
            });
            return result;
        },()->imported(()->showResult(s,showReport)),askDevice,showReport,true);
    }
    private void imported(Runnable next){
        if(clipStamp!=0){clipUsed=true;changed();}
        next.run();
    }
    void acceptBatch(Profile.Batch batch,boolean allow,Consumer<Profile.Report> showReport){
        boolean online=state!=OFF;
        Vault.Data before=data;
        update(copy->{
            String result=mergeMessage(copy,allow?batch:batch.protectedOnly(),showReport);
            if(online)keepSession(before,copy);
            return result;
        },()->imported(()->showResult(batch.source,showReport)),null,showReport,true);
    }
    private String mergeMessage(Vault.Data copy,Profile.Batch b,Consumer<Profile.Report> showReport)throws Exception{
            journal.add(Options.Event.IMPORT);
            int before=b.skipped;
            copy.merge(b);
            int duplicates=b.skipped-before;
            Profile.Report result=copy.reports.get(b.source);
            if(showReport!=null&&result!=null&&(result.skipped()>0||result.compatible>0||result.shared>0||result.recovered>0))return "";
            return "Сохранено серверов: "+(b.items.size()-duplicates)
                    +(b.plainCount()>0?" · Без защиты: "+b.plainCount():"")
                    +(b.blocked>0?" · Без защиты пропущено: "+b.blocked:"")
                    +(b.skipped>b.blocked?" · Прочих пропущено: "+(b.skipped-b.blocked):"");
    }
    private void showResult(String s,Consumer<Profile.Report> showReport){
            Profile.Report report=data.reports.get(s);
            if(showReport!=null&&report!=null&&(report.skipped()>0||report.compatible>0||report.shared>0||report.recovered>0))showReport.accept(report);
    }
    void selectLive(Vault.Entry target){
        if(target==null||target.p.blocked)return;
        // The service owns the VPN. Persist the choice on the same queue as all other writes.
        Vault.Data copy=new Vault.Data(data);
        copy.selected=target.id;
        data=copy;int side=vault.epoch;
        io.execute(()->{
            try { vault.save(copy,side); }
            catch(java.util.concurrent.CancellationException other){}
            catch(Exception e){ui.post(()->message("Сервер переключён. Сохранить выбор для следующего запуска не удалось"));}
        });
    }
    /** Changes the first server of the chain under a running tunnel. */
    void chainLive(String id){
        Vault.Data copy=new Vault.Data(data);copy.hop=id;data=copy;int side=vault.epoch;
        io.execute(()->{
            try{vault.save(copy,side);}
            catch(java.util.concurrent.CancellationException other){}
            catch(Exception e){ui.post(()->message("Цепочка изменена. Сохранить её для следующего запуска не удалось"));}
        });
    }
    // Convert Go/Java errors into fixed categories. Never keep raw diagnostics,
    // which can contain addresses or even parts of a profile.
    private static final String[] SAFE_HINTS={
        "Не удалось запустить сетевое ядро.",
        "Не удалось проверить сертификат TLS.",
        "Время ожидания ответа истекло.",
        "Не удалось определить адрес через DNS.",
        "Сетевое ядро не смогло запустить профиль.",
        "Соединение отклонено.",
        "Проверочный сайт вернул неожиданный статус HTTP.",
        "Сеть недоступна.",
        "Не удалось установить соединение TLS.",
        "Соединение прервалось до завершения проверки.",
        "Проверка HTTPS не прошла. Точная причина неизвестна.",
        "Не удалось установить соединение REALITY.",
        Ping.NO_TOOL,Ping.SILENT,
        Chain.HINT
    };
    static String probeHint(Throwable ex){
        // CoreService has already removed all sensitive information before crossing Binder.
        if(ex instanceof IllegalStateException)
            for(String hint:SAFE_HINTS)if(hint.equals(ex.getMessage()))return hint;
        if(ex instanceof LinkageError)return SAFE_HINTS[0];
        String s=ex==null?"":String.valueOf(ex.getMessage()).toLowerCase(Locale.ROOT);
        if(s.contains("reality:")||s.contains("reality handshake"))return SAFE_HINTS[11];
        if(s.contains("certificate")||s.contains("x509"))return SAFE_HINTS[1];
        if(s.contains("deadline exceeded")||s.contains("timeout")||s.contains("timed out"))
            return SAFE_HINTS[2];
        if(s.contains("no such host")||s.contains("dns lookup")||ex instanceof java.net.UnknownHostException)
            return SAFE_HINTS[3];
        if(s.contains("config load error")||s.contains("instance creation failed")||s.contains("startup failed"))
            return SAFE_HINTS[4];
        if(s.contains("connection refused"))return SAFE_HINTS[5];
        if(s.contains("invalid status:"))return SAFE_HINTS[6];
        if(s.contains("network is unreachable")||s.contains("no route to host"))return SAFE_HINTS[7];
        if(s.contains("tls handshake")||s.contains("tls:"))return SAFE_HINTS[8];
        if(s.contains("connection reset")||s.endsWith("eof"))return SAFE_HINTS[9];
        return SAFE_HINTS[10];
    }
    final Map<String,Long> pingAt=new HashMap<>();
    Vault.Entry preferred(long now){
        Vault.Entry current=data.current(),best=current;
        if(current==null||current.p.plain)return current;
        if(prefs.getBoolean(Habit.ON,false)){
            List<Vault.Entry> fit=new ArrayList<>();
            for(Vault.Entry e:data.entries.values())if(!e.p.plain&&!e.p.blocked&&current.source.equals(e.source)&&Shield.refuse(this,e.p)==null&&(data.hop.isEmpty()||Chain.problem(data,e.p)==null))fit.add(e);
            Vault.Entry known=habit.best(fit,current,hour(),network());if(known!=current)return known;
        }
        if(!prefs.getBoolean("stableConnect",false))return current;
        long bestScore=Long.MAX_VALUE;
        for(Vault.Entry e:data.entries.values()){
            if(e.p.plain||e.p.blocked||!current.source.equals(e.source)||Shield.refuse(this,e.p)!=null)continue;
            Long at=pingAt.get(e.id),last=ping.get(e.id);
            ArrayDeque<Long> samples=quality.samples.get(e.id);
            if(at==null||at>now||now-at>900000L||last==null||last<0||samples==null||samples.size()<3)continue;
            long score=quality.score(e.id,last);
            if(score<bestScore||score==bestScore&&e==current){best=e;bestScore=score;}
        }
        return best;
    }
    final Options.Quality quality=new Options.Quality();
    void recordPing(String id,long ms,String hint){
        pingAt.put(id,SystemClock.elapsedRealtime());
        quality.add(id,ms);if(!vault.decoy)habit.add(id,ms,hour(),network());
        ping.put(id,ms);
        if(ms>=0)pingHints.remove(id);else pingHints.put(id,hint==null?probeHint(null):hint);
    }
    private final java.util.concurrent.locks.ReadWriteLock probeCore=new java.util.concurrent.locks.ReentrantReadWriteLock();
    long measure(Profile p,String site)throws Exception{
        if(p.blocked)throw new Profile.Problem("Нет защиты канала");
        // Xray keeps one global list of chained outbounds per process. A test core must not share
        // a process with the running tunnel: DNS over TLS is chained even without a second server.
        // Plain tests may run together. A chained test needs the test process for itself.
        java.util.concurrent.locks.Lock turn=data.hop.isEmpty()?probeCore.readLock():probeCore.writeLock();
        turn.lock();
        try(RemoteEngine engine=new RemoteEngine(this,CoreService.Probe.class)){return engine.probe(p,site);}
        finally{turn.unlock();}
    }
    // Only IDs wait on the main thread. The executor holds at most three
    // profile checks, even with a large subscription or repeated cancellation.
    private final Set<String> waiting=new LinkedHashSet<>();
    private int inFlight;
    private ConnectivityManager.NetworkCallback watch;
    void watchBatch(){
        if(watch!=null||state!=OFF)return; // A running Tunnel tracks its own link.
        try{
            ConnectivityManager cm=getSystemService(ConnectivityManager.class);
            Network initial=cm.getActiveNetwork();
            watch=new ConnectivityManager.NetworkCallback(){
                private void invalidate(){
                    if(watch!=this)return;
                    clearMeasurements();
                    changed();
                }
                @Override public void onAvailable(Network n){if(!n.equals(initial))invalidate();}
                @Override public void onLost(Network n){if(n.equals(initial))invalidate();}
            };
            cm.registerDefaultNetworkCallback(watch,ui);
        }catch(RuntimeException ignored){watch=null;}
    }
    void endWatchIfIdle(){
        if(watch==null||trial!=null||!tasks.isEmpty())return;
        ConnectivityManager.NetworkCallback old=watch;watch=null;
        try{getSystemService(ConnectivityManager.class).unregisterNetworkCallback(old);}
        catch(RuntimeException ignored){}
    }
    void cancelPings(){
        waiting.clear();tasks.clear();endWatchIfIdle();
    }
    void clearMeasurements(){
        cancelPings();
        ping.clear();pingHints.clear();pingAt.clear();quality.samples.clear();quick.clear();quickHints.clear();
        if(trial!=null)trial.interrupt();
    }
    void check(Collection<Vault.Entry> list){
        if(trial!=null)return;
        for(Vault.Entry e:list){
            if(e.p.blocked||tasks.containsKey(e.id))continue;
            tasks.put(e.id,++serial);waiting.add(e.id);
        }
        if(!tasks.isEmpty())watchBatch();
        dispatchPings();changed();
    }
    private void dispatchPings(){
        int way=Ping.method(this),wait=Ping.wait(this),tries=Ping.tries(this);
        while(inFlight<(way==Ping.HTTPS?PROBE_LIMIT:Ping.LIMIT)&&!waiting.isEmpty()){
            Iterator<String> it=waiting.iterator();
            String id=it.next();it.remove();
            Integer job=tasks.get(id);
            if(job==null)continue;
            Vault.Entry e=data.entries.get(id);
            if(e==null||e.p.blocked){tasks.remove(id);continue;}
            Profile profile=e.p;
            String site=probe();
            inFlight++;
            (way==Ping.HTTPS?probes:taps).execute(()->{
                long ms=-1;String failure=null;
                if(job.equals(tasks.get(id))){
                    try{ms=way==Ping.HTTPS?measure(profile,site):Ping.run(profile,way,wait,tries,()->!job.equals(tasks.get(id))||Ping.method(this)!=way);}
                    catch(Exception|LinkageError ex){failure=probeHint(ex);}
                }
                long measured=ms;String hint=failure;
                ui.post(()->{
                    inFlight--;
                    boolean valid=job.equals(tasks.get(id));
                    if(valid){
                        tasks.remove(id);
                        if(way!=Ping.method(this)){}
                        else if(way!=Ping.HTTPS){quick.put(id,measured);if(measured<0)quickHints.put(id,hint);else quickHints.remove(id);}
                        else if(site.equals(probe()))recordPing(id,measured,hint);
                    }
                    dispatchPings();
                    if(valid)changed();
                });
            });
        }
        endWatchIfIdle();
    }
    String delay(String id){
        if(tasks.containsKey(id))return "…";
        return delay(shown(id));
    }
    static String delay(Long ms){
        return ms==null?"—":ms<0?"Нет ответа":Math.max(1,ms)+" мс";
    }
    String elapsed(){
        return duration(started==0?0:SystemClock.elapsedRealtime()-started);
    }
    static String duration(long ms){
        long s=Math.max(0,ms)/1000;
        return String.format(Locale.ROOT,"%02d:%02d:%02d",s/3600,(s/60)%60,s%60);
    }
    static String bytes(long value){return bytes(value,false);}
    static String bytes(long value,boolean en){
        if(value<1024)return value+(en?" B":" Б");
        double v=value;int i=-1;
        do{v/=1024;i++;}while(v>=1024&&i<3);
        return String.format(en?Locale.US:Locale.forLanguageTag("ru"),v>=100?"%.0f %s":"%.1f %s",v,
            (en?new String[]{"KiB","MiB","GiB","TiB"}:new String[]{"КБ","МБ","ГБ","ТБ"})[i]);
    }
}
