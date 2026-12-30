package io.vela.client;

import android.content.SharedPreferences;
import java.security.*;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * A code of Vela itself. The second code opens an empty Vela. It hides the servers from somebody who looks over the
 * shoulder or asks to open the app. It is no protection from a study of the whole device: the settings show that codes exist.
 */
final class Pin {
    static final String REAL="pinReal",FALSE="pinOther",SALT="pinSalt",MISSES="pinMisses",SINCE="pinSince",BOOT="pinBoot";
    static final int WRONG=0,OPEN=1,EMPTY=2,LEAST=4,MOST=12,FREE=5,ROUNDS=150000;
    private Pin(){}
    static boolean on(SharedPreferences p){return !p.getString(REAL,"").isEmpty();}
    static boolean fits(String s){return s.matches("[0-9]{"+LEAST+","+MOST+"}");}
    static String hash(String code,String salt)throws GeneralSecurityException{
        PBEKeySpec spec=new PBEKeySpec(code.toCharArray(),Base64.getDecoder().decode(salt),ROUNDS,256);
        try{return Base64.getEncoder().encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded());}
        finally{spec.clearPassword();}
    }
    static boolean save(SharedPreferences p,String real,String other)throws GeneralSecurityException{
        if(!fits(real)||!fits(other)||real.equals(other))return false;
        byte[] raw=new byte[16];new SecureRandom().nextBytes(raw);String salt=Base64.getEncoder().encodeToString(raw);
        return p.edit().putString(SALT,salt).putString(REAL,hash(real,salt)).putString(FALSE,hash(other,salt)).remove(MISSES).remove(SINCE).remove(BOOT).commit();
    }
    static boolean remove(SharedPreferences p){return p.edit().remove(SALT).remove(REAL).remove(FALSE).remove(MISSES).remove(SINCE).remove(BOOT).commit();}
    /** Counts up since the device was started and cannot be moved in the settings, unlike the clock on the wall. */
    static long now(){return android.os.SystemClock.elapsedRealtime();}
    static int boot(android.content.Context c){return android.provider.Settings.Global.getInt(c.getContentResolver(),"boot_count",0);}
    /** Seconds until the next try. After a restart of the device the whole pause begins again. */
    static long wait(SharedPreferences p,long now,int boot){
        long whole=pause(p.getInt(MISSES,0));if(whole==0)return 0;
        long since=p.getLong(SINCE,-1);
        if(since<0||now<since||p.getInt(BOOT,-1)!=boot){since=now;p.edit().putLong(SINCE,now).putInt(BOOT,boot).commit();}
        return Math.max(0,(since+whole*1000-now+999)/1000);
    }
    static long pause(int misses){return misses<FREE?0:Math.min(900,30L<<Math.min(5,misses-FREE));}
    /** Both codes are always compared, so the time of the answer tells nothing. */
    static int check(SharedPreferences p,String code,long now,int boot)throws GeneralSecurityException{
        if(!on(p)||wait(p,now,boot)>0)return WRONG;
        byte[] got=hash(code,p.getString(SALT,"")).getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        boolean real=MessageDigest.isEqual(got,p.getString(REAL,"").getBytes(java.nio.charset.StandardCharsets.US_ASCII)),
            other=MessageDigest.isEqual(got,p.getString(FALSE,"").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        // The second code is known to others, so it must not give new tries at the main one.
        if(other)return EMPTY;
        if(real){p.edit().remove(MISSES).remove(SINCE).remove(BOOT).commit();return OPEN;}
        int n=p.getInt(MISSES,0)+1;p.edit().putInt(MISSES,n).putLong(SINCE,now).putInt(BOOT,boot).commit();return WRONG;
    }
}
