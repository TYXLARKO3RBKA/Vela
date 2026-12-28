package android.content.pm;

import java.util.*;

/** On a computer an application is known by the name of its process. */
public class PackageManager {
    public static final int PERMISSION_GRANTED=0,PERMISSION_DENIED=-1,GET_SIGNING_CERTIFICATES=0x8000000,GET_SIGNATURES=64;
    public static class NameNotFoundException extends Exception {}
    public PackageInstaller getPackageInstaller(){throw new UnsupportedOperationException();}
    public PackageInfo getPackageArchiveInfo(String p,int f){return null;}
    public boolean canRequestPackageInstalls(){return true;}
    public List<ResolveInfo> queryIntentActivities(android.content.Intent i,int f){
        List<ResolveInfo> out=new ArrayList<>();for(Map.Entry<String,String> e:io.vela.client.Desk.programs().entrySet())out.add(new ResolveInfo(e.getKey(),e.getValue()));return out;
    }
    public PackageInfo getPackageInfo(String p,int f)throws NameNotFoundException{return io.vela.client.Desk.about();}
    public ApplicationInfo getApplicationInfo(String p,int f)throws NameNotFoundException{return new ApplicationInfo();}
}
