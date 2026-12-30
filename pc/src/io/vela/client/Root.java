package io.vela.client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.json.JSONObject;

/** Entry point of the helper with rights: folder, and on Windows a local port with two passwords. */
public final class Root {
    public static void main(String[] a)throws Exception{
        Session.folder=new File(a[0]).getCanonicalFile();
        CoreUpdate.verify(Session.folder.toPath(),Session.WINDOWS);
        InputStream in=System.in;PrintStream out=new PrintStream(new FileOutputStream(FileDescriptor.out),true,"UTF-8");
        Socket link=null;String[] key={};
        if(a.length==2){
            // Started through UAC: there is no pipe, and passwords come from a file only this user can read.
            // It is read once: Vela deletes the file as soon as the connection stands.
            key=java.nio.file.Files.readString(java.nio.file.Path.of(a[1])).trim().split(" ");
            link=new Socket(Proxy.NO_PROXY);link.connect(new InetSocketAddress(Bridge.HOST,Integer.parseInt(key[0])),5000);
            in=link.getInputStream();out=new PrintStream(link.getOutputStream(),true,"UTF-8");out.println(key[1]);
        }
        BufferedReader lines=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8));
        try{
            if(a.length==2){
                String got=lines.readLine();
                if(got==null||!MessageDigest.isEqual(got.getBytes(StandardCharsets.UTF_8),key[2].getBytes(StandardCharsets.UTF_8)))return;
            }
            String first=lines.readLine();if(first==null)return;
            if(Session.WINDOWS)try{WinLock.recover();}catch(Exception stays){}else try{Firewall.recover();}catch(IOException noTables){}
            Keeper k=new Keeper(new JSONObject(first),out);
            out.println("READY");k.serve(lines);
        }finally{if(link!=null)link.close();}
        System.exit(0);
    }
}
