package io.vela.client;

import java.util.*;
import java.io.*;
import java.net.*;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.os.*;
import android.system.*;
import static android.system.OsConstants.*;

/** Optional Android Q+ packet dispatcher. The VpnService retains the actual TUN. */
final class AppRouter implements AutoCloseable {
    /** Os.fcntlInt is public since API 30. */
    static final int SINCE=30;
    static final int MAX=2;
    final App app;
    final ConnectivityManager cm;
    final Map<Integer,Integer> channels=new HashMap<>();
    final ArrayList<Vault.Entry> targets=new ArrayList<>();
    final ArrayList<RemoteEngine> other=new ArrayList<>();
    final ArrayList<FileDescriptor> sockets=new ArrayList<>();
    volatile boolean closed,failed;
    private boolean guard;
    Thread pump;
    AppRouter(App app,Vault.Entry primary)throws Exception{
        this.app=app;
        cm=app.getSystemService(ConnectivityManager.class);
        targets.add(primary);
        Vault.Data data=app.live();
        for(Map.Entry<String,String> rule:data.apps.entrySet()){
            Vault.Entry e=data.entries.get(rule.getValue());
            if(e==null||e.p.plain||e.p.blocked)throw new IOException("Invalid application rule");
            int uid;
            try{uid=app.getPackageManager().getApplicationInfo(rule.getKey(),0).uid;}
            catch(PackageManager.NameNotFoundException gone){continue;}
            if(!targets.contains(e))targets.add(e);
            int channel=targets.indexOf(e);
            Integer last=channels.put(uid,channel);
            if(last!=null&&last!=channel||channel>MAX)throw new IOException("Conflicting application rules");
        }
    }
    void start(ParcelFileDescriptor owner,Tunnel.Engine main,String config,Routes routes,boolean access,String dns,Tuning tuning)throws Exception{
        guard=tuning.guard&&targets.size()>1;
        for(int i=0;i<targets.size();i++){
            FileDescriptor left=new FileDescriptor(),right=new FileDescriptor();
            Os.socketpair(AF_UNIX,SOCK_DGRAM,0,left,right);
            sockets.add(left);
            try{
                Os.fcntlInt(left,F_SETFL,Os.fcntlInt(left,F_GETFL,0)|O_NONBLOCK);
                try(ParcelFileDescriptor peer=ParcelFileDescriptor.dup(right)){
                    if(i==0)main.start(config,peer.getFd());
                    else{
                        RemoteEngine engine=new RemoteEngine(app,i==1?CoreService.One.class:CoreService.Two.class);
                        other.add(engine);
                        Profile target=targets.get(i).p;
                        String base=engine.prepare(target);
                        engine.start(tuning.apply(routes.apply(base,access,dns.isEmpty()&&target.tcpOnly?Options.DOH:dns,tuning.strict,tuning.guard)),peer.getFd());
                    }
                }
            }finally{Os.close(right);}
        }
        pump=new Thread(()->run(owner.getFileDescriptor()),"vela-apps");pump.start();
    }
    static int u16(byte[] b,int i){return ((b[i]&255)<<8)|(b[i+1]&255);}
    static final class Flow {
        final InetSocketAddress from,to;
        final int protocol;
        Flow(byte[] b,int n)throws Exception{
            int v=b[0]>>>4;
            boolean v4=v==4;
            if(n<(v4?24:44)||!v4&&v!=6)throw new IOException();
            int off=v4?(b[0]&15)*4:40;
            if(off+4>n||off<20||v4&&(u16(b,6)&0x3fff)!=0)throw new IOException();
            protocol=b[v4?9:6]&255;
            if(protocol!=6&&protocol!=17)throw new IOException();
            int x=v4?12:8,y=v4?16:24;
            from=new InetSocketAddress(InetAddress.getByAddress(Arrays.copyOfRange(b,x,y)),u16(b,off));
            to=new InetSocketAddress(InetAddress.getByAddress(Arrays.copyOfRange(b,y,v4?20:40)),u16(b,off+2));
        }
        @Override public int hashCode(){return from.hashCode()*31+to.hashCode()+protocol;}
        @Override public boolean equals(Object obj){
            if(!(obj instanceof Flow))return false;Flow f=(Flow)obj;
            return protocol==f.protocol&&from.equals(f.from)&&to.equals(f.to);
        }
    }
    final LinkedHashMap<Flow,long[]> cache=new LinkedHashMap<>(128,.75f,true);
    static int channel(Map<Integer,Integer> channels,int uid,boolean guard){
        if(uid<0)return guard?-1:0;
        return channels.getOrDefault(uid,0);
    }
    int lookup(byte[] packet,int length){
        try{
            Flow key=new Flow(packet,length);
            long now=SystemClock.elapsedRealtime();
            long[] found=guard?null:cache.get(key);
            if(found!=null&&now<found[1])return (int)found[0];
            int uid=cm.getConnectionOwnerUid(key.protocol,key.from,key.to);
            int id=channel(channels,uid,guard);
            // A reused tuple need not belong to the same Android UID.
            if(guard||uid<0)return id;
            if(cache.size()>=4096)cache.remove(cache.keySet().iterator().next());
            cache.put(key,new long[]{id,now+3000});
            return id;
        }catch(Exception unsupported){return guard?-1:0;}
    }
    void run(FileDescriptor tun){
        byte[] packet=new byte[65536];
        StructPollfd[] fds=new StructPollfd[sockets.size()+1];
        for(int i=0;i<fds.length;i++){
            fds[i]=new StructPollfd();fds[i].fd=i==0?tun:sockets.get(i-1);fds[i].events=(short)POLLIN;
        }
        try{
            while(!closed){
                if(Os.poll(fds,200)==0)continue;
                for(int i=0;i<fds.length&&!closed;i++){
                    if(fds[i].revents==0)continue;
                    if((fds[i].revents&POLLIN)==0)throw new IOException();
                    try{
                        int count=Os.read(fds[i].fd,packet,0,packet.length);
                        if(count<=0)throw new IOException();
                        int target=i==0?lookup(packet,count):0;
                        if(target<0)continue;
                        FileDescriptor dest=i==0?sockets.get(target):tun;
                        Os.write(dest,packet,0,count);
                    }catch(ErrnoException e){if(e.errno!=EAGAIN&&e.errno!=EINTR)throw e;}
                }
            }
        }catch(Exception e){failed=true;}
        finally{Arrays.fill(packet,(byte)0);cache.clear();}
    }
    boolean active(){
        if(failed||closed||pump==null||!pump.isAlive())return false;
        for(RemoteEngine e:other)if(!e.active())return false;
        return true;
    }
    boolean healthy(){
        for(RemoteEngine e:other)if(!e.healthy())return false;
        return true;
    }
    String stats(){StringBuilder all=new StringBuilder();for(RemoteEngine e:other)all.append(';').append(e.stats());return all.toString();}
    @Override public void close(){
        closed=true;
        if(pump!=null)try{pump.join(1200);}catch(InterruptedException end){Thread.currentThread().interrupt();}
        for(FileDescriptor fd:sockets)try{Os.close(fd);}catch(Exception ignored){}
        for(RemoteEngine e:other)e.close();
    }
}
