package io.vela.client;

import android.content.Context;
import java.io.File;
import java.nio.file.*;
import java.util.*;

/** Memory of Vela and of the cores it has started. */
final class MemorySample {
    long mainKiB,otherKiB;int others;boolean incomplete;
    private static long kib(long pid){
        try{for(String row:Files.readAllLines(Path.of("/proc",String.valueOf(pid),"smaps_rollup")))if(row.startsWith("Pss:"))return Long.parseLong(row.replaceAll("[^0-9]",""));}catch(Exception hidden){}
        try{for(String row:Files.readAllLines(Path.of("/proc",String.valueOf(pid),"status")))if(row.startsWith("VmRSS:"))return Long.parseLong(row.replaceAll("[^0-9]",""));}catch(Exception hidden){}
        return 0;
    }
    static MemorySample read(Context c){
        MemorySample m=new MemorySample();
        if(File.separatorChar=='\\'){Runtime r=Runtime.getRuntime();m.mainKiB=(r.totalMemory()-r.freeMemory())/1024;m.incomplete=true;return m;}
        m.mainKiB=kib(ProcessHandle.current().pid());
        ProcessHandle.current().descendants().forEach(p->{long n=kib(p.pid());if(n>0){m.otherKiB+=n;m.others++;}else m.incomplete=true;});
        return m;
    }
    static String size(long kib,boolean en){return kib<=0?"—":String.format(en?Locale.US:Locale.forLanguageTag("ru"),"%.1f %s",kib/1024.0,en?"MiB":"МиБ");}
}
