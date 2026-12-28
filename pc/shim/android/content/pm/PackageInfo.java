package android.content.pm;

public class PackageInfo {
    public String packageName,versionName;public long firstInstallTime,lastUpdateTime,code;public ApplicationInfo applicationInfo=new ApplicationInfo();
    public SigningInfo signingInfo;
    public long getLongVersionCode(){return code;}
}
