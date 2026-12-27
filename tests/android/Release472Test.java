package io.vela.client;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.graphics.*;
import android.view.*;
import java.util.*;
import static io.vela.client.LayoutTest.*;
import static org.junit.Assert.*;

/** Movable blocks, live wallpapers, animations and the map of protections. */
@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Release472Test {
    private App app;
    private final LayoutTest shots=new LayoutTest();
    @Before public void init()throws Exception{
        app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        app.locked=false;app.busy=false;app.data=new Vault.Data();
        app.data.merge(Profile.batch("vless://demo@east.example.org:443?security=tls#Стокгольм"));
        app.data.selected=app.data.entries.keySet().iterator().next();
    }
    private View home(Main ui)throws Exception{View v=ui.findViewById(android.R.id.content);shots.view("Release472",v,800,1680);return v;}
    private Main open()throws Exception{Main ui=Robolectric.buildActivity(Main.class).setup().get();idleHome();home(ui);return ui;}
    private static <T> T find(View v,Class<T> kind){
        if(kind.isInstance(v))return kind.cast(v);
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){T t=find(((ViewGroup)v).getChildAt(i),kind);if(t!=null)return t;}
        return null;
    }
    private Board arrange(Main ui)throws Exception{ui.arrange();idleHome();Board b=find(home(ui),Board.class);assertNotNull(b);return b;}
    private static void send(View v,int action,float x,float y){MotionEvent e=MotionEvent.obtain(1,2,action,x,y,0);v.dispatchTouchEvent(e);e.recycle();}
    private static void drag(View v,float x,float y,float toX,float toY){
        send(v,MotionEvent.ACTION_DOWN,x,y);
        for(int i=1;i<=8;i++)send(v,MotionEvent.ACTION_MOVE,x+(toX-x)*i/8,y+(toY-y)*i/8);
        send(v,MotionEvent.ACTION_UP,toX,toY);idleHome();
    }
    private static float middle(View v,boolean across){return across?v.getLeft()+v.getWidth()*v.getScaleX()/2:v.getTop()+v.getHeight()*v.getScaleY()/2;}

    @Test public void layoutTextIsCheckedAndLimited(){
        Map<String,Board.Spot> m=new LinkedHashMap<>();for(String k:Board.KEYS)m.put(k,new Board.Spot(500,120,100,true));
        String text=Board.write(m);assertEquals(text,Board.write(Board.read(text)));
        for(String bad:new String[]{null,"","x",text+";x",text.replace("power:","pover:"),text.substring(20),text.replace("500","5e3"),text+text})assertNull(bad,Board.read(bad));
        m.get("power").shown=false;m.get("power").size=9000;m.get("ping").x=99999;m.get("ping").y=-50;m.get("stats").size=1;m.get("list").shown=false;
        Map<String,Board.Spot> n=Board.read(Board.write(m));
        assertTrue("The VPN button cannot be hidden",n.get("power").shown);assertEquals(160,n.get("power").size);
        assertEquals(1000,n.get("ping").x);assertEquals(0,n.get("ping").y);assertEquals(55,n.get("stats").size);assertFalse(n.get("list").shown);
    }
    @Test public void blocksMoveOnlyInTheEditor()throws Exception{
        Main ui=open();Board b=arrange(ui);
        assertEquals(View.GONE,((View)field(ui,"nav")).getVisibility());
        View ping=b.block("ping");int before=b.spots.get("ping").y;
        drag(b,middle(ping,true),middle(ping,false),ui.d(80),middle(ping,false)+ui.d(300));
        assertTrue(b.spots.get("ping").y>before+200);assertTrue(b.spots.get("ping").x<400);
        View power=b.block("power");send(b,MotionEvent.ACTION_DOWN,middle(power,true),middle(power,false));send(b,MotionEvent.ACTION_UP,middle(power,true),middle(power,false));idleHome();
        assertEquals("A tap in the editor never connects",App.OFF,app.state);assertEquals("power",b.active);
        tap(home(ui),"Отмена");assertFalse(app.prefs.contains("full.board"));assertNull(find(home(ui),Board.class));
        b=arrange(ui);ping=b.block("ping");drag(b,middle(ping,true),middle(ping,false),ui.d(80),middle(ping,false)+ui.d(300));
        tap(home(ui),"Готово");String saved=app.prefs.getString("full.board","");assertNotNull(Board.read(saved));
        assertFalse("Every mode has its own layout",app.prefs.contains("easy.board"));
        assertEquals(View.VISIBLE,((View)field(ui,"nav")).getVisibility());
        b=find(home(ui),Board.class);assertNotNull(b);assertEquals(saved,Board.write(b.spots));
        app.state=App.HOLD;app.changed();idleHome();home(ui);assertNotNull(labeled(b,"Трафик приостановлен"));app.state=App.OFF;app.changed();idleHome();
        ui.arrange();idleHome();ui.onBackPressed();idleHome();assertEquals(saved,app.prefs.getString("full.board",""));assertFalse(ui.isFinishing());
        ui.layoutPanel();idleHome();tap(dialogBody(),"Обычное расположение");assertFalse(app.prefs.contains("full.board"));assertNull(find(home(ui),Board.class));
    }
    @Test public void overlapsAreFoundAndSpread()throws Exception{
        Main ui=open();Board b=arrange(ui);assertFalse(b.tight());
        View power=b.block("power"),list=b.block("list");drag(b,middle(power,true),middle(power,false),middle(power,true),middle(list,false));home(ui);
        assertTrue(b.tight());int stays=b.spots.get("power").y;tap(home(ui),"Раздвинуть");home(ui);
        assertFalse(b.tight());assertEquals(stays,b.spots.get("power").y);assertNull(labeled(home(ui),"Раздвинуть"));
        for(String name:Board.PRESETS){
            tap(home(ui),name);b=find(home(ui),Board.class);assertFalse(name,b.tight());assertTrue(b.spots.get("power").shown);
            assertNotNull(Board.read(Board.write(b.spots)));
        }
    }
    @Test public void hiddenBlocksComeBack()throws Exception{
        Main ui=open();Board b=arrange(ui);View ping=b.block("ping");float x=middle(ping,true),y=middle(ping,false);
        send(b,MotionEvent.ACTION_DOWN,x,y);send(b,MotionEvent.ACTION_UP,x,y);idleHome();
        tap(home(ui),"Скрыть");b=find(home(ui),Board.class);assertFalse(b.spots.get("ping").shown);assertEquals(View.GONE,b.block("ping").getVisibility());
        tap(home(ui),"+ Пинг");b=find(home(ui),Board.class);assertTrue(b.spots.get("ping").shown);
        app.prefs.edit().putBoolean("lite316",true).apply();tap(home(ui),"Готово");
        b=find(home(ui),Board.class);assertNull("Light mode has no mountains",b.block("landscape"));assertTrue(b.block("power").getTop()<ui.d(30));
        app.prefs.edit().putBoolean("lite316",false).apply();
    }
    @Test public void scenesKeepTextReadable()throws Exception{
        for(int palette:new int[]{0,1,4,7,10})for(int mode=1;mode<3;mode++){
            app.prefs.edit().putInt("palette",palette).putInt("mode",mode).apply();Art a=new Art(app,app);
            for(int k=0;k<Scenes.NAMES.length;k++){
                Backdrop b=new Backdrop(a,app.prefs);b.show(Backdrop.FIRST+k,false);b.measure(View.MeasureSpec.makeMeasureSpec(200,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(420,View.MeasureSpec.EXACTLY));b.layout(0,0,200,420);
                Bitmap image=Bitmap.createBitmap(200,420,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(image);c.drawColor(a.bg);b.draw(c);
                double low=99;int marks=0;int[] row=new int[200*420];image.getPixels(row,0,200,0,0,200,420);
                for(int p:row){low=Math.min(low,Tint.contrast(p,a.ink));if(p!=a.bg)marks++;}
                assertTrue(Scenes.NAMES[k]+" "+palette+" "+mode+" "+low,low>=4.4);assertTrue(Scenes.NAMES[k]+" is empty",marks>40);
            }
        }
    }
    @Test public void ownPaperIsJudgedByContent()throws Exception{
        assertTrue(LivePaper.animation("GIF89a......".getBytes("ISO-8859-1")));assertTrue(LivePaper.animation("RIFF....WEBP".getBytes("ISO-8859-1")));
        assertFalse(LivePaper.animation("RIFF....WAVE".getBytes("ISO-8859-1")));assertFalse(LivePaper.animation(new byte[12]));assertFalse(LivePaper.animation("GIF89a".getBytes("ISO-8859-1")));
        for(int day=0;day<400;day++){int m=Backdrop.resolve(Backdrop.DAILY,day);assertTrue(m>=Backdrop.FIRST&&m<Backdrop.DAILY);}
        assertEquals(Backdrop.PHOTO,Backdrop.resolve(Backdrop.PHOTO,5));assertEquals(Backdrop.DAILY+1,Backdrop.LABELS.length);
        assertEquals(0,Backdrop.loudness(10),0);assertTrue(Backdrop.loudness(3e6)>Backdrop.loudness(3e5));assertTrue(Backdrop.loudness(1e12)<=1);
    }
    @Test public void effectsRespectSettings()throws Exception{
        app.prefs.edit().putInt(Effects.CONNECT,99).putInt(Effects.PAGES,-3).putInt(Effects.TOUCH,2).apply();
        assertEquals(0,Effects.choice(app.prefs,Effects.CONNECT));assertEquals(0,Effects.choice(app.prefs,Effects.PAGES));assertEquals(2,Effects.choice(app.prefs,Effects.TOUCH));
        app.prefs.edit().remove(Effects.CONNECT).apply();assertEquals(Effects.WAVE,Effects.choice(app.prefs,Effects.CONNECT));
        Main ui=open();ui.effectsPanel();idleHome();shots.view("Effects",dialogBody(),800,1650);
        tap(dialogBody(),"Фейерверк");tap(dialogBody(),"Круг");tap(dialogBody(),"Пузыри");tap(dialogBody(),"Сохранить");
        assertEquals(Effects.FIREWORKS,app.prefs.getInt(Effects.CONNECT,0));assertEquals(4,app.prefs.getInt(Effects.PAGES,0));assertEquals(3,app.prefs.getInt(Effects.TOUCH,0));
        for(int kind=0;kind<Effects.PAGE.length;kind++){app.prefs.edit().putInt(Effects.PAGES,kind).apply();ui.page(1);idleHome();ui.page(0);idleHome();assertEquals(1f,((View)field(ui,"scroll")).getAlpha(),0);}
    }
    @Test public void shieldShowsTheRealState()throws Exception{
        Main ui=open();boolean[] on=ui.shields();assertEquals(Panels.SHIELDS.length,on.length);int n=0;for(boolean b:on)if(b)n++;
        ui.shieldPanel();idleHome();View body=dialogBody();shots.view("Shield",body,800,1700);
        ShieldMap map=find(body,ShieldMap.class);assertNotNull(map);assertEquals(n+" / "+on.length,map.getContentDescription());assertNotNull(labeled(body,"Включено · "+n+" / "+on.length));
        latest().dismiss();idleHome();ui.settings();idleHome();
        tap((View)field(ui,"settingsPage"),"Максимальная защита");assertNotNull(find(dialogBody(),ShieldMap.class));latest().dismiss();
        app.prefs.edit().putBoolean(Tuning.GUARD,!on[1]).apply();assertEquals(!on[1],ui.shields()[1]);app.prefs.edit().remove(Tuning.GUARD).apply();
    }
    @Test public void everyNewNameIsTranslated(){
        for(String[] list:new String[][]{Scenes.NAMES,Backdrop.LABELS,Board.NAMES,Board.SHORT,Board.PRESETS,Effects.CONNECTS,Effects.PAGE,Effects.TOUCHES,Panels.SHIELDS})
            for(String name:list)assertFalse(name,Lang.english(name).matches("(?s).*[а-яёА-ЯЁ].*"));
    }
}
