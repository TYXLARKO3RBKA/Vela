package io.vela.client;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.VpnService;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.TrafficStats;
import android.net.Uri;
import android.graphics.drawable.Icon;
import android.provider.Settings;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;


/** Owns the system route for the entire session, independently of any one Xray instance. */
public class Tunnel extends VpnService {
    static final String START="io.vela.CONNECT", STOP="io.vela.DISCONNECT", TEST="io.vela.CHECK";
    static final String CHANNEL="tunnel";
    static final int NOTICE=8;
    private static final String NOTICE_STOP="io.vela.DISCONNECT_NOTIFICATION";
    // A previous session's action must not shut down a new tunnel.
    private final Uri session=Uri.fromParts("vela-session",UUID.randomUUID().toString(),null);
    private static final String RECONNECT="io.vela.RECONNECT_NOTIFICATION";
    private PendingIntent disconnect,reconnectAction;
    private App app;
    Tuning tuning;
    private PowerManager.WakeLock awake;
    private long sampleAt,previousRx,previousTx;
    private String speedLine="";
    private volatile boolean speedVisible;
    private long shownDown=-1,shownUp=-1;
    private boolean shownBits,shownEnglish;
    private void updateVisibility(){
        speedVisible=notificationsAllowed(this);
        if(!speedVisible){sampleAt=0;speedLine="";}
    }
    void syncWake(){
        try{
            if(closing||!app.prefs.getBoolean("keepCpu",false)){
                if(awake!=null&&awake.isHeld())awake.release();
                awake=null;return;
            }
            if(awake==null){
                awake=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Vela:Tunnel");
                awake.setReferenceCounted(false);
            }
            if(!awake.isHeld())awake.acquire();
        }catch(RuntimeException ex){app.message("Не удалось включить WakeLock");}
    }
    void noticeOptions(){
        updateVisibility();syncWake();speedLine="";sampleAt=0;updateNotice(lastNotice);
    }
    private void rates(long id,long rx,long tx){
        if(!current(id)||offline||!speedVisible||!app.noticeSpeed())return;
        long now=SystemClock.elapsedRealtime();
        if(sampleAt>0&&now-sampleAt>=1800&&(app.state==App.ON||app.state==App.UNREACHABLE)){
            boolean bits=app.prefs.getBoolean(Rate.BITS,false),en=app.prefs.getBoolean("en",false);
            long down=Rate.perSecond(rx-previousRx,now-sampleAt),up=Rate.perSecond(tx-previousTx,now-sampleAt);
            if(speedLine.isEmpty()||down!=shownDown||up!=shownUp||bits!=shownBits||en!=shownEnglish){
                shownDown=down;shownUp=up;shownBits=bits;shownEnglish=en;
                String line="↓ "+Rate.label(down,bits,en)+"   ↑ "+Rate.label(up,bits,en);
                if(!line.equals(speedLine)){speedLine=line;updateNotice(lastNotice);}
            }
        }else if(sampleAt>0)return;
        sampleAt=now;previousRx=rx;previousTx=tx;
    }
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private final ExecutorService test=Executors.newSingleThreadExecutor();
    private volatile boolean closing;
    private volatile long generation;
    private boolean destroyed,foreground,systemStart;
    private Vault.Entry entry;
    private int retries,misses;
    final SessionStats summary=new SessionStats();
    // Offset per reader. Only the serial worker updates these totals.
    private long previousDown,previousUp;
    boolean canReconnect(){
        return app.tunnel==this&&!closing&&!offline&&entry!=null&&!app.busy&&!app.locked
            &&app.share==null&&!app.measuring.get()&&!checking()&&probe==null
            &&(app.state==App.ON||app.state==App.UNREACHABLE||app.state==App.HOLD);
    }
    boolean reconnectHere(){
        if(!canReconnect())return false;
        changedNetwork=false;misses=0;connect();return true;
    }
    private final Set<String> tried=new HashSet<>();
    private boolean changedNetwork;
    static Vault.Entry alternative(Vault.Data d,Vault.Entry current,Set<String> tried,Map<String,Long> ping){
        return alternative(d,current,tried,ping,null);
    }
    static Vault.Entry alternative(Vault.Data d,Vault.Entry current,Set<String> tried,Map<String,Long> ping,Options.Quality quality){
        if(current==null||current.p.plain||current.p.blocked)return null;
        Vault.Entry best=null;
        for(Vault.Entry e:d.entries.values()){
            if(!e.source.equals(current.source)||e.p.plain||e.p.blocked||e.p.id.equals(current.p.id)||tried.contains(e.p.id))continue;
            if(best==null||rank(e,d,ping,quality)<rank(best,d,ping,quality))best=e;
        }
        return best;
    }
    static long rank(Vault.Entry e,Vault.Data d,Map<String,Long> ping){
        return rank(e,d,ping,null);
    }
    static long rank(Vault.Entry e,Vault.Data d,Map<String,Long> ping,Options.Quality quality){
        long t=ping.getOrDefault(e.id,-1L);
        if(quality!=null&&t>=0)t=quality.score(e.id,t);
        return (d.favorites.contains(e.id)?0:100000)+(t<0?60000:Math.min(t,59999));
    }
    // A pause closes the TUN, so traffic is direct. The service stays in the foreground:
    // Android may refuse to start a VPN from the background later.
    static final long PAUSE_MS=300000L;
    private static final String PAUSE="io.vela.PAUSE",RESUME="io.vela.RESUME";
    private long pausedUntil;
    private PendingIntent pauseAction,resumeAction;
    private PowerManager.WakeLock pauseLock;
    private final Runnable unpause=this::resumeIfDue;
    long pauseLeft(){return app.state==App.PAUSED?Math.max(0,pausedUntil-SystemClock.elapsedRealtime()):0;}
    boolean canPause(){
        return foreground&&!closing&&entry!=null&&!app.busy&&!app.alwaysOn&&!app.guard()&&!app.prefs.getBoolean("strict",false)
            &&(app.state==App.ON||app.state==App.UNREACHABLE);
    }
    boolean pause(){
        refreshPolicy();
        if(!canPause())return false;
        try{
            // Handlers do not advance while the CPU sleeps. Do not let a pause outlast its limit.
            pauseLock=powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Vela:Pause");
            pauseLock.setReferenceCounted(false);pauseLock.acquire(PAUSE_MS+15000L);
        }catch(RuntimeException unavailable){pauseLock=null;return false;}
        if(app.share!=null)app.stopShare();
        generation++;cancelChecks();app.checkedAt=-1;
        app.ui.removeCallbacks(retry);
        summary.held();speedLine="";sampleAt=0;
        pausedUntil=SystemClock.elapsedRealtime()+PAUSE_MS;
        app.started=0;app.state=App.PAUSED;app.changed();
        updateNotice("Пауза");
        worker.execute(()->{
            try{stopReader(true);}catch(Exception|LinkageError ignored){}
            try{if(fd!=null)fd.close();}catch(Exception ignored){}
            fd=null;
        });
        app.ui.postDelayed(unpause,PAUSE_MS);
        return true;
    }
    private void endPause(){
        app.ui.removeCallbacks(unpause);pausedUntil=0;
        try{if(pauseLock!=null&&pauseLock.isHeld())pauseLock.release();}catch(RuntimeException ignored){}
        pauseLock=null;
    }
    void resume(){
        if(closing||app.state!=App.PAUSED)return;
        endPause();
        if(!permissionGranted()){finishTunnel("Нет доступа к VPN. Подтверди подключение ещё раз");return;}
        tuning=Tuning.read(app);retries=misses=0;tried.clear();
        connect();
    }
    void resumeIfDue(){
        if(closing||app.state!=App.PAUSED)return;
        refreshPolicy();
        long left=pauseLeft();
        if(left<=0||app.alwaysOn)resume();
        else{app.ui.removeCallbacks(unpause);app.ui.postDelayed(unpause,left);}
    }
    private final Runnable loaded=this::beginWhenReady;
    private final Runnable retry=this::retryNow;

