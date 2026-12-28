package io.vela.client;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.content.*;
import android.view.*;
import java.util.*;
import static io.vela.client.LayoutTest.*;
import static org.junit.Assert.*;

/** Ready styles, the user's own styles and their codes. */
@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Release473Test {
    // Looks needs the graphics of Robolectric, which are not ready yet when the class is loaded.
    private Map<String,Integer> HIGH;
    private App app;
    private final LayoutTest shots=new LayoutTest();
    @Before public void init()throws Exception{
        app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        HIGH=Looks.sizes(1,400,false);
        app.locked=false;app.busy=false;app.data=new Vault.Data();
        app.data.merge(Profile.batch("vless://demo@east.example.org:443?security=tls#Стокгольм"));
        app.data.selected=app.data.entries.keySet().iterator().next();
        app.prefs.edit().putInt("palette",2).putString("nickname","Лис").putBoolean("shieldScreen",true).putString("home.phrase","Привет").apply();
    }
    private void wear(int n){SharedPreferences.Editor e=app.prefs.edit();Looks.put(e,Looks.ready(n,HIGH));e.apply();}
    private Main open()throws Exception{Main ui=Robolectric.buildActivity(Main.class).setup().get();idleHome();shots.view("Style",ui.findViewById(android.R.id.content),800,1680);return ui;}
    private static Board board(View v){
        if(v instanceof Board)return (Board)v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){Board b=board(((ViewGroup)v).getChildAt(i));if(b!=null)return b;}
        return null;
    }
    @Test public void everyReadyStyleIsValidAndDifferent()throws Exception{
        assertEquals(Looks.NAMES.length,Looks.ABOUT.length);Set<String> seen=new HashSet<>();
        for(int i=0;i<Looks.NAMES.length;i++){
            Map<String,Object> look=Looks.ready(i,HIGH);assertEquals(Looks.NAMES[i],look,Looks.read(Looks.write(look)));assertTrue(seen.add(Looks.write(look)));
            wear(i);assertEquals(i,Looks.match(app.prefs,HIGH));
            Main ui=open();Board b=board(ui.findViewById(android.R.id.content));
            assertEquals(Looks.NAMES[i],look.containsKey(Looks.BOARD),b!=null);if(b!=null)assertFalse(Looks.NAMES[i],b.tight());
            assertEquals(look.get(Backdrop.MODE),Backdrop.mode(app.prefs));
            assertTrue(Tint.contrast(ui.a.bg,ui.a.ink)>=4.5);assertTrue(Tint.contrast(ui.a.card,ui.a.ink)>=4.5);assertTrue(Tint.contrast(ui.a.primary,ui.a.onPrimary)>=3);
            assertEquals("Лис",app.prefs.getString("nickname",""));assertEquals("Привет",app.prefs.getString("home.phrase",""));assertTrue(app.prefs.getBoolean("shieldScreen",false));
            ui.finish();
        }
    }
    @Test public void styleIsAppliedAndTakenOff()throws Exception{
        app.prefs.edit().putInt(Backdrop.MODE,Backdrop.SMOOTH).putInt("full.shape",2).apply();String mine=Looks.write(Looks.take(app.prefs));
        Main ui=open();ui.looksPanel();idleHome();shots.view("Styles",dialogBody(),800,2600);assertNull(labeled(dialogBody(),"Вернуть мой вид"));
        tap(dialogBody(),"Хакер");assertEquals(0,Looks.match(app.prefs,Looks.sizes(1,400,false)));assertEquals(mine,app.prefs.getString(Looks.BACKUP,""));
        ui=open();ui.looksPanel();idleHome();tap(dialogBody(),"Сакура");assertEquals(4,Looks.match(app.prefs,HIGH));
        assertEquals("Trying styles one after another keeps the user's own look",mine,app.prefs.getString(Looks.BACKUP,""));
        ui=open();ui.looksPanel();idleHome();tap(dialogBody(),"Вернуть мой вид");assertEquals(mine,Looks.write(Looks.take(app.prefs)));
    }
    @Test public void ownStylesAreKeptAndRemoved()throws Exception{
        Main ui=open();ui.looksPanel();idleHome();tap(dialogBody(),"Сохранить этот");
        String mine=app.prefs.getString(Looks.OWN+0,"");assertNotNull(Looks.read(mine));assertNotNull(labeled(dialogBody(),"Мой 1"));
        latest().dismiss();idleHome();wear(9);ui=open();ui.looksPanel();idleHome();tap(dialogBody(),"Мой 1");assertEquals(mine,Looks.write(Looks.take(app.prefs)));
        ui=open();ui.looksPanel();idleHome();View own=labeled(dialogBody(),"Мой 1");while(!own.isLongClickable())own=(View)own.getParent();
        assertTrue(own.performLongClick());idleHome();tap(dialogBody(),"Удалить");assertFalse(app.prefs.contains(Looks.OWN+0));
        for(int i=0;i<Looks.SLOTS;i++)app.prefs.edit().putString(Looks.OWN+i,mine).apply();
        ui=open();ui.looksPanel();idleHome();assertNull(labeled(dialogBody(),"Сохранить этот"));
    }
    @Test public void codesAreCheckedBeforeUse()throws Exception{
        wear(2);Map<String,Object> look=Looks.take(app.prefs);String code=Looks.code(look);assertTrue(Looks.matches(" "+code));assertEquals(look,Looks.decode(code+"\n"));
        assertFalse(code.contains("Лис"));assertFalse(Looks.write(look).contains("nickname"));assertFalse(Looks.write(look).contains("phrase"));
        for(int i=Looks.PREFIX.length();i<code.length();i+=7)assertNull(Looks.decode(code.substring(0,i)+(code.charAt(i)=='a'?'b':'a')+code.substring(i+1)));
        assertNull(Looks.decode(code.substring(0,code.length()-4)));assertNull(Looks.decode(Looks.PREFIX));assertNull(Looks.decode("vela-theme:abc"));assertNull(Looks.decode(null));
        for(String bad:new String[]{null,"","2","1|","1|palette","1|palette=99","1|palette=5","1|palette=1|palette=1","1|shieldScreen=0","1|gate=0","1|nickname=x","1|ink0=1","1|wall=-1","1|full.board=power","1|palette=x"})assertNull(bad,Looks.read(bad));
        assertNull("Text and background of one colour",Looks.read("1|palette=5|ink0=-1|ink1=-1|ink2=-1|ink3=-1|ink4=-1|ink5=-1"));
        look.put(Backdrop.MODE,Backdrop.MOVIE);assertEquals("A video stays on its phone",Backdrop.OFF,Looks.decode(Looks.code(look)).get(Backdrop.MODE));
        Main ui=open();String before=Looks.write(Looks.take(app.prefs));ui.accept(Looks.code(Looks.ready(8,HIGH)));idleHome();
        assertEquals("Nothing changes before the consent",before,Looks.write(Looks.take(app.prefs)));tap(dialogBody(),"Применить");assertEquals(8,Looks.match(app.prefs,HIGH));
        app.prefs.edit().putInt(Backdrop.MODE,Backdrop.MOVIE).apply();String film=Looks.write(Looks.take(app.prefs));app.prefs.edit().putString(Looks.OWN+0,film).putInt(Backdrop.MODE,Backdrop.OFF).putInt("powerMotion",3).apply();
        ui=open();ui.looksPanel();idleHome();tap(dialogBody(),"Мой 1");assertEquals("The file is gone",Backdrop.OFF,app.prefs.getInt(Backdrop.MODE,-1));
    }
    @Test public void stylesAreTranslatedAndFitLargeText(){
        for(String[] list:new String[][]{Looks.NAMES,Looks.ABOUT})for(String s:list)assertFalse(s,Lang.english(s).matches("(?s).*[а-яёА-ЯЁ].*"));
        for(float font:new float[]{1,1.3f,2})for(boolean low:new boolean[]{false,true})for(int i=0;i<Looks.NAMES.length;i++){
            Object text=Looks.ready(i,Looks.sizes(font,low?320:400,low)).get(Looks.BOARD);if(text!=null)assertNotNull(Board.read((String)text));
        }
    }
}
