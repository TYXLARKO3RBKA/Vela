package io.vela.client;

import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.net.*;

/** Optional Linux guard. Never modifies policy, flushes a built-in chain, or claims existing rules. */
final class Firewall {
    static final String CHAIN="VELA3_LOCK";
    static final String[] TOOLS={"/usr/sbin/iptables-nft","/usr/sbin/ip6tables-nft"};
    final List<String> owned=new ArrayList<>();
    static boolean call(String cmd,String... args)throws Exception{
        List<String> argv=new ArrayList<>(Arrays.asList(cmd,"-w","2"));Collections.addAll(argv,args);
        Process p=new ProcessBuilder(argv).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        if(!p.waitFor(5,TimeUnit.SECONDS)){p.destroyForcibly();throw new IOException();}
        return p.exitValue()==0;
    }
    static void run(String cmd,String... args)throws Exception{if(!call(cmd,args))throw new IOException();}
    void enable(Map<InetAddress,Integer> servers)throws Exception{
        if(Session.WINDOWS)throw new IOException();
        try{
            for(String tool:TOOLS){
                run(tool,"-N",CHAIN);owned.add(tool);
                run(tool,"-A",CHAIN,"-o","lo","-j","RETURN");
                run(tool,"-A",CHAIN,"-o","vela0","-j","RETURN");
                for(Map.Entry<InetAddress,Integer> entry:servers.entrySet()){
                    InetAddress ip=entry.getKey();
                    if((ip instanceof Inet6Address)!=tool.contains("ip6"))continue;
                    for(String proto:new String[]{"tcp","udp"})run(tool,"-A",CHAIN,"-p",proto,"-d",ip.getHostAddress(),
                        "--dport",entry.getValue().toString(),"-m","owner","--uid-owner","0","-j","RETURN");
                }
                if(tool.contains("ip6"))for(String type:new String[]{"133","135","136"})
                    run(tool,"-A",CHAIN,"-p","ipv6-icmp","--icmpv6-type",type,"-j","RETURN");
                run(tool,"-A",CHAIN,"-j","DROP");
            }
            for(String tool:owned)run(tool,"-I","OUTPUT","1","-j",CHAIN);
        }catch(Exception e){release();throw e;}
    }
    void release(){
        for(String tool:owned)try{
            call(tool,"-D","OUTPUT","-j",CHAIN);
            if(!call(tool,"-C","OUTPUT","-j",CHAIN)){run(tool,"-F",CHAIN);run(tool,"-X",CHAIN);}
        }catch(Exception ignored){}
        owned.clear();
    }
}
