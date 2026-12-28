package io.vela.client;

import org.json.*;
import java.util.*;
import static io.vela.client.Profile.*;

/** Single remote, TUN TLS client, inline material only. Never pass through scripts or paths. */
final class Ovpn {
    private static final String MODERN="AES-256-GCM:AES-128-GCM:CHACHA20-POLY1305";
    /** Ciphers the server may choose from. Empty when the profile allows only weak ones or none. */
    private static Set<String> ciphers(Map<String,String> fields){
        Set<String> out=new LinkedHashSet<>();
        String old=fields.getOrDefault("cipher","").toUpperCase(Locale.ROOT);
        // The old "cipher" is only a wish: today's servers agree on a modern one from the list.
        String list=fields.containsKey("data-ciphers")?fields.get("data-ciphers").toUpperCase(Locale.ROOT).replace("DEFAULT",MODERN):
            old.equals("NONE")?"":MODERN+":"+old;
        for(String s:list.split(":")){
            s=s.trim();if(s.startsWith("?"))s=s.substring(1);
            if(s.matches("AES-(128|192|256)-GCM|CHACHA20-POLY1305"))out.add(s);
        }
        return out;
    }
    /** A stored profile that is no longer allowed stays in the list but cannot start. */
    static Profile parse(String link,boolean fromVault)throws Exception{
        need(link.length()<128*1024,"Слишком большой профиль OpenVPN");
        String data=b64(after(link,"://"));
        Map<String,String> inline=new HashMap<>(),fields=new HashMap<>();
        String tag=null;StringBuilder value=new StringBuilder();
        for(String line:data.split("\\n")){
            String s=line.trim();
            if(tag!=null){
                if(s.equals("</"+tag+">")){inline.put(tag,value.toString().trim());tag=null;}
                else value.append(s).append('\n');
                continue;
            }
            if(s.isEmpty()||s.startsWith("#")||s.startsWith(";"))continue;
            if(s.matches("<(ca|cert|key|tls-auth|tls-crypt|tls-crypt-v2|auth-user-pass)>")){
                tag=s.substring(1,s.length()-1);value.setLength(0);need(!inline.containsKey(tag),"Повтор блока OpenVPN");continue;
            }
            String[] parts=s.split("\\s+",2);String key=parts[0];
            if(key.matches("client|pull|nobind|persist-key|persist-tun|verb|mute|resolv-retry|explicit-exit-notify|remote-random|auth-nocache|keepalive|ping|ping-restart|route|route-ipv6|dhcp-option|redirect-gateway|block-outside-dns|setenv-safe|tls-client|remote-cert-tls|ignore-unknown-option"))continue;
            need(key.matches("dev|proto|remote|auth-user-pass|cipher|auth|data-ciphers|tls-version-min|verify-x509-name|key-direction|tun-mtu|mssfix|reneg-sec"),"Параметр OpenVPN не поддерживается");
            need(fields.put(key,parts.length==1?"":parts[1])==null,"Нужен один сервер OpenVPN");
        }
        need(tag==null&&inline.containsKey("ca")&&fields.getOrDefault("dev","tun").matches("tun[0-9]*"),"Нужен TUN с блоком <ca>");
        for(String kind:new String[]{"ca","cert"})if(inline.containsKey(kind)){
            String pem=inline.get(kind);
            need(pem.contains("-----BEGIN CERTIFICATE-----")&&pem.contains("-----END CERTIFICATE-----"),"Нужен встроенный сертификат PEM");
        }
        if(inline.containsKey("key"))need(inline.get("key").contains("PRIVATE KEY-----"),"Нужен встроенный ключ PEM");
        if(fields.containsKey("auth-user-pass"))need(fields.get("auth-user-pass").isEmpty(),"Путь к файлу пароля не поддерживается");
        if(fields.containsKey("key-direction"))need(fields.get("key-direction").matches("0|1"),"Проверь key-direction");
        String[] remote=fields.getOrDefault("remote","").split("\\s+");
        need(remote.length<=3&&remote[0].matches("[a-zA-Z0-9.:-]+"),"Проверь remote");
        String host=remote[0],network=(remote.length==3?remote[2]:fields.getOrDefault("proto","udp")).replace("-client","");
        int port=remote.length>1?Integer.parseInt(remote[1]):1194;
        need(network.matches("(tcp|udp)[46]?")&&port>0&&port<65536,"Проверь порт OpenVPN");
        Set<String> ciphers=ciphers(fields);String auth=fields.getOrDefault("auth","SHA1").toUpperCase(Locale.ROOT);
        if(ciphers.isEmpty()||!auth.matches("SHA(1|224|256|384|512)")){
            need(fromVault,"OpenVPN без шифрования или с устаревшим шифром");
            return new Profile(link,host,"OpenVPN","","",host,port,null);
        }
        String min=fields.getOrDefault("tls-version-min","1.2");
        need(min.equals("1.2")||min.equals("1.3"),"Нужен TLS 1.2 или новее");
        JSONObject tls=obj("remote_certificate_tls","server","version_min",min,"certificate",inline.get("ca"));
        if(fields.containsKey("verify-x509-name")){
            String[] name=fields.get("verify-x509-name").split("\\s+");
            need(name.length==2&&name[1].equals("name"),"Поддерживается verify-x509-name с типом name");
            tls.put("server_name",name[0]).put("server_name_type","name");
        }
        if(inline.containsKey("cert")||inline.containsKey("key")){
            need(inline.containsKey("cert")&&inline.containsKey("key"),"Нужна пара cert и key");
            tls.put("client_certificate",inline.get("cert")).put("client_key",inline.get("key"));
        }
        for(String kind:new String[]{"tls-auth","tls-crypt","tls-crypt-v2"})if(inline.containsKey(kind)){
            need(!tls.has("control_wrap"),"Повтор настроек TLS");
            JSONObject wrap=obj("type",kind.replace('-','_'),"key",inline.get(kind));
            if(kind.equals("tls-auth")&&fields.containsKey("key-direction"))wrap.put("direction",fields.get("key-direction").equals("1")?"client":"server");
            tls.put("control_wrap",wrap);
        }
        JSONObject ep=obj("type","openvpn-client","tag","proxy","network",network,"server",host,"server_port",port,"tls",tls);
        if(inline.containsKey("auth-user-pass")){
            String[] pair=inline.get("auth-user-pass").split("\\n");
            need(pair.length==2,"Нужны логин и пароль OpenVPN");ep.put("username",pair[0]).put("password",pair[1]);
        }else need(!fields.containsKey("auth-user-pass"),"Для OpenVPN нужны встроенные данные auth-user-pass");
        if(fields.containsKey("auth"))ep.put("auth",auth);
        ep.put("data_ciphers",arr(ciphers.toArray()));
        return new Profile(link,host,"OpenVPN",network.toUpperCase(Locale.ROOT),"tls",host,port,ep);
    }
}
