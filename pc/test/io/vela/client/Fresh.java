package io.vela.client;

import java.io.File;
import java.nio.file.*;

/** Pictures of what 5.1.0 adds: the sailor, fonts, corners, shapes and colours of a photo. */
public final class Fresh {
    private static void home(String name,int state,Object... prefs)throws Exception{
        android.content.SharedPreferences.Editor e=Desk.main.app.prefs.edit();
        for(int i=0;i<prefs.length;i+=2)if(prefs[i+1] instanceof Boolean)e.putBoolean((String)prefs[i],(Boolean)prefs[i+1]);else e.putInt((String)prefs[i],(Integer)prefs[i+1]);
        e.commit();Desk.main.recreate();Desk.main.app.state=state;Desk.main.page(0);Shots.shot(name);
    }
    public static void main(String[] a)throws Exception{
        Shots.out=Path.of(a[0]);Files.createDirectories(Shots.out);
        Shots.scale=1;Shots.boot(new File(a[1]));Shots.window();Tour.servers();
        home("f-off",App.OFF,"full.mate",true);
        home("f-on",App.ON);
        home("f-sad",App.UNREACHABLE,Mate.WEAR,2,Mate.COAT,1,"mode",2);
        home("f-round",App.OFF,Fonts.KEY,1,Art.CORNERS,2,"full.shape",Power.HEART,Mate.WEAR,3);
        home("f-pixel",App.ON,Fonts.KEY,2,Art.CORNERS,0,"full.shape",Power.HELM,Mate.WEAR,1);
        home("f-mono",App.OFF,Fonts.KEY,3,Art.CORNERS,1,"full.shape",Power.DROP,"palette",Art.PAPER,Art.SEED,Tint.anchor(0xff2f8f5b),"mode",1);
        home("f-star",App.ON,Fonts.KEY,0,"full.shape",Power.STAR,Mate.WEAR,4);
        Main m=Desk.main;m.matePanel();Shots.shot("p-mate");Shots.closeSheets();m.fontPanel();Shots.shot("p-font");Shots.closeSheets();
        m.cornerPanel();Shots.shot("p-corner");Shots.closeSheets();m.layoutPanel();Shots.shot("p-layout");Shots.closeSheets();
        java.lang.reflect.Method ask=Design.class.getDeclaredMethod("colorsOf",int.class);ask.setAccessible(true);ask.invoke(m,Tint.seed(new int[]{0xffc2602a,0xffd07040,0xff203040}));Shots.shot("p-photo");Shots.closeSheets();
        m.stylePanel();Shots.shot("p-style");Shots.closeSheets();
        // He must move while the VPN works and stop when the window loses the focus.
        java.lang.reflect.Field at=Mate.class.getDeclaredField("time"),he=Main.class.getDeclaredField("mate");at.setAccessible(true);he.setAccessible(true);
        Mate mate=(Mate)he.get(m);float t0=at.getFloat(mate);Shots.settle(1500);float t1=at.getFloat(mate);
        mate.allowMotion(false);Shots.settle(500);float t2=at.getFloat(mate);Shots.settle(700);System.out.println("moves "+(t1>t0+.8)+" "+(t1-t0)+" stops "+(at.getFloat(mate)==t2));
        Shots.settle(200);System.out.println("en "+Lang.english("Морячок"));
        m.arrange();Shots.shot("p-arrange");System.exit(0);
    }
}