    // Main-thread state. Only the selected profile is checked automatically.
    static final long CHECK_MS=30000L, TIMEOUT_MS=15000L, CHANGE_MS=600L;
    private long probeSerial;
    private Future<?> probe;
    private Runnable deadline;
    private final Runnable periodic=()->verify(generation,true,false);
    private final Runnable afterChange=()->verify(generation);
    private ConnectivityManager manager;
    // A reader may still be using sockets established on the previous Android
    // network. Keep the system TUN open across a reader replacement.
    private Network currentNetwork,readerNetwork;
    private final Runnable migrate=()->{
        if(needsMigration()&&monitoring())connect();
    };
    // The same network may come back with other addresses. Sockets of the reader are dead then as well.
    private final Set<java.net.InetAddress> readerAddresses=new HashSet<>();
    private boolean moved;
    static boolean moved(Set<java.net.InetAddress> before,Collection<java.net.InetAddress> now){
        return !before.isEmpty()&&!now.isEmpty()&&Collections.disjoint(before,now);
    }
    /** Addresses that belong to this link only. The local ones of IPv6 say nothing about the way out. */
    private static List<java.net.InetAddress> addresses(LinkProperties link){
        List<java.net.InetAddress> out=new ArrayList<>();
        if(link!=null)for(LinkAddress a:link.getLinkAddresses())if(!a.getAddress().isLinkLocalAddress()&&!a.getAddress().isLoopbackAddress())out.add(a.getAddress());
        return out;
    }
    private boolean needsMigration(){
        return !closing&&!offline&&readerNetwork!=null&&currentNetwork!=null
            &&(moved||!readerNetwork.equals(currentNetwork))&&app.privateMode()
            &&app.prefs.getBoolean("reconnect",true);
    }
    private void scheduleMigration(){
        app.ui.removeCallbacks(migrate);
        if(needsMigration())app.ui.postDelayed(migrate,CHANGE_MS);
    }
    private boolean seenDefault;
    private volatile boolean offline;
    boolean offline(){return offline;}
    private final ConnectivityManager.NetworkCallback networks=new ConnectivityManager.NetworkCallback(){
        @Override public void onAvailable(Network n){
            if(closing||n.equals(currentNetwork))return;
            boolean first=!seenDefault;seenDefault=true;currentNetwork=n;
            if(first&&readerNetwork==null)readerNetwork=n;
            if(!first||app.state==App.UNREACHABLE||app.state==App.HOLD)networkChanged(true);
        }
        @Override public void onLost(Network n){
            if(closing||!n.equals(currentNetwork))return;
            currentNetwork=null;networkChanged(false);
        }
        @Override public void onLinkPropertiesChanged(Network n,LinkProperties link){
            // Another network has its own way through onAvailable.
            if(closing||!n.equals(currentNetwork)||!n.equals(readerNetwork))return;
            List<java.net.InetAddress> now=addresses(link);
            if(now.isEmpty())return;
            if(moved(readerAddresses,now)){moved=true;networkChanged(true);}
            readerAddresses.clear();readerAddresses.addAll(now);
        }
    };

    // Only the serial worker may open, switch or release the TUN and its reader.
    private ParcelFileDescriptor fd;
    private volatile Engine engine;
    volatile Benchmark speed;
    private AppRouter router;
    private ScheduledFuture<?> counter;
    private long baseTx,baseRx,coreTx,coreRx;
    private PowerManager powerManager;
    private int sinceCounters;
    static int counterPeriod(boolean foreground,boolean notification){
        return foreground?1:notification?2:10;
    }

