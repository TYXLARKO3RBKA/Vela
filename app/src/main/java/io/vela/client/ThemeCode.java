package io.vela.client;

import java.security.MessageDigest;
import java.util.*;

/** A fixed-size theme code for a QR. Colours and display options only: no names, greetings,
 * photos, servers or links. Unknown versions and values out of range are rejected. */
final class ThemeCode {
    static final String PREFIX="vela-theme:";
    private static final int VERSION=1;
    private static final String[] OPTIONS={"palette","mode","motion","powerMotion","powerTempo",
        "home.greeting","home.dateStyle","home.clock","home.badge","home.shade"};
    private static final int[] MIN={0,0,1,0,50,0,0,0,0,0},MAX={11,2,50,4,200,3,2,2,2,85},FALLBACK={4,0,10,0,100,0,0,0,0,45};
    private static final int INKS=6;
    static final String[] COLORS={"ink0","ink1","ink2","ink3","ink4","ink5","home.hello","home.name","home.date",
        "home.dateBg","home.timeA","home.timeB","home.onBg","home.onText","home.offBg","home.offText"};
    private ThemeCode(){}
    static boolean matches(String text){return text!=null&&text.trim().regionMatches(true,0,PREFIX,0,PREFIX.length());}
    private static byte[] sum(byte[] data,int length)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");md.update(data,0,length);
        return Arrays.copyOf(md.digest(),4);
    }
    static String encode(Map<String,?> values)throws Exception{
        java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
        out.write(VERSION);
        for(int i=0;i<OPTIONS.length;i++){
            Object raw=values.get(OPTIONS[i]);
            int n=raw instanceof Integer?(Integer)raw:FALLBACK[i];
            if(n<MIN[i]||n>MAX[i])n=FALLBACK[i];
            // A custom greeting is personal text. It stays on this phone.
            if(OPTIONS[i].equals("home.greeting")&&n==2)n=0;
            out.write(n);
        }
        boolean custom=out.toByteArray()[1]==5;
        int mask=0;java.io.ByteArrayOutputStream colors=new java.io.ByteArrayOutputStream();
        for(int i=0;i<COLORS.length;i++){
            Object raw=values.get(COLORS[i]);
            if(!(raw instanceof Integer)||(Integer)raw==0||i<INKS&&!custom)continue;
            int c=(Integer)raw;mask|=1<<i;colors.write(c>>16);colors.write(c>>8);colors.write(c);
        }
        out.write(mask>>8);out.write(mask);out.write(colors.toByteArray());
        byte[] body=out.toByteArray();out.write(sum(body,body.length));
        return PREFIX+Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
    }
    /** Null means "return this colour to the palette". Keys not in the map stay unchanged. */
    static Map<String,Integer> decode(String text)throws Profile.Problem{
        try{
            String raw=text.trim();
            if(!matches(raw)||raw.length()>120)throw new IllegalArgumentException();
            byte[] b=Base64.getUrlDecoder().decode(raw.substring(PREFIX.length()));
            int head=1+OPTIONS.length+2;
            if(b.length<head+4||b[0]!=VERSION)throw new IllegalArgumentException();
            int mask=(b[head-2]&255)<<8|b[head-1]&255;
            if(b.length!=head+3*Integer.bitCount(mask)+4||
                !Arrays.equals(sum(b,b.length-4),Arrays.copyOfRange(b,b.length-4,b.length)))throw new IllegalArgumentException();
            Map<String,Integer> result=new LinkedHashMap<>();
            for(int i=0;i<OPTIONS.length;i++){
                int n=b[i+1]&255;
                if(n<MIN[i]||n>MAX[i]||OPTIONS[i].equals("home.greeting")&&n==2)throw new IllegalArgumentException();
                result.put(OPTIONS[i],n);
            }
            boolean custom=result.get("palette")==5;
            int inks=mask&((1<<INKS)-1);
            if(custom?inks!=(1<<INKS)-1:inks!=0)throw new IllegalArgumentException();
            for(int i=0,at=head;i<COLORS.length;i++){
                if((mask&1<<i)!=0){
                    result.put(COLORS[i],0xff000000|(b[at]&255)<<16|(b[at+1]&255)<<8|b[at+2]&255);at+=3;
                }else if(i>=INKS)result.put(COLORS[i],null);
            }
            return result;
        }catch(Exception invalid){throw new Profile.Problem("Код темы повреждён или создан в другой версии Vela");}
    }
}
