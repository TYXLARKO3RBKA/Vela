package io.vela.client;

import android.content.SharedPreferences;
import java.io.File;
import java.nio.file.*;

public final class GlassTour {
    static void look(int palette,int theme,int wall,int clear,int blur){
        Desk.app.prefs.edit().putBoolean("glassSeen",true).putInt("palette",palette).putInt("theme",theme).putInt(Glass.ON,1).putInt(Glass.DOCK,1).putInt(Backdrop.MODE,wall).putInt(Glass.CLEAR,clear).putInt(Glass.BLUR,blur).commit();
        Desk.recreate();
    }
    public static void main(String[] a)throws Exception{
        Shots.out=Path.of(a[0]);Files.createDirectories(Shots.out);
        Shots.boot(new File(a[1]));Shots.window();Tour.servers();Shots.settle(200);
        String only=System.getProperty("only","");
        int[][] all={{8,2,6,60,45},{8,1,2,60,45},{9,2,7,80,30},{4,2,2,70,45},{0,1,8,60,45}};
        for(int i=0;i<all.length;i++){
            int[] v=all[i];look(v[0],v[1],v[2],v[3],v[4]);Desk.main.page(0);Shots.shot("g"+i+"-home");
            if(i<3){Desk.main.page(1);Shots.shot("g"+i+"-servers");Desk.main.page(2);Shots.settle(500);android.view.Window.scroll(300,700,0,-170);Shots.shot("g"+i+"-settings");}
        }
        look(9,2,7,70,45);Desk.main.glassPanel();Shots.shot("g9-panel");
        System.exit(0);
    }
}
