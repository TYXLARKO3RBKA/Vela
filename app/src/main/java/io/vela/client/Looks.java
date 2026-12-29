package io.vela.client;

import android.content.SharedPreferences;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Ready styles and the user's own. A style is colours, wallpaper, places of blocks and animations, written as one short text.
 * It never holds names, greetings, files, servers or protection settings. */
final class Looks {
    static final String PREFIX="vela-style:",BACKUP="lookBefore",OWN="lookMine",BOARD="full.board";
    static final int SLOTS=3;
    static final String[] NAMES={"Хакер","Море","Неон","Космос","Сакура","Закат","Ретро","Аквариум","Пончик","Клетки","Чисто","Ночь","Жидкое стекло","Лёд","Гранат"};
    static final String[] ABOUT={"Матрица, зелёный неон и приборы","Парусник плывёт под кнопками","Эквалайзер от скорости VPN и фейерверк",
        "Полёт сквозь звёзды и огромная кнопка","Лепестки и мягкие пружинки","Огонь снизу, кнопка под большим пальцем",
        "Трубы, как на старой заставке","Рыбки из символов и пузыри","Пончик крутится вокруг кнопки","Живые клетки и пиксели","Только кнопка и сервер","Чёрный фон без анимаций",
        "Плитки из стекла и меню-капля","Светлое стекло, часы и плитки","Тёмное красное стекло и полёт сквозь звёзды"};
    /** Numbers of a style with their limits. */
    private static final String[] NUMBERS={"palette","mode","powerMotion","powerTempo",Backdrop.MODE,Backdrop.SPEED,Snowfall.KEY,
        Effects.CONNECT,Effects.PAGES,Effects.TOUCH,"home.clock","home.dateStyle","home.badge","full.shape","easy.shape",Fonts.KEY,Art.CORNERS,
        Glass.ON,Glass.CLEAR,Glass.BLUR,Glass.DOCK,Glass.HAZE,Glass.KEYS,Glass.PANEL,Glass.MATTE};
    private static final int[] MIN={0,0,0,50,0,20,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},
        MAX={App.PALETTES.length-1,2,Power.MOTIONS.length-1,200,Backdrop.LABELS.length-1,300,Snowfall.LABELS.length-1,
            Effects.CONNECTS.length-1,Effects.PAGE.length-1,Effects.TOUCHES.length-1,2,2,2,Power.SHAPES.length-1,Power.SHAPES.length-1,Fonts.NAMES.length-1,Art.EDGES.length-1,1,100,100,1,1,100,100,1};
    private static final String[] COLORS=new String[ThemeCode.COLORS.length+4];
    static{System.arraycopy(ThemeCode.COLORS,0,COLORS,0,ThemeCode.COLORS.length);for(int i=0;i<3;i++)COLORS[ThemeCode.COLORS.length+i]="tri"+i;COLORS[ThemeCode.COLORS.length+3]=Art.SEED;}
    private Looks(){}

