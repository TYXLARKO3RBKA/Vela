package io.vela.client;

import android.content.Context;
import android.os.*;

/** Optional patterns for connection changes. Off by default. */
final class Pulse {
    static final String KEY="vpnPulse";
    private static boolean connected;
    private Pulse(){}
    /** Two short ticks: connected. Three: connection lost. One long: disconnected or paused. */
    static long[] pattern(int previous,int state,boolean wasConnected){
        if(state==App.ON&&!wasConnected)return new long[]{0,35,70,55};
        if(!wasConnected)return null;
        if(state==App.HOLD||state==App.UNREACHABLE)return new long[]{0,60,90,60,90,60};
        if(state==App.OFF||state==App.PAUSED)return new long[]{0,170};
        return null;
    }
    static void play(App app,int previous,int state){
        long[] timing=pattern(previous,state,connected);
        // VERIFY and STARTING are steps between two results, not results.
        if(state==App.ON)connected=true;
        else if(state==App.OFF||state==App.PAUSED||state==App.HOLD||state==App.UNREACHABLE)connected=false;
        if(timing!=null&&app.prefs.getBoolean(KEY,false))run(app,timing);
    }
    static void play(Context context,int previous,int state,boolean sample){run(context,pattern(previous,state,!sample));}
    private static void run(Context context,long[] timing){
        try{
            Vibrator v=context.getSystemService(Vibrator.class);
            if(timing!=null&&v!=null&&v.hasVibrator())v.vibrate(VibrationEffect.createWaveform(timing,-1));
        }catch(RuntimeException unavailable){}
    }
}
