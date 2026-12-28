package android.text;

public class TextUtils {
    public enum TruncateAt {START,MIDDLE,END,MARQUEE}
    public static boolean equals(CharSequence a,CharSequence b){return a==b||a!=null&&b!=null&&a.toString().equals(b.toString());}
    public static boolean isEmpty(CharSequence s){return s==null||s.length()==0;}
    public static String join(CharSequence by,Iterable<?> list){java.util.StringJoiner j=new java.util.StringJoiner(by);for(Object o:list)j.add(String.valueOf(o));return j.toString();}
    public static CharSequence ellipsize(CharSequence s,TextPaint p,float width,TruncateAt where){
        String t=s.toString();if(p.measureText(t)<=width)return s;
        int lo=0,hi=t.length();
        while(lo<hi){int m=(lo+hi+1)/2;if(p.measureText(cut(t,m,where))<=width)lo=m;else hi=m-1;}
        return cut(t,lo,where);
    }
    private static String cut(String t,int keep,TruncateAt where){
        int head=where==TruncateAt.MIDDLE?(keep+1)/2:where==TruncateAt.START?0:keep,tail=keep-head;
        if(head>0&&Character.isHighSurrogate(t.charAt(head-1)))head--;
        int from=t.length()-tail;if(tail>0&&Character.isLowSurrogate(t.charAt(from)))from++;
        return t.substring(0,head)+"…"+t.substring(from);
    }
}