    private static final class Make {
        final Map<String,Object> m=new HashMap<>();
        Make(int palette,int mode,int wall,int shape){set("palette",palette).set("mode",mode).set(Backdrop.MODE,wall).set("full.shape",shape).set("easy.shape",shape).set(Snowfall.KEY,Snowfall.OFF);}
        Make set(String key,int value){m.put(key,value);return this;}
        Make inks(int... c){for(int i=0;i<6;i++)m.put("ink"+i,c[i]);return this;}
        Make moves(int connect,int pages,int touch,int button){return set(Effects.CONNECT,connect).set(Effects.PAGES,pages).set(Effects.TOUCH,touch).set("powerMotion",button);}
        Make glass(int clear,int blur){return set(Glass.ON,1).set(Glass.CLEAR,clear).set(Glass.BLUR,blur).set(Glass.DOCK,1);}
        Make board(int kind,Map<String,Integer> high){if(kind>=0)m.put(BOARD,Board.write(Board.preset(kind,high)));return this;}
    }
    private static int wall(int scene){return Backdrop.FIRST+scene;}
    static Map<String,Object> ready(int n,Map<String,Integer> high){
        switch(n){
            case 0:return new Make(5,2,wall(0),2).inks(0xff07100b,0xff102018,0xff5dffa0,0xffdcffe8,0xff8dffc0,0xffffa79f).moves(Effects.PIXELS,1,2,1).board(3,high).m;
            case 1:return new Make(8,2,wall(9),1).moves(Effects.SAIL,0,1,3).board(5,high).m;
            case 2:return new Make(5,2,wall(10),0).inks(0xff120b1f,0xff22133a,0xffff7abf,0xffffe9f6,0xff7df2d0,0xffffb0a0).moves(Effects.FIREWORKS,3,2,2).board(2,high).m;
            case 3:return new Make(11,2,wall(6),1).moves(Effects.FIREWORKS,4,1,2).board(1,high).m;
            case 4:return new Make(4,1,wall(8),0).moves(Effects.CONFETTI,2,3,3).m;
            case 5:return new Make(5,2,wall(5),0).inks(0xff1a0f0c,0xff2b1a14,0xffffa45c,0xfffff0e4,0xff9be8a8,0xffffaaa0).moves(Effects.CONFETTI,2,1,1).board(0,high).m;
            case 6:return new Make(7,2,wall(1),2).moves(Effects.PIXELS,5,0,0).board(3,high).set("home.clock",1).m;
            case 7:return new Make(1,1,wall(2),1).moves(Effects.WAVE,2,3,3).board(2,high).m;
            case 8:return new Make(2,2,wall(3),1).moves(Effects.WAVE,2,1,2).m;
            case 9:return new Make(9,1,wall(4),2).moves(Effects.PIXELS,1,2,1).m;
            case 10:return new Make(10,0,Backdrop.OFF,1).moves(0,1,0,4).board(4,high).set("home.badge",2).m;
            case 12:return new Make(11,2,Backdrop.SMOOTH,Power.TILE).glass(70,45).moves(Effects.WAVE,0,1,2).board(6,high).m;
            case 13:return new Make(8,1,Backdrop.SMOOTH,Power.TILE).glass(75,55).moves(Effects.CONFETTI,0,3,3).board(7,high).m;
            case 14:return new Make(9,2,wall(6),0).glass(65,40).moves(Effects.FIREWORKS,0,1,0).m;
            default:return new Make(5,2,Backdrop.OFF,1).inks(0xff000000,0xff121317,0xffe4e7ee,0xfff4f5f8,0xff80dfbb,0xffffb4ae).moves(0,5,0,4).m;
        }
    }
    static Map<String,Integer> sizes(float font,int wide,boolean compact,int room){Map<String,Integer> m=sizes(font,wide,compact);m.put(Board.ROOM,room);return m;}
    /** Heights of the blocks in dp, for a layout that is made without the home screen. */
    static Map<String,Integer> sizes(float font,int wide,boolean compact){
        Map<String,Integer> m=new HashMap<>();float more=Math.max(0,font-1);int side=(wide<360?59:71)+20;
        m.put("landscape",compact?128:147);m.put("graph",74);m.put("stats",78+Math.round(46*more));m.put("list",70+Math.round(42*more));
        m.put("status",35);m.put("server",60);m.put("refresh",side);m.put("ping",side);m.put("power",compact?174:211);return m;
    }

