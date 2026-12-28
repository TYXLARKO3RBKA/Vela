package io.vela.client;

import android.graphics.*;
import android.view.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static io.vela.client.LayoutTest.*;
import static org.junit.Assert.*;

/** The desktop hooks change nothing on a phone, and the glass menu sees the page under it. */
@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Release500Test {
    private App app;private final LayoutTest shots=new LayoutTest();
    @Before public void init()throws Exception{app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);app.locked=false;app.busy=false;app.data=new Vault.Data();}
    private View home(Main ui)throws Exception{View v=ui.findViewById(android.R.id.content);shots.view("Release500",v,800,1680);return v;}
    private static int filled(View v,int size){
        v.measure(View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.EXACTLY));v.layout(0,0,size,size);
        Bitmap b=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));int n=0;for(int y=0;y<size;y++)for(int x=0;x<size;x++)if(Color.alpha(b.getPixel(x,y))>40)n++;return n;
    }
    @Test public void phoneKeepsItsWordsAndMenus()throws Exception{
        assertFalse(Host.PC);
        for(String s:new String[]{"Виджет Vela","Работа в фоне","Защитить вход","Настройки VPN","Выбрать скачанный APK"}){assertFalse(s,Host.hides(s));assertEquals(s,Host.word(s,false));}
        assertEquals("Off",Host.word("Выкл.",true));assertEquals("text",Host.failure("text"));
        Main ui=Robolectric.buildActivity(Main.class).setup().get();idleHome();ui.page(2);idleHome();
        assertNotNull(labeled(home(ui),"Работа в фоне"));assertNull("Computer settings stay on a computer",labeled(home(ui),"Компьютер"));
    }
    @Test public void everyIconOfTheMenusIsDrawn()throws Exception{
        Main ui=Robolectric.buildActivity(Main.class).setup().get();idleHome();
        for(String key:new String[]{"search","copy","gear","power","plus","close","server","globe","check","ping","refresh","trash","edit","moon","palette","apps","shield","bolt","person","drop","info","link","file","qr","paste"})
            assertTrue(key,filled(ui.a.icon(key,Color.WHITE,24),48)>40);
        assertEquals(0,filled(ui.a.icon("nothing",Color.WHITE,24),48));
    }
    @Test public void menuShowsWhatPassesUnderIt()throws Exception{
        app.prefs.edit().putInt(Glass.ON,1).putInt(Glass.DOCK,1).putInt(Backdrop.MODE,Backdrop.SMOOTH).commit();
        Main ui=Robolectric.buildActivity(Main.class).setup().get();idleHome();ui.page(2);idleHome();View all=home(ui);assertNotNull(ui.a.glass);
        Dock dock=null;for(java.util.ArrayDeque<View> q=new java.util.ArrayDeque<>(java.util.List.of(all));!q.isEmpty();){View v=q.poll();if(v instanceof Dock)dock=(Dock)v;if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)q.add(((ViewGroup)v).getChildAt(i));}
        assertNotNull(dock);assertEquals(View.VISIBLE,dock.getVisibility());
        View page=(View)field(ui,"scroll");Bitmap before=picture(all);page.scrollTo(0,260);idleHome();Bitmap after=picture(all);
        int[] at=new int[2],top=new int[2];dock.getLocationInWindow(at);all.getLocationInWindow(top);int changed=0,y=at[1]-top[1]+dock.getHeight()/2;
        for(int x=at[0]-top[0]+12;x<at[0]-top[0]+dock.getWidth()-12;x++)if(before.getPixel(x,y)!=after.getPixel(x,y))changed++;
        assertTrue("The menu must follow the page, changed "+changed,changed>dock.getWidth()/10);
    }
    private static Bitmap picture(View v){Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));v.draw(new Canvas(b));return b;}
}
