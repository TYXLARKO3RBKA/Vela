package io.vela.client;

import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * The lock of the network on Windows, the counterpart of {@link Firewall}. It uses the Windows Filtering Platform:
 * everything that leaves the computer is blocked, except the tunnel, the two cores of Vela and what the network card
 * itself needs. The filters belong to the system and not to a process, so they stay after a crash until a restart of
 * the computer, a new connection or Unlock.cmd. Other rules of the firewall are not touched.
 */
public final class WinLock {
    private boolean on;
    private static final String CODE=String.join("\n",
        "using System;using System.Runtime.InteropServices;using System.Collections.Generic;",
        "public static class VelaLock{",
        " const string D=\"fwpuclnt.dll\";",
        " [StructLayout(LayoutKind.Sequential)]struct Name{public IntPtr a,b;}",
        " [StructLayout(LayoutKind.Sequential)]struct Blob{public uint size;public IntPtr data;}",
        " [StructLayout(LayoutKind.Sequential)]struct Val{public uint type;public ulong v;}",
        " [StructLayout(LayoutKind.Sequential)]struct Sub{public Guid key;public Name name;public uint flags;public IntPtr provider;public Blob data;public ushort weight;}",
        " [StructLayout(LayoutKind.Sequential)]struct Cond{public Guid field;public uint match;public Val val;}",
        " [StructLayout(LayoutKind.Sequential)]struct Act{public uint type;public Guid g;}",
        " [StructLayout(LayoutKind.Sequential)]struct Filter{public Guid key;public Name name;public uint flags;public IntPtr provider;public Blob data;public Guid layer,sub;public Val weight;public uint n;public IntPtr conds;public Act action;public ulong c1,c2;public IntPtr reserved;public ulong id;public Val effective;}",
        " [DllImport(D)]static extern uint FwpmEngineOpen0(IntPtr s,uint auth,IntPtr id,IntPtr session,out IntPtr h);",
        " [DllImport(D)]static extern uint FwpmEngineClose0(IntPtr h);",
        " [DllImport(D)]static extern uint FwpmTransactionBegin0(IntPtr h,uint f);",
        " [DllImport(D)]static extern uint FwpmTransactionCommit0(IntPtr h);",
        " [DllImport(D)]static extern uint FwpmTransactionAbort0(IntPtr h);",
        " [DllImport(D)]static extern uint FwpmSubLayerAdd0(IntPtr h,ref Sub s,IntPtr sd);",
        " [DllImport(D)]static extern uint FwpmSubLayerDeleteByKey0(IntPtr h,ref Guid k);",
        " [DllImport(D)]static extern uint FwpmFilterAdd0(IntPtr h,ref Filter f,IntPtr sd,out ulong id);",
        " [DllImport(D)]static extern uint FwpmFilterDeleteByKey0(IntPtr h,ref Guid k);",
        " [DllImport(D,CharSet=CharSet.Unicode)]static extern uint FwpmGetAppIdFromFileName0(string f,out IntPtr blob);",
        " static readonly Guid V4=new Guid(\"c38d57d1-05a7-4c33-904f-7fbceee60e82\"),V6=new Guid(\"4a72393b-319f-44bc-84c3-ba54dcb3b6b4\"),",
        "  APP=new Guid(\"d78e1e87-8644-4ea5-9437-d809ecefc971\"),FLAGS=new Guid(\"632ce23b-5167-435c-86d7-e903684aa80c\"),CARD=new Guid(\"4cd62a49-59c3-4969-b7f3-bda5d32890a4\"),",
        "  PROTO=new Guid(\"3971ef2b-623e-4f9a-8cb1-6e79b806b9a7\"),RPORT=new Guid(\"c35a604d-d22b-4e1a-91b4-68f674ee674b\"),LPORT=new Guid(\"0c1ba1af-5765-453f-af22-a8f791ac775b\");",
        " const int MOST=48;static Guid Key(int i){return new Guid(0x5e1a0c4b,0x7d21,0x4f36,0x9a,0x5c,0x76,0x65,0x6c,0x61,0x30,(byte)i);}",
        " static List<IntPtr> mem=new List<IntPtr>();static int count;static IntPtr h;",
        " static void Ok(uint r,string w){if(r!=0)throw new Exception(w+\" 0x\"+r.ToString(\"x\"));}",
        " static Cond C(Guid f,uint match,uint type,ulong v){Cond c=new Cond();c.field=f;c.match=match;c.val.type=type;c.val.v=v;return c;}",
        " static void Add(Guid layer,bool permit,byte weight,params Cond[] cs){",
        "  Filter f=new Filter();f.key=Key(++count);if(count>=MOST)throw new Exception(\"count\");f.name.a=Marshal.StringToHGlobalUni(\"Vela lock\");mem.Add(f.name.a);f.layer=layer;f.sub=Key(0);",
        "  f.weight.type=1;f.weight.v=weight;f.n=(uint)cs.Length;f.action.type=permit?0x1002u:0x1001u;",
        "  if(cs.Length>0){int z=Marshal.SizeOf(typeof(Cond));f.conds=Marshal.AllocHGlobal(z*cs.Length);mem.Add(f.conds);for(int i=0;i<cs.Length;i++)Marshal.StructureToPtr(cs[i],new IntPtr(f.conds.ToInt64()+i*z),false);}",
        "  ulong id;Ok(FwpmFilterAdd0(h,ref f,IntPtr.Zero,out id),\"filter\"+count);}",
        " static void Clear(){for(int i=1;i<MOST;i++){Guid k=Key(i);uint r=FwpmFilterDeleteByKey0(h,ref k);if(r!=0&&r!=0x80320003)Ok(r,\"delete\");}Guid s=Key(0);uint q=FwpmSubLayerDeleteByKey0(h,ref s);if(q!=0&&q!=0x80320007)Ok(q,\"layer\");}",
        " static void Do(Action job){Ok(FwpmEngineOpen0(IntPtr.Zero,10,IntPtr.Zero,IntPtr.Zero,out h),\"open\");try{Ok(FwpmTransactionBegin0(h,0),\"begin\");try{job();Ok(FwpmTransactionCommit0(h),\"commit\");}catch{FwpmTransactionAbort0(h);throw;}}finally{FwpmEngineClose0(h);}}",
        " public static void Off(){Do(Clear);}",
        " public static void On(ulong luid,string[] apps){Do(()=>{Clear();count=0;",
        "  Sub s=new Sub();s.key=Key(0);s.name.a=Marshal.StringToHGlobalUni(\"Vela lock\");s.weight=0xffff;Ok(FwpmSubLayerAdd0(h,ref s,IntPtr.Zero),\"add\");",
        "  IntPtr card=Marshal.AllocHGlobal(8);Marshal.WriteInt64(card,(long)luid);",
        "  foreach(Guid l in new[]{V4,V6}){",
        "   Add(l,true,15,C(FLAGS,6,3,1));Add(l,true,14,C(CARD,0,4,(ulong)card.ToInt64()));",
        "   foreach(string a in apps){IntPtr b;Ok(FwpmGetAppIdFromFileName0(a,out b),\"app\");Add(l,true,13,C(APP,0,12,(ulong)b.ToInt64()));}",
        "   Add(l,true,12,C(PROTO,0,1,17),C(RPORT,0,2,l==V4?67ul:547ul));",
        "   if(l==V6)foreach(ulong t in new ulong[]{133,135,136})Add(l,true,12,C(PROTO,0,1,58),C(LPORT,0,2,t));",
        "   Add(l,false,0);}});}",
        "}");
    /** The mark of a lock that is on. Only administrators can write here, so nobody can lead it to another file. */
    private static final String MARK="HKLM:\\Software\\Vela";
    static boolean marked()throws Exception{
        Process p=new ProcessBuilder(System.getenv("SystemRoot")+"\\System32\\reg.exe","query","HKLM\\Software\\Vela","/v","NetworkLock").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        if(!p.waitFor(10,TimeUnit.SECONDS)){p.destroyForcibly();throw new IOException("reg");}return p.exitValue()==0;
    }
    private Process shell;private PrintStream to;private final java.util.concurrent.BlockingQueue<String> said=new java.util.concurrent.LinkedBlockingQueue<>();
    /**
     * Compiles the code and waits for orders. It happens before the tunnel closes the network: Windows may want to look
     * something up while it loads a program. The code goes through the pipe, because it is longer than a command line may be.
     */
    synchronized void prepare()throws Exception{
        if(shell!=null&&shell.isAlive())return;
        Process p=shell=new ProcessBuilder(System.getenv("SystemRoot")+"\\System32\\WindowsPowerShell\\v1.0\\powershell.exe","-NoLogo","-NoProfile","-NonInteractive","-Command","-").redirectErrorStream(true).start();
        to=new PrintStream(p.getOutputStream(),true,"US-ASCII");said.clear();
        Thread t=new Thread(()->{try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream(),java.nio.charset.StandardCharsets.UTF_8))){for(String l;(l=r.readLine())!=null;)said.add(l);}catch(IOException e){}said.add("VELA-FAIL closed");},"vela-lock");t.setDaemon(true);t.start();
        ask("$ErrorActionPreference='Stop';$ProgressPreference='SilentlyContinue';Add-Type -TypeDefinition ([Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('"+Base64.getEncoder().encodeToString(CODE.getBytes(java.nio.charset.StandardCharsets.UTF_8))+"')));$null=Get-NetAdapter -IncludeHidden");
    }
    private void ask(String job)throws Exception{
        to.print("try{"+job+";'VELA-DONE'}catch{'VELA-FAIL '+$_.Exception.Message}\r\n");to.flush();
        long end=System.nanoTime()+45_000_000_000L;StringBuilder all=new StringBuilder();
        for(String l;(l=said.poll(Math.max(1,end-System.nanoTime()),TimeUnit.NANOSECONDS))!=null;){if(l.startsWith("VELA-DONE"))return;all.append(l).append(' ');if(l.startsWith("VELA-FAIL"))break;}
        close();throw new IOException("lock "+(all.length()==0?"time":all));
    }
    synchronized void close(){Process p=shell;shell=null;if(p!=null)p.destroyForcibly();}
    private static String quote(File f)throws IOException{return "'"+f.getCanonicalPath().replace("'","''")+"'";}
    synchronized void enable(File folder)throws Exception{
        prepare();
        try{ask("$null=New-Item '"+MARK+"' -Force;Set-ItemProperty '"+MARK+"' NetworkLock 1 -Type DWord;$l=(Get-NetAdapter -IncludeHidden -Name 'vela0').NetLuid;[VelaLock]::On([uint64]$l,[string[]]@("+quote(new File(folder,"xray.exe"))+","+quote(new File(folder,"sing-box.exe"))+"))");on=true;}
        catch(Exception e){try{clear();}catch(Exception again){}throw e;}
    }
    synchronized void release(){if(on)try{clear();on=false;}catch(Exception e){}close();}
    private void clear()throws Exception{prepare();ask("[VelaLock]::Off();if(Test-Path '"+MARK+"'){Remove-ItemProperty '"+MARK+"' NetworkLock -ErrorAction SilentlyContinue}");}
    static void off()throws Exception{WinLock w=new WinLock();try{w.clear();}finally{w.close();}}
    /** After a crash a new session needs the network to find its server. */
    static void recover()throws Exception{if(marked())off();}
    /** Unlock.cmd */
    public static void main(String[] a)throws Exception{off();System.out.println("The network is unlocked.");}
}
