package io.vela.client;

import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** A small part of D-Bus: enough for an icon in the panel. Only the bus of this user, only over a local socket. */
final class Bus implements Closeable {
    static final int CALL=1,ANSWER=2,ERROR=3,SIGNAL=4;
    /** A value together with its signature. */
    record Any(String sign,Object value){}
    static final class Message {
        int type,serial,reply;String path="",iface="",member="",sender="",dest="",sign="";Object[] args={};
    }
    interface Handler {Object[] call(Message m)throws Exception;}
    private final SocketChannel link;private final InputStream in;private int serial;
    volatile String name="";

    static Path address(){
        String all=System.getenv("DBUS_SESSION_BUS_ADDRESS");
        if(all!=null)for(String one:all.split(";"))if(one.startsWith("unix:"))for(String part:one.substring(5).split(","))
            if(part.startsWith("path="))return Path.of(URLDecoder.decode(part.substring(5).replace("+","%2B"),StandardCharsets.UTF_8));
        String run=System.getenv("XDG_RUNTIME_DIR");Path usual=run==null?null:Path.of(run,"bus");
        return usual!=null&&Files.exists(usual)?usual:null;
    }
    Bus(Path to)throws IOException{
        link=SocketChannel.open(StandardProtocolFamily.UNIX);
        try{
            link.connect(UnixDomainSocketAddress.of(to));in=new BufferedInputStream(Channels.newInputStream(link));
            Object uid=Files.getAttribute(owner(),"unix:uid");StringBuilder hex=new StringBuilder();for(byte b:uid.toString().getBytes(StandardCharsets.US_ASCII))hex.append(String.format("%02x",b));
            raw(("\0AUTH EXTERNAL "+hex+"\r\n").getBytes(StandardCharsets.US_ASCII));
            StringBuilder s=new StringBuilder();for(int c;(c=in.read())!='\n';){if(c<0||s.length()>500)throw new IOException();s.append((char)c);}
            if(!s.toString().startsWith("OK "))throw new IOException("auth");
            raw("BEGIN\r\n".getBytes(StandardCharsets.US_ASCII));
        }catch(IOException|RuntimeException e){link.close();throw e;}
    }
    /** A folder that surely belongs to this user tells the number of the user. */
    private static Path owner(){return android.content.Context.home.toPath();}
    private void raw(byte[] b)throws IOException{ByteBuffer x=ByteBuffer.wrap(b);while(x.hasRemaining())link.write(x);}

    // ---- Writing ---------------------------------------------------------------
    static int size(char c){return "xtd({".indexOf(c)>=0?8:"iuahsob".indexOf(c)>=0?4:"nq".indexOf(c)>=0?2:1;}
    /** End of the first complete type that begins at i. */
    static int end(String s,int i){
        char c=s.charAt(i);if(c=='a')return end(s,i+1);
        if(c=='('||c=='{'){char close=c=='('?')':'}';for(i++;s.charAt(i)!=close;)i=end(s,i);}
        return i+1;
    }
    static final class Out {
        final ByteArrayOutputStream b=new ByteArrayOutputStream();
        void align(int n){while(b.size()%n!=0)b.write(0);}
        void u32(long v){align(4);for(int i=0;i<4;i++)b.write((int)(v>>8*i));}
        void all(String sign,Object... v){int i=0,k=0;while(i<sign.length()){int e=end(sign,i);one(sign.substring(i,e),v[k++]);i=e;}}
        void one(String t,Object v){
            switch(t.charAt(0)){
                case 'y':b.write(((Number)v).intValue());break;
                case 'b':u32((Boolean)v?1:0);break;
                case 'i':case 'u':u32(((Number)v).longValue());break;
                case 's':case 'o':{byte[] x=v.toString().getBytes(StandardCharsets.UTF_8);u32(x.length);b.writeBytes(x);b.write(0);break;}
                case 'g':{byte[] x=v.toString().getBytes(StandardCharsets.US_ASCII);b.write(x.length);b.writeBytes(x);b.write(0);break;}
                case 'v':{Any a=(Any)v;one("g",a.sign());one(a.sign(),a.value());break;}
                case '(':case '{':align(8);all(t.substring(1,t.length()-1),(Object[])v);break;
                case 'a':{
                    String e=t.substring(1);Out body=new Out();u32(0);int at=b.size()-4;align(size(e.charAt(0)));int start=b.size();
                    body.b.writeBytes(new byte[start%8]);int skip=start%8;
                    if(v instanceof byte[])body.b.writeBytes((byte[])v);
                    else if(v instanceof Map)for(Map.Entry<?,?> x:((Map<?,?>)v).entrySet())body.one(e,new Object[]{x.getKey(),x.getValue()});
                    else for(Object x:(List<?>)v)body.one(e,x);
                    byte[] got=body.b.toByteArray();int len=got.length-skip;b.write(got,skip,len);
                    byte[] now=b.toByteArray();for(int i=0;i<4;i++)now[at+i]=(byte)(len>>8*i);b.reset();b.writeBytes(now);break;
                }
                default:throw new IllegalArgumentException(t);
            }
        }
    }
    static byte[] pack(int type,int flags,int serial,int reply,String dest,String path,String iface,String member,String error,String sign,Object... args){
        Out body=new Out();body.all(sign,args);List<Object> fields=new ArrayList<>();
        if(path!=null)fields.add(new Object[]{1,new Any("o",path)});
        if(iface!=null)fields.add(new Object[]{2,new Any("s",iface)});
        if(member!=null)fields.add(new Object[]{3,new Any("s",member)});
        if(error!=null)fields.add(new Object[]{4,new Any("s",error)});
        if(reply!=0)fields.add(new Object[]{5,new Any("u",reply)});
        if(dest!=null)fields.add(new Object[]{6,new Any("s",dest)});
        if(!sign.isEmpty())fields.add(new Object[]{8,new Any("g",sign)});
        Out o=new Out();o.b.write('l');o.b.write(type);o.b.write(flags);o.b.write(1);o.u32(body.b.size());o.u32(serial);o.one("a(yv)",fields);o.align(8);o.b.writeBytes(body.b.toByteArray());
        return o.b.toByteArray();
    }
    private synchronized int send(int type,int reply,String dest,String path,String iface,String member,String error,String sign,Object... args)throws IOException{
        int n=++serial;raw(pack(type,type==CALL?0:1,n,reply,dest,path,iface,member,error,sign,args));return n;
    }
    int call(String dest,String path,String iface,String member,String sign,Object... args)throws IOException{return send(CALL,0,dest,path,iface,member,null,sign,args);}
    void signal(String path,String iface,String member,String sign,Object... args)throws IOException{send(SIGNAL,0,null,path,iface,member,null,sign,args);}

