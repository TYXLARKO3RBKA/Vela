package io.vela.client;

import java.io.File;
import java.nio.file.*;

/** Big windows, the light theme, English and glass panels. */
public final class Wide {
    static void set(String k,Object v){var e=Desk.app.prefs.edit();if(v instanceof Boolean)e.putBoolean(k,(Boolean)v);else e.putInt(k,(Integer)v);e.commit();}
    public static void main(String[] a)throws Exception{
        Shots.out=Path.of(a[0]);Files.createDirectories(Shots.out);
        Shots.scale=1;Shots.boot(new File(a[1]));Shots.size(1000,760);Shots.window();Tour.servers();
        Shots.shot("w1-home");Desk.main.page(1);Shots.shot("w2-servers");Desk.main.page(2);Shots.shot("w3-settings");Desk.main.connection();Shots.shot("w4-sheet");Shots.closeSheets();
        set("en",true);set("mode",1);Desk.recreate();Shots.settle(500);Desk.main.page(2);Shots.shot("w5-light");Desk.main.page(0);Shots.shot("w6-light-home");
        Shots.size(360,560);Desk.recreate();Shots.shot("w7-small");
        System.exit(0);
    }
}
