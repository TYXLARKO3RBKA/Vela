package io.vela.client;

import android.content.SharedPreferences;
import android.graphics.Color;

/** Unset fields follow the current palette. User choices are local to the display. */
final class HomeStyle {
    static final int HELLO=0, NAME=1, DATE=2, DATE_BG=3, TIME_A=4, TIME_B=5,
            ON_BG=6, ON_INK=7, OFF_BG=8, OFF_INK=9;
    static final String[] LABELS={"Приветствие","Ник","Дата","Фон даты","Цифры 1 и 4","Цифры 2 и 3",
            "Фон ON","Текст ON","Фон OFF","Текст OFF"};
    private static final String[] KEYS={"hello","name","date","dateBg","timeA","timeB","onBg","onText","offBg","offText"};
    final Art a;
    // Zero is a sentinel. Custom RGB colours are always opaque.
    final int[] override=new int[KEYS.length];
    int greeting,date,clock,badge,shade=45;
    boolean hideName;
    String phrase="",nickname="";
    HomeStyle(Art art){a=art;}
    HomeStyle(Art art,SharedPreferences p){
        this(art);
        for(int i=0;i<KEYS.length;i++)override[i]=p.getInt("home."+KEYS[i],0);
        greeting=option(p,"greeting",3);date=option(p,"dateStyle",2);
        clock=option(p,"clock",2);badge=option(p,"badge",2);
        shade=Math.max(0,Math.min(85,p.getInt("home.shade",45)));
        hideName=p.getBoolean("home.hideName",false);
        phrase=clean(p.getString("home.phrase",""),36);
        nickname=clean(p.getString("nickname",""),24);
    }
    HomeStyle(HomeStyle s){
        this(s.a);System.arraycopy(s.override,0,override,0,override.length);
        greeting=s.greeting;date=s.date;clock=s.clock;badge=s.badge;shade=s.shade;
        hideName=s.hideName;phrase=s.phrase;nickname=s.nickname;
    }
    static int option(SharedPreferences p,String key,int max){
        int n=p.getInt("home."+key,0);return n>=0&&n<=max?n:0;
    }
    static String clean(String s,int limit){
        s=Profile.clean(s).replaceAll("[\\p{Z}\\s]+"," ").trim();
        return s.substring(0,s.offsetByCodePoints(0,Math.min(limit,s.codePointCount(0,s.length()))));
    }
    void save(SharedPreferences p){
        SharedPreferences.Editor edit=p.edit();
        for(int i=0;i<KEYS.length;i++){
            String key="home."+KEYS[i];
            if(override[i]==0)edit.remove(key);else edit.putInt(key,override[i]);
        }
        edit.putInt("home.greeting",greeting).putInt("home.dateStyle",date)
                .putInt("home.clock",clock).putInt("home.badge",badge)
                .putInt("home.shade",shade).putBoolean("home.hideName",hideName)
                .putString("home.phrase",clean(phrase,36)).putString("nickname",clean(nickname,24)).apply();
    }
    static double contrast(int x,int y){
        double l=Color.luminance(x)+.05,r=Color.luminance(y)+.05;
        return Math.max(l,r)/Math.min(l,r);
    }
    private int readable(int bg,int preferred){
        return contrast(bg,preferred)>=4.5?preferred:Art.foreground(bg);
    }
    int color(int role){
        if(override[role]!=0)return override[role];
        switch(role){
            case HELLO:return Art.mix(a.primary,Color.WHITE,.80f);
            case NAME:return Art.mix(a.ink,Color.WHITE,.93f);
            case DATE_BG:return Art.mix(0xff0a0c15,a.seed,.20f);
            case DATE:return readable(color(DATE_BG),Art.mix(a.primary,Color.WHITE,.83f));
            case TIME_A:return Art.mix(a.primary,Color.WHITE,.88f);
            case TIME_B:return Art.mix(a.primary,Color.WHITE,Color.luminance(a.primary)<.45f?.51f:.09f);
            case ON_BG:return Art.mix(a.good,0xff080e17,.69f);
            case ON_INK:return readable(color(ON_BG),Art.mix(a.good,Color.WHITE,.45f));
            case OFF_BG:return Art.mix(a.primary,0xff0a0c15,.67f);
            case OFF_INK:return readable(color(OFF_BG),Art.mix(a.primary,Color.WHITE,.79f));
            default:throw new IllegalArgumentException();
        }
    }
    String message(int hour){
        if(greeting==3)return "";
        if(greeting==2)return clean(phrase,36);
        String s=greeting==1?(hour<5||hour>=22?"Доброй ночи":hour<12?"Доброе утро":hour<17?"Добрый день":"Добрый вечер"):Welcome.greeting(hour);
        return s+(hideName?"":",");
    }
    String status(int state){
        if(state==App.HOLD||state==App.UNREACHABLE)return "!";
        if(state==App.ON)return badge==1?"ВКЛ":"ON";
        if(state==App.PAUSED)return "II";
        if(state==App.OFF)return badge==1?"ВЫКЛ":"OFF";
        return "•••";
    }
}
