package io.vela.client;

import java.io.IOException;
import java.security.*;
import java.util.*;
import static io.vela.client.Profile.*;

/**
 * AmneziaWG 1.0 to 3.1. The tunnel is ordinary WireGuard. This class only changes how its packets look:
 * other type numbers, random bytes in front, a masked header and decoys before a handshake.
 */
final class Awg {
    /** Both sides must agree on the first line. The rest is chosen by each side alone. */
    static final String SHARED="s[1-4]|h[1-4]|headerprotectionkey|randomtrailers",
        LOCAL="jc|jmin|jmax|i[1-5]|j[1-3]|itime|contentpaddingaddition|rekeyaftertime|rekeytimeout|rejectaftertime|keepalivetimeout|maxhandshakeattempts|disablecookies",
        KEYS=SHARED+"|"+LOCAL;
    static final int LONGEST=1280,TAIL=500;
    private static final int INIT=148,REPLY=92,COOKIE=64,DATA=32;
    final int count,small,large;
    final int[] pad=new int[4];
    final long[] low={1,2,3,4},high={1,2,3,4};
    final List<Object[][]> decoys=new ArrayList<>();
    final byte[] mask;
    final boolean trailers;
    final String version;
    byte[] secret,server;

    private static boolean off(String v){return v==null||v.trim().matches("(?i)|\\(?off\\)?|0|0-0|false|no");}
    private static int number(Map<String,String> p,String key,int max)throws Problem{
        String v=p.get(key);
        if(off(v))return 0;
        need(v.trim().matches("[0-9]{1,5}")&&Integer.parseInt(v.trim())<=max,"Проверь "+key.toUpperCase(Locale.ROOT)+" в AmneziaWG");
        return Integer.parseInt(v.trim());
    }
    /** Null when every option is at its default, because that is plain WireGuard. */
    static Awg read(Map<String,String> p)throws Exception{
        Awg a=new Awg(p);
        return a.count==0&&a.decoys.isEmpty()&&a.mask==null&&!a.trailers&&Arrays.equals(a.pad,new int[4])
            &&Arrays.equals(a.low,new long[]{1,2,3,4})&&Arrays.equals(a.high,a.low)?null:a;
    }
    private Awg(Map<String,String> p)throws Exception{
        count=number(p,"jc",128);
        int from=number(p,"jmin",LONGEST),to=number(p,"jmax",LONGEST);
        need(from<=to||count==0,"Проверь Jmin и Jmax в AmneziaWG");
        small=from;large=to;
        boolean ranges=false;
        for(int i=0;i<4;i++){
            pad[i]=number(p,"s"+(i+1),i==3?128:i==2?LONGEST:i==1?1188:1132);
            String v=p.get("h"+(i+1));
            if(off(v))continue;
            v=v.replace(" ","");
            need(v.matches("[0-9]{1,10}(-[0-9]{1,10})?"),"Проверь H"+(i+1)+" в AmneziaWG");
            low[i]=Long.parseLong(before(v,"-"));high[i]=v.contains("-")?Long.parseLong(after(v,"-")):low[i];
            need(low[i]<=high[i]&&high[i]<=0xffffffffL,"Проверь H"+(i+1)+" в AmneziaWG");
            ranges|=low[i]<high[i];
        }
        for(int i=0;i<4;i++)for(int k=0;k<i;k++)
            need(low[i]>high[k]||high[i]<low[k],"Диапазоны H1–H4 в AmneziaWG пересекаются");
        for(int i=1;i<=5;i++)if(!off(p.get("i"+i)))decoys.add(chain(p.get("i"+i)));
        String key=p.get("headerprotectionkey");
        byte[] raw=null;
        if(!off(key)){
            try{raw=Base64.getDecoder().decode(key.trim().replace('-','+').replace('_','/'));}catch(IllegalArgumentException bad){}
            need(raw!=null&&raw.length==32,"Проверь HeaderProtectionKey в AmneziaWG");
            for(int n:pad)need(n>=12,"Для HeaderProtectionKey нужны S1–S4 не меньше 12");
        }
        mask=raw;trailers=!off(p.get("randomtrailers"));
        boolean three=raw!=null;
        for(String name:new String[]{"contentpaddingaddition","rekeyaftertime","rekeytimeout","rejectaftertime","keepalivetimeout","maxhandshakeattempts"})three|=!off(p.get(name));
        version=trailers||!off(p.get("disablecookies"))?"3.1":three?"3.0":ranges||pad[2]>0||pad[3]>0?"2.0":decoys.isEmpty()?"1.0":"1.5";
    }
    /** Tags of a decoy packet. Unknown tags are an error, as in the original client. */
    private static Object[][] chain(String text)throws Problem{
        String wrong="Проверь I1–I5 в AmneziaWG";
        List<Object[]> tags=new ArrayList<>();
        int size=0;
        for(String rest=text.trim();!rest.isEmpty();){
            int end=rest.indexOf('>');
            need(rest.startsWith("<")&&end>1&&tags.size()<64,wrong);
            String[] tag=rest.substring(1,end).trim().split("\\s+",2);
            String value=tag.length>1?tag[1].trim():"";
            rest=rest.substring(end+1).trim();
            if(tag[0].equals("b")){
                need(value.matches("0x([0-9a-fA-F]{2}){1,1400}"),wrong);
                byte[] raw=new byte[value.length()/2-1];
                for(int i=0;i<raw.length;i++)raw[i]=(byte)Integer.parseInt(value.substring(2+i*2,4+i*2),16);
                tags.add(new Object[]{"b",raw});size+=raw.length;
            }else if(tag[0].matches("r|rd|rc")){
                need(value.matches("[0-9]{1,4}")&&Integer.parseInt(value)<=1000,wrong);
                tags.add(new Object[]{tag[0],new byte[Integer.parseInt(value)]});size+=Integer.parseInt(value);
            }else{
                need(tag[0].matches("t|c")&&value.isEmpty(),wrong);
                tags.add(new Object[]{tag[0],new byte[4]});size+=4;
            }
        }
        need(size>0&&size<=1400,wrong);
        return tags.toArray(new Object[0][]);
    }

