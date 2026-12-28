package io.vela.client;

import org.json.*;
import java.util.*;
import java.net.*;
import static io.vela.client.Profile.*;

/** The only source of policy is the local editor. No raw JSON or remote rule sets: lists ship inside the app. */
final class Routes {
    final List<Rule> rules=new ArrayList<>();
    static final class Rule {
        final String action,kind,value;
        Rule(String a,String k,String v){action=a;kind=k;value=v;}
    }
    static final String HELP="Первое совпадение решает. Остальное идёт через VPN.\n\nvpn api.example.org\ndirect example.org\nblock 203.0.113.0/24\nblock udp:443\ndirect geoip:ru\nblock geosite:category-ads-all\n\nДомен включает поддомены. Подходят также IPv4, IPv6, сети CIDR и tcp:порт. Домен определяется по HTTP, TLS или QUIC и может быть скрыт. direct раскрывает твой IP выбранным сайтам.";
    static final String[] CAPTIONS={"Через VPN","Напрямую","Заблокировать"};
    static final String[] ACTIONS={"vpn","direct","block"};
    static List<String> rows(String input){
        List<String> lines=new ArrayList<>();
        for(String row:input.split("\n")){
            row=row.trim();
            if(!row.isEmpty()&&!row.startsWith("#"))lines.add(row);
        }
        return lines;
    }
    static String target(String row){return row.split("\\s+",2)[1];}
    static String caption(String row){
        int pos=Arrays.asList(ACTIONS).indexOf(row.split("\\s+")[0].toLowerCase(Locale.ROOT));
        return CAPTIONS[pos];
    }
    static String make(int action,String raw)throws Problem{
        String dest=raw.trim();
        need(!dest.isEmpty()&&!dest.matches("(?s).*\\s.*"),"Введи один сайт, IP или порт");
        if(dest.matches("(?i)https?://.*")){
            try{dest=Objects.requireNonNull(URI.create(dest).getHost());}
            catch(Exception e){throw new Problem("Проверь адрес сайта");}
        }
        String row=ACTIONS[action]+" "+dest.toLowerCase(Locale.ROOT);
        try{checked(row);}catch(Problem ex){throw ex==NO_LIST?ex:new Problem("Проверь сайт, IP или порт");}
        return row;
    }
    private static final Problem NO_LIST=new Problem("Такого списка нет в Vela");
    /** Saved rules may name a list that a later version drops, so only new input is checked against the files. */
    static Routes checked(String input)throws Problem{
        Routes r=new Routes(input);
        for(Rule x:r.rules)if(Geo.list(x.kind)&&!Geo.known(x.kind,x.value))throw NO_LIST;
        return r;
    }
    static String change(String input,int index,String replacement,boolean first)throws Problem{
        new Routes(input);
        List<String> all=new ArrayList<>(Arrays.asList(input.split("\n")));
        int pos=0,seen=0;
        if(index>=0){
            for(;pos<all.size();pos++){
                String row=all.get(pos).trim();
                if(!row.isEmpty()&&!row.startsWith("#")&&seen++==index)break;
            }
            need(pos<all.size(),"Список изменился");
            all.remove(pos);
        }else pos=all.size();
        if(!replacement.isEmpty())all.add(first?0:pos,replacement);
        String value=String.join("\n",all).trim();new Routes(value);return value;
    }
    Routes(String input)throws Problem {
        need(input.length()<=8192,"Лимит правил — 8192 символа");
        int line=0;
        for(String row:input.split("\\n")){
            line++;
            row=row.trim().toLowerCase(Locale.ROOT);
            if(row.isEmpty()||row.startsWith("#"))continue;
            need(rules.size()<128,"Максимум 128 правил");
            try{
                String[] parts=row.split("\\s+");
                if(parts.length!=2||!parts[0].matches("vpn|block|direct"))throw new IllegalArgumentException();
                String a=parts[0],v=parts[1],kind;
                if(v.matches("(tcp|udp):[0-9]{1,5}")){
                    kind=before(v,":"); int n=Integer.parseInt(after(v,":"));
                    if(n<1||n>65535)throw new IllegalArgumentException();
                    v=String.valueOf(n);
                }else if(v.matches("geoip:([a-z]{2}|private)|geosite:[a-z0-9!_-]{1,60}")){
                    kind=before(v,":");v=after(v,":");
                }else if(v.contains(":")||v.contains("/")||v.matches("[0-9.]+")){
                    kind="ip";String ip=before(v,"/");int bits=ip.contains(":")?128:32;
                    if(bits==32){
                        if(!ip.matches("(0|[1-9][0-9]{0,2})(\\.(0|[1-9][0-9]{0,2})){3}"))throw new IllegalArgumentException();
                        for(String n:ip.split("\\."))if(Integer.parseInt(n)>255)throw new IllegalArgumentException();
                    }else if(!ip.matches("[0-9a-f:]+")||!(InetAddress.getByName(ip) instanceof Inet6Address))throw new IllegalArgumentException();
                    int prefix=v.contains("/")?Integer.parseInt(after(v,"/")):bits;
                    if(prefix<0||prefix>bits)throw new IllegalArgumentException();
                    v=ip+"/"+prefix;
                }else{
                    kind="domain";boolean zone=v.startsWith(".");if(zone)v=v.substring(1);
                    v=IDN.toASCII(v,IDN.USE_STD3_ASCII_RULES);
                    if((zone?!v.matches("[a-z]{2,24}|xn--[a-z0-9-]+"):!v.contains("."))||v.endsWith(".")||v.length()>253||v.matches("[0-9.]+"))throw new IllegalArgumentException();
                }
                rules.add(new Rule(a,kind,v));
            }catch(Exception e){throw new Problem("Проверь правило в строке "+line);}
        }
    }
    static final String[] PACKS={"Локальная сеть напрямую","Отключить QUIC для веб-сайтов","Блокировать рекламные домены","Обновления Linux через VPN"};
    static final String[] SETS={
        "direct 10.0.0.0/8\ndirect 172.16.0.0/12\ndirect 192.168.0.0/16\ndirect fc00::/7",
        "block udp:443",
        "block doubleclick.net\nblock googlesyndication.com\nblock googleadservices.com\nblock adservice.google.com",
        "vpn deb.debian.org\nvpn archive.ubuntu.com\nvpn security.ubuntu.com\nvpn mirrors.fedoraproject.org"
    };
    static String appendPack(String old,int index)throws Problem{return append(old,SETS[index]);}
    static String append(String old,String rules)throws Problem{
        Set<String> seen=new HashSet<>(rows(old));
        StringBuilder next=new StringBuilder(old);
        for(String row:rows(rules))if(seen.add(row))next.append('\n').append(row);
        String result=next.toString().trim();new Routes(result);return result;
    }
    static boolean has(String old,String rules){return new HashSet<>(rows(old)).containsAll(rows(rules));}
    static String remove(String old,String rules)throws Problem{
        Set<String> gone=new HashSet<>(rows(rules));
        StringBuilder next=new StringBuilder();
        for(String row:old.split("\n"))if(!gone.contains(row.trim()))next.append(row).append('\n');
        String result=next.toString().trim();new Routes(result);return result;
    }
    static boolean inside(String address,String subnet)throws Exception{
        byte[] left=InetAddress.getByName(before(address,"/")).getAddress();
        byte[] right=InetAddress.getByName(before(subnet,"/")).getAddress();
        int bits=Integer.parseInt(after(subnet,"/"));
        if(left.length!=right.length||bits>right.length*8)return false;
        for(int i=0;i<bits;i++)if(((left[i/8]^right[i/8])&(128>>(i%8)))!=0)return false;
        return true;
    }
    String preview(String query)throws Problem{
        String raw=query.trim();
        need(!raw.contains("/"),"Введи один домен, IP или tcp:порт / udp:порт");
        Rule input=new Routes(make(0,raw)).rules.get(0);
        int n=0;
        for(Rule r:rules){
            n++;
            if(Geo.list(r.kind)){
                boolean ours=input.kind.equals(r.kind.equals("geoip")?"ip":"domain");
                try{if(!ours||!Geo.match(r.kind,r.value,input.value))continue;}catch(Exception e){continue;}
                return "№ "+n+"  ·  "+CAPTIONS[Arrays.asList(ACTIONS).indexOf(r.action)]+"  ·  "+r.kind+":"+r.value;
            }
            if(!r.kind.equals(input.kind))continue;
            boolean hit=r.value.equals(input.value);
            if(r.kind.equals("domain"))hit|=input.value.endsWith("."+r.value);
            if(r.kind.equals("ip"))try{hit=inside(input.value,r.value);}catch(Exception e){throw new Problem("Проверь IP");}
            if(hit)return "№ "+n+"  ·  "+CAPTIONS[Arrays.asList(ACTIONS).indexOf(r.action)]+"  ·  "+r.value;
        }
        return "Нет совпадения · через VPN по умолчанию";
    }
    static final String SCOPE="Проверяются только введённые правила одного типа, без DNS, системных фильтров и правил приложений.";
    String apply(String config)throws Exception {
        return apply(config,false);
    }
    String apply(String config,boolean access)throws Exception {
        return apply(config,access,access?Options.DOH:"");
    }
    String apply(String config,boolean access,String dns)throws Exception {
        return apply(config,access,dns,false);
    }
    String apply(String config,boolean access,String dns,boolean strict)throws Exception {
        return apply(config,access,dns,strict,false);
    }
    String apply(String config,boolean access,String dns,boolean strict,boolean guard)throws Exception {
        strict|=guard;
        if(strict&&dns.isEmpty())throw new IllegalArgumentException("Protected DNS required");
        if(rules.isEmpty()&&!access&&dns.isEmpty())return config;
        JSONObject root=new JSONObject(config);
        JSONArray list=new JSONArray(),outs=root.getJSONArray("outbounds");
        if(!dns.isEmpty()||access)Options.dnsRoutes(dns.isEmpty()?Options.DOH:dns,root,outs,list);
        if(access){
            list.put(obj("type","field","inboundTag",arr("tun"),"network","udp","port",443,"outboundTag","block"));
        }
        boolean direct=false,protected853=false;
        for(Rule r:rules){
            // The core refuses to start with a list it cannot find.
            if(Geo.list(r.kind)&&!Geo.known(r.kind,r.value))continue;
            // Android Private DNS uses its own certificate. Keep 853 inside the VPN,
            // even when a wider rule requests direct access.
            if(strict&&!protected853&&r.action.equals("direct")){
                list.put(obj("type","field","inboundTag",arr("tun"),"port",853,"outboundTag","proxy"));
                protected853=true;
            }
            // Never send an explicitly direct destination (including LAN) to
            // a remote provider on the user's behalf. Reject it under guard.
            String tag=r.action.equals("vpn")?"proxy":guard&&r.action.equals("direct")?"block":r.action;
            direct|=tag.equals("direct");
            JSONObject x=obj("type","field","inboundTag",arr("tun"),"outboundTag",tag);
            if(r.kind.equals("ip"))x.put("ip",arr(r.value));
            else if(r.kind.equals("domain"))x.put("domain",arr("domain:"+r.value));
            else if(r.kind.equals("geoip"))x.put("ip",arr("geoip:"+r.value));
            else if(r.kind.equals("geosite"))x.put("domain",arr("geosite:"+r.value));
            else x.put("network",r.kind).put("port",Integer.parseInt(r.value));
            list.put(x);
        }
        root.getJSONArray("inbounds").getJSONObject(0).put("sniffing",
            obj("enabled",true,"destOverride",arr("http","tls","quic"),"routeOnly",true));
        if(direct)outs.put(obj("tag","direct","protocol","freedom"));
        outs.put(obj("tag","block","protocol","blackhole"));
        return root.put("routing",obj("domainStrategy","AsIs","rules",list)).toString();
    }
}
