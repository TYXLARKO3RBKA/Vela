package android.content.pm;

public class ResolveInfo {
    public final ActivityInfo activityInfo=new ActivityInfo();private final String label;
    public ResolveInfo(String id,String label){activityInfo.packageName=id;this.label=label;}
    public CharSequence loadLabel(PackageManager p){return label;}
}
