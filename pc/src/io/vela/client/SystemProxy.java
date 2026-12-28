package io.vela.client;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.json.*;

/** The proxy setting of this account. Old values are kept on the disk and come back, also after a crash. */
final class SystemProxy {
    /** Replaced in tests: the real settings are never touched there. */
    interface Shell {String run(List<String> command,String input)throws Exception;}
    static Shell shell=SystemProxy::real;
    private static final String KEY="proxyBefore",G="org.gnome.system.proxy";
    private static final String[][] KEYS={{G,"mode"},{G+".http","host"},{G+".http","port"},{G+".https","host"},{G+".https","port"},{G+".socks","host"},{G+".socks","port"},{G,"ignore-hosts"}};
    private static String real(List<String> cmd,String input)throws Exception{
        Process p=new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        try(OutputStream o=p.getOutputStream()){if(input!=null)o.write(input.getBytes(StandardCharsets.UTF_8));}catch(IOException e){}
        String s=new String(p.getInputStream().readAllBytes(),StandardCharsets.UTF_8).trim();
        if(!p.waitFor(20,TimeUnit.SECONDS)){p.destroyForcibly();throw new IOException();}
        if(p.exitValue()!=0)throw new IOException();return s;
    }
    private static String run(String... c)throws Exception{return shell.run(List.of(c),null);}
    private static boolean kde(){return String.valueOf(System.getenv("XDG_CURRENT_DESKTOP")).contains("KDE");}
    private static final String WIN="HKCU:\\Software\\Microsoft\\Windows\\CurrentVersion\\Internet Settings";
    private static String power(String job)throws Exception{
        return shell.run(List.of(System.getenv("SystemRoot")+"\\System32\\WindowsPowerShell\\v1.0\\powershell.exe","-NoProfile","-NonInteractive","-Command","$ErrorActionPreference='Stop';$k='"+WIN+"';"+job),null);
    }
    private static final String TELL="Add-Type -Name N -Namespace V -MemberDefinition '[DllImport(\"wininet.dll\")]public static extern bool InternetSetOption(IntPtr h,int o,IntPtr b,int l);';[void][V.N]::InternetSetOption(0,39,0,0);[void][V.N]::InternetSetOption(0,37,0,0)";
    static synchronized void on(App app,int port)throws Exception{
        if(app.prefs.contains(KEY))off(app);
        JSONObject old=new JSONObject();
        if(Session.WINDOWS){
            old.put("win",power("$p=Get-ItemProperty $k;[Console]::Out.Write((@{e=[int]$p.ProxyEnable;s=[string]$p.ProxyServer;o=[string]$p.ProxyOverride}|ConvertTo-Json -Compress))"));
            save(app,old);
            power("Set-ItemProperty $k ProxyServer '127.0.0.1:"+port+"';Set-ItemProperty $k ProxyOverride 'localhost;127.*;10.*;192.168.*;<local>';Set-ItemProperty $k ProxyEnable 1;"+TELL);return;
        }
        if(kde()){
            for(String k:new String[]{"ProxyType","httpProxy","httpsProxy","socksProxy"})old.put(k,run("kreadconfig6","--file","kioslaverc","--group","Proxy Settings","--key",k));
            save(app,old);String to=" "+port;
            kde("httpProxy","http://127.0.0.1"+to);kde("httpsProxy","http://127.0.0.1"+to);kde("socksProxy","socks://127.0.0.1"+to);kde("ProxyType","1");return;
        }
        for(String[] k:KEYS)old.put(k[0]+" "+k[1],run("gsettings","get",k[0],k[1]));
        save(app,old);
        for(String part:new String[]{".http",".https",".socks"}){run("gsettings","set",G+part,"host","127.0.0.1");run("gsettings","set",G+part,"port",String.valueOf(port));}
        run("gsettings","set",G,"mode","manual");
    }
    private static void kde(String k,String v)throws Exception{run("kwriteconfig6","--file","kioslaverc","--group","Proxy Settings","--key",k,v);}
    private static void save(App app,JSONObject o)throws IOException{if(!app.prefs.edit().putString(KEY,o.toString()).commit())throw new IOException();}
    static synchronized void off(App app){
        String text=app.prefs.getString(KEY,"");if(text.isEmpty())return;
        try{
            JSONObject o=new JSONObject(text);
            if(o.has("win")){
                JSONObject w=new JSONObject(o.getString("win"));
                power("Set-ItemProperty $k ProxyServer '"+w.optString("s").replace("'","''")+"';Set-ItemProperty $k ProxyOverride '"+w.optString("o").replace("'","''")+"';Set-ItemProperty $k ProxyEnable "+w.optInt("e")+";"+TELL);
            }else if(o.has("ProxyType"))for(String k:o.keySet())kde(k,o.getString(k).isEmpty()&&k.equals("ProxyType")?"0":o.getString(k));
            else for(String k:o.keySet())run("gsettings","set",k.split(" ")[0],k.split(" ")[1],o.getString(k));
            app.prefs.edit().remove(KEY).commit();
        }catch(Exception e){app.ui.post(()->app.message("Не удалось вернуть настройки прокси. Проверь их в системе"));}
    }
}