    // ---- Reading ---------------------------------------------------------------
    static final class In {
        final ByteBuffer b;int depth;
        In(byte[] x){b=ByteBuffer.wrap(x).order(ByteOrder.LITTLE_ENDIAN);}
        void align(int n){b.position((b.position()+n-1)/n*n);}
        int len(){align(4);int n=b.getInt();if(n<0||n>b.remaining())throw new BufferUnderflowException();return n;}
        Object[] all(String sign){List<Object> r=new ArrayList<>();for(int i=0;i<sign.length();){int e=end(sign,i);r.add(one(sign.substring(i,e)));i=e;}return r.toArray();}
        String text(int n){byte[] x=new byte[n];b.get(x);b.get();return new String(x,StandardCharsets.UTF_8);}
        Object one(String t){
            if(++depth>40)throw new IllegalArgumentException();
            try{switch(t.charAt(0)){
                case 'y':return b.get()&255;
                case 'n':align(2);return (int)b.getShort();
                case 'q':align(2);return b.getShort()&0xffff;
                case 'b':align(4);return b.getInt()!=0;
                case 'i':case 'h':align(4);return b.getInt();
                case 'u':align(4);return b.getInt()&0xffffffffL;
                case 'x':case 't':align(8);return b.getLong();
                case 'd':align(8);return b.getDouble();
                case 's':case 'o':return text(len());
                case 'g':return text(b.get()&255);
                case 'v':{String s=text(b.get()&255);return new Any(s,one(s));}
                case '(':case '{':align(8);return all(t.substring(1,t.length()-1));
                case 'a':{int n=len();align(size(t.charAt(1)));int stop=b.position()+n;List<Object> r=new ArrayList<>();while(b.position()<stop)r.add(one(t.substring(1)));return r;}
                default:throw new IllegalArgumentException(t);
            }}finally{depth--;}
        }
    }
    static Message unpack(byte[] head,byte[] rest){
        byte[] all=Arrays.copyOf(head,head.length+rest.length);System.arraycopy(rest,0,all,head.length,rest.length);
        In r=new In(all);Message m=new Message();m.type=all[1];r.b.position(8);m.serial=r.b.getInt();
        for(Object f:(List<?>)r.one("a(yv)")){
            Object[] p=(Object[])f;Object v=((Any)p[1]).value();
            switch((Integer)p[0]){case 1:m.path=(String)v;break;case 2:m.iface=(String)v;break;case 3:m.member=(String)v;break;case 5:m.reply=((Long)v).intValue();break;case 6:m.dest=(String)v;break;case 7:m.sender=(String)v;break;case 8:m.sign=(String)v;break;default:}
        }
        r.align(8);m.args=r.all(m.sign);return m;
    }
    Message read()throws IOException{
        byte[] head=in.readNBytes(16);if(head.length<16||head[0]!='l')throw new EOFException();
        ByteBuffer h=ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);long body=h.getInt(4)&0xffffffffL,fields=h.getInt(12)&0xffffffffL,n=(fields+7)/8*8+body;
        if(n>1<<20)throw new IOException("size");
        byte[] rest=in.readNBytes((int)n);if(rest.length<n)throw new EOFException();
        try{return unpack(head,rest);}catch(RuntimeException e){return new Message();}
    }
    /** Answers calls until the bus goes away. A handler returns {signature, values…} or null when it does not know the call. */
    void serve(Handler h)throws IOException{
        int hello=call("org.freedesktop.DBus","/org/freedesktop/DBus","org.freedesktop.DBus","Hello","");
        while(true){
            Message m=read();
            if(m.type==ANSWER&&m.reply==hello){name=(String)m.args[0];m.type=0;m.member="ready";try{h.call(m);}catch(Exception e){throw new IOException(e);}continue;}
            if(m.type==SIGNAL){try{h.call(m);}catch(Exception e){}continue;}
            if(m.type!=CALL)continue;
            Object[] r=null;try{r=h.call(m);}catch(Exception e){}
            if(r==null)send(ERROR,m.serial,m.sender,null,null,null,"org.freedesktop.DBus.Error.UnknownMethod","s","Unknown");
            else send(ANSWER,m.serial,m.sender,null,null,null,null,(String)r[0],Arrays.copyOfRange(r,1,r.length));
        }
    }
    @Override public void close(){try{link.close();}catch(IOException e){}}
}
