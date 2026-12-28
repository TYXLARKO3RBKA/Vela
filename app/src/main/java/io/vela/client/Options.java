package io.vela.client;

import java.io.*;
import java.net.*;
import java.util.*;
import java.text.DateFormat;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.*;
import static io.vela.client.Profile.*;

final class Options {
    static final String DOH="https://1.1.1.1/dns-query",ADS="https://dns.adguard-dns.com/dns-query";
    static final String[] COUNTRIES={"Россия","Нидерланды","Германия","Франция","США","Великобритания","Турция","Казахстан","Китай","Япония","Индия"};
    static final String[] CODES={"ru рф","nl","de","fr","us","uk","tr","kz","cn","jp","in"};
    static String preset(int i){
        StringBuilder b=new StringBuilder();
        for(String suffix:CODES[i].split(" "))b.append("direct .").append(suffix).append('\n');
        return b.toString();
    }
    /** Per-session ring of end-to-end checks. Never stores keys or hosts. */
    static final class Quality {
        final Map<String,ArrayDeque<Long>> samples=new LinkedHashMap<>();
        void add(String id,long ms){
            ArrayDeque<Long> q=samples.computeIfAbsent(id,k->new ArrayDeque<>());
            if(q.size()>=12)q.removeFirst();
            q.addLast(ms);
            if(samples.size()>512)samples.remove(samples.keySet().iterator().next());
        }
        long score(String id,long latest){
            if(latest<0)return Long.MAX_VALUE;
            ArrayDeque<Long> q=samples.get(id);
            if(q==null||q.size()<2)return latest;
            long total=0,jitter=0,prev=-1;int ok=0;
            for(long t:q)if(t>=0){
                t=Math.min(t,60000);
                total+=t;if(prev>=0)jitter+=Math.abs(t-prev);prev=t;ok++;
            }
            return ok==0?latest:total/ok+jitter/Math.max(1,ok-1)+1500L*(q.size()-ok)/q.size();
        }
        String report(String id){
            ArrayDeque<Long> q=samples.get(id);if(q==null)return "";
            long sum=0;int ok=0;
            for(long t:q)if(t>=0){sum+=t;ok++;}
            return "Успешные проверки · "+ok+" / "+q.size()+(ok==0?"":"   ·   среднее "+sum/ok+" мс");
        }
    }
    static String usage(String raw){
        long total=0,up=0,down=0,expire=0;
        if(raw==null||raw.length()>512)return "";
        try{
            for(String part:raw.split(";")){
                if(!part.contains("="))continue;
                String n=after(part,"=").trim();
                if(!n.matches("[0-9]{1,18}"))continue;
                long v=Long.parseLong(n);
                switch(before(part,"=").trim().toLowerCase(Locale.ROOT)){
                    case "upload":up=v;break;
                    case "download":down=v;break;
                    case "total":total=v;break;
                    case "expire":expire=v;break;
                }
            }
            String s=total>0?String.format(Locale.ROOT,"%.2f / %.2f GiB",Math.max(0,total-up-down)/1073741824d,total/1073741824d):"";
            if(expire>0&&expire<32503680000L)s+=(s.isEmpty()?"":"  ·  ")+DateFormat.getDateInstance().format(new Date(expire*1000L));
            long left=expire-System.currentTimeMillis()/1000;
            if(total>0&&total-up-down<=total/10)s+=" · "+(up+down>=total?"Лимит исчерпан":"Осталось ≤10%");
            if(expire>0&&left<=259200)s+=" · "+(left<=0?"Срок истёк":"До конца ≤3 дней");
            return s;
        }catch(Exception e){return "";}
    }
    static URI dns(String value)throws Problem{
        try{
            URI u=new URI(value);
            if(u.getHost()==null||u.getUserInfo()!=null||u.getFragment()!=null||u.getQuery()!=null||
                    u.getPort()==0||u.getPort()>65535||value.length()>240)throw new Exception();
            if("https".equals(u.getScheme())&&!u.getPath().isEmpty())return u;
            if("tls".equals(u.getScheme())&&u.getPath().isEmpty())return u;
        }catch(Exception ignored){}
        throw new Problem("Нужен https://host/dns-query или tls://host");
    }
    static JSONObject desktopDns(String raw)throws Exception{
        URI u=dns(raw);
        boolean tls="tls".equals(u.getScheme());
        String host=u.getHost().replace("[","").replace("]","");
        JSONObject server=obj("type",tls?"tls":"https","tag","remote","server",host,"detour","proxy");
        if(u.getPort()>0)server.put("server_port",u.getPort());
        if(!tls)server.put("path",u.getPath());
        return obj("servers",arr(server));
    }
    static void dnsRoutes(String raw,JSONObject root,JSONArray outs,JSONArray rules)throws Exception{
        URI u=dns(raw);
        boolean dot="tls".equals(u.getScheme());
        String target=raw,tag="proxy";
        if(dot){
            String host=u.getHost().replace("[","").replace("]","");
            int port=u.getPort()<0?853:u.getPort();
            target="tcp://"+u.getHost()+":"+port;
            tag="dot";
            outs.put(obj("protocol","freedom","tag",tag,"settings",obj(),
                "streamSettings",obj("network","tcp","security","tls","tlsSettings",obj("serverName",host,"alpn",arr("dot")),
                    "sockopt",obj("dialerProxy","proxy"))));
        }
        root.put("dns",obj("tag","resolver","servers",arr(target),"disableFallback",true));
        outs.put(obj("tag","dns-out","protocol","dns","settings",obj("rules",arr(
            obj("qType","1,28","action","hijack"),obj("action","return","rCode",0)))));
        rules.put(obj("type","field","inboundTag",arr("resolver"),"outboundTag",tag));
        rules.put(obj("type","field","inboundTag",arr("tun"),"port",53,"outboundTag","dns-out"));
    }
    static final class Journal {
        private final ArrayDeque<String> list=new ArrayDeque<>();
        synchronized void add(Event event){
            if(list.size()==64)list.removeFirst();
            list.add(DateFormat.getTimeInstance().format(new Date())+"  "+event.name());
        }
        synchronized String dump(){return String.join("\n",list);}
        synchronized void clear(){list.clear();}
    }
    enum Event { START, CONNECTED, LOST, HOLD, RETRY, SWITCH, STOP, IMPORT, REFRESH, SKIP, ERROR, NETWORK_CHANGED, PAUSE, STALL }
    static final class Backup {
        static final int MAX=16*1024*1024;
        private static final byte[] MAGIC="VELA03".getBytes(StandardCharsets.US_ASCII);
        static byte[] seal(byte[] payload,char[] password)throws Exception{
            try{return encrypt(payload,password);}
            finally{Arrays.fill(password,'\0');}
        }
        private static byte[] encrypt(byte[] payload,char[] password)throws Exception{
            need(payload.length<MAX-64,"Слишком большая копия");
            byte[] header=new byte[34];new SecureRandom().nextBytes(header);
            System.arraycopy(MAGIC,0,header,0,MAGIC.length);
            byte[] encrypted=crypt(Cipher.ENCRYPT_MODE,header,password,payload,0);
            ByteArrayOutputStream output=new ByteArrayOutputStream();
            output.write(header);output.write(encrypted);return output.toByteArray();
        }
        static byte[] open(byte[] payload,char[] password)throws Exception{
            try{
                need(payload.length>=50&&payload.length<=MAX&&Arrays.equals(MAGIC,Arrays.copyOf(payload,6)),"Неверный формат");
                return crypt(Cipher.DECRYPT_MODE,Arrays.copyOf(payload,34),password,payload,34);
            }finally{Arrays.fill(password,'\0');}
        }
        static byte[] crypt(int mode,byte[] header,char[] password,byte[] bytes,int offset)throws Exception{
            need(password.length>=12&&password.length<=256,"Пароль от 12 до 256 символов");
            PBEKeySpec spec=new PBEKeySpec(password,Arrays.copyOfRange(header,6,22),600000,256);
            try{
                byte[] key=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
                Cipher cipher;
                try{
                    cipher=Cipher.getInstance("AES/GCM/NoPadding");
                    cipher.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,header,22,12));
                }finally{Arrays.fill(key,(byte)0);}
                cipher.updateAAD(header);
                return cipher.doFinal(bytes,offset,bytes.length-offset);
            }finally{spec.clearPassword();Arrays.fill(password,'\0');}
        }
    }
}
