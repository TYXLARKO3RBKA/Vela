package io.vela.client;

import android.animation.ValueAnimator;
import android.app.*;
import android.content.*;
import android.content.pm.PackageInfo;
import android.content.res.Resources;
import android.net.*;
import android.os.*;
import android.view.*;
import android.widget.EditText;
import io.github.humbleui.jwm.*;
import io.github.humbleui.jwm.skija.*;
import io.github.humbleui.skija.Surface;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** The program around the interface: the window, its life, the keyboard, the tray and the start of sessions. */
public final class Desk {
    static final String VERSION="5.3.6";static final int CODE=59;
    static App app;static Main main;
    private static io.github.humbleui.jwm.Window window;
    private static final Map<Class<?>,Service> SERVICES=new HashMap<>();
    private static final Map<Integer,Line> LINES=new ConcurrentHashMap<>();
    private static int lines;
    private static float scale=1;private static int width=1,height=1;
    private static boolean shown,focused,drawing,wanted,quitting,inside;
    private static final ScheduledExecutorService CLOCK=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"vela-clock");t.setDaemon(true);return t;});
    private static final ExecutorService SIDE=Executors.newCachedThreadPool(r->{Thread t=new Thread(r,"vela-side");t.setDaemon(true);return t;});
    private static ScheduledFuture<?> alarm;private static long alarmAt=Long.MAX_VALUE;
    private static FileChannel only;
    private static String[] pending={};
    private Desk(){}

    // ---- Start -----------------------------------------------------------------
    static File folder(){
        try{File f=new File(Desk.class.getProtectionDomain().getCodeSource().getLocation().toURI());return f.isFile()?f.getParentFile():new File(".").getCanonicalFile();}
        catch(Exception e){return new File(".");}
    }
    /** Settings never lie next to the program, so an update cannot lose them. */
    static File home(){
        String own=System.getProperty("vela.home");if(own!=null)return new File(own);
        if(Session.WINDOWS){String base=System.getenv("LOCALAPPDATA");return new File(base==null?System.getProperty("user.home"):base,"Vela5");}
        String base=System.getenv("XDG_DATA_HOME");
        return new File(base==null||!base.startsWith("/")?System.getProperty("user.home")+"/.local/share":base,"vela5");
    }
    static void prepare(File home)throws IOException{
        Path p=home.toPath();
        if(p.getFileSystem().supportedFileAttributeViews().contains("posix")){
            if(!Files.exists(p))Files.createDirectories(p,PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
            Files.setPosixFilePermissions(p,PosixFilePermissions.fromString("rwx------"));
        }else Files.createDirectories(p);
        Context.home=home;android.security.keystore.KeyBox.install(new File(home,"keys"));
    }
    public static void main(String[] args)throws Exception{
        if(args.length==1&&args[0].equals(Draw.TRY)){Draw.attempt();return;}
        Session.folder=folder();prepare(home());
        if(args.length>0&&args[0].equals("--help")){System.out.println("Vela "+VERSION+"\n  vela              открыть окно\n  vela --on         подключить\n  vela --off        отключить\n  vela --toggle     переключить\n  vela --status     состояние одной строкой\n  vela --hidden     запустить без окна\n  vela --quit       закрыть Vela");return;}
        only=FileChannel.open(new File(Context.home,"lock").toPath(),StandardOpenOption.CREATE,StandardOpenOption.WRITE);
        if(only.tryLock()==null){String s=send(String.join("\n",args));if(!s.isEmpty())System.out.println(s);System.exit(s.startsWith("!")?1:0);}
        if(args.length>0&&args[0].matches("--(off|status|quit)")){System.out.println("off");return;}
        pending=args;
        io.github.humbleui.jwm.App.start(Desk::boot);
    }
    /** Everything that does not need a window. Tests start here as well. */
    static void core(Thread ui){
        Looper.main(ui);R.load();
        Resources.CONFIG.uiMode=dark()?android.content.res.Configuration.UI_MODE_NIGHT_YES:android.content.res.Configuration.UI_MODE_NIGHT_NO;
        app=new App();app.onCreate();SystemProxy.off(app);
    }
    private static boolean dark(){
        if(Session.WINDOWS)try{return Theme.isDark();}catch(Throwable e){return true;}
        try{
            java.lang.Process p=new ProcessBuilder("gsettings","get","org.gnome.desktop.interface","color-scheme").redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if(p.waitFor(700,TimeUnit.MILLISECONDS))return !new String(p.getInputStream().readAllBytes()).contains("light");p.destroyForcibly();
        }catch(Exception none){}
        return true;
    }
    private static void boot(){
        Looper.wake=Desk::plan;ValueAnimator.frame=Desk::redraw;
        ClipboardManager.read=()->{try{ClipboardEntry e=Clipboard.get(ClipboardFormat.TEXT);return e==null?null:e.getString();}catch(RuntimeException e){return null;}};
        ClipboardManager.write=s->Clipboard.set(ClipboardEntry.makePlainText(s));
        android.view.Window.host=new android.view.Window.Host(){
            public void redraw(){Desk.redraw();}
            public void changed(){io.github.humbleui.jwm.App.runOnUIThread(Desk::typing);}
            public float width(){return Desk.width;}
            public float height(){return Desk.height;}
        };
        window=io.github.humbleui.jwm.App.makeWindow();
        window.setEventListener(Desk::event);
        if(window instanceof WindowX11)((WindowX11)window).setClassHint("vela","Vela");
        window.setTitle("Vela");
        // An empty window has no picture to draw into, and the simple renderer does not survive that.
        window.setContentSize(440,880);
        boolean raster=Boolean.getBoolean("vela.raster")||!Draw.fast();
        if(!raster)try{window.setLayer(new LayerGLSkija());}catch(RuntimeException|LinkageError e){raster=true;}
        if(raster)window.setLayer(new LayerRasterSkija());
        scale=window.getScreen()==null?1:window.getScreen().getScale();
        core(Thread.currentThread());
        SharedPreferences p=place();
        var work=io.github.humbleui.jwm.App.getPrimaryScreen().getWorkArea();
        int w=Math.min(p.getInt("w",Math.round(1120*scale)),work.getWidth()),h=Math.min(p.getInt("h",Math.round(740*scale)),work.getHeight()-Math.round(40*scale));
        window.setContentSize(w,h);
        int x=p.getInt("x",work.getLeft()+(work.getWidth()-w)/2),y=p.getInt("y",work.getTop()+Math.max(0,(work.getHeight()-h)/2));
        window.setWindowPosition(Math.max(work.getLeft()-w/2,Math.min(x,work.getRight()-w/2)),Math.max(work.getTop(),Math.min(y,work.getBottom()-80)));
        size(w,h);built=form();icon();
        Tray.start();listen();Nets.start(app);SIDE.execute(Autostart::refresh);
        boolean hidden=pending.length>0&&pending[0].matches("--(hidden|on|toggle)");
        open();if(!hidden)show();
        command(pending);plan();
    }
    private static SharedPreferences place(){return app.getSharedPreferences("window",0);}
    static void size(int w,int h){
        width=Math.max(1,w);height=Math.max(1,h);
        var m=Resources.METRICS;m.density=m.scaledDensity=scale;m.densityDpi=Math.round(160*scale);m.widthPixels=width;m.heightPixels=height;
        var c=Resources.CONFIG;c.screenWidthDp=Math.round(width/scale);c.screenHeightDp=Math.round(height/scale);c.smallestScreenWidthDp=Math.min(c.screenWidthDp,c.screenHeightDp);
    }
    static void size(int w,int h,float s){scale=s;size(w,h);}

    // ---- The activity ----------------------------------------------------------
    static void open(){if(main==null)start(null);}
    private static void start(Bundle state){
        main=new Main();if(state!=null)main.setIntent(new Intent());
        main.create(state);android.widget.CompoundButton.accent=main.a.primary;main.visible(shown);main.active(shown&&focused);redraw();
    }
    static void show(){
        if(window!=null){window.setVisible(true);window.focus();}
        shown=focused=true;main.visible(true);main.active(true);android.view.Window.focusAll(true);redraw();
    }
    public static void hide(){
        if(!shown)return;
        keep();shown=focused=false;main.active(false);main.visible(false);if(window!=null)window.setVisible(false);
    }
    /** The small window. It is never remembered: a new start opens the usual one. */
    static boolean small;private static boolean floated;private static int[] before;
    static void mini(boolean on){
        if(small==on||main==null)return;
        if(on)keep();small=on;
        if(window!=null){
            var r=window.getContentRect();
            if(on)before=new int[]{r.getWidth(),r.getHeight()};
            int w=on?Math.round(Mini.WIDE*scale):before[0],h=on?Math.round(Mini.HIGH*scale):before[1];
            tiled(on,w,h);window.setContentSize(w,h);
            try{window.setZOrder(on?ZOrder.FLOATING:ZOrder.NORMAL);}catch(RuntimeException|LinkageError e){}
        }
        built=form();recreate();main.page(0);
    }
    /** Hyprland lays windows side by side and ignores the wish for a size, so it is asked in its own way. */
    private static void tiled(boolean on,int w,int h){
        if(Session.WINDOWS||System.getenv("HYPRLAND_INSTANCE_SIGNATURE")==null)return;
        long pid=ProcessHandle.current().pid();String me="pid:"+pid;
        SIDE.execute(()->{
            if(on){
                org.json.JSONObject c=mine(pid);if(c==null)return;floated=c.optBoolean("floating");
                if(!floated)hypr("setfloating",me);hypr("resizewindowpixel","exact "+w+" "+h+","+me);if(!c.optBoolean("pinned"))hypr("pin",me);
            }else{
                org.json.JSONObject c=mine(pid);if(c==null)return;if(c.optBoolean("pinned"))hypr("pin",me);
                if(floated)hypr("resizewindowpixel","exact "+w+" "+h+","+me);else hypr("settiled",me);
            }
        });
    }
    private static org.json.JSONObject mine(long pid){
        try{
            java.lang.Process p=new ProcessBuilder("hyprctl","-j","clients").redirectError(ProcessBuilder.Redirect.DISCARD).start();
            org.json.JSONArray all=new org.json.JSONArray(new String(p.getInputStream().readAllBytes(),StandardCharsets.UTF_8));
            for(int i=0;i<all.length();i++)if(all.getJSONObject(i).optLong("pid")==pid)return all.getJSONObject(i);
        }catch(IOException|RuntimeException e){}
        return null;
    }
    private static void hypr(String what,String arg){
        try{java.lang.Process p=new ProcessBuilder("hyprctl","dispatch",what,arg).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();if(!p.waitFor(2,TimeUnit.SECONDS))p.destroyForcibly();}
        catch(IOException e){}catch(InterruptedException e){Thread.currentThread().interrupt();}
    }
    private static void keep(){
        if(window==null||!shown||small)return;
        try{var r=window.getWindowRect();var c=window.getContentRect();place().edit().putInt("x",r.getLeft()).putInt("y",r.getTop()).putInt("w",c.getWidth()).putInt("h",c.getHeight()).apply();}catch(RuntimeException e){}
    }
    public static void recreate(){
        if(main==null)return;
        Bundle b=new Bundle();main.changing=true;main.save(b);Main old=main;
        for(android.view.Window w:new ArrayList<>(android.view.Window.STACK)){Dialog d=Dialog.of(w);if(d!=null)d.dismiss();}
        old.destroy();start(b);
    }
    public static void finished(){io.github.humbleui.jwm.App.runOnUIThread(Desk::quit);}
    /** Escape on the first page does nothing: a window is closed by its own button. */
    public static void back(){if(small)mini(false);}
    private static void closing(){
        if(app.state==App.OFF&&app.share==null||!app.prefs.getBoolean(Host.TRAY,true)){quit();return;}
        hide();
        if(!app.prefs.getBoolean("pcTold",false)){app.prefs.edit().putBoolean("pcTold",true).apply();notifyUser("Vela работает в фоне","VPN включён. Запусти Vela ещё раз, чтобы открыть окно");}
    }
    /** The tunnel is taken down before the program goes. */
    static void quit(){
        if(quitting)return;quitting=true;keep();
        if(app.state!=App.OFF)app.startService(new Intent(app,Tunnel.class).setAction(Tunnel.STOP));
        app.stopShare();
        Handler h=new Handler(Looper.getMainLooper());long end=SystemClock.elapsedRealtime()+15000;
        h.post(new Runnable(){public void run(){
            if(app.state!=App.OFF&&SystemClock.elapsedRealtime()<end){h.postDelayed(this,100);return;}
            if(window!=null)window.setVisible(false);
            for(Line l:LINES.values())l.close();
            app.traffic.flush();SIDE.execute(()->{Context.flush();Tray.stop();Runtime.getRuntime().halt(0);});
        }});
    }
    public static void wipe(){
        SystemProxy.off(app);for(Line l:LINES.values())l.close();Context.flush();
        try(var all=Files.walk(Context.home.toPath())){all.sorted(Comparator.reverseOrder()).forEach(p->{if(!p.equals(Context.home.toPath()))p.toFile().delete();});}catch(IOException e){}
        Runtime.getRuntime().halt(0);
    }

    // ---- Time and frames -------------------------------------------------------
    /** One alarm for the next job. Without jobs the program sleeps. */
    private static void plan(){
        synchronized(CLOCK){
            long n=Looper.getMainLooper().next();if(n<0)return;
            long at=System.nanoTime()/1000000+n;if(at>=alarmAt)return;
            if(alarm!=null)alarm.cancel(false);alarmAt=at;
            alarm=CLOCK.schedule(()->io.github.humbleui.jwm.App.runOnUIThread(Desk::turn),n,TimeUnit.MILLISECONDS);
        }
    }
    private static void turn(){
        synchronized(CLOCK){alarm=null;alarmAt=Long.MAX_VALUE;}
        Looper.getMainLooper().drain();plan();
    }
    static void redraw(){
        if(window==null||!shown||wanted)return;
        if(Thread.currentThread()!=Looper.getMainLooper().getThread()){io.github.humbleui.jwm.App.runOnUIThread(Desk::redraw);return;}
        if(drawing){inside=true;return;}
        wanted=true;window.requestFrame();
    }
    static void frame(io.github.humbleui.skija.Canvas k){
        drawing=true;
        try{
            ValueAnimator.step();android.view.Window.layoutAll(width,height);
            k.clear(0xff101418);android.view.Window.drawAll(new android.graphics.Canvas(k),width,height);
        }finally{drawing=false;}
    }
    private static void event(io.github.humbleui.jwm.Event e){
        if(e instanceof EventFrameSkija){
            wanted=inside=false;Surface s=((EventFrameSkija)e).getSurface();
            if(s.getWidth()!=width||s.getHeight()!=height)size(s.getWidth(),s.getHeight());
            frame(s.getCanvas());Draw.done();
            if(inside||ValueAnimator.busy())redraw();
        }else if(e instanceof EventWindowResize){
            EventWindowResize r=(EventWindowResize)e;size(r.getContentWidth(),r.getContentHeight());
            resized();redraw();
        }else if(e instanceof EventWindowScreenChange){
            float next=window.getScreen()==null?scale:window.getScreen().getScale();if(next!=scale){scale=next;size(width,height);recreate();}
        }else if(e instanceof EventWindowCloseRequest)closing();
        else if(e instanceof EventWindowFocusIn)focus(true);
        else if(e instanceof EventWindowFocusOut)focus(false);
        else if(e instanceof EventWindowMinimize){if(shown&&main!=null){main.active(false);main.visible(false);}}
        else if(e instanceof EventWindowRestore||e instanceof EventWindowMaximize){if(shown&&main!=null){main.visible(true);main.active(focused);redraw();}}
        else if(e instanceof EventMouseMove){
            EventMouseMove m=(EventMouseMove)e;
            if(m.isButtonDown(MouseButton.PRIMARY))android.view.Window.pointer(MotionEvent.ACTION_MOVE,m.getX(),m.getY());
            else{int c=android.view.Window.hover(m.getX(),m.getY());window.setMouseCursor(c==2?MouseCursor.IBEAM:c==1?MouseCursor.POINTING_HAND:MouseCursor.ARROW);}
        }else if(e instanceof EventMouseButton){
            EventMouseButton m=(EventMouseButton)e;
            if(m.getButton()==MouseButton.PRIMARY)android.view.Window.pointer(m.isPressed()?MotionEvent.ACTION_DOWN:MotionEvent.ACTION_UP,m.getX(),m.getY());
            else if(m.getButton()==MouseButton.SECONDARY&&m.isPressed())android.view.Window.menu(m.getX(),m.getY());
            else if(m.getButton()==MouseButton.BACK&&m.isPressed())escape();
        }else if(e instanceof EventMouseScroll){EventMouseScroll m=(EventMouseScroll)e;android.view.Window.scroll(m.getX(),m.getY(),m.getDeltaX(),m.getDeltaY());}
        else if(e instanceof EventTextInput)text(((EventTextInput)e).getText());
        else if(e instanceof EventTextInputMarked){View v=field();if(v!=null)((EditText)v).mark(((EventTextInputMarked)e).getText());}
        else if(e instanceof EventKey&&((EventKey)e).isPressed())press((EventKey)e);
    }
    private static Runnable late;private static int built=-1;
    private static int form(){var c=Resources.CONFIG;return (c.screenWidthDp<360?1:0)|(c.screenHeightDp<710?2:0)|(Deck.room()?Deck.low()?12:4:0)|(small?16:0);}
    /** Sizes in the interface are taken when it is built, so a new width builds it again, but only once. */
    private static void resized(){
        Handler h=new Handler(Looper.getMainLooper());if(late!=null)h.removeCallbacks(late);
        int now=form();
        if(built<0)built=now;if(now==built)return;
        late=()->{if(Dialog.of(android.view.Window.top())!=null){h.postDelayed(late,700);return;}built=now;recreate();};h.postDelayed(late,350);
    }
    private static void focus(boolean on){
        if(focused==on||main==null||!shown){focused=on;return;}
        focused=on;main.active(on);android.view.Window.focusAll(on);redraw();
    }

    // ---- Keyboard --------------------------------------------------------------
    private static View field(){android.view.Window t=android.view.Window.top();View v=t==null?null:t.focus();return v instanceof EditText?v:null;}
    private static void typing(){if(window!=null)window.setTextInputEnabled(field()!=null);}
    private static void text(String s){
        if(s==null||s.isEmpty()||s.charAt(0)<32||s.charAt(0)==127)return;
        View v=field();if(v!=null)v.onText(s);
    }
    static void escape(){
        android.view.Window t=android.view.Window.top();if(t==null)return;
        Dialog d=Dialog.of(t);if(d!=null)d.onBackPressed();else main.onBackPressed();
    }
    private static final Map<Key,Integer> KEYS=new EnumMap<>(Key.class);
    static{
        KEYS.put(Key.LEFT,KeyEvent.KEYCODE_DPAD_LEFT);KEYS.put(Key.RIGHT,KeyEvent.KEYCODE_DPAD_RIGHT);KEYS.put(Key.UP,KeyEvent.KEYCODE_DPAD_UP);KEYS.put(Key.DOWN,KeyEvent.KEYCODE_DPAD_DOWN);
        KEYS.put(Key.TAB,KeyEvent.KEYCODE_TAB);KEYS.put(Key.ENTER,KeyEvent.KEYCODE_ENTER);KEYS.put(Key.SPACE,KeyEvent.KEYCODE_SPACE);KEYS.put(Key.BACKSPACE,KeyEvent.KEYCODE_DEL);KEYS.put(Key.DELETE,KeyEvent.KEYCODE_FORWARD_DEL);
        KEYS.put(Key.HOME,KeyEvent.KEYCODE_MOVE_HOME);KEYS.put(Key.END,KeyEvent.KEYCODE_MOVE_END);KEYS.put(Key.PAGE_UP,KeyEvent.KEYCODE_PAGE_UP);KEYS.put(Key.PAGE_DOWN,KeyEvent.KEYCODE_PAGE_DOWN);
        KEYS.put(Key.A,KeyEvent.KEYCODE_A);KEYS.put(Key.C,KeyEvent.KEYCODE_C);KEYS.put(Key.V,KeyEvent.KEYCODE_V);KEYS.put(Key.X,KeyEvent.KEYCODE_X);KEYS.put(Key.Z,KeyEvent.KEYCODE_Z);
    }
    private static void press(EventKey e){
        boolean ctrl=e.isModifierDown(KeyModifier.CONTROL),shift=e.isModifierDown(KeyModifier.SHIFT);Key k=e.getKey();
        if(k==Key.ESCAPE){escape();return;}
        if(shortcut(k,ctrl,shift))return;
        if(field()==null&&(k==Key.PAGE_UP||k==Key.PAGE_DOWN||k==Key.HOME||k==Key.END)){
            float page=k==Key.HOME||k==Key.END?1e6f:height*.6f;android.view.Window.scroll(width/2f,height/2f,0,k==Key.PAGE_UP||k==Key.HOME?page:-page);return;
        }
        Integer code=KEYS.get(k);if(code!=null)key(new KeyEvent(code,ctrl,shift));
    }
    static void key(KeyEvent e){
        android.view.Window t=android.view.Window.top();if(t==null)return;
        if(Dialog.of(t)==null)main.dispatchKeyEvent(e);else t.key(e);
    }
    private static boolean shortcut(Key k,boolean ctrl,boolean shift){
        if(!ctrl||main==null)return false;
        if(k==Key.Q){quit();return true;}
        if(k==Key.W){closing();return true;}
        if(Dialog.of(android.view.Window.top())!=null)return false;
        if(k==Key.V&&field()==null){main.paste();return true;}
        if(k==Key.ENTER){toggle();return true;}
        int n=List.of(Key.DIGIT1,Key.DIGIT2,Key.DIGIT3).indexOf(k);if(n>=0){main.page(n);return true;}
        return false;
    }

    // ---- What the interface asks from the system -------------------------------
    static Line line(int number){return LINES.get(number);}
    static Benchmark port(Tunnel t){for(Line l:LINES.values())if(l.alive()&&l.active()&&l.test()!=null)return l.test();return null;}
    public static ParcelFileDescriptor establish(VpnService.Builder b)throws Exception{
        int n;synchronized(LINES){n=++lines;}
        try{Line l=Host.tun(app)?new TunLine(app,n,b):new ProxyLine(app,n,b);LINES.clear();LINES.put(n,l);return new ParcelFileDescriptor(l);}
        catch(TunLine.Refused e){Host.failure=e.getMessage();throw e;}
    }
    public static void service(Context c,Intent i){
        new Handler(Looper.getMainLooper()).post(()->{
            Service s=SERVICES.get(i.target());
            if(s==null)try{s=(Service)i.target().getDeclaredConstructor().newInstance();SERVICES.put(i.target(),s);s.onCreate();}catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
            s.onStartCommand(i,0,1);
        });
    }
    public static void ended(Service s){if(SERVICES.remove(s.getClass(),s))s.onDestroy();}
    public static void open(Intent i){
        if(i.target()==Main.class){if(main!=null){show();main.newIntent(i);}return;}
        if(Intent.ACTION_VIEW.equals(i.getAction())&&i.getData()!=null&&i.getData().toString().startsWith("https://")){browse(i.getData().toString());return;}
        if(Intent.ACTION_SEND.equals(i.getAction())){
            String s=i.getStringExtra(Intent.EXTRA_TEXT);if(s!=null){ClipboardManager.write.accept(s);app.message("Скопировано");return;}
        }
        throw new ActivityNotFoundException();
    }
    static void browse(String url){
        SIDE.execute(()->{try{
            (Session.WINDOWS?new ProcessBuilder("rundll32","url.dll,FileProtocolHandler",url):new ProcessBuilder("xdg-open",url)).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        }catch(IOException e){app.ui.post(()->app.message("Не удалось открыть браузер"));}});
    }
    public static void ask(Intent i,Consumer<Uri> answer){
        boolean save=Intent.ACTION_CREATE_DOCUMENT.equals(i.getAction());String name=i.getStringExtra(Intent.EXTRA_TITLE),type=String.valueOf(i.getType());
        SIDE.execute(()->{File f=null;try{f=choose(save,name==null?"":name,type);}catch(Exception e){app.ui.post(()->app.message("Не удалось открыть выбор файла"));}
            File got=f;app.ui.post(()->answer.accept(got==null?null:Uri.fromFile(got)));});
    }
    private static File choose(boolean save,String name,String type)throws Exception{
        List<String> cmd=null;
        if(!Session.WINDOWS){
            String start=System.getProperty("user.home")+"/";
            if(new File("/usr/bin/zenity").canExecute()){
                cmd=new ArrayList<>(List.of("/usr/bin/zenity","--file-selection","--filename="+start+name));
                if(save){cmd.add("--save");}
                if(type.startsWith("image/"))cmd.add("--file-filter=*.png *.jpg *.jpeg *.webp *.gif *.bmp");else if(type.startsWith("video/"))cmd.add("--file-filter=*.mp4 *.m4v *.mov");
            }else if(new File("/usr/bin/kdialog").canExecute())cmd=new ArrayList<>(List.of("/usr/bin/kdialog",save?"--getsavefilename":"--getopenfilename",start+name));
        }
        if(cmd!=null){
            java.lang.Process p=new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            String s=new String(p.getInputStream().readAllBytes(),StandardCharsets.UTF_8).replaceAll("[\r\n]+$","");
            return p.waitFor()==0&&!s.isEmpty()?new File(s):null;
        }
        java.awt.FileDialog d=new java.awt.FileDialog((java.awt.Frame)null,"Vela",save?java.awt.FileDialog.SAVE:java.awt.FileDialog.LOAD);
        d.setFile(name);d.setAlwaysOnTop(true);d.setVisible(true);String f=d.getFile();File out=f==null?null:new File(d.getDirectory(),f);d.dispose();return out;
    }
    public static PackageInfo about(){PackageInfo p=new PackageInfo();p.packageName="io.vela.client";p.versionName=VERSION;p.code=CODE;return p;}

    /** Process name → title. Programs with a menu entry come first, then what runs now. */
    public static Map<String,String> programs(){
        Map<String,String> out=new LinkedHashMap<>();
        if(!Session.WINDOWS)for(String dir:new String[]{"/usr/share/applications","/usr/local/share/applications",System.getProperty("user.home")+"/.local/share/applications","/var/lib/flatpak/exports/share/applications"}){
            File[] all=new File(dir).listFiles((d,n)->n.endsWith(".desktop"));if(all!=null)for(File f:all)entry(f,out);
        }
        String me=ProcessHandle.current().info().user().orElse("");
        ProcessHandle.allProcesses().filter(p->p.info().user().orElse("-").equals(me)).forEach(p->p.info().command().ifPresent(c->{String n=new File(c.replace('\\','/')).getName();if(!n.isEmpty()&&!n.matches("(?i)javaw?(\\.exe)?|sing-box.*|xray.*"))out.putIfAbsent(n,n.replaceFirst("(?i)\\.exe$",""));}));
        return out;
    }
    private static void entry(File f,Map<String,String> out){
        String name=null,exec=null;boolean section=false;
        try{for(String s:Files.readAllLines(f.toPath())){
            if(s.startsWith("["))section=s.equals("[Desktop Entry]");
            if(!section)continue;
            if(s.startsWith("Name=")&&name==null)name=s.substring(5);if(s.startsWith("Name[ru]="))name=s.substring(9);
            if(s.startsWith("Exec=")&&exec==null)exec=s.substring(5);if(s.equals("NoDisplay=true")||s.equals("Terminal=true"))return;
        }}catch(IOException|RuntimeException e){return;}
        if(name==null||exec==null)return;
        for(String w:exec.replace("\"","").split("\\s+")){
            if(w.contains("=")||w.equals("env"))continue;
            File bin=w.startsWith("/")?new File(w):null;if(bin==null)for(String d:new String[]{"/usr/bin/","/usr/local/bin/"})if(new File(d+w).exists()){bin=new File(d+w);break;}
            try{if(bin!=null)out.putIfAbsent(bin.getCanonicalFile().getName(),name);}catch(IOException e){}
            return;
        }
    }

    // ---- Tray, notifications, commands -----------------------------------------
    static void icon(){
        if(window==null)return;
        try(InputStream in=Desk.class.getResourceAsStream("/res/"+Resources.NAMES.get(Launcher.ICONS[Launcher.index(app)])+(Session.WINDOWS?".ico":".png"))){
            if(in==null)return;
            if(Session.WINDOWS){File f=new File(app.getCacheDir(),"window.ico");Files.write(f.toPath(),in.readAllBytes());window.setIcon(f);}
            else if(window instanceof WindowX11){
                android.graphics.Bitmap b=android.graphics.Bitmap.createScaledBitmap(android.graphics.BitmapFactory.decodeStream(in,null,null),128,128,true);
                int[] px=new int[128*128];b.getPixels(px,0,128,0,0,128,128);ByteBuffer raw=ByteBuffer.allocate(px.length*4).order(java.nio.ByteOrder.LITTLE_ENDIAN);raw.asIntBuffer().put(px);
                ((WindowX11)window).setIconData(128,128,raw.array());
            }
        }catch(IOException|RuntimeException|LinkageError e){}
    }
    static void state(){Tray.update();}
    /** The session notice lives in the tray. Everything else is shown once by the system. */
    public static void notice(int id,Notification n){
        if(id==Tunnel.NOTICE){Tray.notice(n);return;}
        if(n!=null)notifyUser(n.title,n.text);
    }
    static void notifyUser(String title,String text){
        if(Session.WINDOWS){Tray.balloon(title,text);return;}
        SIDE.execute(()->{try{new ProcessBuilder("notify-send","-a","Vela","--",title,text).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();}catch(IOException none){}});
    }
    static void toggle(){
        if(main==null)return;
        if(shown){main.newIntent(new Intent().setAction(Quick.ACTION));return;}
        if(app.state==App.PAUSED){if(app.tunnel!=null)app.tunnel.resume();}
        else if(app.state!=App.OFF)app.startService(new Intent(app,Tunnel.class).setAction(Tunnel.STOP));
        else begin(100);
    }
    /** Without a window there is nobody to ask, so only a ready and protected server starts. Otherwise the window opens. */
    private static void begin(int tries){
        if(app.state!=App.OFF)return;
        if(app.busy&&tries>0){new Handler(Looper.getMainLooper()).postDelayed(()->begin(tries-1),100);return;}
        Vault.Entry e=app.data.current();
        if(app.busy||app.locked||app.share!=null||e==null||e.p.plain||e.p.blocked||app.data.needsChoice()){show();toggle();return;}
        app.startService(new Intent(app,Tunnel.class).setAction(Tunnel.START));
    }
    static String command(String[] a){
        if(a.length==0||a[0].isEmpty())return "";
        switch(a[0]){
            case "--status":return Quick.status(app,true)+(app.state==App.OFF&&!app.lastError.isEmpty()?" · "+app.lastError+(TunLine.last.isEmpty()?"":" ["+TunLine.last+"]"):"")+(app.data.current()==null||app.privateMode()?"":" · "+app.data.current().name());
            case "--quit":quit();return "";
            case "--on":if(!Quick.active(app))toggle();return "";
            case "--off":if(Quick.active(app)||app.state==App.PAUSED)app.startService(new Intent(app,Tunnel.class).setAction(Tunnel.STOP));return "";
            case "--toggle":toggle();return "";
            case "--hidden":return "";
            default:
                if(a[0].startsWith("--"))return "! Неизвестная команда. Список: vela --help";
                String s=a[0];
                // A link from the browser only opens a question. The user sees the server and decides.
                if(s.length()<20000&&s.matches("(?s)[a-z0-9]{2,12}://.*")&&!s.startsWith("file:")&&!s.startsWith("http:")){show();main.whenUnlocked(()->main.offer(s));return "";}
                return "! Это не ссылка на сервер или подписку";
        }
    }
    /** A file socket. Where the system has none, a local port with a password that only this user can read. */
    private static Path door(){return new File(Context.home,"door").toPath();}
    private static Path note(){return new File(Context.home,"door.txt").toPath();}
    private static void listen(){
        try{
            Files.deleteIfExists(door());Files.deleteIfExists(note());ServerSocketChannel s;String word="";
            try{s=ServerSocketChannel.open(StandardProtocolFamily.UNIX);s.bind(UnixDomainSocketAddress.of(door()));}
            catch(IOException|UnsupportedOperationException none){
                byte[] raw=new byte[24];new java.security.SecureRandom().nextBytes(raw);word=Base64.getUrlEncoder().encodeToString(raw);
                s=ServerSocketChannel.open();s.bind(new InetSocketAddress(InetAddress.getByName(Bridge.HOST),0));
                Files.writeString(note(),((InetSocketAddress)s.getLocalAddress()).getPort()+" "+word);
            }
            ServerSocketChannel open=s;String key=word;
            Thread t=new Thread(()->{while(true)try(SocketChannel c=open.accept()){
                // One silent program must not close the door for the others.
                ScheduledFuture<?> late=CLOCK.schedule(()->{try{c.close();}catch(IOException e){}},8,TimeUnit.SECONDS);
                try{
                    String text=new String(Channels.newInputStream(c).readNBytes(32768),StandardCharsets.UTF_8);
                    if(!key.isEmpty()){
                        if(!text.startsWith(key+"\n")){c.close();continue;}
                        text=text.substring(key.length()+1);
                    }
                    String job=text;CompletableFuture<String> answer=new CompletableFuture<>();
                    io.github.humbleui.jwm.App.runOnUIThread(()->{try{if(job.isEmpty())show();answer.complete(command(job.split("\n")));}catch(RuntimeException e){answer.complete("!");}});
                    c.write(ByteBuffer.wrap(answer.get(5,TimeUnit.SECONDS).getBytes(StandardCharsets.UTF_8)));
                }finally{late.cancel(false);}
            }catch(ClosedChannelException e){if(!open.isOpen())return;}catch(Exception e){}},"vela-door");t.setDaemon(true);t.start();
        }catch(IOException|UnsupportedOperationException e){}
    }
    private static String send(String text){
        try{
            SocketAddress to;String key="";boolean port=Files.exists(note());
            if(port){String[] f=Files.readString(note()).split(" ");to=new InetSocketAddress(InetAddress.getByName(Bridge.HOST),Integer.parseInt(f[0]));key=f[1]+"\n";}else to=UnixDomainSocketAddress.of(door());
            try(SocketChannel c=port?SocketChannel.open():SocketChannel.open(StandardProtocolFamily.UNIX)){
                c.connect(to);c.write(ByteBuffer.wrap((key+text).getBytes(StandardCharsets.UTF_8)));c.shutdownOutput();
                return new String(Channels.newInputStream(c).readAllBytes(),StandardCharsets.UTF_8);
            }
        }catch(IOException|RuntimeException e){return "! Vela уже запущена, но не отвечает";}
    }
}
