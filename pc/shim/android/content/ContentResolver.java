package android.content;

import android.net.Uri;
import java.io.*;

public class ContentResolver {
    private static File file(Uri u)throws FileNotFoundException{if(u==null||u.file()==null)throw new FileNotFoundException();return u.file();}
    public InputStream openInputStream(Uri u)throws FileNotFoundException{return new FileInputStream(file(u));}
    public OutputStream openOutputStream(Uri u,String mode)throws FileNotFoundException{return new FileOutputStream(file(u));}
    public OutputStream openOutputStream(Uri u)throws FileNotFoundException{return openOutputStream(u,"w");}
    public String getType(Uri u){String n=u.toString().toLowerCase(java.util.Locale.ROOT);return n.endsWith(".gif")?"image/gif":n.endsWith(".webp")?"image/webp":n.endsWith(".png")?"image/png":n.endsWith(".mp4")||n.endsWith(".m4v")||n.endsWith(".mov")?"video/mp4":n.matches(".*\\.jpe?g")?"image/jpeg":null;}
}
