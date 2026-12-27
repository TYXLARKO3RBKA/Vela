package io.vela.client;

import java.io.ByteArrayOutputStream;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=App.class,manifest=Config.NONE)
public class ProtocolsTest {
    static final Map<String,String> SEEN=new LinkedHashMap<>();
    static String b64(String s){return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));}
    static String key(int fill){byte[] b=new byte[32];Arrays.fill(b,(byte)fill);return Base64.getEncoder().encodeToString(b);}
    static Profile one(String text)throws Exception{
        Profile.Batch b=Profile.batch(text);assertEquals(b.reasons.toString(),1,b.items.size());
        Profile p=b.items.values().iterator().next(),again=Profile.fromVault(p.link);
        assertFalse(p.blocked||p.plain);assertEquals(p.id,again.id);assertEquals(p.config,again.config);assertEquals(p.tuic,again.tuic);
        return p;
    }
    static JSONObject side(String text,String proto)throws Exception{
        Profile p=one(text);assertEquals(proto,p.protocol);assertNotNull(p.tuic);
        JSONObject c=new Bridge().tuic(p,"192.0.2.7",true);
        SEEN.put(p.protocol+" "+p.transport+" "+SEEN.size(),c.toString());
        assertEquals("proxy",c.getJSONArray("outbounds").getJSONObject(0).getString("tag"));
        assertEquals("192.0.2.7",Bridge.dialer(c,p).getString("server"));assertFalse(c.toString().contains("\"via\""));
        return c.getJSONArray("outbounds").getJSONObject(0);
    }
    static void refuse(String... links){
        for(String link:links)try{Profile.batch(link);fail(link);}catch(Profile.Problem expected){}catch(Exception other){fail(link+" "+other);}
    }
    static final String HOST_KEY="AAAAC3NzaC1lZDI1NTE5AAAAIBUVFRUVFRUVFRUVFRUVFRUVFRUVFRUVFRUVFRUVFRUV";
    @Test public void ssh()throws Exception{
        String base="ssh://root:p%40ss@host.example.org:2222?";
        JSONObject o=side(base+"hk="+Side.enc("ssh-ed25519 "+HOST_KEY+" me@home")+"#My%20SSH","SSH");
        assertEquals("root",o.getString("user"));assertEquals("p@ss",o.getString("password"));assertEquals(2222,o.getInt("server_port"));
        assertEquals("ssh-ed25519 "+HOST_KEY,o.getJSONArray("host_key").get(0));assertEquals("ssh-ed25519",o.getJSONArray("host_key_algorithms").get(0));
        assertEquals(1,o.getJSONArray("host_key_algorithms").length());
        side(base+"hk="+HOST_KEY,"SSH");side(base+"hk="+b64("ssh-ed25519 "+HOST_KEY),"SSH");
        String kind="OPENSSH PRIVATE"+" KEY-----",pem="-----BEGIN "+kind+"\nAAAA\n-----END "+kind;
        o=side("ssh://root@host.example.org?hk="+HOST_KEY+"&pk="+b64(pem),"SSH");
        assertEquals(pem,o.getString("private_key"));assertEquals(22,o.getInt("server_port"));
        Profile p=one(base+"hk="+HOST_KEY);
        assertTrue(p.tcpOnly);assertFalse(p.suitableForAccess());assertFalse(Chain.fits(p));assertTrue(HelperCore.supports(p));assertEquals(Shield.GOOD,Shield.level(p));
        refuse(base,"ssh://root@host.example.org?hk="+HOST_KEY,base+"hk=AAAA",base+"hk="+HOST_KEY.replace("NzaC1lZDI1","NzaC1lZDI2"),base+"hk="+HOST_KEY+"&pk="+b64("/etc/passwd"));
    }
    @Test public void snell()throws Exception{
        JSONObject o=side("snell://some-secret@a.example.org:7000?version=5&obfs=http&obfs-host=bing.com#S","Snell");
        assertEquals(4,o.getInt("version"));assertEquals("some-secret",o.getString("psk"));assertEquals("http",o.getString("obfs_mode"));
        assertEquals(6,side("snell://some-secret-long@a.example.org:7000?version=6&mode=unshaped","Snell").getInt("version"));
        Profile p=one("snell://some-secret@a.example.org:7000?version=4");
        assertFalse(p.tcpOnly);assertEquals(Shield.WEAK,Shield.level(p));assertFalse(p.suitableForAccess());
        refuse("snell://some-secret@a.example.org:7000?version=3","snell://short@a.example.org:7000?version=6","snell://some-secret-long@a.example.org:7000?version=6&mode=unsafe-raw","snell://some-secret@a.example.org");
    }
    @Test public void hysteria()throws Exception{
        JSONObject o=side("hysteria://a.example.org:443?protocol=udp&auth=pw&peer=sni.example.org&insecure=0&upmbps=20&downmbps=200&alpn=hysteria&obfs=xplus&obfsParam=mask#H1","Hysteria");
        assertEquals(20,o.getInt("up_mbps"));assertEquals("pw",o.getString("auth_str"));assertEquals("mask",o.getString("obfs"));
        assertEquals("sni.example.org",o.getJSONObject("tls").getString("server_name"));
        o=side("hy2://pw@a.example.org:443,20000-30000/?obfs=salamander&obfs-password=mask&sni=s.example.org","Hysteria 2");
        assertFalse(o.has("server_port"));assertEquals("20000:30000",o.getJSONArray("server_ports").get(1));
        assertEquals("salamander",o.getJSONObject("obfs").getString("type"));assertEquals("mask",o.getJSONObject("obfs").getString("password"));
        side("hysteria2://pw@a.example.org:443?mport=2000-3000","Hysteria 2");
        // Without a disguise the profile stays in Xray, exactly as before.
        Profile p=one("hy2://pw@a.example.org:443?sni=s.example.org&obfs=none");
        assertNull(p.tuic);assertTrue(p.config.contains("\"hysteria\""));assertEquals(Shield.GOOD,Shield.level(p));
        p=one("hy2://pw@a.example.org:443?obfs=salamander&obfs-password=mask");assertEquals(Shield.GOOD,Shield.level(p));assertFalse(p.suitableForAccess());
        refuse("hy2://pw@a.example.org:443?obfs=salamander","hy2://pw@a.example.org:443?obfs=salamander&obfs-password=m&insecure=1","hy2://pw@a.example.org:443?obfs=salamander&obfs-password=m&pinSHA256=aa",
            "hysteria://a.example.org:443?insecure=1","hysteria://a.example.org:443?protocol=faketcp","hy2://pw@a.example.org:443,9-5","hysteria://a.example.org:443?obfs=xplus");
    }
    static String ss(String method,String extra){return "ss://"+b64(method+":pass")+"@a.example.org:8443"+extra;}
    @Test public void shadowsocksCovers()throws Exception{
        String stls="?plugin="+Side.enc("shadow-tls;host=www.example.com;password=a\\;b\\=c;version=3")+"#T";
        JSONObject o=side(ss("2022-blake3-aes-128-gcm",stls),"ShadowTLS");
        assertEquals("cover",o.getString("detour"));assertFalse(o.has("server"));
        Profile p=one(ss("aes-256-gcm",stls));JSONObject c=new Bridge().tuic(p,"192.0.2.7",true),via=c.getJSONArray("outbounds").getJSONObject(1);
        assertEquals("a;b=c",via.getString("password"));assertEquals(3,via.getInt("version"));assertEquals("www.example.com",via.getJSONObject("tls").getString("server_name"));
        assertEquals("cover",via.getString("tag"));assertEquals("shadowtls",via.getString("type"));
        assertTrue(p.tcpOnly);assertEquals(Shield.WEAK,Shield.level(p));assertTrue(p.suitableForAccess());
        assertFalse(one(ss("aes-256-gcm",stls.replace("#","&uot=1#"))).tcpOnly);
        side(ss("aes-256-gcm","?shadow-tls="+b64("{\"version\":\"3\",\"password\":\"k\",\"host\":\"www.example.com\",\"address\":\"b.example.org\",\"port\":\"444\"}")),"ShadowTLS");
        o=side(ss("chacha20-poly1305","?plugin="+Side.enc("obfs-local;obfs=http;obfs-host=bing.com")),"Shadowsocks");
        assertEquals("obfs=http;obfs-host=bing.com",o.getString("plugin_opts"));assertEquals("chacha20-ietf-poly1305",o.getString("method"));
        o=side(ss("aes-256-gcm","?plugin="+Side.enc("v2ray-plugin;tls;host=cdn.example.org;path=/a\\=b;mux=0")),"Shadowsocks");
        assertEquals("mode=websocket;tls;host=cdn.example.org;path=/a\\=b;mux=0",o.getString("plugin_opts"));
        // The certificate is checked for the name even when the link has no host.
        assertTrue(side(ss("aes-256-gcm","?plugin="+Side.enc("v2ray-plugin;tls")),"Shadowsocks").getString("plugin_opts").contains("host=a.example.org"));
        assertEquals(Shield.TLS,Shield.level(one(ss("aes-256-gcm","?plugin=v2ray-plugin%3Btls"))));assertEquals(Shield.WEAK,Shield.level(one(ss("aes-256-gcm","?plugin=v2ray-plugin"))));
        side(ss("xchacha20-ietf-poly1305",""),"Shadowsocks");
        assertNull(one(ss("aes-256-gcm","")).tuic);
        refuse(ss("aes-256-gcm","?plugin=kcptun"),ss("aes-256-gcm","?plugin="+Side.enc("v2ray-plugin;tls;cert=/data/a.pem")),ss("aes-256-gcm","?plugin="+Side.enc("shadow-tls;host=a.b;password=p;version=1")),
            ss("rc4-md5","?plugin=obfs-local%3Bobfs%3Dhttp"),ss("aes-256-gcm","?plugin="+Side.enc("shadow-tls;host=a.b;password=p;skip-cert-verify=true")));
    }
    static String file(String look){
        return "[Interface]\nPrivateKey = "+key(7)+"\nAddress = 10.8.1.2/32\nDNS = 1.1.1.1\n"+look+"\n[Peer]\nPublicKey = "+key(9)+"\nEndpoint = vpn.example.org:51820\nAllowedIPs = 0.0.0.0/0, ::/0\nPersistentKeepalive = 25";
    }
    static final String LOOK="Jc = 4\nJmin = 10\nJmax = 50\nS1 = 60\nS2 = 90\nH1 = 11\nH2 = 12\nH3 = 13\nH4 = 14\nI1 = <b 0xc6ff><r 10><t>\nI2 = ";
    @Test public void amneziaWg()throws Exception{
        Profile p=one(file(LOOK)+"\n");
        assertEquals("AmneziaWG",p.protocol);assertTrue(p.transport,p.transport.contains("1.5"));assertNull(p.tuic);
        assertEquals("vpn.example.org",p.host);assertEquals(51820,p.port);assertTrue(p.link.startsWith("awg://"));
        // A config that misses the relay must lead nowhere instead of showing plain WireGuard to the network.
        assertFalse(p.config.contains("vpn.example.org"));assertTrue(p.config.contains("127.0.0.1:9\""));
        assertEquals(Shield.GOOD,Shield.level(p));assertFalse(HelperCore.supports(p));assertFalse(Chain.fits(p));assertFalse(p.suitableForAccess());
        Profile plain=one(file(""));assertEquals("WireGuard",plain.protocol);assertNull(plain.awg);assertTrue(plain.config.contains("vpn.example.org:51820"));
        assertNull(one(file("Jc = 0\nS1 = 0\nH1 = 1\nH2 = 2\nH3 = 3\nH4 = 4")).awg);
        assertEquals("3.1",one(file("S1 = 12\nS2 = 12\nS3 = 12\nS4 = 12\nHeaderProtectionKey = "+key(3)+"\nRandomTrailers = on")).awg.version);
        String clash="proxies:\n  - {name: awg, type: wireguard, server: vpn.example.org, port: 51820, ip: 10.8.1.2, private-key: "+key(7)+", public-key: "+key(9)+", mtu: 1400, amnezia-wg-option: {jc: 4, jmin: 1, jmax: 9, s1: 5, s2: 6, s4: 30, h1: 10-20, h2: 30-40, h3: 50, h4: 60}}\n";
        p=one(clash);assertEquals("2.0",p.awg.version);assertTrue(p.config.contains("\"mtu\":1390"));
        refuse(file("H1 = 5-20\nH2 = 10\nH3 = 30\nH4 = 40"),file("Jc = 500"),file("Jc = 3\nJmin = 90\nJmax = 10"),file("HeaderProtectionKey = "+key(3)),file("I1 = <z 5>"),file("I1 = <r 5000>"),file("I1 = <b 0xabc>"),
            file(LOOK+"\nPostUp = id"),"awg://"+Side.enc(key(7))+"@h.example.org:1?publickey="+Side.enc(key(9))+"&jc=3&jmax=9&reserved=1,2,3");
    }
    static String pack(String json)throws Exception{
        ByteArrayOutputStream raw=new ByteArrayOutputStream();byte[] b=json.getBytes(StandardCharsets.UTF_8);
        for(int i=24;i>=0;i-=8)raw.write(b.length>>>i);
        try(DeflaterOutputStream z=new DeflaterOutputStream(raw)){z.write(b);}
        return "vpn://"+Base64.getUrlEncoder().withoutPadding().encodeToString(raw.toByteArray());
    }
    @Test public void amneziaKey()throws Exception{
        JSONObject last=new JSONObject().put("config",file(LOOK).replace("DNS = 1.1.1.1","DNS = $PRIMARY_DNS, $SECONDARY_DNS")).put("hostName","vpn.example.org").put("mtu","1376");
        JSONObject box=new JSONObject().put("container","amnezia-awg").put("awg",new JSONObject().put("last_config",last.toString()).put("port","51820"));
        JSONObject xray=new JSONObject().put("container","amnezia-xray").put("xray",new JSONObject().put("last_config","{\"outbounds\":[{\"protocol\":\"vless\",\"settings\":{\"vnext\":[{\"address\":\"x.example.org\",\"port\":443,\"users\":[{\"id\":\""
            +ExtrasTest.ID+"\",\"flow\":\"xtls-rprx-vision\",\"encryption\":\"none\"}]}]},\"streamSettings\":{\"network\":\"tcp\",\"security\":\"reality\",\"realitySettings\":{\"fingerprint\":\"chrome\",\"serverName\":\"www.example.com\",\"publicKey\":\""+ExtrasTest.KEY+"\",\"shortId\":\"01\"}}}]}"));
        JSONObject root=new JSONObject().put("containers",new JSONArray().put(xray).put(box)).put("defaultContainer","amnezia-awg").put("description","Мой сервер").put("hostName","vpn.example.org").put("userName","root").put("password","root-secret");
        Profile.Batch b=Profile.batch(pack(root.toString()));
        assertEquals(b.reasons.toString(),2,b.items.size());
        Iterator<Profile> it=b.items.values().iterator();
        Profile p=it.next();assertEquals("AmneziaWG",p.protocol);assertEquals("Мой сервер",p.label);
        Profile v=it.next();assertEquals("VLESS",v.protocol);assertTrue(v.transport.startsWith("REALITY"));assertEquals("Мой сервер",v.label);
        // The access to the server itself is not kept anywhere.
        for(Profile x:b.items.values())assertFalse(x.link.contains("root-secret"));
        assertEquals(2,Profile.batch("trojan://pw@t.example.org:443\n"+pack(new JSONObject().put("containers",new JSONArray().put(box)).toString())).items.size());
        refuse(pack("{\"api_key\":\"abc\",\"config_version\":2}"),pack("{\"containers\":[{\"container\":\"amnezia-awg\",\"awg\":{\"port\":\"1\"}}]}"),"vpn://AAAA","vpn://%%%",pack("[1]"));
        char[] big=new char[3000000];Arrays.fill(big,'a');refuse(pack("{\"a\":\""+new String(big)+"\"}"));
    }
    @Test public void importedLists()throws Exception{
        String yaml="proxies:\n"
            +"  - {name: H1, type: hysteria, server: a.example.org, port: 443, auth-str: pw, up: 30 Mbps, down: 200 Mbps, sni: s.example.org, obfs: mask, protocol: udp, alpn: [h3]}\n"
            +"  - {name: H2, type: hysteria2, server: a.example.org, ports: 443-8443, password: pw, obfs: salamander, obfs-password: mask}\n"
            +"  - {name: SN, type: snell, server: a.example.org, port: 7000, psk: secret-psk, version: 4, obfs-opts: {mode: tls, host: bing.com}}\n"
            +"  - {name: ST, type: ss, server: a.example.org, port: 443, cipher: aes-256-gcm, password: pw, plugin: shadow-tls, client-fingerprint: chrome, plugin-opts: {host: www.example.com, password: cover, version: 3}}\n"
            +"  - {name: OB, type: ss, server: a.example.org, port: 443, cipher: aes-256-gcm, password: pw, plugin: obfs, plugin-opts: {mode: tls, host: bing.com}}\n"
            +"  - {name: V2, type: ss, server: a.example.org, port: 443, cipher: aes-256-gcm, password: pw, plugin: v2ray-plugin, plugin-opts: {mode: websocket, tls: true, host: c.example.org, path: /ws, mux: true}}\n"
            +"  - {name: SH, type: ssh, server: a.example.org, port: 22, username: root, password: pw, host-key: ['ssh-ed25519 "+HOST_KEY+"']}\n"
            +"  - {name: BAD, type: ss, server: a.example.org, port: 443, cipher: aes-256-gcm, password: pw, plugin: v2ray-plugin, plugin-opts: {mode: websocket, tls: true, skip-cert-verify: true}}\n"
            +"  - {name: BAD2, type: ssh, server: a.example.org, port: 22, username: root, password: pw}\n";
        Profile.Batch b=Profile.batch(yaml);
        List<String> got=new ArrayList<>();for(Profile p:b.items.values()){got.add(p.label+":"+p.protocol);SEEN.put("yaml "+p.label,new Bridge().tuic(p,"192.0.2.7",true).toString());}
        assertEquals("[H1:Hysteria, H2:Hysteria 2, SN:Snell, ST:ShadowTLS, OB:Shadowsocks, V2:Shadowsocks, SH:SSH]",got.toString());assertEquals(2,b.skipped);
        String box="{\"outbounds\":[{\"type\":\"direct\",\"tag\":\"direct\"},{\"type\":\"shadowsocks\",\"tag\":\"st\",\"method\":\"2022-blake3-aes-128-gcm\",\"password\":\"AAAA\",\"detour\":\"c\"},"
            +"{\"type\":\"shadowtls\",\"tag\":\"c\",\"server\":\"b.example.org\",\"server_port\":443,\"version\":3,\"password\":\"x\",\"tls\":{\"enabled\":true,\"server_name\":\"www.example.com\",\"utls\":{\"enabled\":true,\"fingerprint\":\"chrome\"}}},"
            +"{\"type\":\"hysteria2\",\"tag\":\"h\",\"server\":\"a.example.org\",\"server_ports\":[\"2000:3000\"],\"password\":\"p\",\"obfs\":{\"type\":\"salamander\",\"password\":\"m\"},\"tls\":{\"enabled\":true,\"server_name\":\"s.example.org\"}},"
            +"{\"type\":\"vless\",\"tag\":\"d\",\"server\":\"a.example.org\",\"server_port\":443,\"uuid\":\""+ExtrasTest.ID+"\",\"detour\":\"c\",\"tls\":{\"enabled\":true}}]}";
        b=Profile.batch(box);got.clear();for(Profile p:b.items.values())got.add(p.label+":"+p.protocol+":"+p.host+":"+p.port);
        assertEquals("[st:ShadowTLS:b.example.org:443, h:Hysteria 2:a.example.org:2000]",got.toString());assertEquals(1,b.skipped);
        // Hysteria inside an Xray config is version 2.
        assertEquals("Hysteria 2",one("{\"outbounds\":[{\"protocol\":\"hysteria\",\"settings\":{\"address\":\"a.example.org\",\"port\":443},\"streamSettings\":{\"security\":\"tls\",\"hysteriaSettings\":{\"version\":2,\"auth\":\"p\"}}}]}").protocol);
    }
    @Test public void relayPassesOnlyItsOwnClient()throws Exception{
        Profile p=one(file(LOOK));
        try(DatagramSocket net=new DatagramSocket(0,InetAddress.getByName("127.0.0.1"));DatagramSocket app=new DatagramSocket(0,InetAddress.getByName("127.0.0.1"))){
            Relay r=new Relay(p.awg,InetAddress.getByName("127.0.0.1"),net.getLocalPort());
            try{
                String c=r.config(p.config);assertTrue(c.contains("127.0.0.1:"+r.port()+"\""));
                byte[] start=new byte[148];start[0]=1;
                app.send(new DatagramPacket(start,148,InetAddress.getByName("127.0.0.1"),r.port()));
                net.setSoTimeout(250);
                try{net.receive(new DatagramPacket(new byte[2000],2000));fail();}catch(SocketTimeoutException silent){}
                byte[] label=Arrays.copyOf("mac1----".getBytes(StandardCharsets.US_ASCII),40);Arrays.fill(label,8,40,(byte)9);
                System.arraycopy(Crypt.blake2s(Crypt.blake2s(new byte[0],label,0,40,32),start,0,116,16),0,start,116,16);
                app.send(new DatagramPacket(start,148,InetAddress.getByName("127.0.0.1"),r.port()));
                net.setSoTimeout(3000);
                List<Integer> sizes=new ArrayList<>();DatagramPacket in=new DatagramPacket(new byte[2000],2000);
                for(int i=0;i<6;i++){in.setLength(2000);net.receive(in);sizes.add(in.getLength());}
                assertEquals(16,(int)sizes.get(0));for(int i=1;i<5;i++)assertTrue(sizes.get(i)>=10&&sizes.get(i)<=50);assertEquals(208,(int)sizes.get(5));
                assertEquals(11,Crypt.le32(in.getData(),60));
                assertTrue(r.alive());
            }finally{r.close();}
            assertFalse(r.alive());
        }
    }
}
