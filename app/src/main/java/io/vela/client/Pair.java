package io.vela.client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.*;

/**
 * Hands servers to another device of the same local network. The sender shows a code with its address and 72 random bits.
 * Whoever does not know them gets nothing: first the receiver proves that it knows the code, then the data comes encrypted.
 */
final class Pair implements Closeable {
    private static final String LETTERS="0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    static final int MOST=8*1024*1024,LIFE=300000,TRIES=20;
    private final ServerSocket door;
    final String code;
    private final byte[] secret;
    /** Closing only stops the work. The secret is wiped by the sender itself, when nothing can use it any more. */
    private volatile boolean closed;private volatile Socket active;
    Pair(InetAddress me)throws IOException{
        if(!(me instanceof Inet4Address))throw new IOException();
        door=new ServerSocket(0,2,me);byte[] raw=new byte[15];new SecureRandom().nextBytes(raw);
        System.arraycopy(me.getAddress(),0,raw,0,4);raw[4]=(byte)(door.getLocalPort()>>8);raw[5]=(byte)door.getLocalPort();
        secret=Arrays.copyOfRange(raw,6,15);code=write(raw);
    }
    static String write(byte[] raw){
        StringBuilder s=new StringBuilder();int bits=0,have=0;
        for(byte b:raw){bits=bits<<8|b&255;have+=8;while(have>=5){have-=5;s.append(LETTERS.charAt(bits>>have&31));}}
        for(int i=20;i>0;i-=4)if(i<s.length())s.insert(i,'-');
        return s.toString();
    }
    /** Letters that look alike are read as the same one. Null when this is no code. */
    static byte[] read(String text){
        String s=text.toUpperCase(java.util.Locale.ROOT).replaceAll("[\\s-]","").replace('O','0').replace('I','1').replace('L','1');
        if(s.length()!=24)return null;
        byte[] raw=new byte[15];int bits=0,have=0,at=0;
        for(int i=0;i<24;i++){int v=LETTERS.indexOf(s.charAt(i));if(v<0)return null;bits=bits<<5|v;have+=5;if(have>=8){have-=8;raw[at++]=(byte)(bits>>have);}}
        return raw;
    }
    private static byte[] mac(byte[] secret,String what)throws GeneralSecurityException{
        Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(secret,"HmacSHA256"));return m.doFinal(("vela pair 1 "+what).getBytes(StandardCharsets.US_ASCII));
    }
    private static byte[] crypt(int mode,byte[] secret,byte[] iv,byte[] data)throws GeneralSecurityException{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(mode,new SecretKeySpec(mac(secret,"key"),"AES"),new GCMParameterSpec(128,iv));return c.doFinal(data);
    }
    /** Waits for one receiver that knows the code. Others are turned away. */
    void send(byte[] data)throws Exception{
        long end=System.nanoTime()+LIFE*1000000L;
        try{
            for(int n=0;n<TRIES;n++){
                long left=(end-System.nanoTime())/1000000;if(left<=0)break;door.setSoTimeout((int)left);
                try(Socket s=door.accept()){
                    active=s;alive();
                    s.setSoTimeout(6000);DataInputStream in=new DataInputStream(s.getInputStream());byte[] hello=new byte[32];
                    try{in.readFully(hello);}catch(IOException gone){continue;}
                    alive();if(!MessageDigest.isEqual(hello,mac(secret,"hello")))continue;
                    byte[] iv=new byte[12];new SecureRandom().nextBytes(iv);byte[] sealed=crypt(Cipher.ENCRYPT_MODE,secret,iv,data);
                    DataOutputStream out=new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
                    alive();out.writeInt(sealed.length);out.write(iv);out.write(sealed);out.flush();
                    byte[] done=new byte[32];try{in.readFully(done);}catch(IOException gone){continue;}
                    if(MessageDigest.isEqual(done,mac(secret,"done")))return;
                }
            }
            throw new IOException("time");
        }finally{close();Arrays.fill(data,(byte)0);Arrays.fill(secret,(byte)0);}
    }
    private void alive()throws IOException{if(closed)throw new IOException("closed");}
    static byte[] receive(byte[] code)throws Exception{
        byte[] secret=Arrays.copyOfRange(code,6,15);InetAddress there=InetAddress.getByAddress(Arrays.copyOf(code,4));
        // The code comes from a person, so it must not lead out of the local network.
        if(!there.isSiteLocalAddress()&&!there.isLoopbackAddress())throw new IOException("address");
        try(Socket s=new Socket(Proxy.NO_PROXY)){
            s.connect(new InetSocketAddress(there,(code[4]&255)<<8|code[5]&255),6000);s.setSoTimeout(15000);
            s.getOutputStream().write(mac(secret,"hello"));s.getOutputStream().flush();
            DataInputStream in=new DataInputStream(new BufferedInputStream(s.getInputStream()));int n=in.readInt();if(n<17||n>MOST)throw new IOException("size");
            byte[] iv=new byte[12],sealed=new byte[n];in.readFully(iv);in.readFully(sealed);
            byte[] plain=crypt(Cipher.DECRYPT_MODE,secret,iv,sealed);
            s.getOutputStream().write(mac(secret,"done"));s.getOutputStream().flush();return plain;
        }
    }
    @Override public void close(){
        closed=true;try{door.close();}catch(IOException e){}
        Socket s=active;if(s!=null)try{s.close();}catch(IOException e){}
    }
}
