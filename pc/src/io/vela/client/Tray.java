package io.vela.client;

import android.app.Notification;
import android.content.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;

/** The icon near the clock on Windows. On Linux the panel is asked through D-Bus, see TrayLink. */
final class Tray {
    private static TrayIcon icon;private static volatile Notification last;private static String shown="";
    static void start(){
        if(!Session.WINDOWS){TrayLink.start();return;}
        EventQueue.invokeLater(()->{
            try{
                if(!SystemTray.isSupported())return;
                TrayIcon t=new TrayIcon(picture(false),"Vela");t.setImageAutoSize(true);
                t.addActionListener(e->Desk.app.ui.post(Desk::show));
                t.addMouseListener(new java.awt.event.MouseAdapter(){@Override public void mouseClicked(java.awt.event.MouseEvent e){if(e.getButton()==1)Desk.app.ui.post(Desk::show);}});
                SystemTray.getSystemTray().add(t);icon=t;menu();
            }catch(AWTException|RuntimeException|LinkageError e){icon=null;}
        });
    }
    private static Image picture(boolean on)throws RuntimeException{
        BufferedImage b=new BufferedImage(32,32,BufferedImage.TYPE_INT_ARGB);Graphics2D g=b.createGraphics();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(on?new Color(0x2fae7c):new Color(0x77818c));g.fillOval(1,1,30,30);g.setColor(Color.WHITE);
        g.fillPolygon(new int[]{17,17,26},new int[]{6,20,20},3);g.fillPolygon(new int[]{15,15,8},new int[]{10,20,20},3);g.fillRoundRect(8,22,17,3,3,3);g.dispose();return b;
    }
    /** Title → action. The same list serves both systems. */
    static LinkedHashMap<String,Runnable> items(){
        LinkedHashMap<String,Runnable> m=new LinkedHashMap<>();App a=Desk.app;boolean en=a.prefs.getBoolean("en",false);
        m.put(en?"Open Vela":"Открыть Vela",()->a.ui.post(Desk::show));
        Notification n=last;
        if(n==null||a.state==App.OFF)m.put(en?"Connect":"Подключить",()->a.ui.post(Desk::toggle));
        else for(Notification.Action x:n.actions)m.put(en?Lang.english(x.title):x.title,()->a.ui.post(()->x.intent.context.startService(x.intent.intent)));
        m.put(en?"Quit":"Выйти",()->a.ui.post(Desk::quit));return m;
    }
    static String title(){App a=Desk.app;return a==null?"Vela":"Vela · "+Quick.status(a,a.prefs.getBoolean("en",false));}
    static boolean on(){return Desk.app!=null&&Desk.app.state==App.ON;}
    static void notice(Notification n){last=n;update();}
    static void update(){
        if(Desk.app==null)return;
        // The speed changes every second. The panel hears only about new states and buttons.
        String now=title()+items().keySet();if(now.equals(shown))return;shown=now;
        if(!Session.WINDOWS){TrayLink.changed();return;}
        EventQueue.invokeLater(()->{if(icon!=null)menu();});
    }
    private static void menu(){
        icon.setToolTip(title());icon.setImage(picture(on()));PopupMenu p=new PopupMenu();
        items().forEach((s,r)->{MenuItem i=new MenuItem(s);i.addActionListener(e->r.run());p.add(i);});icon.setPopupMenu(p);
    }
    static void balloon(String a,String b){EventQueue.invokeLater(()->{if(icon!=null)icon.displayMessage(a,b,TrayIcon.MessageType.NONE);});}
    static void stop(){if(Session.WINDOWS&&icon!=null)try{SystemTray.getSystemTray().remove(icon);}catch(RuntimeException e){}}
}
