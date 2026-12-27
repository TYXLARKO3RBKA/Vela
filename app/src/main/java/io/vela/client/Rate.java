package io.vela.client;

import java.util.Locale;

/** Counters are always bytes. Only the speed labels change units. */
final class Rate {
    static final String BACKGROUND="speed.backgroundTransparency",CONTENT="speed.contentTransparency",BITS="speed.bits";
    static int percent(int value){return Math.max(0,Math.min(100,value));}
    static int alpha(int transparent){return Math.round(255*(100-percent(transparent))/100f);}
    static long perSecond(long bytes,long millis){
        return bytes<=0||millis<=0?0:Math.round(bytes*1000d/millis);
    }
    static String label(long bytesPerSecond,boolean bits,boolean english){
        if(bytesPerSecond<0)return "—";
        double speed=bytesPerSecond*(bits?8d:1d);
        int base=bits?1000:1024,n=0;
        while(speed>=base&&n<5){speed/=base;n++;}
        String unit=bits?(english?"bit/s":"бит/с"):(english?"B/s":"Б/с");
        String prefix=(english?new String[]{"","k","M","G","T","P"}:new String[]{"","к","М","Г","Т","П"})[n];
        if(!bits&&n>0)prefix=english?prefix.toUpperCase(Locale.ROOT)+"i":prefix.toUpperCase(Locale.ROOT);
        return String.format(english?Locale.ROOT:Locale.forLanguageTag("ru"),n==0||speed>=100?"%.0f %s":"%.1f %s",speed,prefix+unit);
    }
    static void example(long[][] lines){
        for(int i=0;i<lines[0].length;i++){
            lines[0][i]=(long)(1600000+710000*Math.sin(.31*i)+430000*Math.cos(.93*i));
            lines[1][i]=(long)(450000+180000*Math.cos(.7*i)+130000*Math.sin(.23*i));
        }
    }
}
