package io.vela.client;

import java.io.*;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Lists of addresses that ship inside the app: geoip.dat (ranges of a country) and geosite.dat (sites by topic).
 * Nothing is downloaded. Xray reads the files itself, sing-box gets the entries in its configuration.
 */
final class Geo {
    interface Source {InputStream open(String name)throws IOException;}
    static final String IP="geoip.dat",SITE="geosite.dat";
    static final int KEYWORD=0,REGEX=1,SUFFIX=2,FULL=3;
    static volatile Source source=name->{
        InputStream in=Geo.class.getResourceAsStream("/assets/"+name);
        if(in==null)throw new FileNotFoundException(name);return in;
    };
    private static final Map<String,Set<String>> codes=new HashMap<>();
    private Geo(){}

    static final class Site {
        final int type;final String value;
        Site(int type,String value){this.type=type;this.value=value;}
    }
    /** Protocol Buffers, only the parts these two files use. */
    private static final class Reader {
        final byte[] b;int at;final int end;
        Reader(byte[] b,int from,int to){this.b=b;at=from;end=to;}
        boolean more(){return at<end;}
        int number()throws IOException{
            long v=0;
            for(int shift=0;shift<64;shift+=7){
                if(at>=end)throw new EOFException();
                int x=b[at++];v|=(long)(x&127)<<shift;
                if(x>=0){if(v<0||v>Integer.MAX_VALUE)throw new IOException("size");return (int)v;}
            }
            throw new IOException("number");
        }
        Reader part()throws IOException{
            int n=number();if(n>end-at)throw new EOFException();
            Reader r=new Reader(b,at,at+n);at+=n;return r;
        }
        void skip(int type)throws IOException{if(type==0)number();else if(type==2)part();else throw new IOException("type");}
        String text(){return new String(b,at,end-at,StandardCharsets.UTF_8);}
        byte[] bytes(){return Arrays.copyOfRange(b,at,end);}
    }
    private static byte[] load(String file)throws IOException{
        try(InputStream in=source.open(file)){
            ByteArrayOutputStream out=new ByteArrayOutputStream(1<<20);byte[] part=new byte[1<<16];
            for(int n;(n=in.read(part))>0;)out.write(part,0,n);
            return out.toByteArray();
        }
    }
    private static String name(Reader entry)throws IOException{
        while(entry.more()){int key=entry.number();if(key==10)return entry.part().text();entry.skip(key&7);}
        return "";
    }
    /** Lower case names of all lists in the file. */
    static Set<String> codes(String file)throws IOException{
        synchronized(codes){
            Set<String> all=codes.get(file);if(all!=null)return all;
            all=new TreeSet<>();byte[] data=load(file);Reader r=new Reader(data,0,data.length);
            while(r.more()){int key=r.number();if(key==10)all.add(name(r.part()).toLowerCase(Locale.ROOT));else r.skip(key&7);}
            codes.put(file,all=Collections.unmodifiableSet(all));return all;
        }
    }
    static String file(String kind){return kind.equals("geoip")?IP:SITE;}
    static boolean list(String kind){return kind.equals("geoip")||kind.equals("geosite");}
    static boolean known(String kind,String code){
        try{return codes(file(kind)).contains(code);}catch(IOException e){return false;}
    }
    private static Reader entry(String file,String code)throws IOException{
        byte[] data=load(file);Reader r=new Reader(data,0,data.length);
        while(r.more()){
            int key=r.number();if(key!=10){r.skip(key&7);continue;}
            Reader e=r.part();if(name(new Reader(data,e.at,e.end)).equalsIgnoreCase(code))return e;
        }
        throw new FileNotFoundException(file+":"+code);
    }
    static List<String> ranges(String code)throws IOException{
        List<String> out=new ArrayList<>();Reader e=entry(IP,code);
        while(e.more()){
            int key=e.number();if(key!=18){e.skip(key&7);continue;}
            Reader c=e.part();byte[] ip=null;int bits=0;
            while(c.more()){int k=c.number();if(k==10)ip=c.part().bytes();else if(k==16)bits=c.number();else c.skip(k&7);}
            if(ip!=null)out.add(InetAddress.getByAddress(ip).getHostAddress()+"/"+bits);
        }
        return out;
    }
    static List<Site> sites(String code)throws IOException{
        List<Site> out=new ArrayList<>();Reader e=entry(SITE,code);
        while(e.more()){
            int key=e.number();if(key!=18){e.skip(key&7);continue;}
            Reader d=e.part();int type=0;String value="";
            while(d.more()){int k=d.number();if(k==8)type=d.number();else if(k==18)value=d.part().text();else d.skip(k&7);}
            if(!value.isEmpty())out.add(new Site(type,value));
        }
        return out;
    }
    static boolean match(String kind,String code,String query)throws Exception{
        if(kind.equals("geoip")){
            byte[] ip=InetAddress.getByName(Profile.before(query,"/")).getAddress();Reader e=entry(IP,code);
            while(e.more()){
                int key=e.number();if(key!=18){e.skip(key&7);continue;}
                Reader c=e.part();byte[] net=null;int bits=0;
                while(c.more()){int k=c.number();if(k==10)net=c.part().bytes();else if(k==16)bits=c.number();else c.skip(k&7);}
                if(net==null||net.length!=ip.length)continue;
                boolean hit=true;for(int i=0;i<bits&&hit;i++)hit=((net[i/8]^ip[i/8])&(128>>(i%8)))==0;
                if(hit)return true;
            }
            return false;
        }
        for(Site s:sites(code))switch(s.type){
            case KEYWORD:if(query.contains(s.value))return true;break;
            case REGEX:if(Pattern.compile(s.value).matcher(query).find())return true;break;
            case SUFFIX:if(query.equals(s.value)||query.endsWith("."+s.value))return true;break;
            default:if(query.equals(s.value))return true;
        }
        return false;
    }
    /** The core looks for its lists on the disk and does not see files inside the package. */
    static void unpack(File folder,String config,long updated)throws IOException{
        for(String file:new String[]{IP,SITE}){
            if(!config.contains(file.equals(IP)?"\"geoip:":"\"geosite:"))continue;
            File to=new File(folder,file);
            if(to.isFile()&&to.length()>0&&to.lastModified()>=updated)continue;
            // Several core processes can start at once. Each writes its own copy and moves it into place whole.
            File part=File.createTempFile("geo",".part",folder);
            try{
                try(InputStream in=source.open(file)){Files.copy(in,part.toPath(),StandardCopyOption.REPLACE_EXISTING);}
                Files.move(part.toPath(),to.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
            }finally{part.delete();}
        }
    }
}
