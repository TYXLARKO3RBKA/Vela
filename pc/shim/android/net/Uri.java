package android.net;

import android.os.Parcelable;
import java.io.File;
import java.net.*;
import java.nio.charset.StandardCharsets;

public final class Uri implements Parcelable {
    private final String text;private final File file;
    private Uri(String t,File f){text=t;file=f;}
    public static Uri parse(String s){return new Uri(s,null);}
    public static Uri fromFile(File f){return new Uri("content://file"+f.toURI().getRawPath(),f);}
    public static Uri fromParts(String scheme,String rest,String fragment){return parse(scheme+":"+rest);}
    public File file(){return file;}
    public String getScheme(){int i=text.indexOf(':');return i<=0?null:text.substring(0,i);}
    private String part(){int i=text.indexOf("://");if(i<0)return "";String s=text.substring(i+3);return s.split("[/?#]",2)[0];}
    public String getHost(){String a=part();a=a.substring(a.lastIndexOf('@')+1);int c=a.startsWith("[")?a.indexOf(']')+1:a.indexOf(':');return a.isEmpty()?null:c>0&&c<=a.length()?a.substring(0,c):a;}
    public String getPath(){int i=text.indexOf("://");String s=i<0?text:text.substring(i+3);int p=s.indexOf('/');return p<0?"":s.substring(p).split("[?#]",2)[0];}
    public String getLastPathSegment(){if(file!=null)return file.getName();String p=getPath();return p.substring(p.lastIndexOf('/')+1);}
    public String getQueryParameter(String k){int q=text.indexOf('?');if(q<0)return null;for(String s:text.substring(q+1).split("#",2)[0].split("&")){int e=s.indexOf('=');if((e<0?s:s.substring(0,e)).equals(k))return e<0?"":URLDecoder.decode(s.substring(e+1),StandardCharsets.UTF_8);}return null;}
    public static String encode(String s){return URLEncoder.encode(s,StandardCharsets.UTF_8).replace("+","%20");}
    @Override public String toString(){return text;}
    @Override public boolean equals(Object o){return o instanceof Uri&&((Uri)o).text.equals(text);}
    @Override public int hashCode(){return text.hashCode();}
}
