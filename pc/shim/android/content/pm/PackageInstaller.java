package android.content.pm;

import java.io.*;

/** An APK is never installed on a computer. */
public class PackageInstaller {
    public static final String EXTRA_STATUS="";
    public static class SessionParams {public static final int MODE_FULL_INSTALL=1,USER_ACTION_REQUIRED=1;public SessionParams(int m){}public void setAppPackageName(String s){}public void setRequireUserAction(int n){}}
    public static class Session implements Closeable {public OutputStream openWrite(String n,long a,long b){return OutputStream.nullOutputStream();}public void fsync(OutputStream o){}public void commit(Object o){}public void close(){}}
    public int createSession(SessionParams p){throw new UnsupportedOperationException();}
    public Session openSession(int id){throw new UnsupportedOperationException();}
    public void abandonSession(int id){}
}