    interface Out{void packet(byte[] data,int off,int len)throws IOException;}

    /** Packet conversion of one connection. */
    final class Session {
        private final SecureRandom random=new SecureRandom();
        private final byte[] toServer=key("mac1----",server),toDevice=key("mac1----",Crypt.publicKey(secret)),jar=key("cookie--",server);
        private byte[] lastMac,cookie;
        private long baked;
        private int counter=random.nextInt();
        int length;
        private byte[] key(String label,byte[] pub){
            byte[] all=Arrays.copyOf(label.getBytes(java.nio.charset.StandardCharsets.US_ASCII),40);
            System.arraycopy(pub,0,all,8,32);
            return Crypt.blake2s(new byte[0],all,0,40,32);
        }
        private boolean signed(byte[] mac,byte[] b,int off,int size){
            return MessageDigest.isEqual(Crypt.blake2s(mac,b,off,size-32,16),Arrays.copyOfRange(b,off+size-32,off+size-16));
        }
        private int type(int kind){
            long span=high[kind]-low[kind]+1;
            return (int)(low[kind]+(span==1?0:Long.remainderUnsigned(random.nextLong(),span)));
        }
        private boolean known(int kind,int value){long v=value&0xffffffffL;return v>=low[kind]&&v<=high[kind];}
        private void fill(byte[] b,int off,int len){
            if(len<=0)return;
            byte[] r=new byte[len];random.nextBytes(r);System.arraycopy(r,0,b,off,len);
        }
        private byte[] decoy(Object[][] tags){
            int size=0;for(Object[] t:tags)size+=((byte[])t[1]).length;
            byte[] out=new byte[size];int at=0;
            for(Object[] t:tags){
                byte[] v=(byte[])t[1];
                switch((String)t[0]){
                    case "b":System.arraycopy(v,0,out,at,v.length);break;
                    case "r":fill(out,at,v.length);break;
                    case "rd":for(int i=0;i<v.length;i++)out[at+i]=(byte)('0'+random.nextInt(10));break;
                    case "rc":for(int i=0;i<v.length;i++){int n=random.nextInt(52);out[at+i]=(byte)(n<26?'a'+n:'A'+n-26);}break;
                    default:
                        int n=t[0].equals("t")?(int)(System.currentTimeMillis()/1000):counter++;
                        for(int i=0;i<4;i++)out[at+i]=(byte)(n>>>24-i*8);
                }
                at+=v.length;
            }
            return out;
        }
        /** True for a handshake start made by our own WireGuard client: only it knows both keys. */
        boolean opens(byte[] b,int off,int n){return n==INIT&&Crypt.le32(b,off)==1&&signed(toServer,b,off,INIT);}
        /** Needs LONGEST free bytes before off and TAIL after the packet. */
        void send(byte[] b,int off,int n,Out out)throws IOException{
            if(n<DATA)return;
            int kind=Crypt.le32(b,off)-1,end=n;
            if(kind==0||kind==1){
                int size=kind==0?INIT:REPLY;
                if(n!=size||!signed(toServer,b,off,size))return;
                Crypt.le32(b,off,type(kind));
                byte[] mac=Crypt.blake2s(toServer,b,off,size-32,16);
                System.arraycopy(mac,0,b,off+size-32,16);
                synchronized(this){
                    lastMac=mac;
                    boolean fresh=cookie!=null&&System.nanoTime()-baked<120000000000L;
                    System.arraycopy(fresh?Crypt.blake2s(cookie,b,off,size-16,16):new byte[16],0,b,off+size-16,16);
                }
                if(kind==0){
                    for(Object[][] tags:decoys){byte[] d=decoy(tags);out.packet(d,0,d.length);}
                    for(int i=0;i<count;i++){
                        byte[] junk=new byte[small+random.nextInt(large-small+1)];
                        if(junk.length>0){random.nextBytes(junk);out.packet(junk,0,junk.length);}
                    }
                }
                if(trailers)end+=random.nextInt(Math.max(1,Math.min(TAIL,LONGEST-size-pad[kind])));
                fill(b,off+n,end-n);
            }else if(kind==3)Crypt.le32(b,off,type(3));
            // A cookie of this device would be bound to a signature that the server never made.
            else return;
            int gap=pad[kind];
            fill(b,off-gap,gap);
            if(mask!=null)Crypt.chacha(mask,0,b,off-gap,b,off,kind==3?16:n);
            out.packet(b,off-gap,gap+end);
        }
        /** Offset of the WireGuard packet inside b, or -1. The size is in {@link #length}. */
        int receive(byte[] b,int off,int n){
            int[] sizes={INIT,REPLY,COOKIE};
            for(int kind=0;kind<3;kind++){
                int gap=pad[kind],size=sizes[kind],at=off+gap;
                if(trailers?n<gap+size:n!=gap+size)continue;
                byte[] m=Arrays.copyOfRange(b,at,at+size);
                if(mask!=null)Crypt.chacha(mask,0,b,off,m,0,size);
                if(!known(kind,Crypt.le32(m,0)))continue;
                if(kind==2){
                    synchronized(this){
                        byte[] open=lastMac==null?null:Crypt.openCookie(jar,Arrays.copyOfRange(m,8,32),Arrays.copyOfRange(m,32,64),lastMac);
                        if(open==null)continue;
                        cookie=open;baked=System.nanoTime();
                    }
                    return -1; // Used for the next handshake. The client could not verify it.
                }
                if(!signed(toDevice,m,0,size))continue;
                Crypt.le32(m,0,kind+1);
                System.arraycopy(Crypt.blake2s(toDevice,m,0,size-32,16),0,m,size-32,16);
                Arrays.fill(m,size-16,size,(byte)0);
                System.arraycopy(m,0,b,at,size);
                length=size;return at;
            }
            int gap=pad[3];
            // Some versions send an empty packet without the random bytes in front.
            if(n==DATA&&gap>0&&mask==null&&known(3,Crypt.le32(b,off)))gap=0;
            if(n<gap+DATA)return -1;
            int at=off+gap;
            if(mask!=null)Crypt.chacha(mask,0,b,off,b,at,16);
            if(!known(3,Crypt.le32(b,at)))return -1;
            Crypt.le32(b,at,4);length=n-gap;
            return at;
        }
    }
}
