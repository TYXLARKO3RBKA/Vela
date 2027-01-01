package io.vela.client;
import java.io.*;
import java.net.*;
public class OtaMain{
    public static void main(String[] a)throws Exception{
        int port=Integer.parseInt(a[1]);
        Benchmark tunnel=new Benchmark(port,a[2]);
        Proxy direct=new Proxy(Proxy.Type.SOCKS,InetSocketAddress.createUnresolved("127.0.0.1",port));
        String home=Ota.home("# note\n"+a[3]+"/\n");
        Ota ota=new Ota(home,a[0].equals("vpn")?u->new TunnelRequest(u,tunnel):u->(HttpURLConnection)u.openConnection(direct));
        long[] last={-1};int[] back={0};
        try{
            Ota.Release r=ota.check();
            if(r.notes(false).contains("evil")||!r.notes(false).equals("Новые ядра\nБыстрее")||!r.notes(true).equals("New cores"))throw new Error(r.notes(false));
            File f=ota.download(r,new File(a[4]),n->{if(n<last[0])back[0]++;last[0]=n;});
            long before=System.nanoTime();File again=ota.download(r,new File(a[4]),n->{});
            System.out.println("Vela "+r.version+" "+r.code+" "+r.size+" READY "+f.getName().length()+" restarts "+back[0]+" same "+f.equals(again)+" last "+last[0]);
        }catch(Exception e){System.out.println(e.getClass().getSimpleName()+" "+e.getMessage());}
    }
}

// Standalone JVM fixture: app Host reads Build.SUPPORTED_ABIS on Android.
final class Host {
    static String feed(){return Ota.feed(new String[]{"arm64-v8a"});}
}
