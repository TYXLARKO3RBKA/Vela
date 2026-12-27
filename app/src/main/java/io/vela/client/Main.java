package io.vela.client;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.net.VpnService;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class Main extends Design {
    private static final int VPN_REQUEST=67,NOTIFY=68;
    private LinearLayout body,rows,topBar;
    private ScrollView scroll;
    private TextView freshness;
    private Welcome welcome;
    private Power power,refreshKey,pingKey,floating;
    private LinearLayout serverPage,settingsPage,nav;
    private final String[] tabs={"Подключение","Серверы","Настройки"};
    private final String[] signs={"power","server","gear"};
    private final int[] offsets=new int[3];
    private int tab;
    private boolean notificationsEnabled,noticeHintShown;
    private FrameLayout stage;
    private TextView banner;
    private final Runnable hide=()->closeBanner();
    private void closeBanner(){
        banner.animate().cancel();banner.animate().translationY(-d(90)).alpha(0).setDuration(a.ms(200))
            .withEndAction(()->banner.setVisibility(View.GONE)).start();
    }
    void showBanner(String msg){
        banner.removeCallbacks(hide);banner.animate().cancel();banner.setText(tr(msg));
        banner.setVisibility(View.VISIBLE);banner.setAlpha(0f);banner.setTranslationY(-d(80));
        banner.animate().alpha(1).translationY(0).setDuration(a.ms(320))
            .setInterpolator(new android.view.animation.PathInterpolator(.16f,.8f,.17f,1f)).start();
        banner.postDelayed(hide,4400+a.ms(320));
    }
    @Override public void onSaveInstanceState(Bundle out){out.putInt("tab",tab);super.onSaveInstanceState(out);}
    @Override public void onBackPressed(){if(arranging)stopArranging(false);else if(tab!=0)page(0);else super.onBackPressed();}
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN&&fx!=null&&!sealed&&!app.lite()&&!arranging){
            int kind=Effects.choice(app.prefs,Effects.TOUCH);
            if(kind>0){int[] at=new int[2];fx.getLocationInWindow(at);fx.touched(kind,e.getX()-at[0],e.getY()-at[1]);}
        }
        return super.dispatchTouchEvent(e);
    }
    private int fxState=-1;
    /** Celebrates a new connection and shakes the button when it is lost. */
    private void react(int state){
        int before=fxState;fxState=state;
        if(before<0||before==state||!resumed||sealed||app.lite()||tab!=0||power==null||fx==null)return;
        if(state==App.ON&&before!=App.UNREACHABLE&&before!=App.HOLD){
            int[] p=new int[2],q=new int[2];power.getLocationInWindow(p);fx.getLocationInWindow(q);float z=power.getParent() instanceof View?((View)power.getParent()).getScaleX():1;
            fx.connected(Effects.choice(app.prefs,Effects.CONNECT),p[0]-q[0]+power.getWidth()*z/2,p[1]-q[1]+power.getHeight()*z/2);
        }else if((state==App.HOLD||state==App.UNREACHABLE)&&Effects.choice(app.prefs,Effects.CONNECT)!=0)Effects.shake(a,power);
    }
    @Override void settings(){page(2);}
    @Override void refreshPrivacyUi(){
        invalidateSettings();
        if(welcome!=null)welcome.invalidate();
    }
    private boolean focused,saving;
    private Snowfall snow;
    private void syncSnow(){
        if(snow==null)return;
        boolean allowed=!app.lite()&&android.animation.ValueAnimator.areAnimatorsEnabled();
        int level=Snowfall.level(app.prefs.getInt(Snowfall.KEY,Snowfall.WINTER),java.util.Calendar.getInstance().get(java.util.Calendar.MONTH));
        snow.update(allowed?level:Snowfall.OFF,resumed&&focused&&!sealed&&!saving);
    }
    private Backdrop back;
    private LivePaper movie;
    private Effects fx;
    @Override void paperChanged(){
        if(isDestroyed())return;
        if(movie!=null){movie.update(LivePaper.NONE);movie.shade(LivePaper.shade(app.prefs));}
        buildPage();shownState=-1;display();syncClip();
    }
    @Override Backdrop backdrop(){return back;}
    private void syncBack(){
        if(back==null)return;
        int mode=app.lite()?Backdrop.OFF:Backdrop.mode(app.prefs);
        back.speed(Backdrop.speed(app.prefs));back.quiet(tab!=0);
        boolean go=resumed&&focused&&!sealed&&!saving&&android.animation.ValueAnimator.areAnimatorsEnabled();
        back.show(mode,go);
        // A dialog only holds the video. It is released when Vela leaves the screen.
        if(movie!=null)movie.update(mode!=Backdrop.MOVIE||sealed||!started?LivePaper.NONE:go?LivePaper.RUN:LivePaper.HOLD);
        if(mode!=Backdrop.PHOTO)dropPhoto();else if(resumed&&!sealed)readPhoto();
    }
    private final BroadcastReceiver battery=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){powerMode();}
    };
    void powerMode(){
        PowerManager manager=getSystemService(PowerManager.class);
        saving=manager!=null&&manager.isPowerSaveMode();
        syncClip();
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);focused=focus;syncClip();
    }
    void syncClip(){
        syncSnow();syncBack();
        app.showingTraffic=resumed&&!sealed&&(tab==0&&(element("stats")||element("graph"))||back!=null&&back.traffic());
        scheduleClock();
        if(welcome==null)return;
        int scene=app.prefs.getInt("scene",0);
        boolean visible=resumed&&!sealed&&tab==0&&element("landscape");
        if(visible&&scene==Daylight.STILL)readWall();
        boolean motion=visible&&focused&&!saving;
        welcome.allowMotion(motion);
        boolean play=motion&&scene==Daylight.VIDEO;
        if(play!=(welcome.movie!=null))welcome.play(play);
    }
    @Override void sceneChanged(){
        if(welcome!=null)welcome.play(false);
        if(app.prefs.getInt("scene",0)!=Daylight.STILL)dropWall();
        syncClip();wallChanged();
    }
    @Override void wallChanged(){if(welcome!=null)welcome.invalidate();}
    @Override void applyHome(){
        HomeStyle style=new HomeStyle(a,app.prefs);
        if(welcome!=null)welcome.restyle(style);
        if(power!=null)power.restyle(style);
        invalidateSettings();
        app.message("Главный экран обновлён");
    }
    @Override void changedStyle(){
        syncSnow();syncBack();
        if(graph!=null)graph.applySettings();
        floating.setVisibility(tab==1&&app.prefs.getBoolean("floating",true)?View.VISIBLE:View.GONE);
    }
    private void drawNav(){
        nav.removeAllViews();
        for(int i=0;i<3;i++){
            boolean active=i==tab;int n=i;
            LinearLayout link=col();link.setGravity(CENTER);
            LinearLayout pill=row();pill.setGravity(CENTER);
            pill.setBackground(a.ripple(active?a.soft:Color.TRANSPARENT,22));
            add(pill,a.icon(signs[i],active?a.primary:a.muted,23),26,27);
            add(link,pill,63,33);space(link,3);
            TextView word=label(tabs[i],12,active?a.primary:a.muted,active);word.setGravity(CENTER);fit(word,10,12);
            add(link,word,F,18);link.setSelected(active);action(link,tabs[i],()->page(n));add(nav,link,0,F,1);
        }
    }
    private void invalidateSettings(){
        if(settingsPage==null)return;
        settingsPage.removeAllViews();
        if(tab==2)settingsPage(settingsPage);
    }
    void page(int next){
        if(arranging&&next!=0)stopArranging(false);
        int old=tab;offsets[old]=scroll.getScrollY();tab=next;
        if(tab==2&&settingsPage.getChildCount()==0)settingsPage(settingsPage);
        if(tab==1&&rendered!=null)ensureServers();
        if(tab==0&&rendered!=null)tick();
        boolean focus=minimal()&&tab==0;
        topBar.setVisibility(focus?View.GONE:View.VISIBLE);
        nav.setVisibility(focus?View.GONE:View.VISIBLE);
        scroll.setFillViewport(focus);
        LinearLayout content=tab==0?body:tab==1?serverPage:settingsPage;
        scroll.removeAllViews();scroll.addView(content,F,W);drawNav();changedStyle();syncClip();
        if(old==1&&next!=1&&(!slices.isEmpty()||app.lite()))resetServers();
        if(old==2&&next!=2&&app.lite())settingsPage.removeAllViews();
        scroll.post(()->{if(tab==next){scroll.scrollTo(0,offsets[next]);updateSlices();}});
        if(old!=next){
            int kind=app.lite()?0:Effects.choice(app.prefs,Effects.PAGES);float from=scroll.getWidth()*(next*2+1)/6f,below=offsets[next]+scroll.getHeight();
            // The circle needs the new page to be measured first.
            if(kind==4){Effects.enter(a,content,5,0,0,0);content.post(()->{if(tab==next)Effects.enter(a,content,4,0,from,below);});}
            else Effects.enter(a,content,kind,next>old?1:-1,0,0);
        }
    }
    boolean simple(){return app.prefs.getBoolean("simple",false);}
    boolean minimal(){return app.prefs.getBoolean("minimal",false);}
    @Override boolean minimalMode(){return minimal();}
    boolean element(String name){
        if(minimal()||app.lite()&&(name.equals("landscape")||name.equals("graph")))return false;
        Map<String,Board.Spot> free=layout();
        if(free!=null)return name.equals("actions")?free.get("refresh").shown||free.get("ping").shown:free.get(name).shown;
        return configured(name);
    }
    private boolean configured(String name){
        return app.prefs.getBoolean((simple()?"easy.":"full.")+name,name.equals("landscape")||!simple());
    }
    private void freeHiddenViews(){
        if(tab!=1&&serverPage!=null)resetServers();
        if(tab!=2&&settingsPage!=null)settingsPage.removeAllViews();
    }
    @Override public void onTrimMemory(int level){
        super.onTrimMemory(level);
        if(level>=TRIM_MEMORY_RUNNING_LOW)freeHiddenViews();
    }
    @Override void applyLite(){
        syncSnow();
        if(app.lite()){dropWall();freeHiddenViews();}
        if(app.tunnel!=null)app.tunnel.noticeOptions();
        buildPage();shownState=-1;display();
        syncClip();
    }
    // Own layout of the home screen. While it is being edited, the draft is shown instead of the saved one.
    private boolean arranging;
    private Map<String,Board.Spot> draft;
    private String chosen;
    private Board board;
    private LinearLayout tools;
    private TextView toolName,toolSize;
    private SeekBar toolBar;
    private LinearLayout toolLine,toolAdd;
    private String boardKey(){return (simple()?"easy.":"full.")+"board";}
    private String layoutText="";private Map<String,Board.Spot> layoutRead;
    private Map<String,Board.Spot> layout(){
        if(minimal())return null;
        if(arranging)return draft;
        String text=app.prefs.getString(boardKey(),"");
        if(!text.equals(layoutText)){layoutText=text;layoutRead=Board.read(text);}
        return layoutRead;
    }
    @Override void arrange(){
        if(arranging)return;
        if(minimal()){app.message("Выбери простой или полный режим");return;}
        if(app.locked||app.data.entries.isEmpty()){app.message("Сначала добавь сервер");return;}
        if(tab!=0)page(0);
        Map<String,Board.Spot> saved=layout();
        if(saved!=null){startArranging(saved);return;}
        // The first time the blocks start from where they stand now.
        scroll.post(()->{if(!arranging&&tab==0&&!isDestroyed())startArranging(measured());});
    }
    private final Map<String,View> blocks=new HashMap<>();
    /** The usual layout turned into coordinates. */
    private Map<String,Board.Spot> measured(){
        Map<String,Board.Spot> out=new LinkedHashMap<>();
        float width=Math.max(1,body.getWidth()-body.getPaddingLeft()-body.getPaddingRight());int low=0;boolean late=false;
        for(String key:Board.KEYS){
            View v=blocks.get(key);boolean seen=v!=null&&v.getParent()!=null&&v.getWidth()>0;
            if(!seen){out.put(key,new Board.Spot(500,0,100,key.equals("graph")&&element("graph")));late|=key.equals("graph");continue;}
            int x=v.getWidth()/2-body.getPaddingLeft(),y=-body.getPaddingTop();
            for(View p=v;p!=null&&p!=body;p=p.getParent() instanceof View?(View)p.getParent():null){x+=p.getLeft();y+=p.getTop();}
            y=Math.round(y/(d(100)/100f));low=Math.max(low,y+Math.round(v.getHeight()/(d(100)/100f)));
            out.put(key,new Board.Spot(Board.limit(Math.round(x/width*1000),0,1000),Math.max(0,y),100,true));
        }
        // The graph appears only after the first traffic, so its place is below everything.
        for(Map.Entry<String,Board.Spot> e:out.entrySet())if(!e.getValue().shown||late&&e.getKey().equals("graph"))e.getValue().y=low+12;
        return out;
    }
    private void startArranging(Map<String,Board.Spot> from){
        draft=Board.read(Board.write(from));if(draft==null)return;
        arranging=true;chosen="power";topBar.setVisibility(View.GONE);nav.setVisibility(View.GONE);
        buildTools();redraw();
        app.message("Двигай блоки пальцем. За кружок в углу меняется размер.");
    }
    private void stopArranging(boolean save){
        if(!arranging)return;
        if(save)app.prefs.edit().putString(boardKey(),Board.write(draft)).apply();
        arranging=false;draft=null;tools.setVisibility(View.GONE);tools.removeAllViews();
        topBar.setVisibility(View.VISIBLE);nav.setVisibility(View.VISIBLE);
        invalidateSettings();redraw();if(save)app.message("Расположение сохранено");
    }
    private void redraw(){buildPage();shownState=-1;display();syncClip();}
    private void buildTools(){
        tools.removeAllViews();pad(tools,14,10,14,12);tools.setVisibility(View.VISIBLE);
        LinearLayout head=row();toolName=label("",16,a.ink,true);toolName.setGravity(MID);add(head,toolName,0,40,1);
        toolSize=label("",14,a.primary,true);toolSize.setGravity(CENTER);add(head,toolSize,54,40);
        TextView hide=label("Скрыть",14,a.primary,true);hide.setGravity(CENTER);hide.setBackground(a.ripple(a.tint,20));
        action(hide,"Скрыть блок",()->{if(chosen!=null&&!chosen.equals("power")){draft.get(chosen).shown=false;chosen=null;redraw();}});
        add(head,hide,84,38);fill(tools,head);toolLine=head;
        toolBar=new SeekBar(this);toolBar.setContentDescription(tr("Размер блока"));
        toolBar.setOnSeekBarChangeListener(new Design.Slider(){
            public void onProgressChanged(SeekBar b,int v,boolean user){if(user&&chosen!=null&&board!=null){board.resize(chosen,Board.least(chosen)+v);showTool();}}
            public void onStopTrackingTouch(SeekBar b){if(arranging)showHidden();}
        });
        add(tools,toolBar,F,40);
        toolAdd=row();fill(tools,toolAdd);
        LinearLayout ready=row();
        for(int i=0;i<Board.PRESETS.length;i++){
            int n=i;TextView t=label(Board.PRESETS[i],13,a.primary,true);t.setGravity(CENTER);fit(t,9,13);pad(t,4,0,4,0);t.setBackground(a.ripple(a.tint,18));
            action(t,null,()->{draft=Board.preset(n,naturalSizes());chosen="power";redraw();scroll.scrollTo(0,0);});
            if(i>0)space(ready,5);add(ready,t,0,40,1);
        }
        space(tools,8);fill(tools,ready);space(tools,9);
        LinearLayout end=row();
        add(end,button("Как было",null,false,()->{app.prefs.edit().remove(boardKey()).apply();stopArranging(false);}),0,48,1);space(end,7);
        add(end,button("Отмена",null,false,()->stopArranging(false)),0,48,1);space(end,7);
        add(end,button("Готово",null,true,()->stopArranging(true)),0,48,1.15f);fill(tools,end);
    }
    private Map<String,Integer> naturalSizes(){
        Map<String,Integer> m=new HashMap<>();
        if(board!=null)for(String key:Board.KEYS){View v=board.block(key);if(v!=null&&v.getMeasuredHeight()>0)m.put(key,Math.round(v.getMeasuredHeight()/(d(100)/100f)));}
        return m;
    }
    /** The panel follows the selected block. */
    private void showTool(){
        if(!arranging||board==null)return;
        boolean some=chosen!=null&&board.block(chosen)!=null;
        toolName.setText(tr(some?Board.name(chosen):"Нажми на блок, чтобы выбрать"));
        toolSize.setText(some?draft.get(chosen).size+"%":"");
        toolLine.getChildAt(2).setVisibility(some&&!chosen.equals("power")?View.VISIBLE:View.GONE);
        toolBar.setVisibility(some?View.VISIBLE:View.GONE);
        if(some){
            toolBar.setMax(Board.most(chosen)-Board.least(chosen));toolBar.setProgress(draft.get(chosen).size-Board.least(chosen));
            toolBar.setContentDescription(tr("Размер блока"));
        }
    }
    private void showHidden(){
        toolAdd.removeAllViews();int n=0;
        if(board!=null&&board.tight()){
            TextView t=label("Раздвинуть",13,a.onPrimary,true);t.setGravity(CENTER);fit(t,9,13);pad(t,5,0,5,0);t.setBackground(a.ripple(a.primary,18));
            action(t,"Раздвинуть блоки",()->board.spread());add(toolAdd,t,0,38,1);n++;
        }
        for(String key:Board.KEYS){
            if(draft.get(key).shown||board==null||board.block(key)==null)continue;
            TextView t=label("+ "+tr(Board.SHORT[Arrays.asList(Board.KEYS).indexOf(key)]),13,a.ink,true);t.setGravity(CENTER);fit(t,9,13);pad(t,5,0,5,0);t.setBackground(a.ripple(a.soft,18));
            action(t,Board.name(key),()->{draft.get(key).shown=true;chosen=key;redraw();});
            if(n++>0)space(toolAdd,5);add(toolAdd,t,0,38,1);if(n==4)break;
        }
    }
    private final Runnable follow=new Runnable(){
        /** Scrolls while a block is held near the edge of the screen. */
        public void run(){
            if(!arranging||board==null||!board.dragging())return;
            int top=scroll.getScrollY(),step=0;
            if(board.activeBottom()>top+scroll.getHeight()-d(26))step=d(9);else if(board.activeTop()<top+d(4)&&top>0)step=-d(9);
            if(step!=0)scroll.scrollBy(0,step);
            board.postDelayed(this,32);
        }
    };
    /** The same blocks as in the usual layout, each one separate. */
    private void buildBoard(boolean compact){
        board=new Board(this,a,layout());
        LinearLayout notes=col();hint=text("",14,a.bad,false);noteBox();fill(notes,hint);news=col();fill(notes,news);
        board.notice(notes);
        if(welcome!=null)board.put("landscape",welcome,F,compact?128:147);
        refreshKey=new Power(a,"refresh");pingKey=new Power(a,"ping");power=new Power(a);
        action(refreshKey,"Обновить подписку",this::refresh);
        action(pingKey,"Проверить пинг",()->{if(app.data.hasUsable())measureAll();else addPanel();});
        action(power,null,this::primaryAction);power.editBadge(()->homeEditor(2));
        int side=getResources().getConfiguration().screenWidthDp<360?59:71,word=papered()?a.ink:a.primary;
        for(int i=0;i<2;i++){
            LinearLayout key=col();key.setGravity(CENTER);add(key,i==0?refreshKey:pingKey,side,side);
            add(key,label(i==0?"Обновить":"Пинг",12,word,true),W,20);board.put(i==0?"refresh":"ping",key,W,W);
        }
        board.put("power",power,226,simple()?(compact?215:285):(compact?174:211));
        title=stateTitle();board.put("status",title,F,35);
        // The line under the server comes and goes, so its place is always kept.
        LinearLayout place=col();place.setGravity(Gravity.CENTER_HORIZONTAL);add(place,chip(),W,40);
        freshness=label("",12,a.muted,false);freshness.setGravity(CENTER);action(freshness,"Диагностика сети",this::diagnostics);
        add(place,freshness,W,20);freshness.setVisibility(View.GONE);board.put("server",place,W,60);
        if(app.data.current()!=null)board.put("stats",statsCard(),F,W);
        board.put("list",simple()&&app.data.current()!=null?changeButton():shortcutCard(),F,simple()&&app.data.current()!=null?52:W);
        if(app.data.current()!=null&&!app.lite()&&(element("graph")||arranging)){
            graph=new Charts.Speed(this);action(graph,"Тест скорости",this::speedMenu);board.put("graph",graph,F,74);
            if(arranging){Rate.example(graph.series);graph.setVisibility(View.VISIBLE);}
        }
        add(body,board,F,W);
        if(arranging){
            board.edit(chosen,()->{
                chosen=board.active;showTool();
                if(board.dragging()){board.removeCallbacks(follow);board.post(follow);}else showHidden();
            });
            chosen=board.active;showTool();showHidden();board.post(()->{if(arranging)showHidden();});
        }
        news();
    }
    void applyLayout(){
        offsets[0]=offsets[2]=0;
        invalidateSettings();
        buildPage();shownState=-1;display();page(0);
    }
    boolean launchPending;
    boolean canLaunch(){
        Vault.Entry e=app.data.current();
        return (simple()||app.prefs.getBoolean("launchBoth",false))&&app.state==App.OFF&&!app.locked&&!app.busy&&!sealed&&e!=null&&!e.p.plain&&!e.p.blocked
            &&e.id.equals(app.prefs.getString("launchEntry",""))&&e.p.id.equals(app.prefs.getString("launchProfile",""));
    }
    void modePanel(){
        Sheet s=new Sheet("Режим Vela");
        boolean light=simple();
        if(minimal()){
            s.item("server","Серверы","Выбрать или добавить сервер",()->page(1));
            s.item("gear","Настройки","Интерфейс и подключение",this::settings);
        }
        s.note("У каждого режима своя компоновка. Маршруты, DNS и защита сохраняются.");
        s.item("power","Одна кнопка","Удерживай кнопку, чтобы открыть меню",a.primary,minimal()?"check":null,()->{
            app.prefs.edit().putBoolean("minimal",true).apply();applyLayout();
        });
        s.item("power","Простой","Одна кнопка и выбранный сервер",a.primary,!minimal()&&light?"check":null,()->{
            app.prefs.edit().putBoolean("minimal",false).putBoolean("simple",true).apply();applyLayout();
        });
        s.item("apps","Полный","Статистика, пинг и быстрые действия",a.primary,!minimal()&&!light?"check":null,()->{
            app.prefs.edit().putBoolean("minimal",false).putBoolean("simple",false).apply();applyLayout();
        });
        if(!minimal()){
            s.item("edit","Двигать блоки","Поставь каждую кнопку куда удобно",this::arrange);
            s.item("palette","Настроить экран",light?"Простой":"Полный",this::layoutPanel);
        }
        if(app.lite())s.item("moon","Живой фон","Скрыт в лёгком режиме",this::memoryPanel);
        else s.item("moon","Живой фон","Горы по времени · видео",this::scenePanel);
        s.item("refresh","Восстановление связи","Повтор подключения и резерв",this::preferences);
        launchOptions(s);
        s.show();
    }
    void launchOptions(Sheet s){
        {
            Vault.Entry e=app.data.current();
            boolean enabled=!app.prefs.getString("launchEntry","").isEmpty();
            s.group("При запуске Android-приложения");
            if(enabled){
                boolean match=e!=null&&e.id.equals(app.prefs.getString("launchEntry",""))&&e.p.id.equals(app.prefs.getString("launchProfile",""));
                s.item("close","Выключить автоподключение",match?e.name():"Профиль изменён · приостановлено",()->{
                    app.prefs.edit().remove("launchEntry").remove("launchProfile").apply();modePanel();
                });
            }else if(e!=null&&!e.p.plain&&!e.p.blocked){
                s.item("bolt","Включить автоподключение",e.name(),()->{
                    Sheet ask=new Sheet("Автоподключение");
                    ask.note(e.name()+"\n"+e.p.host+" · "+e.p.protocol);
                    ask.note("При новом запуске Vela с иконки после разблокировки будет запрошено подключение. Во всех режимах, пока выбран этот профиль.");
                    ask.submit("Включить",()->{
                        if(app.data.current()!=e||e.p.plain||e.p.blocked){app.message("Профиль изменён");return;}
                        app.prefs.edit().putBoolean("launchBoth",true).putString("launchEntry",e.id).putString("launchProfile",e.p.id).apply();modePanel();
                    });ask.show();
                });
            }else s.note("Для автоподключения выбери защищённый сервер.");
        }
    }
    void layoutPanel(){
        Sheet s=new Sheet("Настроить экран");
        String prefix=simple()?"easy.":"full.";
        String[] keys={"landscape","actions","stats","graph"};
        String[] labels={"Горы и часы","Обновить и проверить пинг","Пинг и трафик","График скорости"};
        Switch[] switches=new Switch[keys.length];
        s.group(simple()?"Простой":"Полный");
        boolean own=layout()!=null;
        if(own)s.note("Сейчас включено твоё расположение. Показать или скрыть блоки можно в редакторе.");
        s.item("edit","Двигать блоки","Поставь каждую кнопку куда удобно",this::arrange);
        if(own)s.item("refresh","Обычное расположение","Блоки снова встанут по порядку",()->{app.prefs.edit().remove(boardKey()).apply();applyLayout();});
        for(int i=0;i<keys.length&&!own;i++){
            Switch sw=switches[i]=new Switch(this);sw.setText(tr(labels[i]));sw.setTextColor(a.ink);
            sw.setTextSize(16);sw.setChecked(configured(keys[i]));pad(sw,8,0,8,0);add(s.body,sw,F,50);
        }
        if(app.lite())s.note("Горы и график появятся после выхода из лёгкого режима.");
        s.group("Форма кнопки");
        String[] names={"Цветок","Круг","Квадрат"};
        int[] shape={app.prefs.getInt(prefix+"shape",0)};
        LinearLayout row=row();TextView[] buttons=new TextView[3];
        Runnable paint=()->{
            for(int i=0;i<3;i++){
                TextView t=buttons[i];boolean on=shape[0]==i;
                t.setSelected(on);t.setBackground(a.ripple(on?a.primary:a.tint,23));t.setTextColor(on?a.onPrimary:a.ink);
            }
        };
        for(int i=0;i<3;i++){
            int k=i;TextView t=buttons[i]=label(names[i],15,a.ink,true);t.setGravity(CENTER);
            action(t,null,()->{shape[0]=k;paint.run();});if(i>0)space(row,5);add(row,t,0,46,1);
        }
        paint.run();fill(s.body,row);
        s.submit("Сохранить",()->{
            SharedPreferences.Editor edit=app.prefs.edit().putInt(prefix+"shape",shape[0]);
            for(int i=0;i<keys.length&&!own;i++)edit.putBoolean(prefix+keys[i],switches[i].isChecked());
            edit.apply();applyLayout();
        });
        s.item("refresh","Вернуть исходный вид","Только этот режим",()->{
            SharedPreferences.Editor edit=app.prefs.edit().remove(prefix+"shape");
            for(String key:keys)edit.remove(prefix+key);
            edit.remove(boardKey()).apply();applyLayout();
        });
        s.show();
    }
    void refresh(){
        if(!app.importable())return;
        if(app.data.feedNames.isEmpty()){addPanel();return;}
        if(app.data.feedNames.size()==1){loadSubscription(app.data.feedNames.keySet().iterator().next());return;}
        Sheet p=new Sheet("Обновить подписку");
        for(Map.Entry<String,String> feed:app.data.feedNames.entrySet())
            p.item("refresh",feed.getValue(),Vault.Group.host(feed.getKey()),()->loadSubscription(feed.getKey()));
        p.show();
    }
    private void heroButtons(boolean compact){
        LinearLayout line=row();line.setGravity(CENTER);
        refreshKey=new Power(a,"refresh");pingKey=new Power(a,"ping");power=new Power(a);
        action(refreshKey,"Обновить подписку",this::refresh);
        action(pingKey,"Проверить пинг",()->{if(app.data.hasUsable())measureAll();else addPanel();});
        action(power,null,this::primaryAction);
        if(minimal()){
            power.setOnLongClickListener(v->{modePanel();return true;});
            add(line,power,F,F);add(body,line,F,compact?228:286);return;
        }
        power.editBadge(()->homeEditor(2));
        int side=getResources().getConfiguration().screenWidthDp<360?59:71;
        LinearLayout left=col(),right=col();left.setGravity(CENTER);right.setGravity(CENTER);
        add(left,refreshKey,side,side);add(right,pingKey,side,side);
        int word=papered()?a.ink:a.primary;
        add(left,label("Обновить",12,word,true),W,20);
        add(right,label("Пинг",12,word,true),W,20);
        if(element("actions")){
            add(line,left,side,W);add(line,power,0,F,1);add(line,right,side,W);blocks.put("refresh",left);blocks.put("ping",right);
        }else add(line,power,F,F);
        blocks.put("power",power);
        add(body,line,F,simple()?(compact?215:285):(compact?174:211));
    }
    private TextView title,subtitle,valuePing,rx,tx,hint,checkAll,quick;
    private LinearLayout serverChip;
    private boolean entered;
    private Vault.Data rendered;
    private boolean wasLocked,wasBusy;
    private int shownState=-1;
    private final Map<String,TextView> delays=new HashMap<>();
    private final Set<String> collapsed=new HashSet<>();
    private final Runnable observer=this::display;
    private LinearLayout news;
    private String newsKey="";
    private int newsPhase;
    private final Runnable newsObserver=()->{
        news();
        if(newsPhase!=app.updates.phase){newsPhase=app.updates.phase;invalidateSettings();}
    };
    /** One card on the home screen: a question, a new version or the state of its download. */
    private void news(){
        if(news==null)return;
        Updates u=app.updates;Ota.Release r=u.release;
        if(u.phase==Updates.CHECKING&&r!=null)return; // The daily check must not make the card blink.
        boolean known=u.configured()&&r!=null&&(u.phase==Updates.LOADING||u.phase==Updates.READY||(u.phase==Updates.FOUND||u.phase==Updates.FAILED)&&!u.dismissed());
        boolean ask=!known&&u.configured()&&app.state==App.ON&&u.daily()==Updates.UNASKED;
        int percent=u.phase==Updates.LOADING&&r!=null?(int)(100*u.done/r.size):0;
        String key=known?r.code+" "+u.phase+" "+percent:ask?"ask":"";
        if(key.equals(newsKey))return;
        newsKey=key;news.removeAllViews();
        if(key.isEmpty())return;
        space(news,14);
        LinearLayout card=row();card.setBackground(known?a.ripple(a.tint,23):a.round(a.tint,23));pad(card,16,13,known?8:16,13);
        View icon=a.icon("down",a.primary,22);icon.setBackground(a.round(a.card,22));
        LinearLayout words=col();
        if(known){
            add(card,icon,44,44);space(card,12);
            fill(words,label("Vela "+r.version,16,a.ink,true));space(words,3);
            fill(words,label(u.phase==Updates.LOADING?tr("Скачиваю")+" · "+percent+"%":u.phase==Updates.READY?"Скачана. Нажми, чтобы установить":
                u.phase==Updates.FAILED?"Загрузка прервалась. Нажми, чтобы продолжить":"Вышла новая версия. Нажми, чтобы обновить",13,a.muted,false));
            add(card,words,0,W,1);
            if(u.phase==Updates.FOUND||u.phase==Updates.FAILED)add(card,circle("close","Скрыть",a.muted,android.graphics.Color.TRANSPARENT,u::dismiss),44,44);
            action(card,"Обновление Vela",this::updateCenter);
        }else{
            fill(words,text("Сообщать о новых версиях Vela?",16,a.ink,true));space(words,4);
            fill(words,text("Раз в день и только через VPN. Сайт обновлений не увидит твой IP-адрес.",13,a.muted,false));space(words,12);
            LinearLayout choice=row();
            add(choice,button("Да",null,true,()->{u.daily(true);u.auto();}),0,46,1);space(choice,10);
            add(choice,button("Не надо",null,false,()->u.daily(false)),0,46,1);fill(words,choice);
            add(card,words,0,W,1);
        }
        fill(news,card);
    }
    private final Runnable clock=new Runnable(){
        public void run(){tick();scheduleClock();}
    };
    long clockDelay(){
        if(!resumed||sealed||tab!=0||rendered==null)return 0;
        if(app.started!=0)return 1000;
        return element("landscape")?60000-System.currentTimeMillis()%60000:0;
    }
    private void scheduleClock(){
        app.ui.removeCallbacks(clock);
        long delay=clockDelay();
        if(delay>0)app.ui.postDelayed(clock,delay);
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        // The wallpaper lies outside the padded root, so it also covers the system bar areas.
        FrameLayout shell=new FrameLayout(this),root=new FrameLayout(this);shell.setBackgroundColor(a.bg);
        back=new Backdrop(a,app.prefs);shell.addView(back,F,F);
        movie=new LivePaper(this,a.bg,()->{
            app.prefs.edit().putInt(Backdrop.MODE,Backdrop.OFF).apply();app.message("Не удалось показать живые обои");paperChanged();
        });
        movie.shade(LivePaper.shade(app.prefs));shell.addView(movie,F,F);shell.addView(root,F,F);
        noCapture(root,true);
        root.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        root.setOnApplyWindowInsetsListener((v,in)->{
            if(Build.VERSION.SDK_INT>=30){
                Insets inset=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(inset.left,inset.top,inset.right,inset.bottom);
            }else v.setPadding(in.getSystemWindowInsetLeft(),in.getSystemWindowInsetTop(),in.getSystemWindowInsetRight(),in.getSystemWindowInsetBottom());
            return in;
        });
        LinearLayout page=new LinearLayout(this) {
            @Override protected void onMeasure(int ws,int hs){
                super.onMeasure(MeasureSpec.makeMeasureSpec(Math.min(d(590),MeasureSpec.getSize(ws)),MeasureSpec.EXACTLY),hs);
            }
        };
        page.setOrientation(LinearLayout.VERTICAL);
        snow=new Snowfall(a);root.addView(snow,F,F);
        root.addView(page,new FrameLayout.LayoutParams(F,F,Gravity.CENTER_HORIZONTAL));
        LinearLayout bar=topBar=row();pad(bar,21,0,17,0);
        add(bar,a.icon("logo",a.primary,29),30,36);space(bar,9);
        TextView logo=label("Vela",27,a.ink,true);logo.setTypeface(Typeface.create(Typeface.DEFAULT,900,false));logo.setLetterSpacing(-.04f);add(bar,logo,W,W);spring(bar);
        add(bar,circle("palette","Режим Vela",a.primary,a.card,this::modePanel),44,44);space(bar,6);
        add(bar,circle("shield","Защита при обрыве",a.primary,a.card,this::guardPanel),44,44);space(bar,6);
        add(bar,circle("plus","Добавить",a.onPrimary,a.primary,this::addPanel),44,44);
        add(page,bar,F,65);
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        scroll.setOnScrollChangeListener((v,x,y,ox,oy)->updateSlices());
        scroll.addOnLayoutChangeListener((v,l,t,r,bottom,ol,ot,or,ob)->{
            if(!slices.isEmpty())v.post(fillViewport);
        });
        body=col();pad(body,16,4,16,24);serverPage=col();pad(serverPage,16,2,16,98);
        serverPage.addOnLayoutChangeListener((v,l,t,r,bottom,ol,ot,or,ob)->{
            if(!slices.isEmpty())v.post(fillViewport);
        });
        notificationsEnabled=Tunnel.notificationsAllowed(this);
        settingsPage=col();pad(settingsPage,19,4,19,22);
        stage=new FrameLayout(this);stage.addView(scroll,F,F);add(page,stage,F,0,1);
        floating=new Power(a,"float");action(floating,"Подключить",this::primaryAction);floating.setElevation(d(6));
        FrameLayout.LayoutParams floatBox=new FrameLayout.LayoutParams(d(80),d(80),Gravity.END|Gravity.BOTTOM);
        floatBox.setMargins(0,0,d(12),d(8));stage.addView(floating,floatBox);
        nav=row();nav.setBackground(a.round(a.card,28));pad(nav,5,6,5,5);add(page,nav,F,72);
        banner=text("",15,a.onPrimary,true);banner.setBackground(a.round(a.primary,23));pad(banner,19,15,19,15);
        banner.setGravity(CENTER);banner.setElevation(d(12));banner.setVisibility(View.GONE);
        banner.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        tools=col();tools.setBackground(a.round(a.card,28));tools.setVisibility(View.GONE);add(page,tools,F,W);
        fx=new Effects(a);shell.addView(fx,F,F);
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(F,W,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        bp.setMargins(d(14),d(10),d(14),0);root.addView(banner,bp);action(banner,"Закрыть уведомление",this::closeBanner);
        tab=b==null?0:Math.min(2,Math.max(0,b.getInt("tab",0)));page(tab);
        protectWindows(getWindow());
        launchPending=b==null&&(simple()||app.prefs.getBoolean("launchBoth",false))&&Intent.ACTION_MAIN.equals(getIntent().getAction())&&getIntent().hasCategory(Intent.CATEGORY_LAUNCHER);
        setContentView(shell);lock();if(b==null)readAction(getIntent());root.requestApplyInsets();root.post(()->status(getWindow()));
    }
    boolean requested,resumed,openExpiry,started;
    void readAction(Intent i){
        openExpiry=i!=null&&"io.vela.EXPIRY".equals(i.getAction())&&Expiry.enabled(app);
        requested=Quick.consume(app,i);
    }
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);launchPending=false;readAction(i);afterUnlock();}
    @Override void afterUnlock(){
        syncClip();tick();
        if(openExpiry&&resumed&&!sealed&&!app.busy){
            openExpiry=false;if(!app.locked)expiryPanel();return;
        }
        if(launchPending&&resumed&&!sealed&&!app.busy){
            launchPending=false;
            if(!requested&&canLaunch()){connect();return;}
        }
        if(resumed&&requested&&!sealed&&!app.busy){
            requested=false;
            if(app.state==App.OFF&&app.data.current()!=null&&app.data.current().p.plain)serverMenu(app.data.current());
            else primaryAction();
        }
    }
    @Override protected void onPause(){resumed=false;syncClip();super.onPause();}
    @Override protected void onStart(){
        super.onStart();started=true;app.banner=this::showBanner;app.review=this::reviewFeed;
        if(app.pendingMessage!=null){showBanner(app.pendingMessage);app.pendingMessage=null;}
        IntentFilter filter=new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(battery,filter,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(battery,filter);
        powerMode();app.listeners.add(observer);app.updates.listeners.add(newsObserver);display();
    }
    @Override protected void onResume(){
        super.onResume();resumed=true;unlock();afterUnlock();if(Expiry.enabled(app))Expiry.sync(app);
        boolean allowed=Tunnel.notificationsAllowed(this);
        if(allowed!=notificationsEnabled&&settingsPage!=null){
            notificationsEnabled=allowed;
            invalidateSettings();
        }
        if(app.tunnel!=null){
            app.tunnel.refreshPolicy();app.tunnel.restoreNotice();app.tunnel.recheckIfDue();app.tunnel.resumeIfDue();
            if(power!=null)updateHero();
        }
    }
    @Override protected void onStop(){
        started=false;if(movie!=null)movie.update(LivePaper.NONE);if(fx!=null)fx.clear();
        unregisterReceiver(battery);dropWall();dropPhoto();freeHiddenViews();lock();app.banner=null;app.review=null;banner.removeCallbacks(hide);app.listeners.remove(observer);app.updates.listeners.remove(newsObserver);app.ui.removeCallbacks(clock);super.onStop();
    }
    private boolean chooseStable;
    private void connect(){chooseStable=false;connect(false);}
    private void connect(boolean manual){
        chooseStable=manual;
        if(!app.editable())return;
        if(Tuning.only(app.prefs)&&Tuning.appList(app.prefs).isEmpty()){
            app.message("Выбери приложения для VPN");exclusions(true);return;
        }
        if(app.data.needsChoice()){
            if(!app.data.hasUsable()){addPanel();return;}
            page(1);
            return;
        }
        if(app.data.current()==null){addPanel();return;}
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED
                &&!app.prefs.getBoolean("notified",false)){
            app.prefs.edit().putBoolean("notified",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFY);return;
        }
        prepare();
    }
    private void prepare(){
        try{
            Intent i=VpnService.prepare(this);
            if(i!=null)startActivityForResult(i,VPN_REQUEST);else start();
        }catch(Exception e){app.message("Не удалось запросить доступ к VPN");}
    }
    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] result){
        super.onRequestPermissionsResult(code,perms,result);if(code==NOTIFY)prepare();
    }
    @Override protected void onActivityResult(int request,int result,Intent i){
        super.onActivityResult(request,result,i);
        if(request==VPN_REQUEST){
            if(result==RESULT_OK)start();else app.message("Без разрешения Android подключение невозможно");
        }
    }
    private void start(){
        if(!app.editable()||app.data.current()==null)return;
        try{
            if(chooseStable){
                chooseStable=false;
                Vault.Entry best=app.preferred(SystemClock.elapsedRealtime());
                if(best!=null&&best!=app.data.current()){
                    app.selectLive(best);app.message(tr("Автовыбор")+" · "+best.name());
                }
            }
            app.state=App.STARTING;app.lastError="";app.changed();
            startForegroundService(new Intent(this,Tunnel.class).setAction(Tunnel.START));
            if(!noticeHintShown&&!Tunnel.notificationsAllowed(this)){
                noticeHintShown=true;
                app.message("Для кнопки «Отключить» в шторке открой «Настройки» → «Работа в фоне» и разреши уведомления.");
            }
        }catch(RuntimeException ex){app.state=App.OFF;app.lastError="Android не разрешил запуск VPN";app.changed();}
    }
    private void stop(){
        if(app.tunnel!=null)app.tunnel.refreshPolicy();
        if(app.alwaysOn){guardPanel();return;}
        if(app.state!=App.STOPPING)startService(new Intent(this,Tunnel.class).setAction(Tunnel.STOP));
    }
    private void primaryAction(){
        if(app.locked){app.load();app.changed();return;}
        // Loading a subscription through the VPN must not delay a disconnect.
        if(app.busy&&app.state==App.OFF)return;
        if(app.state==App.OFF&&app.share!=null){sharePanel();return;}
        if(app.state==App.PAUSED&&app.tunnel!=null){app.tunnel.resume();return;}
        if(app.state==App.OFF)connect(true);else stop();
    }
    private void select(Vault.Entry e){
        if(app.busy)return;
        if(e.p.blocked||e.id.equals(app.data.selected)){serverMenu(e);return;}
        if(app.state==App.OFF){
            Runnable choose=()->app.update(copy->{copy.choose(e.id);return "";},()->{if(simple())page(0);});
            if(app.data.needsChoice()||e.p.plain){
                Sheet confirm=new Sheet("Выбрать сервер?");
                confirm.note(e.name()+"\n"+e.p.host+"  ·  "+e.p.port+"\n"+e.p.protocol+"  ·  "+e.p.transport);
                if(!e.source.isEmpty())confirm.note("Подписка · "+android.net.Uri.parse(e.source).getHost());
                if(e.p.plain)confirm.note(Profile.PLAIN_WARNING);
                confirm.submit(e.p.plain?"Выбрать без защиты":"Выбрать",choose);confirm.show();
            }else choose.run();
            return;
        }
        if(app.state==App.STOPPING)return;
        Sheet p=new Sheet("Сменить сервер?");
        p.note("Переключиться на «"+e.name()+"»? На время смены сервера передача данных через VPN приостановится. Туннель останется открытым.");
        if(e.p.plain)p.note(Profile.PLAIN_WARNING);
        p.submit("Переключиться",()->{
            Tunnel t=app.tunnel;
            if(t==null||!t.switchTo(e.id))app.message("Подожди завершения подключения");
        });p.show();
    }
    private void measureAll(){
        if(!app.tasks.isEmpty()){
            app.cancelPings();app.changed();return;
        }
        List<Vault.Entry> group=new ArrayList<>(app.data.entries.values());
        if(app.state!=App.OFF&&app.data.current()!=null){group.remove(app.data.current());checkOne(app.data.current());}
        group.removeIf(e->e.p.plain);
        app.check(group);
    }
    private void fastest(){
        Vault.Entry best=null;
        long ms=Long.MAX_VALUE;
        for(Vault.Entry e:app.data.entries.values()){
            if(e.p.blocked||e.p.plain)continue;
            Long t=app.ping.get(e.id);
            if(t==null||t<0)continue;
            long score=app.quality.score(e.id,t);
            if(score<ms){ms=score;best=e;}
        }
        if(best==null)app.message("Нет успешных измерений");
        else if(best==app.data.current())app.message("Уже выбран лучший по истории проверок");
        else select(best);
    }
    // Once, after the first connection: only then does Vela appear in the Android VPN list.
    private void offerLockdown(){
        if(!resumed||sealed||app.busy||app.state!=App.ON||app.tunnel==null||!sheets.isEmpty()
                ||app.prefs.getBoolean("lockdownOffer",false))return;
        app.tunnel.refreshPolicy();
        if(app.lockdown)return;
        app.prefs.edit().putBoolean("lockdownOffer",true).apply();
        Sheet s=new Sheet("Включи блокировку без VPN");
        s.note("Если Android остановит Vela, трафик пойдёт напрямую и сайты увидят твой IP. Системная блокировка это предотвращает.");
        s.note("Открой системные настройки VPN, нажми на шестерёнку рядом с Vela и включи «Постоянный VPN» и «Блокировать соединения без VPN».");
        if(!app.guard()&&(Tuning.only(app.prefs)||!Tuning.appList(app.prefs).isEmpty()))
            s.note("Приложения, которые работают мимо VPN, при такой блокировке останутся без интернета.");
        s.item("info","Подробнее","Защита при обрыве",this::guardPanel);
        s.submit("Открыть настройки VPN",()->{
            try{startActivity(new Intent(android.provider.Settings.ACTION_VPN_SETTINGS));}
            catch(RuntimeException e){app.message("Найди VPN в системных настройках Android");}
        });
        s.show();
    }
    private void display(){
        wipeClip();
        if(app.state==App.ON&&!app.prefs.getBoolean("lockdownOffer",false))app.ui.post(this::offerLockdown);
        if(requested||launchPending||openExpiry)app.ui.post(this::afterUnlock);
        if(rendered!=app.data||wasLocked!=app.locked||wasBusy!=app.busy&&app.data.current()==null){
            rendered=app.data;wasLocked=app.locked;wasBusy=app.busy;
            buildPage();shownState=-1;
        }
        if(shownState!=app.state||wasBusy!=app.busy||app.state==App.OFF) {
            shownState=app.state;wasBusy=app.busy;updateHero();
        }
        boolean pending=!app.tasks.isEmpty()||app.state==App.VERIFY;
        refreshKey.show(app.busy?App.STARTING:App.OFF,tr("Обновить подписку"),!app.busy);
        pingKey.show(pending?App.STARTING:App.OFF,tr(pending?"Остановить проверку":"Проверить пинг"),!app.busy&&app.state!=App.VERIFY);
        if(tab==1)ensureServers();
        news();if(resumed&&!sealed)app.updates.auto();
        tick();scheduleClock();
    }
    private void ensureServers(){
        if(serverPage.getChildCount()==0){
            if(!app.locked&&!app.data.entries.isEmpty())buildServers(serverPage);
            else{space(serverPage,14);add(serverPage,button("Добавить сервер","plus",true,this::addPanel),F,56);}
        }
        updateServerStats();
    }
    private void updateServerStats(){
        boolean pending=!app.tasks.isEmpty()||app.state==App.VERIFY;
        if(checkAll!=null){
            boolean cancel=!app.tasks.isEmpty();
            checkAll.setText(tr(cancel?"Остановить":pending?"Проверка…":"Проверить все"));
            checkAll.setEnabled(cancel||!pending);checkAll.setAlpha(pending&&!cancel?.6f:1);
        }
        if(quick!=null)quick.setVisibility(!pending&&app.ping.values().stream().anyMatch(x->x>=0)?View.VISIBLE:View.GONE);
        for(Map.Entry<String,TextView> e:delays.entrySet()){
            String id=e.getKey();TextView t=e.getValue();
            String delay=app.delay(id);
            if(id.equals(app.data.selected)&&app.state==App.VERIFY)delay="…";
            if(!delay.contentEquals(t.getText()))t.setText(delay);
            Long ms=app.ping.get(id);
            t.setTextColor(ms==null||app.tasks.containsKey(id)?a.muted:ms<0?a.bad:ms<200?a.good:a.muted);
        }
    }
    Charts.Speed graph;
    void atlas(){
        Sheet s=new Sheet("Карта серверов");
        Map<String,List<Vault.Entry>> places=new TreeMap<>();
        for(Vault.Entry e:app.data.entries.values())places.computeIfAbsent(Charts.country(e.name()),k->new ArrayList<>()).add(e);
        add(s.body,new Charts.MapView(this,places.keySet()),F,165);
        s.note("Страна по флагу или коду в названии. Адреса серверов остаются на устройстве.");
        for(String code:places.keySet()){
            List<Vault.Entry> group=places.get(code);
            String name=code.isEmpty()?tr("Без страны"):new Locale("",code).getDisplayCountry(app.prefs.getBoolean("en",false)?Locale.ENGLISH:new Locale("ru"));
            s.item("globe",name,""+group.size(),()->{
                Sheet list=new Sheet(name);
                for(Vault.Entry e:group)list.item("server",e.name(),e.p.protocol,()->select(e));
                list.show();
            });
        }
        s.show();
    }
    private int displayedWeather=-1;
    private long renderedRx=-1,renderedTx=-1;
    private boolean renderedEnglish;
    private void tick(){
        if(rendered==null||tab!=0||sealed)return;
        if(graph!=null&&!arranging)graph.sample();
        if(resumed&&welcome!=null&&app.prefs.getInt("scene",0)==Daylight.CYCLE){
            app.weather.refresh(app);
            int sky=app.weather.current();
            if(sky!=displayedWeather){displayedWeather=sky;welcome.invalidate();}
        }
        if(welcome!=null)welcome.refreshClock();
        Vault.Entry current=app.data.current();
        boolean running=app.started!=0;
        String name=current!=null?current.name():app.busy?"Загрузка…":
                app.data.needsChoice()&&app.data.hasUsable()?"Выбрать сервер":"Добавить сервер";
        if(current==null)name=tr(name);
        String sub=running?app.elapsed()+"   ·   "+name:name;
        if(app.locked)sub="Повторить";
        if(!sub.contentEquals(subtitle.getText()))subtitle.setText(tr(sub));
        if(freshness!=null){
            boolean show=app.checkedAt>=0&&(app.state==App.ON||app.state==App.UNREACHABLE);
            boolean local=app.state==App.ON&&!show&&app.privateMode();
            freshness.setVisibility(show||local?View.VISIBLE:View.GONE);
            if(local){
                String line=tr("Интернет не проверялся · Диагностика ›");
                if(!line.contentEquals(freshness.getText()))freshness.setText(line);
            }
            if(show){
                long sec=Math.max(0,(SystemClock.elapsedRealtime()-app.checkedAt)/1000);
                String ago=sec<2?"только что":sec<60?sec+" с назад":sec<3600?sec/60+" мин назад":sec/3600+" ч назад";
                String line=(app.state==App.ON?"Проверено · ":"Нет ответа · ")+ago;
                if(app.prefs.getBoolean("en",false))line=(app.state==App.ON?"Checked · ":"No response · ")+(sec<2?"just now":sec<60?sec+" s ago":sec/60+" min ago");
                line+="   ·   "+tr("Диагностика")+"  ›";
                if(!line.contentEquals(freshness.getText()))freshness.setText(line);
            }
        }
        if(valuePing!=null){
            String delay=app.state==App.VERIFY?"…":app.delay(app.data.selected);
            if(!delay.contentEquals(valuePing.getText()))valuePing.setText(delay);
            boolean english=app.prefs.getBoolean("en",false);
            long down=app.rx,up=app.tx;
            if(down!=renderedRx||renderedEnglish!=english){
                rx.setText(App.bytes(down,english));renderedRx=down;
            }
            if(up!=renderedTx||renderedEnglish!=english){
                tx.setText(App.bytes(up,english));renderedTx=up;
            }
            renderedEnglish=english;
        }
    }
    private void updateHero(){
        int state=app.state;react(state);
        boolean off=state==App.OFF, online=state==App.ON, failed=state==App.UNREACHABLE;
        String[] statuses={"Не подключено","Подключение…","Проверка…","Подключено","Нет ответа","Отключение…","Трафик приостановлен","Пауза"};
        String status=app.locked?"Нет доступа":app.busy&&app.data.current()==null?"Загрузка…":statuses[state];
        if(online&&app.tunnel!=null&&app.checkedAt<0&&app.privateMode())status="Туннель включён";
        boolean choose=off&&!app.busy&&!app.locked&&app.data.needsChoice();
        if(off&&app.share!=null)status="Прокси · VPN выключен";
        if(choose)status=app.data.hasUsable()?"Сервер не выбран":"Нет доступных серверов";
        if(!tr(status).contentEquals(title.getText())){
            if(title.length()>0&&title.isShown())easeInto(title,0);
            title.setText(tr(status));
        }
        title.setTextColor(failed&&!papered()?a.bad:online&&!papered()?a.primary:a.ink);
        String btn=app.locked?"Повторить":app.busy?"Сохранение…":off?(app.data.current()==null?"Добавить сервер":"Подключить"):
                state==App.PAUSED?"Включить VPN":state==App.STARTING?"Отменить":state==App.STOPPING?"Отключение…":"Отключить";
        if(choose&&app.data.hasUsable())btn="Выбрать сервер";
        if(!off&&app.alwaysOn)btn="Настройки постоянного VPN";
        btn=tr(btn);power.show(state,btn,!app.busy&&state!=App.STOPPING);floating.show(state,btn,!app.busy&&state!=App.STOPPING);
        serverChip.setEnabled(!app.busy);
        String msg=state==App.PAUSED?"VPN на паузе. Трафик идёт напрямую. Нажми, чтобы посмотреть оставшееся время.":state==App.HOLD?"VPN удерживает трафик. Восстанавливаем соединение. Нажми для диагностики.":failed?"VPN включён, но проверка не прошла. Нажми для диагностики.":app.lastError;
        if(msg.isEmpty()&&app.data.current()!=null&&app.data.current().p.plain)msg="VLESS · Канал до сервера не зашифрован";
        if(choose)msg=app.data.hasUsable()?"Выбери сервер в списке. Vela не будет подключаться без твоего выбора.":
                "У сохранённых профилей нет защиты канала. Обнови подписку или добавь защищённый сервер.";
        hint.setTextColor(choose?a.muted:a.bad);
        hint.setVisibility(msg.isEmpty()?View.GONE:View.VISIBLE);hint.setText(tr(msg));
        action(hint,null,()->{if(choose){primaryAction();return;}if(app.state==App.PAUSED)pausePanel();else if(app.state==App.HOLD||app.state==App.UNREACHABLE)diagnostics();else connectionHelp();});
    }
    private void buildPage(){
        graph=null;news=null;newsKey="";board=null;blocks.clear();
        body.removeAllViews();resetServers();valuePing=freshness=rx=tx=null;renderedRx=renderedTx=-1;
        boolean compact=getResources().getConfiguration().screenHeightDp<710;
        if(welcome!=null)welcome.play(false);
        welcome=element("landscape")||arranging&&!app.lite()&&!minimal()?new Welcome(a):null;
        syncClip();
        if(welcome!=null){
            action(welcome,null,()->{if(app.prefs.getBoolean("home.hideName",false))homeEditor(0);else editNick();});
            welcome.editClock(()->homeEditor(1));
            welcome.setOnLongClickListener(view->{homeEditor(0);return true;});
        }
        body.setGravity(minimal()?CENTER:Gravity.TOP);
        // Without servers the page shows how to add one, so the usual order stays.
        if(layout()!=null&&!app.locked&&!app.data.entries.isEmpty()){buildBoard(compact);return;}
        if(arranging){arranging=false;draft=null;tools.setVisibility(View.GONE);topBar.setVisibility(View.VISIBLE);nav.setVisibility(View.VISIBLE);}
        if(minimal()){
            TextView word=label("Vela",19,papered()?a.ink:a.primary,true);word.setGravity(CENTER);
            add(body,word,F,36);space(body,18);
        }else if(welcome!=null){add(body,welcome,F,compact?128:147);blocks.put("landscape",welcome);}
        else space(body,compact?12:38);
        heroButtons(compact);
        title=stateTitle();
        add(body,title,F,35);
        space(body,8);
        LinearLayout center=row();center.setGravity(CENTER);
        add(center,chip(),W,40);
        if(minimal()){
            TextView how=text("Удерживай кнопку для меню",14,a.muted,false);
            how.setGravity(CENTER);fill(body,how);
            hint=text("",14,a.bad,false);hint.setGravity(CENTER);noteBox();fill(body,hint);
            return;
        }
        add(body,center,F,40);
        if(!entered&&!app.busy){
            entered=true;
            if(welcome!=null)easeInto(welcome,20);
            easeInto(power,70);easeInto(center,95);
        }
        freshness=label("",12,a.muted,false);freshness.setGravity(CENTER);
        action(freshness,"Диагностика сети",this::diagnostics);
        add(body,freshness,F,34);freshness.setVisibility(View.GONE);
        hint=text("",14,a.bad,false);noteBox();fill(body,hint);
        if(app.locked||app.busy&&app.data.current()==null)return;
        news=col();fill(body,news);news();
        if(app.data.entries.isEmpty()){empty();return;}
        if(app.data.current()!=null){
            if(element("stats")){
            space(body,19);
            fill(body,statsCard());
            }
        }
        if(simple()&&app.data.current()!=null){
            space(body,22);
            add(body,changeButton(),F,52);
            speedGraph();return;
        }
        space(body,17);
        fill(body,shortcutCard());
        if(app.data.current()!=null)speedGraph();
    }
    private TextView stateTitle(){
        TextView t=label("",26,a.ink,true);
        t.setTypeface(Typeface.create(Typeface.DEFAULT,900,false));
        t.setGravity(CENTER);t.setLetterSpacing(-.032f);fit(t,17,26);
        t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        blocks.put("status",t);return t;
    }
    private LinearLayout chip(){
        serverChip=row();serverChip.setBackground(a.ripple(a.soft,28));pad(serverChip,16,0,13,0);
        subtitle=label("",14,a.primary,true);subtitle.setGravity(CENTER);
        subtitle.setMaxWidth(d(Math.min(340,Math.max(145,getResources().getConfiguration().screenWidthDp-116))));
        add(serverChip,subtitle,W,39);space(serverChip,8);
        add(serverChip,a.icon(app.data.current()==null&&!app.data.hasUsable()?"plus":"next",a.primary,18),18,20);
        action(serverChip,null,()->{
            if(app.data.current()==null)primaryAction();else serverMenu(app.data.current());
        });
        blocks.put("server",serverChip);return serverChip;
    }
    private LinearLayout statsCard(){
        LinearLayout stats=row();stats.setBackground(a.round(a.card,24));pad(stats,3,14,3,14);
        valuePing=metric(stats,"ping","Пинг",()->checkOne(app.data.current()));
        divider(stats);rx=metric(stats,"down","Принято",this::sessionPanel);divider(stats);tx=metric(stats,"up","Отдано",this::sessionPanel);
        blocks.put("stats",stats);return stats;
    }
    private TextView changeButton(){
        TextView change=label("Сменить сервер",15,a.primary,true);change.setGravity(CENTER);
        change.setBackground(a.ripple(a.card,26));action(change,null,()->page(1));blocks.put("list",change);return change;
    }
    private LinearLayout shortcutCard(){
        Vault.Entry selected=app.data.current();
        LinearLayout shortcut=row();shortcut.setBackground(a.ripple(a.card,23));pad(shortcut,16,13,16,13);
        View icon=a.icon("server",a.primary,22);icon.setBackground(a.round(a.tint,22));add(shortcut,icon,44,44);space(shortcut,12);
        LinearLayout words=col();
        fill(words,label(selected==null?"Выбрать сервер":selected.source.isEmpty()?"Сменить сервер":app.data.feedNames.get(selected.source),16,a.ink,true));space(words,3);
        String note=selected==null?"Серверы и подписки":selected.p.protocol+"  ·  "+selected.p.transport;
        fill(words,label(note,13,a.muted,false));add(shortcut,words,0,W,1);add(shortcut,a.icon("next",a.primary,21),25,25);
        action(shortcut,"Открыть список серверов",()->page(1));blocks.put("list",shortcut);return shortcut;
    }
    // Always the last block of the home screen.
    private void speedGraph(){
        if(!element("graph"))return;
        graph=new Charts.Speed(this);
        LinearLayout.LayoutParams place=new LinearLayout.LayoutParams(F,d(74));place.topMargin=d(12);
        body.addView(graph,place);action(graph,"Тест скорости",this::speedMenu);blocks.put("graph",graph);
    }
    // Errors keep their colour on wallpaper because they get a card of their own.
    private void noteBox(){
        pad(hint,15,12,15,papered()?12:4);
        if(papered())hint.setBackground(a.round(a.card,20));
    }
    private boolean papered(){return Backdrop.on(app);}
    private void resetServers(){
        serverPage.removeCallbacks(fillViewport);serverPage.removeAllViews();slices.clear();delays.clear();quick=checkAll=null;rows=null;
    }
    // A small group stays intact. A large group keeps placeholders at its measured
    // height, plus live rows within one screen of the viewport in either direction.
    private final List<ServerSlice> slices=new ArrayList<>();
    private final Runnable fillViewport=this::updateSlices;
    private final class ServerSlice {
        final LinearLayout box=col();
        final List<Vault.Entry> entries;
        ServerSlice(List<Vault.Entry> entries){
            this.entries=entries;
            box.setMinimumHeight((d(73)+d(8))*entries.size());
        }
        boolean update(int top,int bottom){
            int y=0;
            View v=box;
            while(v!=serverPage){
                if(v.getVisibility()!=View.VISIBLE||!(v.getParent() instanceof View)){v=null;break;}
                y+=v.getTop();v=(View)v.getParent();
            }
            boolean visible=v!=null&&y<bottom&&y+Math.max(box.getHeight(),box.getMinimumHeight())>top;
            if(visible&&box.getChildCount()==0){
                for(Vault.Entry e:entries)server(box,e);
                return true;
            }
            if(!visible&&box.getChildCount()>0&&!box.hasFocus()){
                box.setMinimumHeight(Math.max(box.getHeight(),box.getMinimumHeight()));
                box.removeAllViews();
                for(Vault.Entry e:entries)delays.remove(e.id);
            }
            return false;
        }
    }
    private void updateSlices(){
        if(tab!=1||slices.isEmpty()||scroll.getHeight()==0||serverPage.getHeight()==0)return;
        int y=scroll.getScrollY(),h=scroll.getHeight();
        boolean added=false;
        for(ServerSlice part:slices)added|=part.update(y-h,y+2*h);
        if(added)updateServerStats();
    }
    private void serverRows(LinearLayout list,List<Vault.Entry> entries){
        if(entries.size()<=32){
            for(Vault.Entry e:entries)server(list,e);
            return;
        }
        for(int i=0;i<entries.size();i+=8){
            ServerSlice part=new ServerSlice(entries.subList(i,Math.min(i+8,entries.size())));
            slices.add(part);fill(list,part.box);
        }
        serverPage.removeCallbacks(fillViewport);serverPage.post(fillViewport);
    }
    private void buildServers(LinearLayout body){
        LinearLayout headline=row();pad(headline,6,0,0,0);
        TextView heading=label("Серверы",21,a.ink,true);heading.setTypeface(Typeface.create(Typeface.DEFAULT,800,false));heading.setGravity(MID);fit(heading,16,21);add(headline,heading,W,48);
        space(headline,7);TextView count=label(String.valueOf(app.data.entries.size()),13,a.muted,true);count.setGravity(CENTER);
        count.setBackground(a.round(a.tint,16));pad(count,8,0,8,0);count.setMinimumWidth(d(26));add(headline,count,W,26);
        spring(headline);add(headline,circle("globe","Карта серверов",a.primary,a.tint,this::atlas),39,39);space(headline,6);
        checkAll=label("Проверить все",14,a.primary,true);checkAll.setGravity(CENTER);pad(checkAll,9,0,8,0);
        checkAll.setBackground(a.ripple(Color.TRANSPARENT,24));action(checkAll,null,this::measureAll);
        if(!app.data.hasUsable())checkAll.setVisibility(View.GONE);
        add(headline,checkAll,W,46);add(body,headline,F,52);space(body,4);
        rows=col();
        if(app.data.entries.size()<=4)fill(body,rows);
        if(app.data.entries.size()>1){
            quick=label("Выбрать по стабильности",15,a.primary,true);quick.setGravity(CENTER);
            quick.setBackground(a.ripple(Color.TRANSPARENT,28));action(quick,null,this::fastest);add(body,quick,F,46);
        }
        if(app.data.entries.size()>4)fill(body,rows);
        List<Vault.Group> groups=app.data.groups();
        Set<String> present=new HashSet<>();
        for(Vault.Group group:groups)present.add(group.source);
        collapsed.retainAll(present);
        for(Vault.Group group:groups){
            if(group.source.isEmpty()&&groups.size()==1){
                collapsed.remove("");
                if(group.servers.size()>1)add(rows,button("Автовыбор","bolt",false,()->autoSelect(group)),F,49);
                serverRows(rows,group.servers);
            }else section(group);
        }
    }
    private void section(Vault.Group group){
        boolean folded=collapsed.contains(group.source);
        boolean selected=app.data.current()!=null&&group.source.equals(app.data.current().source);
        LinearLayout header=row(),toggle=row(),list=col();
        toggle.setBackground(a.ripple(Color.TRANSPARENT,24));pad(toggle,6,0,6,0);
        View arrow=a.icon("next",a.primary,21);arrow.setRotation(folded?0:90);
        add(toggle,arrow,24,24);space(toggle,7);
        TextView title=label(group.title,16,a.primary,true);title.setGravity(MID);
        title.setTypeface(Typeface.create(Typeface.DEFAULT,700,false));
        title.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        add(toggle,title,0,36,1);space(toggle,6);
        TextView count=label(String.valueOf(group.servers.size()),13,selected?a.onPrimary:a.primary,true);
        count.setGravity(CENTER);count.setBackground(a.round(selected?a.primary:a.tint,16));
        count.setMinimumWidth(d(27));pad(count,8,0,8,0);add(toggle,count,W,25);
        add(header,toggle,0,48,1);
        if(!group.source.isEmpty()){
            add(header,circle("more","Подписка · "+group.title,a.muted,Color.TRANSPARENT,()->feedMenu(group)),44,48);
        }else space(header,44);
        toggle.setAccessibilityHeading(true);
        String desc=group.title+", серверов: "+group.servers.size()+(selected?", выбранный сервер":"");
        action(toggle,(folded?"Развернуть · ":"Свернуть · ")+desc,()->{
            boolean open=collapsed.remove(group.source);
            if(!open)collapsed.add(group.source);
            toggle.setContentDescription((open?"Свернуть · ":"Развернуть · ")+desc);
            arrow.animate().rotation(open?90:0).setDuration(a.ms(185)).start();
            list.setVisibility(open?View.VISIBLE:View.GONE);
            if(open)easeInto(list,0);
            if(!slices.isEmpty())serverPage.post(fillViewport);
        });
        add(rows,header,F,48);
        if(group.servers.size()>1){
            LinearLayout auto=row();
            auto.setBackground(a.ripple(a.tint,23));pad(auto,18,0,14,0);
            add(auto,a.icon("bolt",a.primary,21),22,22);space(auto,12);
            add(auto,label("Автовыбор",15,a.primary,true),0,21,1);
            add(auto,label("Стабильность",13,a.muted,false),W,20);space(auto,6);
            add(auto,a.icon("next",a.primary,18),20,20);
            action(auto,"Автовыбор · "+group.title,()->autoSelect(group));
            add(list,auto,F,49);space(list,8);
        }
        String quota=Options.usage(app.data.usage.get(group.source));
        if(!quota.isEmpty())fill(list,label(tr("Остаток и срок")+" · "+quota,13,a.muted,false));
        List<Vault.Entry> ordered=new ArrayList<>(group.servers.size());
        for(boolean favorite:new boolean[]{true,false})for(Vault.Entry e:group.servers)
            if(app.data.favorites.contains(e.id)==favorite)ordered.add(e);
        serverRows(list,ordered);
        list.setVisibility(folded?View.GONE:View.VISIBLE);
        fill(rows,list);space(rows,5);
    }
    private void divider(LinearLayout line){View v=new View(this);v.setBackgroundColor(a.edge);add(line,v,1,33);}
    private TextView metric(LinearLayout parent,String icon,String name,Runnable tap){
        LinearLayout m=col();m.setGravity(CENTER);
        LinearLayout top=row();top.setGravity(CENTER);add(top,a.icon(icon,a.primary,17),18,18);space(top,4);
        add(top,label(name,13,a.muted,false),W,W);add(m,top,F,21);space(m,3);
        TextView t=label("—",18,a.ink,true);t.setGravity(CENTER);fit(t,11,18);
        add(m,t,F,26);add(parent,m,0,W,1);
        if(tap!=null){m.setBackground(a.ripple(Color.TRANSPARENT,18));action(m,null,tap);}
        return t;
    }
    private void empty(){
        space(body,24);
        TextView t=text("Быстрый импорт",21,a.ink,true);t.setTypeface(Typeface.create(Typeface.DEFAULT,800,false));pad(t,5,0,0,0);fill(body,t);space(body,14);
        LinearLayout options=row();
        tile(options,"paste","Из буфера",this::paste);space(options,9);
        tile(options,"qr","QR-код",this::cameraScan);space(options,9);
        tile(options,"file","Файл",()->pick(false));add(body,options,F,103);
        space(body,20);
        LinearLayout guide=col();guide.setBackground(a.round(a.tint,25));pad(guide,20,19,20,19);
        LinearLayout line=row();add(line,a.icon("link",a.primary,23),24,24);space(line,10);
        add(line,text("Где взять ключ?",17,a.ink,true),W,W);fill(guide,line);space(guide,9);
        TextView explanation=text("Скопируй ссылку на сервер или подписку у своего провайдера и нажми «Из буфера».",15,a.muted,false);
        explanation.setLineSpacing(d(3),1);fill(guide,explanation);space(guide,12);
        add(guide,button("Как подключиться","info",false,this::firstSteps),F,48);fill(body,guide);
        space(body,18);
        TextView support=text("VLESS   ·   VMess   ·   Trojan   ·   Shadowsocks   ·   ShadowTLS   ·   Hysteria 1 и 2   ·   TUIC v5   ·   AnyTLS   ·   Snell   ·   SSH   ·   OpenVPN   ·   WireGuard   ·   AmneziaWG",12,a.muted,false);
        support.setGravity(CENTER);pad(support,7,0,7,0);fill(body,support);
    }
    private void tile(LinearLayout parent,String icon,String title,Runnable run){
        LinearLayout tile=col();tile.setGravity(CENTER);tile.setBackground(a.ripple(a.card,23));
        View symbol=a.icon(icon,a.primary,23);symbol.setBackground(a.round(a.tint,24));add(tile,symbol,42,42);space(tile,7);
        TextView label=label(title,14,a.ink,true);fit(label,11,14);label.setGravity(CENTER);pad(label,3,0,3,0);
        add(tile,label,F,21);action(tile,title,run);add(parent,tile,0,F,1);
    }
    private void server(LinearLayout list,Vault.Entry e){
        boolean selected=e.id.equals(app.data.selected);
        LinearLayout container=row();container.setBackground(a.ripple(selected?a.soft:a.card,23));
        pad(container,14,6,0,6);container.setMinimumHeight(d(73));
        String name=e.name(),flag="";
        if(name.codePointCount(0,name.length())>=2) {
            int end=name.offsetByCodePoints(0,2);
            if(name.substring(0,end).codePoints().allMatch(v->v>=0x1f1e6&&v<=0x1f1ff)){
                flag=name.substring(0,end);name=name.substring(end).trim();
                if(name.isEmpty())name=e.p.host;
            }
        }
        View symbol;
        if(!flag.isEmpty()){
            TextView t=text(flag,24,a.ink,false);t.setGravity(CENTER);symbol=t;
        }else symbol=a.icon("globe",a.primary,23);
        symbol.setBackground(a.round(selected?a.card:a.tint,23));add(container,symbol,44,44);space(container,12);
        LinearLayout words=col();
        LinearLayout first=row();
        TextView n=label((app.data.favorites.contains(e.id)?"★ ":"")+name,16,a.ink,true);
        if(selected){
            View check=a.icon("check",a.onPrimary,12);check.setBackground(a.round(a.primary,10));
            // Keep the check beside short names, and reserve room for long ones.
            first.setWeightSum(1f);
            add(first,n,0,23,1);space(first,5);add(first,check,16,16);
        }else add(first,n,F,23);
        n.setGravity(MID);
        words.addView(first,new LinearLayout.LayoutParams(W,W));space(words,2);
        fill(words,label(e.p.blocked?"Без защиты · заблокирован":e.p.protocol+"  ·  "+e.p.transport,
                12.5f,e.p.blocked||e.p.plain?a.bad:a.muted,false));
        add(container,words,0,W,1);space(container,4);
        TextView delay=label("—",14,a.muted,true);delay.setGravity(Gravity.END|MID);fit(delay,10,14);
        if(!e.p.blocked){
            add(container,delay,getResources().getConfiguration().screenWidthDp<360?61:70,46);delays.put(e.id,delay);
            action(delay,null,()->checkOne(e));
        }
        add(container,circle("more","Действия · "+e.name(),a.muted,Color.TRANSPARENT,()->serverMenu(e)),43,48);
        action(container,(e.p.blocked?"Заблокирован · ":selected?"Выбран · ":"")+e.name()+", "+e.p.protocol,()->select(e));
        fill(list,container);space(list,8);
    }
}
