package io.vela.client;

import java.io.File;
import java.nio.file.*;

public final class Tour {
    static String link(int i,String name){return "vless://3b1f7c5a-0000-4000-8000-00000000000"+i+"@s"+i+".example.org:443?type=tcp&security=reality&flow=xtls-rprx-vision&sni=www.example.org&fp=chrome&pbk=0000000000000000000000000000000000000000000&sid=0123#"+name;}
    static void servers()throws Exception{
        Shots.settle(400);
        Desk.app.acceptBatch(Profile.review(link(1,"Амстердам")+"\n"+link(2,"Хельсинки")+"\n"+link(3,"Франкфурт")+"\n"+link(4,"Варшава")),false,null);
        Shots.settle(600);
        int i=0;for(Vault.Entry e:Desk.app.data.entries.values()){long ms=new long[]{42,58,71,96}[i++%4];Desk.app.recordPing(e.id,ms,null);}
        Desk.app.changed();
    }
    public static void main(String[] a)throws Exception{
        Shots.out=Path.of(a[0]);Files.createDirectories(Shots.out);
        File home=new File(a[1]);Shots.boot(home);Shots.window();
        Shots.shot("01-first");
        servers();Shots.shot("02-home");
        Desk.main.page(1);Shots.shot("03-servers");
        Desk.main.page(2);Shots.shot("04-settings");
        System.exit(0);
    }
}