    /** The style on the screen now. Only values that were set. */
    static Map<String,Object> take(SharedPreferences p){
        Map<String,?> all=p.getAll();Map<String,Object> out=new HashMap<>();
        for(int i=0;i<NUMBERS.length;i++)if(all.get(NUMBERS[i]) instanceof Integer){int v=(Integer)all.get(NUMBERS[i]);if(v>=MIN[i]&&v<=MAX[i])out.put(NUMBERS[i],v);}
        for(String key:COLORS)if(all.get(key) instanceof Integer&&(Integer)all.get(key)!=0)out.put(key,(Integer)all.get(key)|0xff000000);
        Object board=all.get(BOARD);if(board instanceof String&&Board.read((String)board)!=null)out.put(BOARD,board);
        return out;
    }
    static void put(SharedPreferences.Editor e,Map<String,Object> look){
        List<String> keys=new ArrayList<>(Arrays.asList(NUMBERS));keys.addAll(Arrays.asList(COLORS));keys.add(BOARD);
        for(String key:keys){
            Object v=look.get(key);
            if(v instanceof Integer)e.putInt(key,(Integer)v);else if(v instanceof String)e.putString(key,(String)v);else e.remove(key);
        }
    }
    static String write(Map<String,Object> look){
        StringBuilder s=new StringBuilder("1");
        for(String key:new TreeSet<>(look.keySet()))s.append('|').append(key).append('=').append(look.get(key));
        return s.toString();
    }
    /** Null when anything is unknown, repeated, out of limits or unreadable. */
    static Map<String,Object> read(String text){
        if(text==null||text.length()>1500)return null;
        String[] parts=text.split("\\|",-1);if(!parts[0].equals("1"))return null;
        Map<String,Object> out=new HashMap<>();
        try{
            for(int i=1;i<parts.length;i++){
                int at=parts[i].indexOf('=');if(at<1)return null;
                String key=parts[i].substring(0,at),value=parts[i].substring(at+1);int n=Arrays.asList(NUMBERS).indexOf(key);
                if(out.containsKey(key))return null;
                if(key.equals(BOARD)){if(Board.read(value)==null)return null;out.put(key,Board.write(Board.read(value)));continue;}
                int v=Integer.parseInt(value);
                if(n>=0){if(v<MIN[n]||v>MAX[n])return null;}
                else if(!Arrays.asList(COLORS).contains(key)||v>>>24!=255)return null;
                out.put(key,v);
            }
        }catch(NumberFormatException e){return null;}
        if(Integer.valueOf(Art.PAPER).equals(out.get("palette"))&&!out.containsKey(Art.SEED))return null;
        if(Integer.valueOf(5).equals(out.get("palette"))){
            int[] inks=new int[6];for(int i=0;i<6;i++){if(!(out.get("ink"+i) instanceof Integer))return null;inks[i]=(Integer)out.get("ink"+i);}
            if(!Design.readable(inks))return null;
        }
        return out;
    }
    private static String sum(byte[] data){java.util.zip.CRC32 c=new java.util.zip.CRC32();c.update(data);return String.format(Locale.ROOT,"%08x",c.getValue());}
    /** A photo or a video cannot travel in a text, so the wallpaper is left out. */
    static String code(Map<String,Object> look){
        Map<String,Object> m=new HashMap<>(look);Object wall=m.get(Backdrop.MODE);
        if(Integer.valueOf(Backdrop.PHOTO).equals(wall)||Integer.valueOf(Backdrop.MOVIE).equals(wall))m.put(Backdrop.MODE,Backdrop.OFF);
        byte[] data=write(m).getBytes(StandardCharsets.UTF_8);
        return PREFIX+sum(data)+Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }
    static boolean matches(String text){return text!=null&&text.trim().regionMatches(true,0,PREFIX,0,PREFIX.length());}
    static Map<String,Object> decode(String text){
        if(!matches(text)||text.trim().length()>2200)return null;
        String raw=text.trim().substring(PREFIX.length());if(raw.length()<9)return null;
        try{
            byte[] data=Base64.getUrlDecoder().decode(raw.substring(8));
            return sum(data).equals(raw.substring(0,8))?read(new String(data,StandardCharsets.UTF_8)):null;
        }catch(IllegalArgumentException e){return null;}
    }
    /** Number of the ready style on the screen, or -1 when the user changed something. */
    static int match(SharedPreferences p,Map<String,Integer> high){
        Map<String,Object> now=take(p);for(int i=0;i<NAMES.length;i++)if(ready(i,high).equals(now))return i;return -1;
    }
}
