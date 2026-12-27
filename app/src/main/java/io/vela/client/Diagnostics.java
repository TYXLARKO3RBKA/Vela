package io.vela.client;

import org.json.*;
import java.util.Locale;
import android.os.SystemClock;

/** Main-thread snapshots. No endpoints, IPs, credentials or response bodies are retained. */
final class Diagnostics {
    static final long WAIT=-2, SKIP=-3;
    long ipv4=WAIT,ipv6=WAIT,reality=SKIP;
    int pending;
    LinkCheck.Sample sample;
    boolean udpDone,full;
    long at;
    String failure="";
    static boolean reality(Profile p){return p!=null&&p.transport.startsWith("REALITY · ");}
    static String describe(Profile profile){
        if(!reality(profile))return "Этот профиль не использует REALITY.";
        try{
            JSONObject stream=new JSONObject(profile.config).getJSONArray("outbounds").getJSONObject(0).getJSONObject("streamSettings");
            JSONObject r=stream.getJSONObject("realitySettings");
            boolean key=r.optString("password").matches("[a-zA-Z0-9_-]{43}");
            boolean name=!r.optString("serverName").isEmpty();
            boolean fingerprint=!r.optString("fingerprint").isEmpty();
            boolean sid=r.optString("shortId").matches("([0-9a-fA-F]{2}){0,8}");
            if(!"reality".equals(stream.optString("security"))||!key||!name||!fingerprint||!sid)
                return "Проверь SNI, отпечаток, публичный ключ и Short ID в подписке.";
            return profile.protocol+" · "+profile.transport+"\nSNI и отпечаток указаны. Формат ключа подходит. "+
                (r.optString("shortId").isEmpty()?"Short ID пустой. Сервер должен это разрешать.":"Формат Short ID подходит.");
        }catch(JSONException invalid){return "Не удалось прочитать параметры REALITY.";}
    }
    static String time(long ms,boolean english){
        if(ms==SKIP)return english?"disabled":"отключено";
        if(ms==WAIT)return english?"checking…":"проверяем…";
        if(ms<0)return english?"no response":"нет ответа";
        return ms+(english?" ms":" мс");
    }
    String result(Tuning t,boolean english){
        StringBuilder text=new StringBuilder("IPv4   ").append(time(ipv4,english)).append("     IPv6   ").append(time(ipv6,english));
        if(!udpDone)text.append(english?"\nMeasuring UDP…":"\nИзмеряем UDP…");
        else if(sample==null||sample.received==0)
            text.append(english?"\nNo UDP replies. Loss and jitter unknown.":"\nНет ответов UDP. Потери и джиттер неизвестны.");
        else{
            text.append(String.format(Locale.ROOT,english?"\nUDP loss   %.2f%%   ·   %d/%d replies":"\nПотери UDP   %.2f%%   ·   %d/%d ответов",
                sample.loss,sample.received,sample.count));
            text.append(english?"\nJitter   ":"\nДжиттер   ").append(sample.jitter<0?"—":String.format(Locale.ROOT,english?"%.1f ms":"%.1f мс",sample.jitter));
        }
        text.append("\nMTU   ").append(t.mtu);
        if(udpDone&&sample!=null&&sample.mtu>0){
            if(sample.mtu==t.mtu)text.append(english?" · size delivered":" · пакет прошёл");
            else text.append(english?" · delivered at ":" · прошёл при ").append(sample.mtu);
        }else if(udpDone)text.append(english?" · inconclusive":" · размер не подтверждён");
        if(reality!=SKIP)text.append("\nREALITY + HTTPS   ").append(time(reality,english));
        if(at!=0)text.append(english?"\nTest age, min   ":"\nМинут с проверки   ").append(Math.max(0,SystemClock.elapsedRealtime()-at)/60000);
        return text.toString();
    }
}
