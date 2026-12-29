package io.vela.client;

import java.io.File;
import java.nio.file.*;

/** The wide home screen in several looks and sizes, and what must happen when the window changes. */
public final class Decks {
    static void set(Object... p){var e=Desk.app.prefs.edit();for(int i=0;i<p.length;i+=2)if(p[i+1] instanceof Boolean)e.putBoolean((String)p[i],(Boolean)p[i+1]);else e.putInt((String)p[i],(Integer)p[i+1]);e.commit();}
    static void look(String name,int w,int h,int state,Object... p)throws Exception{
        set(p);Shots.size(w,h);Desk.main.app.state=state;Desk.recreate();Shots.settle(500);Desk.main.page(0);Shots.shot(name);
    }
    static boolean bad;
    static void check(String what,boolean ok){System.out.println((ok?"PASS ":"FAIL ")+what);bad|=!ok;}
    static android.view.View find(android.view.View v,String name){
        if(!v.isShown())return null;
        if(name.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;
        if(v instanceof android.view.ViewGroup g)for(int i=0;i<g.getChildCount();i++){var x=find(g.getChildAt(i),name);if(x!=null)return x;}
        return null;
    }
    static android.view.View seen(String name){return find(android.view.Window.top().getDecorView(),name);}
    static float[] at(String name){var v=seen(name);if(v==null)throw new IllegalStateException("not on the screen: "+name);int[] p=new int[2];v.getLocationInWindow(p);return new float[]{p[0]+v.getWidth()/2f,p[1]+v.getHeight()/2f};}
    static void click(String name)throws Exception{
        float[] p=at(name);android.view.Window.pointer(android.view.MotionEvent.ACTION_DOWN,p[0],p[1]);Shots.settle(60);android.view.Window.pointer(android.view.MotionEvent.ACTION_UP,p[0],p[1]);Shots.settle(600);
    }
    static boolean sheet(){return android.app.Dialog.of(android.view.Window.top())!=null;}
    /** Only the mouse is used here, as a person would. */
    static void acts()throws Exception{
        App app=Desk.app;app.started=0;look("e0",1200,760,App.OFF,"glass",0,"palette",4,"mode",2);
        String first=app.data.selected;click("Следующий сервер");check("next server",!first.equals(app.data.selected));
        click("Предыдущий сервер");check("previous server",first.equals(app.data.selected));
        click(app.data.entries.values().stream().filter(e->!e.id.equals(app.data.selected)).findFirst().get().name());check("a click on a row chooses it",!first.equals(app.data.selected));
        float[] p=at(app.data.entries.values().stream().filter(e->!e.id.equals(app.data.selected)).findFirst().get().name());
        android.view.Window.menu(p[0],p[1]);Shots.settle(500);check("right click opens the menu",sheet());Shots.shot("e1-menu");Shots.closeSheets();
        click("Настройки");check("settings bring the menu back",seen("Подключение")!=null&&seen("Следующий сервер")==null);
        Desk.escape();Shots.settle(500);check("Esc returns to the panel",seen("Следующий сервер")!=null&&seen("Подключение")==null);
        click("Интерфейс");check("interface opens",sheet());Shots.closeSheets();
        click(App.PALETTES[1]);Shots.settle(500);check("a dot changes the palette",app.prefs.getInt("palette",4)==1&&seen("Следующий сервер")!=null);
        Shots.size(1200,1000);Shots.settle(300);var top=seen("Следующий сервер");Shots.shot("e2-high");check("a higher window keeps the panel",top!=null);
        Shots.size(941,481);Desk.recreate();Shots.settle(500);check("a tile of the screen shows the panel",seen("Следующий сервер")!=null&&at("Настройки")[1]<481-20&&at("Подключить")[1]>0);
        Shots.size(Deck.WIDE,Deck.HIGH);Desk.recreate();Shots.settle(500);check("the least window shows everything",at("Настройки")[1]<Deck.HIGH-20&&at("Следующий сервер")[1]<Deck.HIGH-40&&seen("Тест скорости")!=null);
        Shots.size(1200,660);Desk.recreate();Shots.settle(500);float[] gear=at("Настройки");check("a lower window shows everything",gear[1]<660-16);
        Shots.size(500,800);Desk.recreate();Shots.settle(500);check("a narrow window is the usual screen",seen("Подключение")!=null&&seen("Следующий сервер")==null);
        Shots.size(1200,760);Desk.recreate();Shots.settle(500);Desk.main.arrange();Shots.settle(600);Shots.shot("e3-arrange");check("the editor opens",seen("Следующий сервер")==null&&seen("Подключить")!=null&&Math.abs(at("Подключить")[0]-600)<20);
        Desk.escape();Shots.settle(500);check("and gives the panel back",seen("Следующий сервер")!=null);
        set("minimal",true);Desk.recreate();Shots.settle(400);check("one button mode wins",seen("Следующий сервер")==null);set("minimal",false,Deck.KEY,false);
        Desk.recreate();Shots.settle(400);check("the panel can be turned off",seen("Следующий сервер")==null&&seen("Подключение")!=null);set(Deck.KEY,true,"liteMode",false);
        Desk.main.applyLite();
    }
    public static void main(String[] a)throws Exception{
        Shots.out=Path.of(a[0]);Files.createDirectories(Shots.out);
        Shots.scale=1;Shots.boot(new File(a[1]));Shots.size(1200,760);Shots.window();Tour.servers();Shots.settle(5200);
        Desk.app.prefs.edit().putInt("updateDaily",2).commit();
        look("d1-off",1200,760,App.OFF);
        App app=Desk.app;app.started=android.os.SystemClock.elapsedRealtime()-3725000;
        long now=android.os.SystemClock.elapsedRealtime(),r=0,t=0;for(int i=60;i>=0;i--){r+=(long)(1500000+900000*Math.sin(i*.4));t+=(long)(160000+90000*Math.cos(i*.7));app.flow.add(now-i*1000,r,t);}app.rx=r;app.tx=t;
        look("d2-on",1200,760,App.ON);
        look("d3-glass",1600,900,App.ON,"glass",1,"wall",7,"palette",4,"glassClear",80);
        look("d4-yours",941,980,App.ON,"glass",1,"wall",7,"palette",1,"glassClear",100,"glassBlur",0,"dock",1,"mode",2,"full.shape",1);
        look("d5-light",1200,760,App.OFF,"mode",1,"glass",0,"wall",0,"palette",4,"dock",0,"en",true);
        look("d6-least",Deck.WIDE,Deck.HIGH,App.UNREACHABLE,"mode",2,"en",false,"full.shape",3);
        look("d9-tile",941,481,App.OFF,"glass",1,"wall",7,"palette",1,"glassClear",100,"glassBlur",0,"dock",1,"full.shape",1);
        look("d10-lowest",Deck.WIDE,Deck.HIGH,App.ON,"glass",0,"wall",0,"palette",4,"dock",0);
        look("d11-glass",960,540,App.ON,"glass",1,"wall",7,"palette",4,"glassClear",80,"full.shape",0);
        look("d7-narrow",700,760,App.ON,"full.shape",0);
        Shots.size(1200,760);Desk.recreate();Shots.settle(400);Desk.main.page(1);Shots.shot("d8-servers");
        Shots.size(1200,760);Desk.recreate();Shots.settle(300);app.state=App.OFF;app.started=0;
        String in=new java.util.ArrayList<>(app.data.entries.keySet()).get(3);app.update(d->{d.hop=in;return "";});Shots.settle(600);
        app.started=android.os.SystemClock.elapsedRealtime()-30000;app.flow.clear();now=android.os.SystemClock.elapsedRealtime();for(int i=20;i>=0;i--)app.flow.add(now-i*1000,(20-i)*30,(20-i)*600);
        look("c1-chain",941,503,App.ON);check("a silent chain is told about",Desk.main.hint.isShown());
        Desk.main.chainHelp();Shots.shot("c2-help");Shots.closeSheets();
        app.state=App.OFF;app.started=0;app.update(d->{d.hop="";return "";});Shots.settle(600);
        app.prefs.edit().putInt(Voyage.DAYS,70).commit();
        for(int i=0;i<4;i++){app.prefs.edit().putInt(Voyage.BOAT,i).putInt(Voyage.PLACE,i).putInt(Mate.WEAR,i==0?0:5+i).commit();look("m"+i,960,700,i==0?App.OFF:App.ON,"glass",0,"palette",4,"mode",i==2?1:2);}
        Desk.main.matePanel();Shots.settle(1500);Shots.shot("m4-panel");Shots.closeSheets();
        app.state=App.ON;app.started=android.os.SystemClock.elapsedRealtime()-65000;Shots.size(Mini.WIDE,Mini.HIGH);Desk.mini(true);Shots.settle(500);Shots.shot("m5-mini");
        check("the small window has its button",seen("Большое окно")!=null&&seen("Настройки")==null);
        Shots.size(1200,760);click("Большое окно");check("and opens the big one",!Desk.small&&seen("Мини-окно")!=null);
        app.state=App.OFF;app.started=0;Desk.main.vaultMenu();Shots.shot("m6-vault");Shots.closeSheets();Desk.main.pinPanel();Shots.shot("m7-pin");Shots.closeSheets();
        Nets.panel(Desk.main);Shots.shot("m8-nets");Shots.closeSheets();Place.panel(Desk.main);Shots.shot("m9-place");Shots.closeSheets();
        acts();System.exit(bad?1:0);
    }
}
