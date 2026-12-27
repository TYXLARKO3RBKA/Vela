package io.vela.client;
import libv2ray.*;
import android.os.ParcelFileDescriptor;
import java.nio.*;
import java.util.concurrent.*;
import java.io.*;
public class EngineTest {
 public static void main(String[] args) throws Exception {
   System.out.println("Starting engine test");
   Profile p=Profile.parse("ss://aes-256-gcm:demo-only-local@127.0.0.1:18765#Vela");
   Libv2ray.initCoreEnv("/data/local/tmp","");
   System.out.println(Libv2ray.checkVersionX());
   CoreController c=Libv2ray.newCoreController(new CoreCallbackHandler(){
    public long onEmitStatus(long k,String s){System.out.println("Status "+s);return 0;}
    public long startup(){return 0;} public long shutdown(){return 0;}
   });
   ParcelFileDescriptor[] fds=ParcelFileDescriptor.createSocketPair();
   c.startLoop(p.config.replace("\"loglevel\":\"none\"","\"loglevel\":\"debug\""),fds[0].getFd());
   if(!c.getIsRunning())throw new AssertionError();
   try{
    byte[] data="vela-ping".getBytes("UTF-8");
    byte[] pkt=new byte[28+data.length];
    ByteBuffer b=ByteBuffer.wrap(pkt).order(ByteOrder.BIG_ENDIAN);
    b.putShort((short)0x4500).putShort((short)pkt.length).putInt(0).putShort((short)0x4011).putShort((short)0);
    b.putInt(0xac1dcb01).putInt(0xc0000201);
    int sum=0;for(int n=0;n<20;n+=2)sum+=(b.getShort(n)&0xffff);
    while(sum>65535)sum=(sum&0xffff)+(sum>>>16);
    b.putShort(10,(short)~sum);
    b.putShort((short)49300).putShort((short)8080).putShort((short)(8+data.length)).putShort((short)0).put(data);
    new FileOutputStream(fds[1].getFileDescriptor()).write(pkt);
    System.out.println("Test packet sent");
    ExecutorService pool=Executors.newSingleThreadExecutor();
    try{
       String got=pool.submit(()->{byte[] buffer=new byte[1400];int n=new FileInputStream(fds[1].getFileDescriptor()).read(buffer);return new String(buffer,28,n-28,"UTF-8");}).get(24,TimeUnit.SECONDS);
       System.out.println("Inbound result "+got);
    }catch(Exception e){e.printStackTrace();}finally{pool.shutdownNow();}
    String test="http://192.0.2.1:8080/health";
    System.out.println("Active route: "+c.measureDelay(test)+" ms");
    System.out.println("Traffic: "+c.queryAllOutboundTrafficStats());
    System.out.println("Standalone: "+Libv2ray.measureOutboundDelay(p.config,test)+" ms");
   } finally {c.stopLoop(); fds[0].close();fds[1].close();}
   System.out.println("DONE"); System.exit(0);
 }
}
