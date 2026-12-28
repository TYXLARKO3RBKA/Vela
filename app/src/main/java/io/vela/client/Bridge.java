package io.vela.client;

import java.io.*;
import java.net.*;
import java.util.*;
import java.security.SecureRandom;
import org.json.*;
import static io.vela.client.Profile.*;

/** Per-session authenticated loopback. A different listener can't decrypt captured traffic. */
final class Bridge {
    static final String HOST="127.0.0.1",METHOD="aes-128-gcm";
    final int port;
    final String secret;
    Bridge(int port,String secret){this.port=port;this.secret=secret;}
    Bridge()throws Exception{
        byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);
        secret=Base64.getEncoder().encodeToString(bytes);
        try(ServerSocket s=new ServerSocket(0,1,InetAddress.getByName(HOST))){port=s.getLocalPort();}
    }
    JSONObject inbound()throws Exception{
        return obj("type","shadowsocks","listen",HOST,"listen_port",port,"method",METHOD,"password",secret);
    }
    JSONObject outbound()throws Exception{
        return obj("type","shadowsocks","tag","proxy","server",HOST,"server_port",port,"method",METHOD,"password",secret);
    }
    JSONObject tuic(Profile p)throws Exception{
        JSONObject main=new JSONObject(p.tuic);
        Object cover=main.remove("via");
        return obj("log",obj("disabled",true),"inbounds",arr(inbound()),kind(p),
            cover==null?arr(main):arr(main,cover),"route",obj("final","proxy"));
    }
    private static String kind(Profile p){return p.protocol.equals("OpenVPN")?"endpoints":"outbounds";}
    /** The part that opens the connection to the server. It is the cover when there is one. */
    static JSONObject dialer(JSONObject config,Profile p)throws Exception{
        JSONArray list=config.getJSONArray(kind(p));
        return list.getJSONObject(list.length()-1);
    }
    // TLS keeps the original name. Only the dialed address changes.
    JSONObject tuic(Profile p,String address)throws Exception{return tuic(p,address,false);}
    JSONObject tuic(Profile p,String address,boolean strong)throws Exception{
        JSONObject config=tuic(p);
        dialer(config,p).put("server",address);
        if(p.protocol.equals("AnyTLS"))config.getJSONArray("outbounds").getJSONObject(0).getJSONObject("tls").put("min_version",strong?"1.3":"1.2");
        return config;
    }
    static String resolve(Profile p)throws Exception{
        String network="OpenVPN".equals(p.protocol)?new JSONObject(p.tuic).optString("network"):"";
        for(InetAddress ip:InetAddress.getAllByName(p.host)){
            if(network.endsWith("4")&&!(ip instanceof Inet4Address)||network.endsWith("6")&&!(ip instanceof Inet6Address))continue;
            return before(ip.getHostAddress(),"%");
        }
        throw new UnknownHostException("no such host");
    }
    String android()throws Exception{
        JSONObject out=obj("tag","proxy","protocol","shadowsocks","settings",
            obj("address",HOST,"port",port,"method",METHOD,"password",secret));
        return obj("log",obj("loglevel","none"),"inbounds",arr(obj("tag","tun","protocol","tun","settings",obj("name","vela0","mtu",MTU))),
            "outbounds",arr(out),"stats",obj(),"policy",obj("system",obj("statsOutboundUplink",true,"statsOutboundDownlink",true))).toString();
    }
    void ready(Process child)throws Exception{
        for(int i=0;i<150&&child.isAlive();i++){
            try(Socket socket=new Socket(Proxy.NO_PROXY)){
                socket.connect(new InetSocketAddress(HOST,port),80);
                return;
            }catch(IOException waiting){Thread.sleep(30);}
        }
        throw new IOException("Startup failed");
    }
}
