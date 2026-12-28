package io.vela.client;

import java.io.*;
import java.nio.*;
import java.nio.file.Path;
import java.util.*;

/** StatusNotifierItem for Linux panels, with a menu. Without a panel or a bus Vela simply has no icon. */
final class TrayLink {
    private static final String ITEM="org.kde.StatusNotifierItem",MENU="com.canonical.dbusmenu",PATH="/StatusNotifierItem",LIST="/MenuBar",WATCH="org.kde.StatusNotifierWatcher",PROPS="org.freedesktop.DBus.Properties";
    private static volatile Bus bus;private static volatile int revision=1;
    private static volatile List<Map.Entry<String,Runnable>> rows=List.of();
    static void start(){
        Path to=Bus.address();if(to==null)return;
        Thread t=new Thread(()->{
            for(int fails=0;fails<5;fails++){
                try(Bus b=new Bus(to)){bus=b;b.serve(TrayLink::call);}catch(IOException|RuntimeException e){}finally{bus=null;}
                try{Thread.sleep(3000);}catch(InterruptedException e){return;}
            }
        },"vela-tray");t.setDaemon(true);t.start();
    }
    static void changed(){
        rows=List.copyOf(Tray.items().entrySet());revision++;Bus b=bus;if(b==null||b.name.isEmpty())return;
        Thread.ofVirtual().start(()->{try{
            b.signal(PATH,ITEM,"NewIcon","");b.signal(PATH,ITEM,"NewToolTip","");b.signal(PATH,ITEM,"NewTitle","");
            b.signal(LIST,MENU,"LayoutUpdated","ui",revision,0);
        }catch(IOException e){}});
    }
    private static String own(){return "org.kde.StatusNotifierItem-"+ProcessHandle.current().pid()+"-1";}
    private static void register(Bus b)throws IOException{b.call(WATCH,"/StatusNotifierWatcher",WATCH,"RegisterStatusNotifierItem","s",own());}
    private static Object[] call(Bus.Message m)throws Exception{
        Bus b=bus;
        if(m.type==0){
            rows=List.copyOf(Tray.items().entrySet());
            b.call("org.freedesktop.DBus","/org/freedesktop/DBus","org.freedesktop.DBus","RequestName","su",own(),4);
            // A panel that starts later is told as well.
            b.call("org.freedesktop.DBus","/org/freedesktop/DBus","org.freedesktop.DBus","AddMatch","s","type='signal',sender='org.freedesktop.DBus',member='NameOwnerChanged',arg0='"+WATCH+"'");
            register(b);return null;
        }
        if(m.type==Bus.SIGNAL){if(m.member.equals("NameOwnerChanged")&&WATCH.equals(m.args[0])&&!"".equals(m.args[2]))register(b);return null;}
        if(m.iface.equals(PROPS)){
            Map<String,Bus.Any> all=m.path.equals(LIST)?menu():item();
            if(m.member.equals("GetAll"))return new Object[]{"a{sv}",all};
            if(m.member.equals("Get")){Bus.Any v=all.get(m.args[1]);return v==null?null:new Object[]{"v",v};}
            return null;
        }
        if(m.path.equals(PATH)){
            if(m.member.matches("Activate|SecondaryActivate")){Desk.app.ui.post(Desk::show);return new Object[]{""};}
            if(m.member.matches("ContextMenu|Scroll|ProvideXdgActivationToken"))return new Object[]{""};
        }
        if(m.path.equals(LIST))switch(m.member){
            case "GetLayout":{
                List<Object> kids=new ArrayList<>();List<Map.Entry<String,Runnable>> r=rows;boolean top=((Integer)m.args[0])==0;
                if(top)for(int i=0;i<r.size();i++)kids.add(new Bus.Any("(ia{sv}av)",new Object[]{i+1,row(r.get(i).getKey()),List.of()}));
                return new Object[]{"u(ia{sv}av)",revision,new Object[]{m.args[0],top?Map.of("children-display",new Bus.Any("s","submenu")):Map.of(),kids}};
            }
            case "GetGroupProperties":{
                List<Object> out=new ArrayList<>();List<Map.Entry<String,Runnable>> r=rows;List<?> ids=(List<?>)m.args[0];
                for(int i=0;i<r.size();i++)if(ids.isEmpty()||ids.contains(i+1))out.add(new Object[]{i+1,row(r.get(i).getKey())});
                return new Object[]{"a(ia{sv})",out};
            }
            case "Event":press((Integer)m.args[0],(String)m.args[1]);return new Object[]{""};
            case "EventGroup":for(Object x:(List<?>)m.args[0])press((Integer)((Object[])x)[0],(String)((Object[])x)[1]);return new Object[]{"ai",List.of()};
            case "AboutToShow":return new Object[]{"b",false};
            case "AboutToShowGroup":return new Object[]{"aiai",List.of(),List.of()};
            default:
        }
        return null;
    }
    private static void press(int id,String what){List<Map.Entry<String,Runnable>> r=rows;if(what.equals("clicked")&&id>0&&id<=r.size())r.get(id-1).getValue().run();}
    private static Map<String,Bus.Any> row(String title){return Map.of("label",new Bus.Any("s",title.replace("_","__")),"enabled",new Bus.Any("b",true),"visible",new Bus.Any("b",true));}
    private static Map<String,Bus.Any> menu(){return Map.of("Version",new Bus.Any("u",3),"TextDirection",new Bus.Any("s","ltr"),"Status",new Bus.Any("s","normal"),"IconThemePath",new Bus.Any("as",List.of()));}
    private static Map<String,Bus.Any> item(){
        Map<String,Bus.Any> m=new LinkedHashMap<>();
        m.put("Category",new Bus.Any("s","Communications"));m.put("Id",new Bus.Any("s","vela"));m.put("Title",new Bus.Any("s",Tray.title()));m.put("Status",new Bus.Any("s","Active"));m.put("WindowId",new Bus.Any("i",0));
        m.put("IconName",new Bus.Any("s",""));m.put("IconThemePath",new Bus.Any("s",""));m.put("IconPixmap",new Bus.Any("a(iiay)",List.<Object>of(picture(24),picture(48))));
        m.put("OverlayIconName",new Bus.Any("s",""));m.put("OverlayIconPixmap",new Bus.Any("a(iiay)",List.of()));m.put("AttentionIconName",new Bus.Any("s",""));m.put("AttentionIconPixmap",new Bus.Any("a(iiay)",List.of()));m.put("AttentionMovieName",new Bus.Any("s",""));
        m.put("ToolTip",new Bus.Any("(sa(iiay)ss)",new Object[]{"",List.of(),Tray.title(),""}));m.put("ItemIsMenu",new Bus.Any("b",false));m.put("Menu",new Bus.Any("o",LIST));return m;
    }
    /** The sail, bright while the VPN works. Pixels go as ARGB, big end first. */
    private static Object[] picture(int n){
        try(io.github.humbleui.skija.Surface s=io.github.humbleui.skija.Surface.makeRasterN32Premul(n,n);io.github.humbleui.skija.Paint p=new io.github.humbleui.skija.Paint().setAntiAlias(true).setColor(Tray.on()?0xff5fe0ae:0xffe6e9ee)){
            var c=s.getCanvas();c.clear(0);c.scale(n/24f,n/24f);
            try(var a=io.github.humbleui.skija.Path.makeFromSVGString("M13 2.5V16H21.5Z");var b=io.github.humbleui.skija.Path.makeFromSVGString("M11 6V16H4.5Z");var d=io.github.humbleui.skija.Path.makeFromSVGString("M2.5 18H21.5L18.5 21.8H5.5Z")){c.drawPath(a,p);c.drawPath(b,p);c.drawPath(d,p);}
            try(var bits=new io.github.humbleui.skija.Bitmap()){
                bits.allocPixels(new io.github.humbleui.skija.ImageInfo(n,n,io.github.humbleui.skija.ColorType.BGRA_8888,io.github.humbleui.skija.ColorAlphaType.UNPREMUL));
                s.readPixels(bits,0,0);byte[] px=bits.readPixels();
                IntBuffer in=ByteBuffer.wrap(px).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();ByteBuffer out=ByteBuffer.allocate(px.length);while(in.hasRemaining())out.putInt(in.get());
                return new Object[]{n,n,out.array()};
            }
        }
    }
}