    interface Engine {
        void start(String config,int fd) throws Exception;
        void stop() throws Exception;
        boolean active();
        boolean healthy();
        long measure() throws Exception;
        String stats();
    }
    Engine createEngine(){
        return new RemoteEngine(app);
    }
    @Override public void onCreate(){
        super.onCreate();app=(App)getApplication();powerManager=getSystemService(PowerManager.class);
        NotificationChannel c=new NotificationChannel(CHANNEL,"VPN",NotificationManager.IMPORTANCE_LOW);
        c.setDescription("Состояние VPN и управление подключением в фоне");
        c.setShowBadge(false);getSystemService(NotificationManager.class).createNotificationChannel(c);
    }
    private PendingIntent home(){
        return PendingIntent.getActivity(this,0,new Intent(this,Main.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    static boolean notificationsAllowed(Context ctx){
        try{
            NotificationManager m=ctx.getSystemService(NotificationManager.class);
            if(m==null||!m.areNotificationsEnabled())return false;
            if(Build.VERSION.SDK_INT>=33&&ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    !=PackageManager.PERMISSION_GRANTED)return false;
            NotificationChannel channel=m.getNotificationChannel(CHANNEL);
            return channel==null||channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
        }catch(RuntimeException ex){return false;}
    }
    static Intent notificationSettings(Context ctx){
        String pkg=ctx.getPackageName();
        NotificationManager m=ctx.getSystemService(NotificationManager.class);
        NotificationChannel c=m==null?null:m.getNotificationChannel(CHANNEL);
        if(m!=null&&m.areNotificationsEnabled()&&c!=null&&c.getImportance()==NotificationManager.IMPORTANCE_NONE)
            return new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE,pkg).putExtra(Settings.EXTRA_CHANNEL_ID,CHANNEL);
        return new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,pkg);
    }
    private Notification notice(String status){
        if(!Host.PC&&app.prefs.getBoolean("noticePlayer",true)){
            try{return notice(status,true);}
            catch(RuntimeException unavailable){
                // Rebuild from scratch so platform-specific style errors never remove the controls.
            }
        }
        return notice(status,false);
    }
    private Notification notice(String status,boolean player){
        PendingIntent open=home(),middle=null,end;
        Notification.Builder b=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.sail)
                .setContentTitle("Vela · "+status).setContentIntent(open).setOnlyAlertOnce(true)
                .setShowWhen(false).setVisibility(Notification.VISIBILITY_SECRET)
                .setCategory(Notification.CATEGORY_SERVICE).setOngoing(true).setLocalOnly(true);
        if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        if(!player&&app.started>0&&app.prefs.getBoolean("noticeTimer",true)){
            long age=Math.max(0,SystemClock.elapsedRealtime()-app.started);
            b.setWhen(System.currentTimeMillis()-age).setShowWhen(true).setUsesChronometer(true);
        }
        if(app.state==App.PAUSED){
            if(resumeAction==null)resumeAction=PendingIntent.getService(this,4,
                    new Intent(this,Tunnel.class).setAction(RESUME).setData(session),PendingIntent.FLAG_IMMUTABLE);
            middle=resumeAction;
            if(!player)b.setWhen(System.currentTimeMillis()+pauseLeft()).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true);
            if(!player)b.addAction(new Notification.Action.Builder(Icon.createWithResource(this,R.drawable.sail),"Включить",resumeAction).build());
        }
        if(!app.alwaysOn){
            if(disconnect==null)disconnect=PendingIntent.getService(this,1,
                    new Intent(this,Tunnel.class).setAction(NOTICE_STOP).setData(session),
                    PendingIntent.FLAG_IMMUTABLE);
            end=disconnect;
            b.setContentText("Разверни уведомление для управления VPN.");
            if(!player)b.addAction(new Notification.Action.Builder(Icon.createWithResource(this,R.drawable.disconnect),
                    "Отключить",disconnect).build());
            if(app.state==App.PAUSED)b.setContentText("Трафик идёт напрямую. VPN включится сам.");
            else if(canPause()&&app.prefs.getBoolean("noticePause",true)){
                if(pauseAction==null)pauseAction=PendingIntent.getService(this,3,
                        new Intent(this,Tunnel.class).setAction(PAUSE).setData(session),PendingIntent.FLAG_IMMUTABLE);
                middle=pauseAction;
                if(!player)b.addAction(new Notification.Action.Builder(Icon.createWithResource(this,R.drawable.sail),
                        "Пауза 5 мин",pauseAction).build());
            }
        }else{
            PendingIntent policy=PendingIntent.getActivity(this,2,new Intent(Settings.ACTION_VPN_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),PendingIntent.FLAG_IMMUTABLE);
            end=policy;
            b.setContentText("Постоянным VPN управляет Android");
            if(!player)b.addAction(new Notification.Action.Builder(Icon.createWithResource(this,R.drawable.sail),
                    "Настройки VPN",policy).build());
        }
        String speed=app.noticeSpeed()&&(app.state==App.ON||app.state==App.UNREACHABLE)?speedLine:"";
        if(!speed.isEmpty())b.setContentText(speed);
        if(player){
            boolean retry=canReconnect();
            if(retry&&reconnectAction==null)reconnectAction=PendingIntent.getService(this,5,
                new Intent(this,Tunnel.class).setAction(RECONNECT).setData(session),PendingIntent.FLAG_IMMUTABLE);
            return TunnelCard.build(app,b,status,speed,pausedUntil,open,retry?reconnectAction:null,middle,end);
        }
        return b.build();
    }
    private String lastNotice="Подключение";
    private void updateNotice(String text){
        lastNotice=text;
        if(!foreground||closing)return;
        try{getSystemService(NotificationManager.class).notify(NOTICE,notice(text));}
        catch(RuntimeException ignored){}
    }
    // Never close the TUN on task dismissal. Restore the notification when
    // permission becomes available while the service is already running.
    void restoreNotice(){
        updateVisibility();
        if(!foreground||closing||!speedVisible)return;
        try{
            for(android.service.notification.StatusBarNotification n:
                    getSystemService(NotificationManager.class).getActiveNotifications())
                if(n.getId()==NOTICE&&n.getTag()==null)return;
        }catch(RuntimeException ignored){}
        updateNotice(lastNotice);
    }
    @Override public void onTaskRemoved(Intent rootIntent){
        super.onTaskRemoved(rootIntent);
        if(!foreground||closing)return;
        refreshPolicy();recheckIfDue();resumeIfDue();
        // Repost the active controls from the service when the last window goes away.
        // Never start a second tunnel or revive a session explicitly stopped by the user.
        updateVisibility();
        if(speedVisible)updateNotice(lastNotice);
    }
    void refreshPolicy(){
        boolean before=app.alwaysOn;
        app.policyKnown=false;app.alwaysOn=systemStart;app.lockdown=false;
        if(Build.VERSION.SDK_INT>=29){
            try{
                boolean a=isAlwaysOn(),l=isLockdownEnabled();
                app.alwaysOn=a||l;app.lockdown=l;app.policyKnown=true;
            }catch(RuntimeException ignored){}
        }
        if(before!=app.alwaysOn){updateNotice(lastNotice);Quick.update(app);}
    }
    boolean permissionGranted(){return prepare(this)==null;}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        String action=intent==null?null:intent.getAction();
        if(closing)return START_NOT_STICKY;
        if(NOTICE_STOP.equals(action)&&session.equals(intent.getData()))action=STOP;
        if(RECONNECT.equals(action)){
            if(!foreground){stopSelf(startId);return START_NOT_STICKY;}
            if(session.equals(intent.getData())&&!reconnectHere())app.message("Повторное подключение сейчас недоступно");
            return START_STICKY;
        }
        if(PAUSE.equals(action)||RESUME.equals(action)){
            if(!foreground){stopSelf(startId);return START_NOT_STICKY;}
            if(session.equals(intent.getData())){
                if(RESUME.equals(action))resume();
                else if(!app.prefs.getBoolean("noticePause",true)||!pause())app.message("Пауза сейчас недоступна");
            }
            return START_STICKY;
        }
        if(STOP.equals(action)||TEST.equals(action)){
            if(!foreground){stopSelf(startId);return START_NOT_STICKY;}
            refreshPolicy();
            if(STOP.equals(action)){
                if(!app.alwaysOn){finishTunnel("");return START_NOT_STICKY;}
                app.message("Постоянный VPN отключается в настройках Android");
            }else if(app.state==App.HOLD)retryNow();
            else if(app.state==App.ON||app.state==App.UNREACHABLE)verify(generation,false,true);
            return START_STICKY;
        }
        boolean fromSystem=action==null||SERVICE_INTERFACE.equals(action);
        if(!START.equals(action)&&!fromSystem){
            if(!foreground)stopSelf(startId);
            return foreground?START_STICKY:START_NOT_STICKY;
        }
        if(intent!=null&&fromSystem)systemStart=true;
        if(foreground){refreshPolicy();resume();app.changed();return START_STICKY;}
        updateVisibility();app.tunnel=this;app.rx=app.tx=0;app.flow.clear();
        refreshPolicy();
        try{
            if(Build.VERSION.SDK_INT>=34)
                startForeground(NOTICE,notice(lastNotice),ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED);
            else startForeground(NOTICE,notice(lastNotice));
            foreground=true;
            if(app.prefs.getBoolean("strict",false)&&(!app.policyKnown||!app.lockdown)){
                finishTunnel("Включи «Блокировать без VPN» в Android");return START_NOT_STICKY;
            }
            if(!permissionGranted()){
                finishTunnel("Нет доступа к VPN. Подтверди подключение ещё раз");return START_NOT_STICKY;
            }
        }catch(RuntimeException ex){finishTunnel("Android не разрешил запуск службы VPN");return START_NOT_STICKY;}
        app.state=App.STARTING;app.lastError="";app.changed();
        // Always-on may start us before the encrypted profile file has loaded.
        beginWhenReady();
        return closing?START_NOT_STICKY:START_STICKY;
    }
    private void beginWhenReady(){
        if(closing||entry!=null)return;
        if(app.busy){app.listeners.add(loaded);return;}
        app.listeners.remove(loaded);
        tuning=Tuning.read(app);syncWake();
        entry=app.data.current();
        if(app.locked||entry==null){
            finishTunnel(app.locked?"Хранилище недоступно":app.data.needsChoice()?
                    "Открой Vela и выбери защищённый сервер":"Открой Vela и добавь сервер");
            return;
        }
        String reason=refusal(entry.p);
        if(reason!=null){finishTunnel(reason);return;}
        try{
            currentNetwork=tuning.network;
            seenDefault=currentNetwork!=null;
            manager=getSystemService(ConnectivityManager.class);
            manager.registerDefaultNetworkCallback(networks,app.ui);
        }catch(RuntimeException ignored){manager=null;}
        connect();
    }
    boolean switchTo(String id){
        Vault.Entry next=app.data.entries.get(id);
        if(closing||app.busy||entry==null||next==null||next.p.blocked||app.tunnel!=this)return false;
        if(entry.id.equals(id)){retryNow();return true;}
        String reason=refusal(next.p);
        if(reason!=null){app.message(reason);return true;}
        app.selectLive(next);entry=next;retries=0;tried.clear();misses=0;
        connect();
        return true;
    }
    /** Another entry of the chain, or none for an empty id. The route stays open, so no traffic goes past it. */
    boolean chain(String id){
        if(closing||app.busy||entry==null||app.tunnel!=this||app.vault.decoy)return false;
        if(!id.isEmpty()){
            Vault.Data d=new Vault.Data(app.data);d.hop=id;if(Chain.problem(d,entry.p)!=null)return false;
        }
        app.chainLive(id);retries=0;tried.clear();misses=0;app.flow.clear();connect();return true;
    }
    private String refusal(Profile main){
        String reason=Shield.refuse(app,main);
        Vault.Data data=app.live();
        for(String id:data.apps.values()){
            Vault.Entry e=data.entries.get(id);
            if(reason==null&&e!=null)reason=Shield.refuse(app,e.p);
        }
        return reason;
    }
    void retryNow(){if(!offline&&!closing&&entry!=null&&app.state==App.HOLD)connect();}
    private boolean current(long id){return !closing&&generation==id;}
    private void connect(){
        if(app.share!=null)app.stopShare();
        sampleAt=0;speedLine="";
        if(currentNetwork!=null&&!currentNetwork.equals(readerNetwork))readerAddresses.clear();
        readerNetwork=currentNetwork;moved=false;
        try{
            List<java.net.InetAddress> now=manager==null||currentNetwork==null?Collections.emptyList():addresses(manager.getLinkProperties(currentNetwork));
            if(!now.isEmpty()){readerAddresses.clear();readerAddresses.addAll(now);}
        }catch(RuntimeException ignored){}
        changedNetwork=false;misses=0;
        final long id=++generation;
        cancelChecks();app.checkedAt=-1;
        final Vault.Entry selected=entry;
        app.ui.removeCallbacks(retry);
        app.state=App.STARTING;app.started=0;
        app.lastError="";app.changed();updateNotice("Подключение");
        Vault.Data live=app.live();String rules=live.routes;boolean access=live.access;
        String dns=tuning.resolver;
        // Recheck after asynchronous vault loading and on every reconnect.
        // On policy loss keep an existing TUN open, with its reader stopped.
        if(app.prefs.getBoolean("strict",false)){
            refreshPolicy();
            if(!app.policyKnown||!app.lockdown){
                worker.execute(()->hold(id,true));
                return;
            }
        }
        worker.execute(()->attach(id,selected,rules,access,dns));
    }
    private static final String ADDRESS4="172.29.203.1",ADDRESS6="fd67:7665:6c61::1";
    ParcelFileDescriptor openRoute() throws Exception {
        Builder b=new Builder().setSession("Vela").setConfigureIntent(home()).setMtu(tuning.mtu);
        // Android blocks an unconfigured family. Never allowFamily() for the omitted side.
        link="";
        if(tuning.ip!=2)b.addAddress(ADDRESS4,30).addRoute("0.0.0.0",0);
        if(tuning.ip!=1)b.addAddress(ADDRESS6,126).addRoute("::",0);
        b.addDnsServer(tuning.dns);
        if(Build.VERSION.SDK_INT>=29)b.setMetered(false);
        boolean only=Tuning.only(app.prefs);
        if(!only)b.addDisallowedApplication(getPackageName());
        int allowed=0;
        for(String pkg:Tuning.appList(app.prefs)){
            if(pkg.equals(getPackageName()))continue;
            try{if(only){b.addAllowedApplication(pkg);allowed++;}else b.addDisallowedApplication(pkg);}
            catch(PackageManager.NameNotFoundException ignored){}
        }
        if(only&&allowed==0)throw new java.io.IOException("No matching apps");
        return b.establish();
    }
    private void stopReader(boolean drain) throws Exception {
        if(counter!=null){
            counter.cancel(false);counter=null;
            // Traffic counters reset when the core is stopped. Collect the last
            // fraction of the interval on a clean switch or disconnect only.
            if(drain)try{
                if(engine!=null&&engine.active()&&(router==null||router.active()))
                    account(readCounters());
            }catch(RuntimeException|LinkageError ignored){}
        }
        app.traffic.flush();
        Benchmark helper=speed;speed=null;
        if(helper!=null)helper.shutdown();
        if(router!=null){router.close();router=null;}
        if(engine!=null){engine.stop();engine=null;}
    }
    private void attach(long id,Vault.Entry selected,String rules,boolean access,String dns){
        if(!current(id))return;
        try{
            stopReader(true);
            if(!current(id))return;
            if(fd==null)fd=openRoute();
            if(fd==null)throw new IllegalStateException();
            if(!current(id))return;
            Engine next=createEngine();
            engine=next;
            baseTx=TrafficStats.getUidTxBytes(getApplicationInfo().uid);
            baseRx=TrafficStats.getUidRxBytes(getApplicationInfo().uid);
            previousDown=app.rx;previousUp=app.tx;
            coreTx=coreRx=0;sinceCounters=10;stall.clear();lastDown=app.rx;lastUid=-1;
            // AndroidTun in the pinned Xray revision duplicates this fd, and closes
            // only its own duplicate on stop. Vela retains the original until teardown.
            String base=next instanceof RemoteEngine?((RemoteEngine)next).prepare(selected.p):selected.p.config;
            Routes policy=new Routes(rules);
            // SSH and similar servers carry no UDP, so names are asked over HTTPS.
            if(dns.isEmpty()&&selected.p.tcpOnly)dns=Options.DOH;
            String config=tuning.apply(policy.apply(base,access,dns,tuning.strict,tuning.guard));
            if(next instanceof RemoteEngine){
                if(HelperCore.supports(selected.p))speed=new Benchmark(new HelperCore(app,selected.p));
                else{speed=new Benchmark();config=speed.attach(config,true);}
            }
            if(Build.VERSION.SDK_INT>=AppRouter.SINCE&&!app.live().apps.isEmpty()&&next instanceof RemoteEngine){
                router=new AppRouter(app,selected);
                router.start(fd,next,config,policy,access,dns,tuning);
            }else next.start(config,fd.getFd());
            if(!next.active())throw new IllegalStateException();
            if(!current(id))return;
            counter=worker.scheduleWithFixedDelay(()->stats(id),1,1,TimeUnit.SECONDS);
            app.ui.post(()->{
                if(!current(id))return;
                summary.attached(SystemClock.elapsedRealtime());
                app.started=summary.since;
                refreshPolicy();verify(id);
                // onAvailable can race a slow bind/start. Re-evaluate the link
                // after attaching, even if the change came during STARTING.
                scheduleMigration();
            });
        }catch(Exception|LinkageError failure){hold(id);}
    }
    // With no reader, the kernel queues or drops packets on the same TUN. There is
    // no intermediate stopService(), fd.close(), direct outbound or route change.
    private void hold(long id){hold(id,false);}
    private void hold(long id,boolean needsLockdown){
        if(current(id))app.ui.post(()->{if(current(id)&&app.share!=null&&app.share.paired)app.stopShare();});
        if(!current(id))return;
        try{stopReader(false);}catch(Exception|LinkageError ignored){}
        boolean held=fd!=null&&fd.getFileDescriptor().valid();
        app.ui.post(()->{
            if(!current(id))return;
            if(!held){finishTunnel(needsLockdown?"Включи «Блокировать без VPN» в Android":Host.failure("Не удалось создать VPN. Проверь разрешение в настройках Android"));return;}
            generation++;
            cancelChecks();app.checkedAt=-1;
            // A stable local run resets backoff even with all external probes off.
            if(summary.stable(SystemClock.elapsedRealtime()))retries=0;
            summary.held();
            app.started=0;app.state=App.HOLD;app.changed();
            updateNotice(needsLockdown?"Включи «Блокировать без VPN» в Android":"Трафик приостановлен. Восстанавливаем VPN");
            int seconds=Math.min(30,2<<Math.min(4,retries));
            retries=Math.min(5,retries+1);
            app.ui.removeCallbacks(retry);
            if(!offline)app.ui.postDelayed(retry,seconds*1000L);
        });
    }
    // These optional checks have a lifetime independent of the UI, but never
    // outlive the session's authenticated loopback listener or the underlying link.
    private LinkCheck activeCheck;
    Diagnostics report;
    private Runnable linkDeadline;
    private boolean autoChecked;
    boolean canCheck(){
        return !closing&&!offline&&entry!=null&&!entry.p.plain&&speed!=null&&
            (app.state==App.ON||app.state==App.UNREACHABLE);
    }
    boolean checking(){return activeCheck!=null;}
    private void stopDiagnostics(){
        if(linkDeadline!=null)app.ui.removeCallbacks(linkDeadline);
        if(activeCheck!=null)activeCheck.close();
        activeCheck=null;linkDeadline=null;
    }
    private void received(Diagnostics d,Benchmark owner,Runnable update){
        if(report!=d||speed!=owner||activeCheck==null||closing)return;
        update.run();
        if(--d.pending==0){if(d.full&&d.at==0)d.at=SystemClock.elapsedRealtime();stopDiagnostics();}
        app.changed();
    }
    boolean diagnose(boolean onlyReality){
        if(!canCheck()||checking())return false;
        Benchmark owner=speed;if(owner==null)return false;
        boolean reality=Diagnostics.reality(entry.p);
        if(onlyReality&&!reality)return false;
        Diagnostics d=new Diagnostics();
        if(onlyReality&&report!=null){
            d.full=report.full;d.at=report.at;d.ipv4=report.ipv4;d.ipv6=report.ipv6;
            d.udpDone=report.udpDone;d.sample=report.sample;
        }else if(!onlyReality)d.full=true;
        if(onlyReality&&report==null){d.ipv4=d.ipv6=Diagnostics.SKIP;d.udpDone=true;}
        report=d;
        LinkCheck job=new LinkCheck(owner);
        activeCheck=job;
        linkDeadline=()->{
            if(activeCheck!=job)return;
            if(d.ipv4==Diagnostics.WAIT)d.ipv4=-1;
            if(d.ipv6==Diagnostics.WAIT)d.ipv6=-1;
            if(d.reality==Diagnostics.WAIT){d.reality=-1;d.failure=App.probeHint(new java.net.SocketTimeoutException("timeout"));}
            d.pending=0;d.udpDone=true;
            if(!onlyReality)d.at=SystemClock.elapsedRealtime();
            stopDiagnostics();app.changed();
        };
        app.ui.postDelayed(linkDeadline,onlyReality?16000:21000);
        if(reality){
            d.pending++;d.failure="";d.reality=Diagnostics.WAIT;
            String site=app.probe();
            app.probes.execute(()->{
                try{
                    long ms=job.https(site);
                    app.ui.post(()->received(d,owner,()->d.reality=ms));
                }catch(Exception e){
                    String reason=App.probeHint(e);
                    app.ui.post(()->received(d,owner,()->{d.reality=-1;d.failure=reason;}));
                }
            });
        }
        if(!onlyReality){
            autoChecked=true;
            Network link=currentNetwork==null?tuning.network:currentNetwork;
            d.pending++;
            app.probes.execute(()->{
                LinkCheck.Sample sample=job.udp(tuning.mtu,tuning.ip==2);
                app.ui.post(()->received(d,owner,()->{
                    d.sample=sample;d.udpDone=true;
                    if(tuning.adaptive&&sample!=null&&sample.mtu>0&&sample.mtu<tuning.mtu)
                        app.mtuHint.accept(link,entry.p.id,sample.mtu,SystemClock.elapsedRealtime());
                }));
            });
            for(int i=1;i<=2;i++){
                boolean v6=i==2;
                if(tuning.ip!=0&&tuning.ip!=i){
                    if(v6)d.ipv6=Diagnostics.SKIP;else d.ipv4=Diagnostics.SKIP;
                    continue;
                }
                d.pending++;
                app.probes.execute(()->{
                    long value=job.family(v6);
                    app.ui.post(()->received(d,owner,()->{if(v6)d.ipv6=value;else d.ipv4=value;}));
                });
            }
        }
        app.changed();return true;
    }
    private long checkInterval(){
        return tuning.fast&&!app.prefs.contains("checkTime")?15000L:app.interval();
    }
    private int missLimit(){
        return Tuning.number(app.prefs,"missLimit",1,4,tuning.fast?2:3);
    }
    private void cancelChecks(){
        app.ui.removeCallbacks(migrate);
        stopDiagnostics();report=null;autoChecked=false;
        ++probeSerial;
        app.ui.removeCallbacks(periodic);
        app.ui.removeCallbacks(afterChange);
        if(deadline!=null){app.ui.removeCallbacks(deadline);deadline=null;}
        if(probe!=null){probe.cancel(true);probe=null;}
    }
    private boolean monitoring(){
        return !closing&&entry!=null&&engine!=null&&
                (app.state==App.ON||app.state==App.UNREACHABLE||app.state==App.VERIFY);
    }
    // A handler may have slept through a scheduled check while the device was idle.
    void recheckIfDue(){
        if(!app.privateMode()&&monitoring()&&app.checkedAt>=0&&probe==null&&
                SystemClock.elapsedRealtime()-app.checkedAt>=checkInterval())verify(generation);
    }
    void networkChanged(boolean available){
        if(closing)return;
        offline=!available;
        summary.network(available,SystemClock.elapsedRealtime());
        speedLine="";sampleAt=0;
        app.clearMeasurements();
        app.checkedAt=-1;tried.clear();misses=0;
        app.ui.removeCallbacks(migrate);
        if(app.state==App.HOLD){
            app.ui.removeCallbacks(retry);
            if(available)app.ui.postDelayed(retry,CHANGE_MS);
            else updateNotice("Туннель удерживается. Ждём сеть");
            app.changed();return;
        }
        if(!monitoring())return;
        changedNetwork=available;
        app.journal.add(Options.Event.NETWORK_CHANGED);
        cancelChecks();
        if(available&&app.privateMode()){
            localStatus();
            scheduleMigration();
            return;
        }
        app.state=available?App.VERIFY:App.UNREACHABLE;
        updateNotice(available?"Проверяем новую сеть":"VPN включён, нет сети");
        app.changed();
        if(available)app.ui.postDelayed(afterChange,CHANGE_MS);
        // No probes on a known lost network. onAvailable resumes checks.
    }
    private void localStatus(){
        // The engine reader is monitored by stats(). This does not establish
        // remote reachability. Never invent a ping, successful TLS check or MTU.
        app.checkedAt=-1;changedNetwork=false;misses=0;
        app.state=offline?App.UNREACHABLE:App.ON;
        if(entry!=null){app.ping.remove(entry.id);app.pingHints.remove(entry.id);}
        updateNotice(offline?"VPN включён, нет сети":entry.p.plain?"VLESS без защиты":"Туннель включён");
        app.changed();
    }
    void probeSiteChanged(){
        if(closing||entry==null)return;
        cancelChecks();app.checkedAt=-1;misses=0;changedNetwork=false;tried.clear();
        if(!monitoring())return;
        if(app.privateMode()){localStatus();scheduleMigration();}
        else verify(generation);
    }
    void privacyChanged(){
        if(closing||entry==null)return;
        if(app.privateMode()&&tuning!=null&&!tuning.strict){
            // Preserve the Android descriptor and its IP/MTU choices. Only
            // promote the resolver policy of the current session.
            tuning=tuning.withStrictDns(app.prefs);
            if(monitoring()||app.state==App.STARTING)connect();
            return;
        }
        if(!monitoring())return;
        cancelChecks();
        if(app.privateMode()){localStatus();scheduleMigration();}
        else verify(generation);
    }
    private void verify(long id){verify(id,false,false);}
    private void verify(long id,boolean quiet,boolean manual){
        Engine running=engine;
        if(!current(id)||running==null||entry==null||probe!=null)return;
        if(quiet&&!monitoring())return;
        if(!manual&&app.privateMode()){if(!quiet)localStatus();return;}
        if(offline){
            app.state=App.UNREACHABLE;
            updateNotice("VPN включён, нет сети");app.changed();return;
        }
        app.ui.removeCallbacks(periodic);app.ui.removeCallbacks(afterChange);
        long seq=++probeSerial;
        String target=entry.id;
        app.tasks.remove(target);
        if(!quiet){
            app.state=App.VERIFY;
            app.ping.remove(target);app.pingHints.remove(target);
            updateNotice("Проверка соединения");
            app.changed();
        }
        // Go has a 12-second context timeout. The independent UI deadline also
        // covers a blocked reader or JNI call. Ignore all late completions.
        deadline=()->completeProbe(id,seq,running,target,-1,true,"Время ожидания ответа истекло.");
        app.ui.postDelayed(deadline,TIMEOUT_MS);
        probe=test.submit(()->{
            if(!current(id)||Thread.currentThread().isInterrupted())return;
            long t=-1;String failure=null;
            if(!manual&&app.privateMode())return;
            try{t=running.measure();}catch(Exception|LinkageError ex){failure=App.probeHint(ex);}
            long delay=t;String hint=failure;
            app.ui.post(()->completeProbe(id,seq,running,target,delay,false,hint));
        });
    }
    private void completeProbe(long id,long seq,Engine running,String target,long delay,boolean timedOut,String hint){
        if(!current(id)||seq!=probeSerial||engine!=running)return;
        ++probeSerial;
        if(deadline!=null){app.ui.removeCallbacks(deadline);deadline=null;}
        if(timedOut&&probe!=null)probe.cancel(true);
        probe=null;
        app.recordPing(target,delay,hint);
        app.checkedAt=SystemClock.elapsedRealtime();
        if(delay>=0){retries=misses=0;tried.clear();changedNetwork=false;}
        else if(!app.privateMode()&&(!seenDefault||currentNetwork!=null)&&app.prefs.getBoolean("reconnect",true)){
            if(changedNetwork){
                changedNetwork=false;connect();return;
            }
            if(++misses>=missLimit()){
                misses=0;
                if(app.prefs.getBoolean("failover",false)&&!app.busy){
                    tried.add(entry.p.id);
                    for(Vault.Entry e:app.data.entries.values())if(Shield.refuse(app,e.p)!=null)tried.add(e.p.id);
                    Vault.Entry next=alternative(app.data,entry,tried,app.ping,app.quality);
                    if(next!=null){
                        app.journal.add(Options.Event.SWITCH);
                        app.selectLive(next);entry=next;connect();return;
                    }
                    tried.clear();
                }
                connect();return;
            }
        }
        app.state=delay>=0?App.ON:App.UNREACHABLE;
        String status=delay>=0?(entry.p.plain?"VLESS без защиты":"Подключено"):"VPN включён, нет ответа";
        if(!lastNotice.equals(status))updateNotice(status);
        app.changed();
        if(app.privateMode())return;
        app.ui.postDelayed(periodic,checkInterval());
        if(delay>=0&&!autoChecked&&app.prefs.getBoolean("linkOnStart",false))diagnose(false);
    }
    boolean lockdownActive(){
        try{return Build.VERSION.SDK_INT>=29&&isLockdownEnabled();}
        catch(RuntimeException unknown){return false;}
    }
    private void stats(long id){
        if(!current(id))return;
        if(app.prefs.getBoolean("strict",false)&&!lockdownActive()){
            hold(id,true);return;
        }
        // One local health check on every tick, including with the screen off.
        // Query reset-on-read byte counters only when a consumer needs them.
        boolean interactive=true;
        try{interactive=powerManager==null||powerManager.isInteractive();}catch(RuntimeException ignored){}
        boolean notify=!offline&&interactive&&speedVisible&&app.noticeSpeed();
        String snapshot;
        try{
            if(engine==null||!engine.active()||router!=null&&!router.active()){hold(id);return;}
            // Continue checking the core while offline, but skip traffic IPC,
            // notification work and counter allocations until a link returns.
            boolean watch=interactive&&!offline&&watching();
            if(!watch)stall.clear();
            int every=counterPeriod(interactive&&app.showingTraffic,notify);
            if(offline||++sinceCounters<(watch?Math.min(every,WATCH):every)){
                if(!engine.healthy()||router!=null&&!router.healthy())hold(id);
                return;
            }
            sinceCounters=0;
            snapshot=readCounters();
            if(!engine.active()||router!=null&&!router.active()){hold(id);return;}
        }catch(RuntimeException|LinkageError ex){hold(id);return;}
        account(snapshot);
        if(notify&&current(id))app.ui.post(()->rates(id,app.rx,app.tx));
        if(interactive&&watching()&&stuck(snapshot)&&current(id))app.ui.post(()->recover(id));
    }
    // A reader can stay alive while nothing passes through it: a server that dropped the session, a
    // router that forgot it, a fault in the core. Nobody would notice that without remote checks.
    private static final int WATCH=4;
    private final Stall stall=new Stall();
    private long lastDown,lastUid=-1;
    private String link="";
    private boolean watching(){return app.state==App.ON&&app.share==null&&app.prefs.getBoolean("reconnect",true);}
    private boolean stuck(String snapshot){
        long uid=-1,packets=packets();
        try{uid=TrafficStats.getUidRxBytes(getApplicationInfo().uid);}catch(RuntimeException|LinkageError ignored){}
        // Some protocols are not counted by the core. What the process itself received counts as well.
        boolean alive=Stall.received(snapshot)||app.rx>lastDown||lastUid>=0&&uid-lastUid>1500;
        lastDown=app.rx;lastUid=uid;
        return packets>0?stall.tick(SystemClock.elapsedRealtime(),packets,8,alive):stall.tick(SystemClock.elapsedRealtime(),app.tx,300,alive);
    }
    /** What Android has put into the tunnel so far. Zero where Android does not tell it. */
    private long packets(){
        if(Build.VERSION.SDK_INT<31||fd==null)return 0;
        try{
            if(link.isEmpty()){
                java.net.NetworkInterface own=java.net.NetworkInterface.getByInetAddress(java.net.InetAddress.getByName(tuning.ip==2?ADDRESS6:ADDRESS4));
                if(own==null)return 0;
                link=own.getName();
            }
            return Math.max(0,TrafficStats.getTxPackets(link));
        }catch(java.io.IOException|RuntimeException|LinkageError unknown){return 0;}
    }
    /** The TUN stays open, so nothing leaves past the VPN while the reader is replaced. */
    private void recover(long id){
        if(!current(id)||offline||!watching()||entry==null||app.measuring.get()||checking()||probe!=null)return;
        app.journal.add(Options.Event.STALL);summary.held();
        connect();
    }
    private String readCounters(){
        String main=engine.stats();
        return router==null?main:main+router.stats();
    }
    private static long plus(long a,long b){
        return b<=0?a:a>Long.MAX_VALUE-b?Long.MAX_VALUE:a+b;
    }
    // The serial worker finishes accounting for the old reader before the next
    // reader takes its baseline. A broken row must not discard the remaining rows.
    private void account(String snapshot){
        if(snapshot==null)return;
        for(String row:snapshot.split(";")){
            boolean down=row.startsWith("proxy,downlink,");
            if(!down&&!row.startsWith("proxy,uplink,"))continue;
            try{
                long bytes=Long.parseLong(row.substring(down?"proxy,downlink,".length():"proxy,uplink,".length()));
                if(down)coreRx=plus(coreRx,bytes);
                else coreTx=plus(coreTx,bytes);
            }catch(NumberFormatException ignored){}
        }
        long rx=coreRx,tx=coreTx;
        try{
            if(rx==0&&baseRx>=0)rx=Math.max(0,TrafficStats.getUidRxBytes(getApplicationInfo().uid)-baseRx);
            if(tx==0&&baseTx>=0)tx=Math.max(0,TrafficStats.getUidTxBytes(getApplicationInfo().uid)-baseTx);
        }catch(RuntimeException ignored){}
        long down=Math.max(app.rx,plus(previousDown,rx)),up=Math.max(app.tx,plus(previousUp,tx));
        app.traffic.sample(down-app.rx,up-app.tx);
        if(!closing){app.rx=down;app.tx=up;app.flow.add(SystemClock.elapsedRealtime(),down,up);}
    }
    private void finishTunnel(String error){
        if(closing)return;
        closing=true;generation++;syncWake();endPause();
        if(app.share!=null&&app.share.paired)app.stopShare();
        if(reconnectAction!=null){reconnectAction.cancel();reconnectAction=null;}
        if(disconnect!=null){disconnect.cancel();disconnect=null;}
        if(pauseAction!=null){pauseAction.cancel();pauseAction=null;}
        if(resumeAction!=null){resumeAction.cancel();resumeAction=null;}
        cancelChecks();
        if(manager!=null){
            try{manager.unregisterNetworkCallback(networks);}catch(RuntimeException ignored){}
            manager=null;
        }
        app.ui.removeCallbacks(retry);app.listeners.remove(loaded);
        if(app.tunnel==this){app.state=App.STOPPING;app.changed();}
        test.shutdownNow();
        worker.execute(()->{
            try{stopReader(true);}catch(Exception|LinkageError ignored){}
            try{if(fd!=null)fd.close();}catch(Exception ignored){}
            fd=null;
            app.ui.post(()->{
                if(app.tunnel==this){
                    app.tunnel=null;app.kept=null;
                    app.policyKnown=app.alwaysOn=app.lockdown=false;
                    app.started=app.rx=app.tx=0;app.checkedAt=-1;app.state=App.OFF;app.lastError=error;
                    app.changed();
                }
                if(!destroyed){stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}
            });
        });
        worker.shutdown();
    }
    @Override public void onRevoke(){app.ui.post(()->finishTunnel("Android отозвал разрешение VPN"));}
    @Override public void onDestroy(){destroyed=true;finishTunnel("");super.onDestroy();}
}
