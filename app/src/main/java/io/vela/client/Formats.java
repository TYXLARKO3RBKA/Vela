package io.vela.client;

import java.util.*;
import java.net.*;
import org.json.*;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.events.*;
import org.yaml.snakeyaml.parser.*;
import org.yaml.snakeyaml.reader.StreamReader;
import static io.vela.client.Profile.*;

/** Data-only YAML/JSON. No object construction, custom tags, anchors, external rules or executable fields. */
final class Formats {
    private final Parser parser;
    private int count;
    Formats(String text){
        LoaderOptions options=new LoaderOptions();
        options.setCodePointLimit(LIMIT);options.setAllowDuplicateKeys(false);
        options.setNestingDepthLimit(32);options.setMaxAliasesForCollections(0);
        parser=new ParserImpl(new StreamReader(plain(text)),options);
    }
    /** JSON may write a slash as "\/", the YAML parser does not know this escape. */
    private static String plain(String text){
        if(!text.contains("\\/")||!text.matches("(?s)\\s*[{\\[].*"))return text;
        StringBuilder out=new StringBuilder(text.length());
        for(int i=0;i<text.length();i++){
            char c=text.charAt(i);
            if(c=='\\'&&i+1<text.length()){char next=text.charAt(++i);if(next!='/')out.append(c);out.append(next);}
            else out.append(c);
        }
        return out.toString();
    }
    private Object node(int depth)throws Exception{
        need(depth<=24&&++count<=50000,"Слишком сложный документ");
        Event e=parser.getEvent();
        if(e instanceof NodeEvent)need(((NodeEvent)e).getAnchor()==null,"Якоря YAML не поддерживаются");
        if(e instanceof ScalarEvent){
            ScalarEvent v=(ScalarEvent)e;need(v.getTag()==null&&v.getValue().length()<=65536,"Проверь значение YAML");
            return v.getValue();
        }
        need(e instanceof CollectionStartEvent&&((CollectionStartEvent)e).getTag()==null,"Проверь структуру файла");
        if(e instanceof SequenceStartEvent){
            JSONArray a=new JSONArray();
            while(!(parser.peekEvent() instanceof SequenceEndEvent))a.put(node(depth+1));
            parser.getEvent();return a;
        }
        JSONObject o=new JSONObject();
        while(!(parser.peekEvent() instanceof MappingEndEvent)){
            Object key=node(depth+1);need(key instanceof String&&!o.has((String)key)&&!key.equals("<<"),"Повтор ключа в документе");
            o.put((String)key,node(depth+1));
        }
        parser.getEvent();return o;
    }
    private Object root()throws Exception{
        parser.getEvent();parser.getEvent();Object value=node(0);
        need(parser.getEvent() instanceof DocumentEndEvent&&parser.getEvent() instanceof StreamEndEvent,"Нужен один документ");
        return value;
    }
    static Object document(String text)throws Exception{return new Formats(text).root();}
    static String links(String text)throws Exception{
        try{
            Object data=new Formats(text).root();
            JSONArray rows=data instanceof JSONArray?(JSONArray)data:arr(data);
            StringBuilder out=new StringBuilder();
            for(int i=0;i<rows.length();i++){
                JSONObject root=rows.optJSONObject(i); if(root==null)continue;
                JSONArray list=root.optJSONArray("proxies");
                if(list==null)list=root.optJSONArray("outbounds");
                if(list==null)list=arr(root);
                need(list.length()<=2048,"Слишком много узлов");
                for(int k=0;k<list.length();k++){
                    JSONObject proxy=list.optJSONObject(k);
                    if(proxy==null)continue;
                    try{
                        String link=convert(proxy,list);
                        if(link!=null)out.append(link).append('\n');
                    }catch(Exception ex){out.append("unsupported://invalid\n");}
                    need(out.length()<=LIMIT,"Слишком большой список");
                }
            }
            need(out.length()>0,"В документе нет поддерживаемых серверов");
            return out.toString();
        }catch(Problem e){throw e;}catch(Exception e){throw new Problem("Не удалось прочитать JSON или YAML");}
    }
    private static String get(JSONObject o,String... keys){
        for(String k:keys){
            Object v=o.opt(k);
            if(v instanceof String&&!((String)v).isEmpty())return (String)v;
        }
        return "";
    }
    private static JSONObject sub(JSONObject o,String... keys){
        for(String k:keys)if(o.optJSONObject(k)!=null)return o.optJSONObject(k);
        return new JSONObject();
    }
    private static JSONObject first(JSONObject o,String key){
        JSONArray a=o.optJSONArray(key);
        return a!=null&&a.optJSONObject(0)!=null?a.optJSONObject(0):o;
    }
    private static boolean on(String s){return s.matches("(?i)true|1|yes|on|tls");}
    private static String enc(String v)throws Exception{return URLEncoder.encode(v,"UTF-8").replace("+","%20");}
    private static void arg(StringBuilder b,String name,String value)throws Exception{
        if(!value.isEmpty())b.append('&').append(name).append('=').append(enc(value));
    }
    /** ShadowTLS and SIP003 options become the "plugin" parameter of a Shadowsocks link. */
    private static String plugin(JSONObject o,JSONArray all)throws Exception{
        String name=get(o,"plugin"),via=get(o,"detour");
        if(!via.isEmpty()){
            for(int i=0;i<all.length();i++){
                JSONObject t=all.optJSONObject(i);
                if(t==null||!via.equals(t.opt("tag")))continue;
                need("shadowtls".equals(t.opt("type"))&&name.isEmpty()&&!t.has("detour"),"Внешние или дополнительные параметры");
                JSONObject tls=sub(t,"tls");
                for(String flag:new String[]{"insecure","disable_sni"})need(get(tls,flag).matches("(?i)|0|false|no|off"),"Проверка TLS обязательна");
                need(!get(t,"version").matches("|1"),"Нужен ShadowTLS версии 2 или 3");
                // The cover owns the address of the server.
                o.put("server",get(t,"server")).put("server_port",get(t,"server_port"));
                return "shadow-tls;version="+get(t,"version")+";password="+escape(get(t,"password"))+";host="+escape(get(tls,"server_name"));
            }
            throw new Problem("Внешние или дополнительные параметры");
        }
        if(name.isEmpty())return "";
        JSONObject v=sub(o,"plugin-opts");
        for(String flag:new String[]{"skip-cert-verify","fingerprint","ech-opts","certificate","private-key"})need(get(v,flag).matches("(?i)|false"),"Внешние или дополнительные параметры");
        if(name.equals("shadow-tls"))return name+";version="+(get(v,"version").isEmpty()?"2":get(v,"version"))+";password="+escape(get(v,"password"))+";host="+escape(get(v,"host"));
        if(name.equals("obfs"))return "obfs-local;obfs="+escape(get(v,"mode"))+(get(v,"host").isEmpty()?"":";obfs-host="+escape(get(v,"host")));
        if(name.equals("v2ray-plugin")&&v.length()>0)return name+";mode="+escape(get(v,"mode"))+(on(get(v,"tls"))?";tls":"")
            +(get(v,"host").isEmpty()?"":";host="+escape(get(v,"host")))+(get(v,"path").isEmpty()?"":";path="+escape(get(v,"path")))+";mux="+(get(v,"mux").equals("false")?"0":"1");
        String raw=get(o,"plugin_opts");
        need(v.length()==0,"Внешние или дополнительные параметры");
        return raw.isEmpty()?name:name+";"+raw;
    }
    private static String escape(String v){return v.replaceAll("([\\\\;=])","\\\\$1");}
    private static String joined(JSONObject o,String key){
        JSONArray a=o.optJSONArray(key);
        if(a==null)return get(o,key);
        StringJoiner list=new StringJoiner(",");
        for(int i=0;i<a.length();i++)list.add(String.valueOf(a.opt(i)));
        return list.toString();
    }
    private static String convert(JSONObject o,JSONArray all)throws Exception{
        String type=get(o,"protocol","type").toLowerCase(Locale.ROOT);
        // Clash writes "protocol: udp" into Hysteria 1. Xray names its outbound with "protocol".
        boolean x=o.has("protocol")&&!o.has("type");
        if(!x)type=get(o,"type").toLowerCase(Locale.ROOT);
        if(type.matches("direct|block|dns|selector|urltest|freedom|blackhole|balancer|shadowtls"))return null;
        if(type.equals("shadowsocks"))type="ss";
        if(type.equals("hysteria")&&x)type="hy2";
        need(type.matches("vless|vmess|ss|trojan|hysteria2|hy2|hysteria|tuic|anytls|wireguard|ssh|snell"),"Тип");
        String cover=type.equals("ss")&&!x?plugin(o,all):"";
        JSONObject st=sub(o,"settings");
        JSONObject srv=x?first(first(st,"vnext"),"servers"):o;
        JSONObject user=first(srv,"users");
        JSONObject stream=sub(o,"streamSettings"),tr=sub(o,"transport");
        JSONObject tls=x?sub(stream,"tlsSettings","realitySettings"):sub(o,"tls");
        JSONObject reality=x?sub(stream,"realitySettings"):sub(tls,"reality");
        if(o.has("reality-opts"))reality=sub(o,"reality-opts");
        for(JSONObject v:new JSONObject[]{o,tls,stream,reality}){
            for(String flag:new String[]{"insecure","skip-cert-verify","allowInsecure","allow_insecure","disable_sni"})
                need(get(v,flag).matches("(?i)|0|false|no|off"),"Проверка TLS обязательна");
            for(String field:new String[]{"plugin","detour","dialer-proxy","certificate_path","certificate","certificate_public_key_sha256","pinnedPeerCertificateChainSha256","fingerprint-sha256","obfs","ech"}){
                if(v==o&&(!cover.isEmpty()&&field.matches("plugin|detour")||field.equals("obfs")&&type.matches("hy2|hysteria2|hysteria")))continue;
                need(!v.has(field),"Внешние или дополнительные параметры");
            }
        }
        String host=get(srv,"server","address"),port=get(srv,"server_port","port"),hops=joined(o,o.has("ports")?"ports":"server_ports").replace(":","-").replace("/",",").replace(" ","");
        if(port.isEmpty()&&type.startsWith("hy"))port=hops.split("[,-]")[0];
        if(type.equals("ssh")&&port.isEmpty())port="22";
        need(host.matches("[a-zA-Z0-9.:_-]+")&&port.matches("[0-9]{1,5}"),"Адрес");
        String target=(host.contains(":")?"["+host+"]":host)+":"+port,title="#"+enc(clean(get(o,"name","tag","remarks")));
        if(type.matches("ssh|snell|hysteria"))return more(type,target,o,tls,hops)+title;
        String secret=get(user,"password","auth"),uuid=get(user,"uuid","id");
        if(x&&type.equals("hy2"))secret=get(sub(stream,"hysteriaSettings"),"auth");
        if(type.matches("vmess|vless"))secret=uuid;
        if(type.equals("vmess"))need(get(user,"alterId","alter_id").matches("|0"),"alterId");
        if(type.equals("tuic"))secret=uuid+":"+secret;
        if(type.equals("ss"))secret=get(user,"cipher","method")+":"+secret;
        if(type.equals("wireguard"))secret=get(user,"private-key","private_key");
        need(!secret.isEmpty()&&!secret.endsWith(":"),"Ключ");
        String net=x?get(stream,"network"):get(tr,"type");
        if(net.isEmpty()&&o.has("name"))net=get(o,"network");
        if(net.isEmpty())net="tcp";
        JSONObject opt=x?sub(stream,net+"Settings"):sub(o,net+"-opts");
        if(tr.length()>0)opt=tr;
        String security=x?get(stream,"security"):on(get(o,"tls"))||on(get(tls,"enabled"))?"tls":"none";
        if(o.has("reality-opts")||on(get(reality,"enabled")))security="reality";
        if(type.matches("trojan|anytls|tuic|hy2|hysteria2")&&!x&&!o.has("tls"))security="tls";
        StringBuilder b=new StringBuilder(type+"://"+enc(secret)+"@"+target+"?security="+enc(security));
        if(type.equals("wireguard")){
            arg(b,"publickey",get(o,"public-key","peer_public_key"));
            String ip=o.has("ip")?get(o,"ip")+(get(o,"ipv6").isEmpty()?"":","+get(o,"ipv6")):joined(o,o.has("address")?"address":"local_address");
            arg(b,"address",ip);arg(b,"presharedkey",get(o,"pre-shared-key","pre_shared_key"));
            arg(b,"mtu",get(o,"mtu"));
            JSONObject look=sub(o,"amnezia-wg-option");
            for(Iterator<String> it=look.keys();it.hasNext();){
                String key=it.next();need(key.toLowerCase(Locale.ROOT).matches(Awg.KEYS),"Внешние или дополнительные параметры");
                arg(b,key.toLowerCase(Locale.ROOT),get(look,key));
            }
        }
        if(!cover.isEmpty()){arg(b,"plugin",cover);}
        if(type.equals("ss")&&(on(get(o,"udp-over-tcp"))||on(get(sub(o,"udp_over_tcp"),"enabled"))||on(get(o,"udp_over_tcp"))))arg(b,"uot","1");
        if(type.matches("hy2|hysteria2")&&!x){
            JSONObject mask=sub(o,"obfs");
            arg(b,"obfs",mask.length()>0?get(mask,"type"):get(o,"obfs"));
            arg(b,"obfs-password",mask.length()>0?get(mask,"password"):get(o,"obfs-password"));
            arg(b,"mport",hops);
        }
        if(!net.equals("tcp"))arg(b,"type",net);
        String sni=get(o,"sni","servername","server_name");
        arg(b,"sni",sni.isEmpty()?get(tls,"serverName","server_name"):sni);
        String fp=get(o,"client-fingerprint");
        if(fp.isEmpty())fp=get(tls,"fingerprint");
        if(fp.isEmpty())fp=get(sub(tls,"utls"),"fingerprint");
        arg(b,"fp",fp);
        arg(b,"pbk",get(reality,"public-key","public_key","publicKey","password"));
        arg(b,"sid",get(reality,"short-id","short_id","shortId"));
        arg(b,"flow",get(user,"flow"));arg(b,"encryption",get(user,"encryption"));
        if(type.equals("vmess"))arg(b,"scy",get(user,"cipher","security"));
        arg(b,"path",get(opt,"path"));arg(b,"serviceName",get(opt,"grpc-service-name","service_name","serviceName"));
        String h=get(opt,"host");arg(b,"host",h.isEmpty()?get(sub(opt,"headers"),"Host","host"):h);
        arg(b,"congestion_control",get(o,"congestion-controller","congestion_control"));
        arg(b,"udp_relay_mode",get(o,"udp-relay-mode","udp_relay_mode"));
        JSONArray alpn=tls.optJSONArray("alpn");if(alpn==null)alpn=o.optJSONArray("alpn");
        if(alpn!=null){
            List<String> a=new ArrayList<>();
            for(int i=0;i<alpn.length();i++)a.add(alpn.getString(i));arg(b,"alpn",String.join(",",a));
        }
        return b.append(title).toString();
    }
    private static String more(String type,String target,JSONObject o,JSONObject tls,String hops)throws Exception{
        String key=type.equals("ssh")?get(o,"username","user")+":"+get(o,"password"):type.equals("snell")?get(o,"psk"):"";
        StringBuilder b=new StringBuilder(type+"://"+(key.isEmpty()?"":enc(key)+"@")+target+"?");
        if(type.equals("ssh")){
            arg(b,"hk",joined(o,o.has("host-key")?"host-key":"host_key"));
            String own=o.optJSONArray("private_key")!=null?joined(o,"private_key").replace(",","\n"):get(o,"private-key","private_key");
            need(own.isEmpty()||own.contains("-----BEGIN"),"Путь к файлу ключа не поддерживается");
            arg(b,"pk",own);arg(b,"pkp",get(o,"private-key-passphrase","private_key_passphrase"));
        }else if(type.equals("snell")){
            JSONObject mask=sub(o,"obfs-opts");
            arg(b,"version",get(o,"version").isEmpty()?"1":get(o,"version"));arg(b,"userkey",get(o,"userkey"));arg(b,"mode",get(o,"mode"));
            arg(b,"obfs",mask.length()>0?get(mask,"mode"):get(o,"obfs_mode"));arg(b,"obfs-host",mask.length()>0?get(mask,"host"):get(o,"obfs_host"));
        }else{
            arg(b,"protocol",get(o,"protocol"));arg(b,"auth",get(o,"auth-str","auth_str","auth_string"));
            need(!o.has("auth")||!get(o,"auth-str","auth_str","auth_string").isEmpty(),"Ключ");
            String sni=get(o,"sni","servername");arg(b,"peer",sni.isEmpty()?get(tls,"server_name"):sni);
            arg(b,"upmbps",get(o,"up_mbps","up"));arg(b,"downmbps",get(o,"down_mbps","down"));arg(b,"obfs",get(o,"obfs"));arg(b,"mport",hops);
            JSONArray alpn=tls.optJSONArray("alpn");arg(b,"alpn",alpn!=null?joined(tls,"alpn"):joined(o,"alpn"));
        }
        return b.toString();
    }
    static String normalize(String s)throws Exception{
        if(s.startsWith("[Interface]"))return s;
        if(s.matches("(?s).*?(?:^|\\n)\\s*client\\s*(?:\\r?\\n).*")&&s.contains("<ca>")){
            return "ovpn://"+Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes("UTF-8"));
        }
        if(s.startsWith("{")||s.startsWith("[")||s.matches("(?s).*?(?:^|\\n)\\s*(?:proxies|outbounds)\\s*:.*"))return links(s);
        return s;
    }
}
