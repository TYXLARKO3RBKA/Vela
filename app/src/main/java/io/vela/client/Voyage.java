package io.vela.client;

import android.content.SharedPreferences;

/** Days with a working VPN open new things for the sailor. A count and the last day, nothing else, only on this device. */
final class Voyage {
    static final String DAYS="voyageDays",LAST="voyageLast",BOAT="mateBoat",PLACE="matePlace";
    static final String[] BOATS={"Деревянная","Белая","Чёрная","Золотая"},PLACES={"Море","Остров","Маяк","Луна"};
    /** Hats after the first six open with days too. */
    static final int[] HAT={0,0,0,0,0,0,3,7,30},BOATING={0,5,14,60},SIGHT={0,10,21,45};
    private Voyage(){}
    static int days(SharedPreferences p){return Math.max(0,p.getInt(DAYS,0));}
    /** Returns the new count when this day is counted for the first time, otherwise 0. */
    static int sail(SharedPreferences p,long today){
        long last=p.getLong(LAST,Long.MIN_VALUE);
        // A clock that was moved back must not count days twice.
        if(last!=Long.MIN_VALUE&&today<=last)return 0;
        int n=days(p)+1;p.edit().putInt(DAYS,n).putLong(LAST,today).apply();return n;
    }
    static boolean open(int[] need,int i,int days){return i<need.length&&days>=need[i];}
    /** What was opened on exactly this day, or null. */
    static String gift(int day){
        for(int i=0;i<HAT.length;i++)if(HAT[i]==day&&day>0)return Mate.WEARS[i];
        for(int i=0;i<BOATING.length;i++)if(BOATING[i]==day&&day>0)return BOATS[i];
        for(int i=0;i<SIGHT.length;i++)if(SIGHT[i]==day&&day>0)return PLACES[i];
        return null;
    }
    static int next(int days){
        int best=0;for(int[] all:new int[][]{HAT,BOATING,SIGHT})for(int n:all)if(n>days&&(best==0||n<best))best=n;
        return best;
    }
}
