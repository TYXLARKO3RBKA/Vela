package io.vela.client;

import java.io.*;
import org.json.JSONObject;

/** Stands in for the helper with rights. It speaks the protocol and touches nothing. */
public final class Stub {
    public static void main(String[] a)throws Exception{
        BufferedReader in=new BufferedReader(new InputStreamReader(System.in));File log=new File(a[0]);
        try(PrintStream out=new PrintStream(new FileOutputStream(log,true),true,"UTF-8")){
            String first=in.readLine();out.println("SETUP "+first);
            if(new File(a[0]+".refuse").exists())return;
            System.out.println("READY");boolean told=false;
            for(String s;(s=in.readLine())!=null;){
                out.println(s);String[] f=s.split(" ",3);
                if(f[0].equals("STOP"))break;
                if(!f[0].equals("USE"))continue;
                new JSONObject(f[2]);
                if(new File(a[0]+".fail").exists()){System.out.println("FAIL "+f[1]+" dns");continue;}
                if(!told){System.out.println("TEST 1 secret");told=true;}
                System.out.println("ACTIVE "+f[1]);
                if(new File(a[0]+".down").delete()){Thread.sleep(400);System.out.println("DOWN "+f[1]);}
            }
            out.println("END");
        }
    }
}
