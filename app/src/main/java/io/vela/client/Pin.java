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
    static final String REAL="pinReal",FALSE="pinOther",SALT="pinSalt",MISSES="pinMisses",UNTIL="pinUntil";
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
        return p.edit().putString(SALT,salt).putString(REAL,hash(real,salt)).putString(FALSE,hash(other,salt)).remove(MISSES).remove(UNTIL).commit();
    }
    static boolean remove(SharedPreferences p){return p.edit().remove(SALT).remove(REAL).remove(FALSE).remove(MISSES).remove(UNTIL).commit();}
    /** Seconds until the next try is allowed. The clock of the device may be moved, so a wait never grows past its length. */
    static long wait(SharedPreferences p,long now){return Math.max(0,Math.min(pause(p.getInt(MISSES,0)),(p.getLong(UNTIL,0)-now+999)/1000));}
    static long pause(int misses){return misses<FREE?0:Math.min(900,30L<<Math.min(5,misses-FREE));}
    /** Both codes are always compared, so the time of the answer tells nothing. */
    static int check(SharedPreferences p,String code,long now)throws GeneralSecurityException{
        if(!on(p)||wait(p,now)>0)return WRONG;
        byte[] got=hash(code,p.getString(SALT,"")).getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        boolean real=MessageDigest.isEqual(got,p.getString(REAL,"").getBytes(java.nio.charset.StandardCharsets.US_ASCII)),
            other=MessageDigest.isEqual(got,p.getString(FALSE,"").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        if(real||other){p.edit().remove(MISSES).remove(UNTIL).commit();return real?OPEN:EMPTY;}
        int n=p.getInt(MISSES,0)+1;p.edit().putInt(MISSES,n).putLong(UNTIL,now+pause(n)*1000).commit();return WRONG;
    }
}
