package android.content;

import java.util.function.*;

public class ClipboardManager {
    /** Set by the host. */
    public static Supplier<String> read=()->null;
    public static Consumer<String> write=s->{};
    private static String seen="";private static long at=1;
    public ClipData getPrimaryClip(){String s=read.get();return s==null||s.isEmpty()?null:ClipData.newPlainText("",s);}
    public void setPrimaryClip(ClipData d){write.accept(d.getItemAt(0).getText().toString());}
    /** A computer tells no time of copying, so a new text counts as a new time. */
    public ClipDescription getPrimaryClipDescription(){String s=read.get();if(s==null||s.isEmpty())return null;if(!s.equals(seen)){seen=s;at=System.currentTimeMillis();}return new ClipDescription(at);}
    public void clearPrimaryClip(){write.accept("");seen="";}
}
