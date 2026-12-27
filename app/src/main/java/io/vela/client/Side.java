package io.vela.client;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
import static io.vela.client.Profile.*;

/** Profiles for the second core. Every option is written here by name, nothing else reaches the core. */
final class Side {
    static final String SCHEMES="ssh|snell|hysteria|hy";
    private Side(){}
    private static String first(Map<String,String> q,String... names){
        for(String n:names){String v=q.get(n);if(v!=null&&!v.isEmpty())return v;}
        return "";
    }
    private static int speed(String v)throws Problem{
        if(v.isEmpty())return 0;
        need(v.matches("(?i)[0-9]{1,5}( ?mbps)?"),"Проверь скорость Hysteria");
        return Integer.parseInt(v.replaceAll("[^0-9]",""));
    }
    /** "443,20000-50000" becomes the port ranges of the core. */
    static JSONArray hops(String v)throws Exception{
        JSONArray list=new JSONArray();
        for(String part:v.split(",")){
            need(part.matches("[0-9]{1,5}(-[0-9]{1,5})?")&&list.length()<16,"Проверь порты Hysteria");
            int a=Integer.parseInt(before(part,"-")),b=part.contains("-")?Integer.parseInt(after(part,"-")):a;
            need(a>0&&a<=b&&b<65536,"Проверь порты Hysteria");list.put(a+":"+b);
        }
        return list;
    }
    private static JSONObject remote(String type,String host,int port)throws Exception{
        return obj("type",type,"tag","proxy","server",host,"server_port",port);
    }
    private static void hop(JSONObject out,String ports)throws Exception{
        if(ports.isEmpty())return;
        out.put("server_ports",hops(ports));out.remove("server_port");
    }
    private static JSONArray alpn(String v)throws Exception{
        need(v.matches("[A-Za-z0-9./_-]{1,32}(,[A-Za-z0-9./_-]{1,32}){0,7}"),"Проверь ALPN");
        return arr((Object[])v.split(","));
    }
    static Profile hysteria2(String link,String name,String host,int port,String password,Map<String,String> q)throws Exception{
        String obfs=first(q,"obfs").toLowerCase(Locale.ROOT),key=first(q,"obfs-password","obfs_password","obfsPassword"),ports=first(q,"mport");
        need(obfs.matches("|none|salamander|gecko"),"Не поддерживается параметр obfs");
        for(String no:new String[]{"pinSHA256","extra","pcs","vcn","ech","echConfigList","finalmask"})need(first(q,no).isEmpty(),"Не поддерживается параметр "+no);
        String sni=first(q,"sni","serverName","peer");
        JSONObject out=remote("hysteria2",host,port).put("password",password)
            .put("tls",obj("enabled",true,"server_name",address(sni.isEmpty()?host:sni),"alpn",alpn(q.containsKey("alpn")&&!q.get("alpn").isEmpty()?q.get("alpn"):"h3")));
        boolean hidden=!obfs.matches("|none");
        if(hidden){need(!key.isEmpty(),"Нужен пароль маскировки Hysteria 2");out.put("obfs",obj("type",obfs,"password",key));}
        hop(out,ports);
        return new Profile(link,name,"Hysteria 2","QUIC"+(hidden?obfs.equals("gecko")?" · Gecko":" · Salamander":"")+(ports.isEmpty()?"":" · смена портов"),"tls",host,port,out);
    }
    private static Profile hysteria(String link,String name,String host,int port,String user,Map<String,String> q)throws Exception{
        String mode=first(q,"protocol"),obfs=first(q,"obfs"),auth=first(q,"auth","auth_str"),sni=first(q,"peer","sni");
        need(mode.matches("|udp"),"Hysteria работает здесь только поверх UDP");
        String hidden=first(q,"obfsParam","obfs-param");
        // Links write "obfs=xplus&obfsParam=password", Clash writes the password into obfs.
        if(obfs.matches("|none"))hidden="";else if(!obfs.equals("xplus"))hidden=obfs;else need(!hidden.isEmpty(),"Нужен пароль маскировки Hysteria");
        int up=speed(first(q,"upmbps","up")),down=speed(first(q,"downmbps","down"));
        if(auth.isEmpty())auth=user;
        JSONObject out=remote("hysteria",host,port).put("up_mbps",up>0?up:50).put("down_mbps",down>0?down:100)
            .put("tls",obj("enabled",true,"server_name",address(sni.isEmpty()?host:sni),"alpn",alpn(first(q,"alpn").isEmpty()?"hysteria":first(q,"alpn"))));
        if(!auth.isEmpty())out.put("auth_str",auth);
        if(!hidden.isEmpty())out.put("obfs",hidden);
        String ports=first(q,"mport");hop(out,ports);
        return new Profile(link,name,"Hysteria","v1 · QUIC"+(hidden.isEmpty()?"":" · XPlus")+(ports.isEmpty()?"":" · смена портов"),"tls",host,port,out);
    }
    private static Profile snell(String link,String name,String host,int port,String user,Map<String,String> q)throws Exception{
        String psk=user.isEmpty()?first(q,"psk"):user,version=first(q,"version","v"),mode=first(q,"obfs","obfs-mode").toLowerCase(Locale.ROOT),site=first(q,"obfs-host","obfs_host");
        need(!version.matches("[123]"),"Snell версий 1–3 устарел. Нужен Snell 4, 5 или 6");
        need(version.matches("|[456]")&&!psk.isEmpty()&&psk.length()<=255,"Проверь ключ и версию Snell");
        boolean six=version.equals("6");
        need(!six||psk.length()>=12,"Ключ Snell 6 должен быть не короче 12 символов");
        // The author of the core keeps version 5 on the wire format of version 4.
        JSONObject out=remote("snell",host,port).put("version",six?6:4).put("psk",psk);
        if(!first(q,"userkey").isEmpty())out.put("userkey",first(q,"userkey"));
        if(six){
            String shape=first(q,"mode");
            need(shape.matches("|default|unshaped")&&mode.matches("|none|off"),"Проверь параметры Snell 6");
            if(!shape.isEmpty())out.put("mode",shape);
        }else if(!mode.matches("|none|off")){
            need(mode.matches("http|tls"),"Проверь маскировку Snell");
            out.put("obfs_mode",mode);if(!site.isEmpty())out.put("obfs_host",address(site));
        }
        return new Profile(link,name,"Snell","v"+(version.isEmpty()?"4":version)+(out.has("obfs_mode")?" · obfs":""),"psk",host,port,out);
    }
    private static final String NO_HOST_KEY="Для SSH нужен ключ сервера, иначе его могут подменить. Добавь в ссылку hk=… из команды ssh-keyscan -t ed25519 адрес";
    /** Accepts "ssh-ed25519 AAAA…", only "AAAA…" or either of them in Base64. */
    private static String hostKey(String raw)throws Exception{
        String v=raw.trim();
        if(v.contains(" "))v=v.split("\\s+")[1];
        try{
            if(!v.startsWith("AAAA")){v=b64(v).trim();if(v.contains(" "))v=v.split("\\s+")[1];}
            byte[] key=Base64.getDecoder().decode(v.replace('-','+').replace('_','/'));
            int n=key[0]==0&&key[1]==0&&key[2]==0?key[3]:0;
            String type=new String(key,4,n,StandardCharsets.US_ASCII);
            if(type.matches("ssh-ed25519|ecdsa-sha2-nistp(256|384|521)|ssh-rsa"))return type+" "+Base64.getEncoder().encodeToString(key);
        }catch(RuntimeException bad){}
        throw new Problem("Проверь ключ сервера SSH");
    }
    private static Profile ssh(String link,String name,String host,int port,String user,Map<String,String> q)throws Exception{
        String login=user.contains(":")?before(user,":"):user,password=user.contains(":")?after(user,":"):first(q,"password");
        String keys=first(q,"hk","host_key","host-key","hostkey"),own=first(q,"pk","private_key","private-key");
        need(!login.isEmpty(),"Нужен логин SSH");
        need(!keys.isEmpty(),NO_HOST_KEY);
        JSONArray known=new JSONArray();Set<String> kinds=new LinkedHashSet<>();
        for(String key:keys.split("[,\\n]")){
            if(key.trim().isEmpty())continue;
            String line=hostKey(key);known.put(line);
            // The server must present a key of a kind that can be compared.
            if(line.startsWith("ssh-rsa"))kinds.addAll(Arrays.asList("rsa-sha2-512","rsa-sha2-256"));else kinds.add(before(line," "));
        }
        need(known.length()>0&&known.length()<=8,NO_HOST_KEY);
        JSONObject out=remote("ssh",host,port).put("user",login).put("host_key",known).put("host_key_algorithms",arr(kinds.toArray()))
            .put("kex_algorithm",arr("mlkem768x25519-sha256","curve25519-sha256","curve25519-sha256@libssh.org"))
            .put("cipher",arr("chacha20-poly1305@openssh.com","aes256-gcm@openssh.com","aes128-gcm@openssh.com"));
        if(!own.isEmpty()){
            String pem=own.contains("-----BEGIN")?own:b64(own);
            need(pem.contains("-----BEGIN")&&pem.contains("PRIVATE KEY-----")&&pem.length()<=16384,"Проверь личный ключ SSH");
            out.put("private_key",pem.replace("\r",""));
            if(!first(q,"pkp","private_key_passphrase").isEmpty())out.put("private_key_passphrase",first(q,"pkp","private_key_passphrase"));
        }
        need(!password.isEmpty()||!own.isEmpty(),"Нужен пароль или личный ключ SSH");
        if(!password.isEmpty())out.put("password",password);
        return new Profile(link,name,"SSH","только TCP","ssh",host,port,out);
    }
    /** name;key=value;flag with a backslash before special characters. */
    static List<String[]> plugin(String text)throws Problem{
        List<String[]> list=new ArrayList<>();
        StringBuilder part=new StringBuilder();String key=null;
        for(int i=0;i<=text.length();i++){
            char c=i<text.length()?text.charAt(i):';';
            if(c=='\\'&&i+1<text.length()){part.append(text.charAt(++i));continue;}
            if(c=='='&&key==null){key=part.toString();part.setLength(0);continue;}
            if(c!=';'){part.append(c);continue;}
            if(key!=null||part.length()>0)list.add(key==null?new String[]{part.toString(),""}:new String[]{key,part.toString()});
            key=null;part.setLength(0);
        }
        need(!list.isEmpty()&&list.size()<=16,"Проверь плагин Shadowsocks");
        return list;
    }
    private static String quote(String v){return v.replaceAll("([\\\\;=])","\\\\$1");}
    static Profile shadowsocks(String link,String name,String host,int port,String method,String password,Map<String,String> q)throws Exception{
        String cipher=method.equals("chacha20-poly1305")?"chacha20-ietf-poly1305":method;
        String text=first(q,"plugin"),shadow=first(q,"shadow-tls");
        JSONObject out=obj("type","shadowsocks","tag","proxy","method",cipher,"password",password);
        boolean over=yes(first(q,"uot","udp-over-tcp"));
        if(over)out.put("udp_over_tcp",obj("enabled",true,"version",2));
        Map<String,String> o=new LinkedHashMap<>();String plugin="";
        if(!shadow.isEmpty()){
            // Shadowrocket keeps the same three values in JSON.
            need(text.isEmpty(),"Проверь плагин Shadowsocks");
            String json=b64(shadow);
            need(json.length()<=2048&&json.chars().filter(c->c=='{'||c=='[').count()==1,"Проверь ShadowTLS");
            JSONObject v=new JSONObject(json);
            for(String k:new String[]{"version","password","host"})o.put(k,v.optString(k));
            if(!v.optString("address").isEmpty())host=address(v.optString("address"));
            if(!v.optString("port").isEmpty())port=Integer.parseInt(v.optString("port"));
            need(port>0&&port<65536,"Проверь порт ShadowTLS");
            plugin="shadow-tls";
        }else if(!text.isEmpty()){
            List<String[]> parts=plugin(text);
            plugin=parts.remove(0)[0];
            for(String[] p:parts)need(o.put(p[0],p[1])==null,"Проверь плагин Shadowsocks");
        }
        if(plugin.isEmpty())
            return new Profile(link,name,"Shadowsocks","TCP","ss",host,port,out.put("server",host).put("server_port",port));
        if(plugin.equals("shadow-tls")){
            String site=first(o,"host","sni"),key=first(o,"password","passwd"),version=first(o,"version"),fp=first(q,"fp");
            if(version.isEmpty())version="3";
            need(o.keySet().stream().allMatch(k->k.matches("host|sni|password|passwd|version|fp|tfo|alpn")),"Не поддерживается параметр ShadowTLS");
            need(version.matches("[23]"),"Нужен ShadowTLS версии 2 или 3");
            need(!site.isEmpty()&&!key.isEmpty(),"Для ShadowTLS нужны сайт и пароль");
            if(fp.isEmpty())fp="chrome";
            need(fp.matches("chrome|firefox|safari|ios|android|edge|360|qq|random|randomized"),"Проверь отпечаток TLS");
            JSONObject via=remote("shadowtls",host,port).put("tag","cover").put("version",Integer.parseInt(version)).put("password",key)
                .put("tls",obj("enabled",true,"server_name",address(site),"utls",obj("enabled",true,"fingerprint",fp)));
            return new Profile(link,name,"ShadowTLS","v"+version+" · Shadowsocks"+(over?"":" · только TCP"),"ss",host,port,out.put("detour","cover").put("via",via));
        }
        out.put("server",host).put("server_port",port);
        if(plugin.matches("obfs-local|simple-obfs|obfs")){
            String mode=first(o,"obfs","mode"),site=first(o,"obfs-host","host");
            need(o.keySet().stream().allMatch(k->k.matches("obfs|mode|obfs-host|host|obfs-uri|fast-open")),"Не поддерживается параметр плагина");
            need(mode.matches("http|tls"),"Проверь режим obfs");
            out.put("plugin","obfs-local").put("plugin_opts","obfs="+mode+(site.isEmpty()?"":";obfs-host="+quote(address(site))));
            return new Profile(link,name,"Shadowsocks","obfs","ss",host,port,out);
        }
        need(plugin.equals("v2ray-plugin"),"Плагин Shadowsocks не поддерживается");
        need(o.keySet().stream().allMatch(k->k.matches("mode|tls|host|path|mux|fast-open|loglevel"))&&first(o,"mode").matches("|websocket"),"Не поддерживается параметр плагина");
        boolean tls=o.containsKey("tls")&&!o.get("tls").matches("(?i)false|0");
        String site=first(o,"host"),path=first(o,"path"),mux=first(o,"mux");
        need(mux.matches("|[0-9]{1,3}")&&path.length()<=2048,"Проверь параметры плагина");
        // The core falls back to the dialed IP as the certificate name, so the name is always written.
        String opts="mode=websocket"+(tls?";tls":"")+";host="+quote(address(site.isEmpty()?host:site))+";path="+quote(path.isEmpty()?"/":path)+(mux.isEmpty()?"":";mux="+mux);
        return new Profile(link,name,"Shadowsocks","WebSocket",tls?"tls":"ss",host,port,out.put("plugin","v2ray-plugin").put("plugin_opts",opts));
    }
    static Profile parse(String link,String scheme)throws Exception{
        need(link.length()<=32768,"Слишком длинная ссылка");
        String body=after(link,"://"),name=clean(decode(after(body,"#")));body=before(body,"#");
        Map<String,String> q=new HashMap<>();
        for(String pair:after(body,"?").split("&")){
            if(pair.isEmpty())continue;
            String k=decode(before(pair,"=")),v=decode(after(pair,"="));
            need(v.length()<=16384&&!v.matches("(?s).*[\\p{Cntrl}&&[^\\r\\n]].*")&&(k.matches("pk|private_key|private-key")||!v.matches("(?s).*[\\r\\n].*")),"Некорректный параметр");
            need(q.put(k,v)==null,"Параметр указан дважды");
        }
        for(String flag:new String[]{"insecure","allowInsecure","skip-cert-verify"})
            need(first(q,flag).matches("(?i)|0|false"),"Нужен профиль с проверкой сертификата");
        String main=before(body,"?");
        while(main.endsWith("/"))main=main.substring(0,main.length()-1);
        int at=main.lastIndexOf('@');
        String user=at<0?"":decode(main.substring(0,at)),hp=main.substring(at+1);
        need(!user.matches("(?s).*[\\p{Cntrl}].*"),"Проверь порт и ключ");
        int sep=hp.lastIndexOf(':');
        boolean withPort=sep>hp.lastIndexOf(']');
        need(withPort||scheme.equals("ssh"),"Не указан порт сервера");
        String host=address(withPort?hp.substring(0,sep):hp),ports=withPort?hp.substring(sep+1):"22";
        if(scheme.startsWith("hy")&&!ports.matches("[0-9]{1,5}")){q.putIfAbsent("mport",ports);ports=ports.split("[,-]")[0];}
        need(ports.matches("[0-9]{1,5}"),"Проверь порт и ключ");
        int port=Integer.parseInt(ports);
        need(port>0&&port<65536,"Проверь порт и ключ");
        switch(scheme){
            case "ssh":return ssh(link,name,host,port,user,q);
            case "snell":return snell(link,name,host,port,user,q);
            default:return hysteria(link,name,host,port,user,q);
        }
    }
    static String enc(String v)throws Exception{return URLEncoder.encode(v,"UTF-8").replace("+","%20");}
}
