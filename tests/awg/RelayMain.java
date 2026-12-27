package io.vela.client;
import java.nio.file.*;
import java.net.*;
import java.util.*;
public class RelayMain{
    static byte[] hex(String s){byte[] b=new byte[s.length()/2];for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(s.substring(i*2,i*2+2),16);return b;}
    static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format("%02x",x&255));return s.toString();}
    public static void main(String[] a)throws Exception{
        if(a[0].equals("crypt")){
            Scanner in=new Scanner(System.in);
            while(in.hasNext()){
                String op=in.next();
                if(op.equals("b2s")){byte[] k=hex(in.next().substring(1)),d=hex(in.next().substring(1));System.out.println(hex(Crypt.blake2s(k,d,0,d.length,in.nextInt())));}
                if(op.equals("x"))System.out.println(hex(Crypt.publicKey(hex(in.next()))));
                if(op.equals("cha")){byte[] k=hex(in.next()),n=hex(in.next()),d=hex(in.next());Crypt.chacha(k,0,n,0,d,0,d.length);System.out.println(hex(d));}
                if(op.equals("cookie")){byte[] r=Crypt.openCookie(hex(in.next()),hex(in.next()),hex(in.next()),hex(in.next()));System.out.println(r==null?"null":hex(r));}
            }
            return;
        }
        Profile p=Profile.batch(new String(Files.readAllBytes(Paths.get(a[0])),"UTF-8")).items.values().iterator().next();
        Profile again=Profile.fromVault(p.link);
        if(!again.config.equals(p.config)||again.awg==null||!again.id.equals(p.id))throw new Error();
        Relay r=new Relay(again.awg,InetAddress.getByName(p.host),p.port);
        String c=r.config(p.config);
        if(!p.config.contains("127.0.0.1:9\"")||!c.contains("127.0.0.1:"+r.port()+"\""))throw new Error(c);
        System.out.println(r.port()+" "+p.protocol+" "+p.transport);System.out.flush();
        System.in.read();
        long t=System.nanoTime();r.close();Thread.sleep(300);
        System.out.println("closed "+!r.alive()+" threads "+Thread.getAllStackTraces().keySet().stream().filter(x->x.getName().startsWith("vela-awg")).count());
    }
}
