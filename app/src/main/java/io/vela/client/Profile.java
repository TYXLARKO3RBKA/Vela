package io.vela.client;

import org.json.JSONArray;
import org.json.JSONObject;
import java.net.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.io.*;

/** Accept share links only. Never run arbitrary JSON, routing directives or plugins from a feed. */
final class Profile {
    static final int CAP = 256, LIMIT = 1024 * 1024, MTU = 1400;
    final String link, id, label, protocol, transport, host, config;
    final int port;
    /** Settings for the second core, or null when Xray connects itself. */
    final String tuic;
    /** Disguise of a WireGuard profile, or null. */
    final Awg awg;
    final boolean blocked,plain,tcpOnly;
    static final String PLAIN_WARNING="VLESS без шифрования канала может раскрыть ключ подключения и незашифрованный трафик между устройством и сервером. HTTPS у сайтов продолжит работать. Выбирай только доверенные серверы.";
    boolean suitableForAccess(){
        return !plain&&!blocked&& !protocol.matches("TUIC|Hysteria( 2)?|WireGuard|AmneziaWG") &&
            (protocol.equals("ShadowTLS")||transport.contains("TLS")||transport.contains("REALITY")||transport.contains("VLESS Encryption"));
    }
    /** Two connections with the same key push each other out. */
    boolean single(){return protocol.matches("WireGuard|AmneziaWG|OpenVPN");}
    enum Mode { ORIGINAL, VISION, HTTP }
    final Mode mode;
    Profile(String link, String label, String proto, String net, String security,
                    String host, int port, JSONObject out) throws Exception {
        this(link,label,proto,net,security,host,port,out,Mode.ORIGINAL,null);
    }
    private Profile(String link, String label, String proto, String net, String security,
                    String host, int port, JSONObject out,Mode mode,Awg awg) throws Exception {
        this.mode=mode;
        this.awg=awg;
        this.link = link;
        this.host = host;
        this.port = port;
        this.protocol = proto;
        this.label = label.isEmpty() ? host : label;
        // The second core names a kind of connection with "type", Xray with "protocol".
        tuic=out!=null&&out.has("type")?out.toString():null;
        tcpOnly=tuic!=null&&(proto.equals("SSH")||proto.equals("ShadowTLS")&&!out.has("udp_over_tcp"));
        blocked=out==null;
        plain=security.equals("plain");
        this.transport = blocked?"Без шифрования":plain?"Без защиты · "+net:security.equals("reality")?"REALITY · "+net :
            net+(security.equals("tls")?" · TLS":proto.equals("VLESS")?" · VLESS Encryption":"");
        this.id = hash(before(link,"#"));
        // Older vaults may contain plaintext LAN records. Keep them manageable but inert.
        if(blocked||tuic!=null){this.config="";return;}
        JSONObject tun = obj("tag","tun","protocol","tun","settings",obj("name","vela0","mtu",MTU));
        this.config = obj("log",obj("loglevel","none"), "inbounds",arr(tun), "outbounds",arr(out),
                "stats",obj(),"policy",obj("system",obj("statsOutboundUplink",true,"statsOutboundDownlink",true))).toString();
    }
    static String hash(String s) throws Exception {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    }
    static JSONObject obj(Object... pairs) throws Exception {
        JSONObject o = new JSONObject();
        for (int i=0;i<pairs.length;i+=2) o.put((String)pairs[i],pairs[i+1]);
        return o;
    }
    static JSONArray arr(Object... values) {
        JSONArray a = new JSONArray();
        for (Object v:values) a.put(v);
        return a;
    }
    static String before(String s, String key) {
        int i=s.indexOf(key); return i<0?s:s.substring(0,i);
    }
    static String after(String s, String key) {
        int i=s.indexOf(key); return i<0?"":s.substring(i+key.length());
    }
    static String decode(String s) throws Exception {
        return URLDecoder.decode(s.replace("+","%2B"),"UTF-8");
    }
    static String b64(String s) {
        byte[] raw = Base64.getDecoder().decode(s.replaceAll("\\s+","").replace('-','+').replace('_','/'));
        return new String(raw, StandardCharsets.UTF_8);
    }
    static String clean(String s) {
        s=s.replaceAll("[\\p{Cntrl}\\u202A-\\u202E\\u2066-\\u2069]","").trim();
        return s.substring(0,s.offsetByCodePoints(0,Math.min(s.codePointCount(0,s.length()),80)));
    }
    static class Problem extends IOException { Problem(String msg){super(msg);} }
    private static final class Unprotected extends Problem {
        Unprotected(String reason){super(reason);}
    }
    static void need(boolean v,String msg) throws Problem { if(!v) throw new Problem(msg); }
    static String or(String s,String other) { return s==null || s.trim().isEmpty()?other:s; }
    static boolean yes(String s) { return "1".equals(s)||"true".equalsIgnoreCase(s); }
    static String address(String h) throws Exception {
        if(h.startsWith("[") && h.endsWith("]")) h=h.substring(1,h.length()-1);
        if(h.contains(":")) {
            need(h.matches("[0-9A-Fa-f:.]+") && InetAddress.getByName(h) instanceof Inet6Address, "Неверный IPv6");
            return h;
        }
        h=IDN.toASCII(h,IDN.USE_STD3_ASCII_RULES);
        need(!h.isEmpty() && h.length()<=253 && !h.contains(".."),"Проверь адрес сервера");
        return h;
    }
    // Only the VLESS Encryption format supported by the pinned core can stand on
    // its own. Unknown settings and placeholder values are never a security mode.
    private static boolean vlessEncryption(String value) {
        if(value==null)return false;
        String[] parts=value.split("\\.",-1);
        if(parts.length<4||!"mlkem768x25519plus".equals(parts[0])||
                !parts[1].matches("native|xorpub|random")||!parts[2].matches("0rtt|1rtt"))return false;
        boolean key=false;
        for(int i=3;i<parts.length;i++){
            String part=parts[i];
            if(!key&&part.length()<20&&part.matches("[0-9-]+"))continue;
            if(part.length()!=43&&part.length()!=1579)return false;
            try {
                byte[] bytes=Base64.getUrlDecoder().decode(part);
                if(bytes.length!=32&&bytes.length!=1184)return false;
                if(!Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).equals(part))return false;
            }catch(IllegalArgumentException ex){return false;}
            key=true;
        }
        return key;
    }
    static String wireguardFile(String raw)throws Exception{
        need(raw.length()<=65536,"Файл WireGuard слишком большой");
        String section="";
        Map<String,String> values=new LinkedHashMap<>();
        for(String line:raw.split("[\\r\\n]+")){
            line=before(line,"#").trim();if(line.isEmpty())continue;
            if(line.equalsIgnoreCase("[Interface]")&&section.isEmpty()){section="local";continue;}
            if(line.equalsIgnoreCase("[Peer]")&&section.equals("local")){section="peer";continue;}
            String key=before(line,"=").trim().toLowerCase(Locale.ROOT);
            String value=after(line,"=").trim();
            boolean look=section.equals("local")&&key.matches(Awg.KEYS);
            if(look&&value.isEmpty())continue;
            need((section.equals("local")?look||key.matches("address|privatekey|mtu|dns"):
                 section.equals("peer")&&key.matches("publickey|endpoint|allowedips|presharedkey|persistentkeepalive"))
                 &&!value.isEmpty()&&values.put(key,value)==null,"Нужен профиль WireGuard с одним пиром без команд и скриптов");
        }
        need(values.containsKey("privatekey")&&values.containsKey("endpoint")&&values.containsKey("address")
                &&values.containsKey("allowedips"),"Проверь поля WireGuard");
        String endpoint=values.remove("endpoint");
        need(endpoint.matches("[A-Za-z0-9._:\\[\\]-]+:[0-9]+"),"Проверь адрес WireGuard");
        boolean disguised=false;for(String key:values.keySet())disguised|=key.matches(Awg.KEYS);
        StringBuilder url=new StringBuilder(disguised?"awg://":"wireguard://").append(URLEncoder.encode(values.remove("privatekey"),"UTF-8"))
            .append('@').append(endpoint).append('?');
        // VPN interface DNS stays under user control, never import system resolver changes.
        values.remove("dns");
        for(Map.Entry<String,String> entry:values.entrySet())
            url.append(entry.getKey()).append('=').append(URLEncoder.encode(entry.getKey().matches("i[1-5]")?entry.getValue():entry.getValue().replace(" ",""),"UTF-8").replace("+","%20")).append('&');
        return url.toString();
    }
    private static String wgKey(String key)throws Problem {
        if(key!=null)try{
            byte[] data=Base64.getDecoder().decode(key.replace('-','+').replace('_','/'));
            if(data.length==32&&!Arrays.equals(data,new byte[32]))return Base64.getEncoder().encodeToString(data);
        }catch(Exception ignored){}
        throw new Problem("Проверь ключ WireGuard");
    }
    private static JSONArray prefixes(String values)throws Exception{
        JSONArray list=new JSONArray();
        for(String value:values.split(",")){
            String ip=before(value,"/");
            need(ip.matches("[0-9a-fA-F:.]+")&&(ip.contains(":")||ip.matches("[0-9.]+"))&&list.length()<32,
                    "Проверь IP в WireGuard");
            int bits=InetAddress.getByName(ip).getAddress().length*8;
            int prefix=value.contains("/")?Integer.parseInt(after(value,"/")):bits;
            need(prefix>=0&&prefix<=bits,"Проверь маску WireGuard");list.put(ip+"/"+prefix);
        }
        need(list.length()>0,"Нужен IP WireGuard");return list;
    }
    private static JSONObject wg(String user,String host,int port,Map<String,String> p,Awg awg)throws Exception{
        // The disguise needs its relay. Without it this address leads nowhere.
        String endpoint=awg!=null?"127.0.0.1:9":(host.contains(":")?"["+host+"]":host)+":"+port;
        String every=or(p.get("persistentkeepalive"),"0");
        int mtu=Integer.parseInt(or(p.get("mtu"),"1280")),keep=every.matches("(?i)\\(?off\\)?")?0:Integer.parseInt(before(every,"-"));
        need(mtu>=1280&&mtu<=1500&&keep>=0&&keep<=65535,"Проверь MTU и интервал WireGuard");
        if(awg!=null){
            need(!p.containsKey("reserved"),"AmneziaWG не работает вместе с reserved");
            awg.secret=Base64.getDecoder().decode(wgKey(user));awg.server=Base64.getDecoder().decode(wgKey(p.get("publickey")));
            mtu=Math.max(1280,Math.min(mtu,1420-awg.pad[3]));
        }
        JSONObject peer=obj("publicKey",wgKey(p.get("publickey")),"endpoint",endpoint,"keepAlive",keep);
        if(p.containsKey("presharedkey"))peer.put("preSharedKey",wgKey(p.get("presharedkey")));
        if(p.containsKey("allowedips"))peer.put("allowedIPs",prefixes(p.get("allowedips")));
        JSONObject out=obj("secretKey",wgKey(user),"address",prefixes(or(p.get("address"),"10.0.0.2/32")),
                "peers",arr(peer),"mtu",mtu,"noKernelTun",true);
        if(p.containsKey("reserved")){
            JSONArray v=new JSONArray();
            for(String r:p.get("reserved").split(",")){int i=Integer.parseInt(r);need(i>=0&&i<256,"Проверь reserved WireGuard");v.put(i);}
            need(v.length()==3,"Проверь reserved WireGuard");out.put("reserved",v);
        }
        return out;
    }
    private static void xhttpOptions(JSONObject x,String raw)throws Exception{
        if(raw==null||raw.trim().isEmpty())return;
        need(raw.length()<=4096&&raw.chars().filter(c->c=='{'||c=='[').count()<=8,"Слишком сложные параметры XHTTP");
        JSONObject extra=new JSONObject(raw);
        for(Iterator<String> it=extra.keys();it.hasNext();){
            String key=it.next();Object val=extra.get(key);
            if(key.matches("noGRPCHeader|noSSEHeader")&&val instanceof Boolean)x.put(key,val);
            else if(key.matches("scMaxEachPostBytes|scMinPostsIntervalMs|scStreamUpServerSecs|xPaddingBytes")){
                String range=val.toString();
                need(range.matches("[0-9]{1,7}(-[0-9]{1,7})?"),"Неверный диапазон XHTTP");
                int low=Integer.parseInt(before(range,"-")),high=range.contains("-")?Integer.parseInt(after(range,"-")):low;
                need(low<=high&&high<=(key.equals("scMaxEachPostBytes")?4194304:16384),"Недопустимый диапазон XHTTP");
                x.put(key,range);
            }else if(key.equals("scMaxBufferedPosts")&&val instanceof Integer&&(int)val>=1&&(int)val<=64)x.put(key,val);
            else if(key.equals("xmux")&&val instanceof JSONObject){
                JSONObject source=(JSONObject)val,clean=new JSONObject();
                need(!(source.has("maxConcurrency")&&source.has("maxConnections")),"Выбери один лимит XMUX");
                for(Iterator<String> keys=source.keys();keys.hasNext();){
                    String name=keys.next(),range=source.get(name).toString();
                    if(name.equals("hKeepAlivePeriod")){
                        need(range.matches("[0-9]{1,4}")&&Integer.parseInt(range)<=3600,"Неверный интервал XMUX");
                        clean.put(name,Integer.parseInt(range));continue;
                    }
                    need(name.matches("maxConcurrency|maxConnections|cMaxReuseTimes|hMaxRequestTimes|hMaxReusableSecs")&&range.matches("[0-9]{1,6}(-[0-9]{1,6})?"),"Неверный параметр XMUX");
                    int lo=Integer.parseInt(before(range,"-")),hi=range.contains("-")?Integer.parseInt(after(range,"-")):lo;
                    need(lo>0&&hi>=lo&&hi<=(name.startsWith("max")?128:86400),"Неверный диапазон XMUX");
                    clean.put(name,range);
                }
                x.put("xmux",clean);
            }
            else if(key.equals("headers")&&val instanceof JSONObject&&((JSONObject)val).length()==0)continue;
            else throw new Problem("Не поддерживаются расширенные настройки XHTTP");
        }
    }
    static final String HTTP_TCP="TCP + HTTP",CLEAR_HTTP="VLESS через TCP + HTTP без шифрования";
    static final String UNKNOWN_HEADER="Неизвестный тип заголовка TCP";
    // Construct structured Xray settings. Never accept arbitrary headers, bodies or raw JSON.
    private static String tcpHttp(JSONObject stream,String hosts,String paths,String endpoint)throws Exception{
        JSONArray names=new JSONArray(),targets=new JSONArray();
        String first=null;
        if(hosts.isEmpty())hosts=endpoint.contains(":")?"["+endpoint+"]":endpoint;
        for(String raw:hosts.split(",",-1)){
            String value=raw.trim(),host=value,suffix="";
            need(!value.isEmpty()&&value.length()<=320&&names.length()<16,"Проверь список Host для TCP + HTTP");
            if(value.startsWith("[")){
                int close=value.indexOf(']');
                need(close>1&&value.substring(0,close).contains(":"),"Проверь IPv6 в Host");
                host=value.substring(0,close+1);suffix=value.substring(close+1);
            }else if(value.contains(":")){
                host=before(value,":");suffix=value.substring(host.length());
            }
            if(!suffix.isEmpty()){
                need(suffix.matches(":[0-9]{1,5}"),"Проверь порт в Host");
                int port=Integer.parseInt(suffix.substring(1));
                need(port>0&&port<=65535,"Проверь порт в Host");
            }
            try{host=address(host);}catch(Exception ex){throw new Problem("Проверь Host для TCP + HTTP");}
            need(host.matches("[A-Za-z0-9.:-]+")&&!host.startsWith("."),"Проверь Host для TCP + HTTP");
            if(first==null)first=host;
            names.put((host.contains(":")?"["+host+"]":host)+suffix);
        }
        for(String raw:paths.split(",",-1)){
            String value=raw.trim();
            if(!value.startsWith("/"))value="/"+value;
            need(targets.length()<16&&value.length()<=2048&&!value.startsWith("//")
                &&!value.contains("\\")&&!value.contains("#")&&!value.matches("(?i).*%(0a|0d|00).*")
                &&value.codePoints().noneMatch(c->Character.isWhitespace(c)||Character.isISOControl(c)
                        ||Character.getType(c)==Character.FORMAT||c==0xfffd),"Проверь путь для TCP + HTTP");
            targets.put(value);
        }
        JSONObject request=obj("method","GET","version","1.1","path",targets,"headers",obj("Host",names));
        stream.put("tcpSettings",obj("header",obj("type","http","request",request)));
        return first;
    }
    static Profile parse(String input) throws Exception {return parse(input,false,false);}
    // At most one upgrade on the same address and port, for an explicit test.
    // Never use the HTTP Host as the certificate name or try a clear transport.
    static Profile protectedCandidate(String raw) {
        try {
            if(raw.length()>16384||!raw.regionMatches(true,0,"vless://",0,8))return null;
            String body=before(raw,"#"),base=before(body,"?");
            String user=decode(before(after(base,"://"),"@"));
            if(!user.matches("(?i)[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}")||user.matches("[0-]+"))return null;
            String hp=after(base,"@");
            if(hp.contains("@")||hp.contains("/"))return null;
            String host=address(hp.substring(0,hp.lastIndexOf(':')));
            if(!publicTarget(host))return null;
            Map<String,String> q=new HashMap<>();
            StringBuilder kept=new StringBuilder();
            for(String pair:after(body,"?").split("&")){
                if(pair.isEmpty())continue;
                String key=decode(before(pair,"=")),value=decode(after(pair,"="));
                if(q.put(key,value)!=null||!key.matches("security|encryption|type|headerType|path|host|sni|serverName|flow|pbk|publicKey|sid|spx|pqv|fp|alpn|mode|serviceName|authority|allowInsecure|insecure|skip-cert-verify"))return null;
                if(value.isEmpty()&&key.matches("sni|serverName|pbk|publicKey|sid|spx|pqv"))continue;
                if(!key.equals("security"))kept.append('&').append(pair);
            }
            q.values().removeIf(String::isEmpty);
            if(!or(q.get("security"),"none").equalsIgnoreCase("none")||
               !or(q.get("encryption"),"none").equals("none"))return null;
            boolean reality=q.containsKey("pbk")||q.containsKey("publicKey");
            if(!reality&&(q.containsKey("sid")||q.containsKey("spx")||q.containsKey("pqv")))return null;
            if(q.containsKey("pbk")&&q.containsKey("publicKey"))return null;
            String sni=or(q.get("sni"),or(q.get("serverName"),""));
            if(sni.isEmpty()){
                if(reality||q.containsKey("sni")||q.containsKey("serverName"))return null;
                kept.append("&sni=").append(host);
            }else if(!address(sni).equalsIgnoreCase(sni)||q.containsKey("sni")&&q.containsKey("serverName"))return null;
            Profile test=parse(base+"?security="+(reality?"reality":"tls")+kept+(raw.contains("#")?"#"+after(raw,"#"):""));
            return !test.blocked&&test.host.equals(host)?test:null;
        }catch(Exception ignored){return null;}
    }
    // Reject common placeholder and LAN literals without resolving any name.
    private static boolean publicTarget(String host)throws Exception{
        if(host.matches("[0-9.]+")||host.contains(":")){
            if(!host.contains(":")&&!host.matches("(0|[1-9][0-9]{0,2})(\\.(0|[1-9][0-9]{0,2})){3}"))return false;
            InetAddress ip=InetAddress.getByName(host);
            byte[] b=ip.getAddress();
            if(ip.isAnyLocalAddress()||ip.isLoopbackAddress()||ip.isSiteLocalAddress()||
                ip.isLinkLocalAddress()||ip.isMulticastAddress())return false;
            if(b.length==16)return (b[0]&224)==32;
            int a=b[0]&255,c=b[1]&255;
            return a>0&&a<224&&!(a==100&&c>=64&&c<=127)&&!(a==198&&(c==18||c==19));
        }
        return host.matches("(?i)[a-z0-9.-]+\\.[a-z][a-z0-9-]+")&&
            !host.matches("(?i).*\\.(localhost|local|lan|home|internal|invalid|onion|arpa)");
    }
    static Profile fromVault(String link) throws Exception {return parse(link,true,false);}
    static Profile fromVault(String link,boolean preferHttp) throws Exception {return parse(link,true,preferHttp);}
    Profile withMode(Mode choice) throws Exception {
        need(mode!=Mode.ORIGINAL&&(choice==Mode.VISION||choice==Mode.HTTP),"Для этого сервера доступен один режим");
        Profile result=parse(link,false,choice==Mode.HTTP);
        need(result.mode==choice&&id.equals(result.id)&&!result.blocked,"Проверь параметры сервера");
        return result;
    }
    private static Profile parse(String input,boolean fromVault,boolean preferHttp) throws Exception {
        return parse(input,fromVault,preferHttp,false);
    }
    static Profile withConsent(String input)throws Exception{
        return parse(input,false,false,true);
    }
    private static Profile parse(String input,boolean fromVault,boolean preferHttp,boolean consent) throws Exception {
        String link=input.trim();
        if(link.startsWith("ovpn://"))return Ovpn.parse(link,fromVault);
        need(link.contains("://"),"Нужна ссылка на сервер или подписку");
        String scheme=before(link,"://").toLowerCase(Locale.ROOT);
        if(scheme.matches(Side.SCHEMES))return Side.parse(link,scheme);
        boolean wire=scheme.matches("wireguard|wg|awg|amneziawg");
        need(link.length()<=(wire?65536:16384),"Нужна ссылка на сервер или подписку");
        String body=after(link,"://"),name=clean(decode(after(body,"#")));
        body=before(body,"#");
        String user,host,method="",cipher="auto";
        int port;
        Map<String,String> p=new HashMap<>();
        boolean proxy=scheme.equals("socks5s")||scheme.equals("socks+tls")||scheme.equals("https+proxy");
        boolean hy=scheme.equals("hy2")||scheme.equals("hysteria2");
        boolean ss=scheme.equals("ss"), vm=scheme.equals("vmess"), vl=scheme.equals("vless"), tr=scheme.equals("trojan");
        boolean isTuic=scheme.equals("tuic"),any=scheme.equals("anytls");
        need(vl||vm||tr||ss||hy||wire||proxy||isTuic||any,"Не поддерживается тип ссылки");
        if(vm && !body.contains("@")) {
            String json=b64(body);
            // Bound nesting before passing external data to Android's recursive JSON parser.
            need(json.chars().filter(c->c=='{'||c=='[').count()<=16,"Слишком сложный профиль");
            JSONObject v=new JSONObject(json);
            host=address(v.getString("add")); port=Integer.parseInt(v.optString("port"));
            user=v.getString("id"); cipher=or(v.optString("scy"),"auto");
            name=or(name,clean(v.optString("ps")));
            for(String key:new String[]{"host","path","sni","fp","alpn","allowInsecure","insecure","skip-cert-verify"}){
                String value=v.optString(key);
                if(value.length()>4096 || value.chars().anyMatch(Character::isISOControl)){
                    if(fromVault)return new Profile(link,name,"VMess","", "",host,port,null);
                    throw new Problem("Некорректный параметр VMess");
                }
                p.put(key,value);
            }
            p.put("type",v.optString("net")); p.put("security",v.optString("tls"));
            p.put("serviceName",v.optString("path")); p.put("headerType",or(v.optString("headerType"),v.optString("type")));
            need(v.optInt("aid",0)==0,"Старый формат VMess с alterId не поддерживается");
        } else {
            for(String kv:after(body,"?").split("&")) {
                String k=decode(before(kv,"=")),v=decode(after(kv,"="));
                need(v.length()<=(wire?8192:4096) && !v.matches("(?s).*[\\p{Cntrl}].*"),"Некорректный параметр");
                if(!fromVault&&!k.isEmpty()&&p.containsKey(k))throw new Problem("Параметр указан дважды");
                p.put(k,v);
            }
            if(vm&&!fromVault)cipher=or(p.get("scy"),"auto");
            String main=before(body,"?");
            if(ss && !main.contains("@")) main=b64(decode(main));
            int at=main.lastIndexOf('@');
            need(at>0,"В ссылке нет ключа");
            user=decode(main.substring(0,at));
            String hp=before(main.substring(at+1),"/");
            int sep=hp.lastIndexOf(':');
            boolean withPort=sep>hp.lastIndexOf(']');
            need(withPort||hy,"Не указан порт сервера");
            host=address(withPort?hp.substring(0,sep):hp);
            String ports=withPort?hp.substring(sep+1):"443";
            if(hy&&ports.matches("[0-9]+[,-][0-9,-]+")){p.putIfAbsent("mport",ports);ports=ports.split("[,-]")[0];}
            port=Integer.parseInt(ports);
            if(ss) {
                if(!user.contains(":"))user=b64(user);
                method=before(user,":"); user=after(user,":");
                need(method.matches("aes-(128|256)-gcm|x?chacha20-ietf-poly1305|chacha20-poly1305|2022-blake3-(aes-128-gcm|aes-256-gcm|chacha20-poly1305)"),"Неподдерживаемый шифр Shadowsocks");
            }
        }
        need(port>0&&port<65536 && !user.isEmpty() && !user.matches("(?s).*[\\p{Cntrl}].*"),"Проверь порт и ключ");
        if(wire){
            TreeMap<String,String> fields=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);fields.putAll(p);
            Awg awg=Awg.read(fields);
            return new Profile(link,name,awg==null?"WireGuard":"AmneziaWG",awg==null?"UDP":"версия "+awg.version+" · UDP","wg",host,port,
                obj("tag","proxy","protocol","wireguard","settings",wg(user,host,port,fields,awg)),Mode.ORIGINAL,awg);
        }
        if(vl||vm) need(user.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}") || user.getBytes(StandardCharsets.UTF_8).length<=30,"Проверь ID пользователя");
        String security=or(p.get("security"),tr||hy||proxy||isTuic||any?"tls":"none").toLowerCase(Locale.ROOT);
        String net=hy?"hysteria":or(p.get("type"),"tcp").toLowerCase(Locale.ROOT);
        if(net.equals("raw"))net="tcp";
        if(net.equals("splithttp"))net="xhttp";
        for(String flag:new String[]{"insecure","allowInsecure","skip-cert-verify"}){
            String value=or(p.get(flag),"0");
            if(!value.equals("0")&&!value.equalsIgnoreCase("false")){
                if(fromVault)return new Profile(link,name,vm?"VMess":scheme.toUpperCase(Locale.ROOT),net,security,host,port,null);
                throw new Problem("Нужен профиль с проверкой сертификата");
            }
        }
        if(hy&&!(or(p.get("obfs"),"none").equalsIgnoreCase("none")&&or(p.get("mport"),"").isEmpty())){
            need(security.equals("tls"),"Для Hysteria 2 нужен TLS");
            return Side.hysteria2(link,name,host,port,user,p);
        }
        if(ss&&(method.startsWith("xchacha20")||!or(p.get("plugin"),"").isEmpty()||!or(p.get("shadow-tls"),"").isEmpty()))
            return Side.shadowsocks(link,name,host,port,method,user,p);
        if(hy&&"none".equalsIgnoreCase(p.get("obfs")))p.remove("obfs");
        for(String key:new String[]{"obfs","pinSHA256","mport","extra","eh","pcs","vcn","ech","echConfigList","finalmask"})
            need((key.equals("extra")&&net.equals("xhttp"))||or(p.get(key),"").isEmpty(),"Не поддерживается параметр "+key);
        if(any){
            need(security.equals("tls")&&net.equals("tcp")&&!yes(p.get("allow_insecure")),"AnyTLS требует TLS");
            String server=address(or(p.get("sni"),or(p.get("serverName"),host)));
            return new Profile(link,name,"AnyTLS","TCP","tls",host,port,
                obj("type","anytls","tag","proxy","server",host,"server_port",port,"password",user,
                    "tls",obj("enabled",true,"server_name",server)));
        }
        if(isTuic){
            String uuid=before(user,":"),pass=after(user,":");
            need(uuid.matches("(?i)[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}")&&!pass.isEmpty(),"TUIC v5 требует UUID и пароль");
            need(security.equals("tls")&&or(p.get("version"),"5").equals("5"),"Нужен TUIC v5 с TLS");
            String cc=or(p.get("congestion_control"),or(p.get("congestion"),"cubic"));
            String udp=or(p.get("udp_relay_mode"),"native");
            need(cc.matches("cubic|bbr|new_reno")&&udp.matches("native|quic"),"Проверь параметры TUIC");
            need(!yes(p.get("disable_sni"))&&!yes(p.get("zero_rtt_handshake"))&&!yes(p.get("allow_insecure")),"Для TUIC нужны SNI, проверка TLS и отключённый 0-RTT");
            String server=address(or(p.get("sni"),or(p.get("serverName"),host)));
            String alpn=or(p.get("alpn"),"h3");
            need(alpn.matches("[A-Za-z0-9./_-]{1,32}(,[A-Za-z0-9./_-]{1,32}){0,7}"),"Проверь ALPN");
            return new Profile(link,name,"TUIC","v5 · QUIC","tls",host,port,
                obj("type","tuic","tag","proxy","server",host,"server_port",port,"uuid",uuid,
                    "password",pass,"congestion_control",cc,"udp_relay_mode",udp,
                    "tls",obj("enabled",true,"server_name",server,"alpn",arr((Object[])alpn.split(",")))));
        }
        need(!hy||security.equals("tls"),"Для Hysteria 2 нужен TLS");
        String path=or(p.get("path"),"/"), httpHost=or(p.get("host"),"");
        String fallbackName=or(httpHost,host);
        JSONObject stream=obj("network",net,"security",security);
        String netLabel=net.toUpperCase(Locale.ROOT);
        switch(net) {
            case "tcp":
                String header=or(p.get("headerType"),"none").trim().toLowerCase(Locale.ROOT);
                need(header.equals("none")||header.equals("http"),UNKNOWN_HEADER);
                if(header.equals("http")){
                    fallbackName=tcpHttp(stream,httpHost,path,host);
                    netLabel=HTTP_TCP;
                }
                break;
            case "ws":
                stream.put("wsSettings",obj("host",httpHost,"path",path)); netLabel="WebSocket";break;
            case "grpc":
                stream.put("grpcSettings",obj("serviceName",or(p.get("serviceName"),""),"authority",or(p.get("authority"),""),"multiMode","multi".equals(p.get("mode"))));
                netLabel="gRPC";break;
            case "httpupgrade":
                stream.put("httpupgradeSettings",obj("host",httpHost,"path",path)); netLabel="HTTPUpgrade";break;
            case "xhttp":
                String mode=or(p.get("mode"),"auto");
                need(mode.matches("auto|packet-up|stream-up|stream-one"),"Неизвестный режим XHTTP");
                JSONObject x=obj("host",httpHost,"path",path,"mode",mode);
                xhttpOptions(x,p.get("extra"));stream.put("xhttpSettings",x);break;
            case "hysteria":
                need(hy,"Некорректный протокол");
                stream.put("hysteriaSettings",obj("version",2,"auth",user)); netLabel="QUIC";break;
            default: throw new Problem("Транспорт не поддерживается");
        }
        String sni=or(p.get("sni"),or(p.get("serverName"),fallbackName));
        if(security.equals("reality")) {
            need(net.matches("tcp|xhttp|grpc") && (vl||tr),"Неподдерживаемый транспорт REALITY");
            String key=or(p.get("pbk"),or(p.get("publicKey"),"")),sid=or(p.get("sid"),"");
            need(key.matches("[a-zA-Z0-9_-]{43}")&&sid.matches("([a-fA-F0-9]{2}){0,8}"),"Проверь публичный ключ и short ID REALITY");
            stream.put("realitySettings",obj("serverName",sni,"fingerprint",or(p.get("fp"),"chrome"),"password",key,
                    "shortId",sid,"spiderX",or(p.get("spx"),"/"),"mldsa65Verify",or(p.get("pqv"),"")));
        } else if(security.equals("tls")) {
            JSONObject tls=obj("serverName",sni);
            if(!or(p.get("fp"),"").isEmpty() && !hy)tls.put("fingerprint",p.get("fp"));
            String alpn=or(p.get("alpn"),scheme.equals("https+proxy")?"http/1.1":"");
            if(!alpn.isEmpty())tls.put("alpn",arr((Object[])alpn.split(",")));
            stream.put("tlsSettings",tls);
        } else {
            need(security.equals("none"),"Неизвестный тип защиты");
            if(consent&&vl&&"none".equalsIgnoreCase(or(p.get("encryption"),"none"))){
                need(or(p.get("flow"),"").isEmpty()&&or(p.get("pbk"),"").isEmpty()&&
                    or(p.get("publicKey"),"").isEmpty()&&or(p.get("sid"),"").isEmpty(),
                    "Параметры Vision или REALITY без защиты канала");
                security="plain"; // Internal label only. Xray streamSettings still has security=none.
            }else if(tr || (vl && !vlessEncryption(p.get("encryption")))) {
                if(fromVault)return new Profile(link,name,vl?"VLESS":"Trojan",netLabel,security,host,port,null);
                if(tr)throw new Unprotected("Trojan без TLS или REALITY");
                if(!"none".equalsIgnoreCase(or(p.get("encryption"),"none")))
                    throw new Unprotected("Не распознано шифрование VLESS без TLS или REALITY");
                if(HTTP_TCP.equals(netLabel))throw new Unprotected(CLEAR_HTTP);
                throw new Unprotected(or(p.get("security"),"").isEmpty()
                    ?"VLESS без указания защиты канала":"VLESS с отключённой защитой канала");
            }
        }
        JSONObject set=obj("address",host,"port",port);
        String proto;
        Mode mode=Mode.ORIGINAL;
        if(proxy){
            need(security.equals("tls")&&net.equals("tcp")&&user.contains(":"),"Для прокси нужны TLS и логин с паролем");
            set.put("user",before(user,":")).put("pass",after(user,":"));
            scheme=scheme.equals("https+proxy")?"http":"socks";proto=scheme.equals("http")?"HTTPS":"SOCKS5";
        }else if(vl) {
            String flow=or(p.get("flow"),"");
            need(flow.isEmpty()||flow.matches("xtls-rprx-vision(-udp443)?"),"Неизвестный flow VLESS");
            String encryption=security.equals("plain")?"none":or(p.get("encryption"),"none");
            if(HTTP_TCP.equals(netLabel)&&!flow.isEmpty()&&!vlessEncryption(encryption)){
                // Vision requires direct access to TLS/REALITY. The TCP HTTP wrapper
                // prevents this. Preserve the link and TLS identity in both modes.
                need("none".equalsIgnoreCase(encryption),"Не распознано шифрование VLESS");
                need(security.equals("tls")||security.equals("reality"),"Нужны TLS или REALITY");
                encryption="none";
                if(preferHttp){
                    mode=Mode.HTTP;flow="";
                }else{
                    mode=Mode.VISION;stream.remove("tcpSettings");netLabel="TCP · Vision";
                }
            }
            set.put("id",user).put("encryption",encryption).put("flow",flow); proto="VLESS";
        } else if(vm) {
            need(cipher.matches("auto|aes-128-gcm|chacha20-poly1305"),"Неподдерживаемый шифр VMess");
            set.put("id",user).put("security",cipher); proto="VMess";
        } else if(ss) {
            set.put("method",method).put("password",user); proto="Shadowsocks";
        } else if(hy) {
            set.put("version",2); scheme="hysteria"; proto="Hysteria 2";
        } else {
            set.put("password",user); proto="Trojan";
        }
        if(ss) scheme="shadowsocks";
        return new Profile(link,name,proto,netLabel,security,host,port,
                obj("tag","proxy","protocol",scheme,"settings",set,"streamSettings",stream),mode,null);
    }

    // Names and potential protected alternatives are session-only. The encoded
    // report contains only counts and parser-defined messages.
    static final class Missing {
        final int index;
        final String label,reason;
        final Profile candidate;
        Missing(int index,String raw,String reason,Profile candidate){
            this.index=index;this.reason=reason;this.candidate=candidate;
            String name="";
            try{
                if(raw.length()<=16384&&raw.contains("://")&&raw.contains("#"))
                    name=clean(decode(after(raw,"#")));
            }catch(Exception ignored){}
            if(name.contains("@")||name.contains("://")||name.matches(".*[A-Za-z0-9_=-]{24,}.*"))name="";
            label=name.isEmpty()?"Без названия":name;
        }
    }
    static final class Report {
        final long time;
        final int saved,acceptedHttp,compatible,shared,recovered;
        final List<Missing> missing;
        final Map<String,Integer> reasons;
        Report(long time,int saved,Map<String,Integer> reasons,int acceptedHttp,int compatible,int shared,int recovered,List<Missing> missing){
            this.time=time;this.saved=saved;this.acceptedHttp=acceptedHttp;this.compatible=compatible;
            this.shared=shared;this.recovered=recovered;
            this.missing=Collections.unmodifiableList(new ArrayList<>(missing));
            this.reasons=Collections.unmodifiableMap(new LinkedHashMap<>(reasons));
        }
        int skipped(){int n=0;for(int count:reasons.values())n+=count;return n;}
        JSONObject json() throws Exception {
            JSONArray list=new JSONArray();
            for(Map.Entry<String,Integer> reason:reasons.entrySet())
                list.put(arr(reason.getKey(),reason.getValue()));
            return obj("at",time,"saved",saved,"reasons",list,"tcpHttp",acceptedHttp,"compatible",compatible,
                "shared",shared,"recovered",recovered);
        }
        static Report restore(JSONObject json)throws Exception {
            LinkedHashMap<String,Integer> reasons=new LinkedHashMap<>();
            JSONArray list=json.getJSONArray("reasons");
            for(int i=0;i<list.length();i++){
                JSONArray row=list.getJSONArray(i);
                reasons.put(row.getString(0),row.getInt(1));
            }
            return new Report(json.getLong("at"),json.getInt("saved"),reasons,json.optInt("tcpHttp",0),json.optInt("compatible",0),
                    json.optInt("shared",0),json.optInt("recovered",0),Collections.emptyList());
        }
    }
    static final class Rejected extends Problem {
        final Report report;
        Rejected(String why,Report report){super(why);this.report=report;}
    }
    static final class Batch {
        final LinkedHashMap<String,Profile> items=new LinkedHashMap<>();
        final LinkedHashMap<String,Integer> reasons=new LinkedHashMap<>();
        final List<Missing> missing=new ArrayList<>();
        final Set<String> recovered=new HashSet<>();
        int skipped,blocked,shared;
        String source="",usage="",feedTitle="";
        private String reviewed;
        int plainCount(){int n=0;for(Profile p:items.values())if(p.plain)n++;return n;}
        Batch protectedOnly()throws Exception{
            if(reviewed==null)return this;
            Batch safe=batch(reviewed);safe.source=source;safe.usage=usage;safe.feedTitle=feedTitle;return safe;
        }
        void reject(int row,String raw,String reason,boolean unprotected){
            skip(reason);
            if(missing.size()<CAP)missing.add(new Missing(row,raw,reason,unprotected?protectedCandidate(raw):null));
        }
        void restore(Missing row,Profile p){
            if(!missing.remove(row))return;
            reasons.compute(row.reason,(k,n)->n==1?null:n-1);
            blocked--;skipped--;
            items.put(p.id,p);recovered.add(p.id);
        }
        void skip(String reason){
            skipped++;
            reasons.put(reason,reasons.getOrDefault(reason,0)+1);
        }
        Report report(int saved){
            int count=0,compatible=0;
            for(Profile item:items.values()){
                if(item.mode!=Mode.ORIGINAL)compatible++;
                else if(item.transport.contains(HTTP_TCP))count++;
            }
            return new Report(System.currentTimeMillis(),saved,reasons,Math.min(saved,count),Math.min(saved,compatible),
                    Math.min(saved,shared),recovered.size(),missing);
        }
    }
    // Parse only public, unencrypted import wrappers. No Android intents, no commands
    // and no second URL. The user must still confirm the HTTPS authority in Panels.
    static String importTarget(String input)throws Problem{
        String raw=input.trim();
        if(raw.length()>16384||raw.contains("\n")||raw.contains("\r"))return raw;
        String lower=raw.toLowerCase(Locale.ROOT);
        if(lower.startsWith("https://"))return "https://"+raw.substring(8);
        String url=null;
        try{
            for(String prefix:new String[]{"v2raytun://import/","happ://add/","hiddify://import/"}){
                if(!lower.startsWith(prefix))continue;
                url=before(raw.substring(prefix.length()),"#");
                if(!url.regionMatches(true,0,"https://",0,8))url=decode(url);
                break;
            }
            if(lower.startsWith("v2rayng://install-config?")||lower.startsWith("clash://install-config?")||
               lower.startsWith("sing-box://import-remote-profile?")){
                for(String part:before(after(raw,"?"),"#").split("&")){
                    String key=decode(before(part,"=")).toLowerCase(Locale.ROOT);
                    if(key.equals("url")&&url==null)url=decode(after(part,"="));
                    else if(!key.equals("name"))throw new IllegalArgumentException();
                }
                if(url==null)throw new IllegalArgumentException();
            }
            if(url==null){
                if(lower.startsWith("happ://")||lower.startsWith("http://"))throw new IllegalArgumentException();
                return raw;
            }
            if(!url.regionMatches(true,0,"https://",0,8))throw new IllegalArgumentException();
            url="https://"+url.substring(8);
            subscription(url);
            return url;
        }catch(Exception invalid){
            throw new Problem("Нужна прямая HTTPS-ссылка на подписку. Запрос не отправлен.");
        }
    }
    static String providerTitle(String raw){
        if(raw==null||raw.length()>512)return "";
        String value=raw.trim();
        try{if(value.regionMatches(true,0,"base64:",0,7))value=b64(value.substring(7));}
        catch(IllegalArgumentException ex){return "";}
        // Do not surface credential-like strings or bidi formatting from provider headers.
        if(value.codePointCount(0,value.length())>56||value.contains("\ufffd")||
           value.matches("(?s).*[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}:/@?&#=\\\\].*")||
           value.matches("(?s).*[a-zA-Z0-9_-]{28,}.*"))return "";
        return clean(value);
    }
    static String quota(String raw){
        if(raw==null||raw.length()>512)return "";
        Map<String,String> fields=new LinkedHashMap<>();
        for(String part:raw.split("[;,]")){
            String key=before(part,"=").trim().toLowerCase(Locale.ROOT);
            if(!key.matches("upload|download|total|expire"))continue;
            String value=after(part,"=").trim();
            if(!value.matches("[0-9]{1,18}")||fields.containsKey(key))return "";
            if(key.equals("expire")&&value.length()==13)value=Long.toString(Long.parseLong(value)/1000L);
            fields.put(key,value);
        }
        StringJoiner result=new StringJoiner("; ");
        for(Map.Entry<String,String> field:fields.entrySet())result.add(field.getKey()+"="+field.getValue());
        return result.toString();
    }
    private static String feedDocument(String text,Batch b){
        // A provider may prefix the body with comments in front of Base64, YAML or URIs.
        int pos=0;
        for(int i=0;i<64&&pos<text.length();i++){
            int next=text.indexOf('\n',pos);
            if(next<0||next-pos>1024)break;
            String line=text.substring(pos,next).trim();
            if(!line.isEmpty()&&!line.startsWith("#"))break;
            if(line.startsWith("#")){
                String name=before(line.substring(1),":").trim();
                String value=after(line,":").trim();
                if(name.equalsIgnoreCase("profile-title"))b.feedTitle=providerTitle(value);
                if(name.equalsIgnoreCase("subscription-userinfo"))b.usage=quota(value);
            }
            pos=next+1;
        }
        return text.substring(pos).trim();
    }
    static Batch batch(String s)throws Exception{return batch(s,false);}
    // Keep consent bound to the exact downloaded bytes. Never fetch the feed twice.
    static Batch review(String s)throws Exception{return batch(s,true);}
    private static Batch batch(String s,boolean review)throws Exception {
        need(s.length()<=LIMIT,"Файл больше 1 МБ");
        s=s.replace("\ufeff","").trim();
        need(!s.isEmpty(),"Вставь ссылку или выбери файл");
        Batch b=new Batch();
        s=feedDocument(s,b);
        if(s.matches("[a-zA-Z0-9+/=_\\s-]+")&&!s.startsWith("client\n")){
            try{s=feedDocument(b64(s).replace("\ufeff","").trim(),b);}catch(IllegalArgumentException ignored){}
        }
        s=Formats.normalize(Amnezia.expand(s));
        if(s.regionMatches(true,0,"[Interface]",0,11))s=wireguardFile(s);
        if(!s.contains("://")) {
            try {s=b64(s);} catch (IllegalArgumentException ex) {throw new Problem("Не удалось распознать формат");}
        }
        String why="Не найдено поддерживаемых ссылок";
        int count=0;
        for(String line:s.split("[\\r\\n]+")) {
            line=line.trim();
            if(line.isEmpty()||line.startsWith("#"))continue;
            need(++count<=2048,"В подписке слишком много строк");
            Profile item;
            try {
                try{item=parse(line);}
                catch(Unprotected original){
                    if(!review)throw original;
                    try{item=withConsent(line);}catch(Exception invalid){throw original;}
                    if(!item.plain)throw original;
                    b.reviewed=s;
                }
            }
            catch(Problem ex){
                if(ex instanceof Unprotected)b.blocked++;
                why=ex.getMessage();b.reject(count,line,why,ex instanceof Unprotected);continue;
            }
            catch(Exception ex){why="Некорректная запись";b.reject(count,line,why,false);continue;}
            Profile first=b.items.get(item.id);
            if(first==null)b.items.put(item.id,item);
            else if(first.label.equals(item.label)||b.items.putIfAbsent(item.id+"#"+item.label,item)!=null)
                b.reject(count,line,"Повтор одного и того же профиля",false);
            else b.shared++;
            need(b.items.size()<=CAP,"Можно добавить до 256 серверов");
        }
        if(b.items.isEmpty()){
            if(b.blocked>0)why="Нет защиты канала. Используй TLS, REALITY или VLESS Encryption";
            if(b.skipped>0)throw new Rejected(why,b.report(0));
            throw new Problem(why);
        }
        return b;
    }
    private static void ensureActive(BooleanSupplier cancelled)throws InterruptedIOException{
        if(cancelled!=null&&cancelled.getAsBoolean())throw new InterruptedIOException();
    }
    static byte[] read(InputStream input,int limit) throws IOException {
        return read(input,limit,null);
    }
    private static byte[] read(InputStream input,int limit,BooleanSupplier cancelled) throws IOException {
        // A sensitive upload may be an entire backup. Don't keep an unwiped
        // ByteArrayOutputStream (and its old growth buffers) alongside the result.
        byte[] buf=null;
        try{
            int used=0;
            try(InputStream in=input){
                need(in!=null&&limit>=0,"Не получилось прочитать файл");
                buf=new byte[Math.min(8192,limit)];
                while(true){
                    ensureActive(cancelled);
                    if(used==buf.length){
                        int next=in.read();
                        if(next<0)break;
                        need(used<limit,"Слишком большой файл");
                        byte[] larger=Arrays.copyOf(buf,used==0?1:used>limit/2?limit:used*2);
                        Arrays.fill(buf,(byte)0);buf=larger;buf[used++]=(byte)next;
                        continue;
                    }
                    int n=in.read(buf,used,Math.min(8192,buf.length-used));
                    if(n<0)break;
                    if(n==0)throw new IOException();
                    used+=n;
                }
            }
            ensureActive(cancelled);
            if(used<buf.length)return Arrays.copyOf(buf,used);
            byte[] result=buf;buf=null;return result;
        }finally{if(buf!=null)Arrays.fill(buf,(byte)0);}
    }
    static final class DeviceRequired extends IOException {
        DeviceRequired(){super("Для подписки нужен идентификатор устройства (HWID)");}
    }
    static URL subscription(String raw) throws Problem {
        try {
            URL url=new URL(raw);
            URI uri=new URI(raw);
            if(raw.length()<=4096 && "https".equals(url.getProtocol()) && uri.getHost()!=null &&
                    uri.getHost().equalsIgnoreCase(url.getHost()) && url.getUserInfo()==null &&
                    uri.getRawUserInfo()==null && url.getPort()<=65535 && url.getPort()!=0)
                return url;
        }catch(MalformedURLException|URISyntaxException ignored){}
        throw new Problem("Проверь HTTPS-ссылку на подписку");
    }
    // A provider receives one stable code per HTTPS origin. Neither the subscription secret
    // nor the original Android identifier becomes part of the header or error messages.
    static String deviceCode(URL url,String androidId) throws Exception {
        need(androidId!=null && androidId.matches("[0-9a-fA-F]{1,16}") && !androidId.matches("0+"),
                "Android не предоставил идентификатор устройства");
        String origin=url.getHost().toLowerCase(Locale.ROOT)+":"+(url.getPort()<0?443:url.getPort());
        String key="io.vela.client/hwid/v1\n"+origin+"\n"+androidId.toLowerCase(Locale.ROOT);
        byte[] bytes=MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
        StringBuilder code=new StringBuilder(64);
        for(byte b:bytes)code.append(Character.forDigit((b&255)>>>4,16)).append(Character.forDigit(b&15,16));
        return code.toString();
    }
    private static boolean flag(HttpURLConnection conn,String name){
        String value=conn.getHeaderField(name);
        return value!=null && yes(value.trim());
    }
    static Batch fetch(String raw,String androidId) throws Exception {
        URL url=subscription(raw);
        return download(raw,(HttpURLConnection)url.openConnection(Proxy.NO_PROXY),androidId,true);
    }
    static Batch download(String raw,HttpURLConnection conn,String androidId) throws Exception {
        return download(raw,conn,androidId,false);
    }
    static Batch download(String raw,HttpURLConnection conn,String androidId,boolean review) throws Exception {
        return download(raw,conn,androidId,review,null);
    }
    static Batch download(String raw,HttpURLConnection conn,String androidId,boolean review,BooleanSupplier cancelled) throws Exception {
        try {
            ensureActive(cancelled);
            URL url=subscription(raw);
            need(url.toExternalForm().equals(conn.getURL().toExternalForm()),"Адрес подписки изменился");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(8000);conn.setReadTimeout(12000);
            conn.setUseCaches(false);
            conn.setRequestProperty("Cache-Control","no-store, no-cache");
            conn.setRequestProperty("Pragma","no-cache");
            conn.setRequestProperty("User-Agent","Dalvik".equals(System.getProperty("java.vm.name"))?"Vela/5.0.2 (Android; V2Ray)":"Vela/5.0.2 (Desktop; V2Ray)");
            if(androidId!=null)conn.setRequestProperty("X-HWID",deviceCode(url,androidId));
            ensureActive(cancelled);
            int status=conn.getResponseCode();
            ensureActive(cancelled);
            need(status<300||status>=400,"Подписка перенаправляет на другой адрес. Нужна прямая HTTPS-ссылка");
            // Some providers set the legacy limit flag together with not-supported and return
            // placeholder VLESS links with HTTP 200. Check these flags before parsing the body.
            boolean missing=flag(conn,"x-hwid-not-supported");
            boolean limit=flag(conn,"x-hwid-max-devices-reached") ||
                    (!missing && flag(conn,"x-hwid-limit"));
            need(!limit,"Достигнут лимит устройств. Проверь устройства в кабинете провайдера");
            if(missing){
                if(androidId==null)throw new DeviceRequired();
                throw new Problem("Сервер не принял HWID. Уточни поддержку Vela у провайдера");
            }
            need(status==200,"Сервер подписки вернул HTTP "+status+". Проверь ссылку у провайдера");
            String encoding=conn.getHeaderField("Content-Encoding");
            boolean gzip="gzip".equalsIgnoreCase(encoding)||"x-gzip".equalsIgnoreCase(encoding);
            need(gzip||encoding==null||encoding.isEmpty()||"identity".equalsIgnoreCase(encoding),"Неподдерживаемое сжатие подписки");
            ensureActive(cancelled);
            byte[] response=read(conn.getInputStream(),LIMIT,cancelled);
            // Android normally decodes gzip transparently. Handle explicit gzip on
            // other stacks, limiting both compressed and expanded bytes.
            if(gzip){
                byte[] compressed=response;
                try{response=read(new java.util.zip.GZIPInputStream(new ByteArrayInputStream(compressed)),LIMIT,cancelled);}
                finally{Arrays.fill(compressed,(byte)0);}
            }
            Batch b;
            try{ensureActive(cancelled);b=batch(new String(response,StandardCharsets.UTF_8),review);}
            finally{Arrays.fill(response,(byte)0);}
            b.source=raw;
            String title=providerTitle(conn.getHeaderField("Profile-Title"));
            String usage=quota(conn.getHeaderField("Subscription-Userinfo"));
            if(!title.isEmpty())b.feedTitle=title;
            if(!usage.isEmpty())b.usage=usage;
            return b;
        } finally {conn.disconnect();}
    }
}
