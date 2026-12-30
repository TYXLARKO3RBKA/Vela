package io.vela.client;

import static org.junit.Assert.*;
import java.net.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowLooper;

/** The way of the ping: HTTPS, TCP or ICMP. */
@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,manifest=Config.NONE)
public class PingTest {
    private App app(){return (App)RuntimeEnvironment.getApplication();}
    private static Profile server(String host,int port)throws Exception{
        return Profile.parse("vless://3b1f7c5a-0000-4000-8000-000000000001@"+host+":"+port+"?type=tcp&security=reality&flow=xtls-rprx-vision&sni=www.example.org&fp=chrome&pbk="+"0".repeat(43)+"&sid=ab12#S"+port);
    }
    private static Vault.Data data(Profile... ps)throws Exception{
        Vault.Data d=new Vault.Data();for(Profile p:ps){Vault.Entry e=new Vault.Entry(p,"","");d.entries.put(e.id,e);if(d.selected.isEmpty())d.selected=e.id;}return d;
    }
    @Test public void readsTheAnswerInEveryLanguage(){
        assertEquals(12,Ping.time("64 bytes from 1.1.1.1: icmp_seq=1 ttl=57 time=12.3 ms\n",false));
        assertEquals(1,Ping.time("64 bytes from ::1: icmp_seq=1 ttl=64 time=0.031 ms",false));
        assertEquals(-1,Ping.time("1 packets transmitted, 0 received, 100% packet loss, time 0ms",false));
        for(String s:new String[]{"Reply from 1.1.1.1: bytes=32 time=12ms TTL=57","Ответ от 1.1.1.1: число байт=32 время=12мс TTL=57","Réponse de 1.1.1.1 : octets=32 temps=12 ms TTL=57","Antwort von 1.1.1.1: Bytes=32 Zeit=12ms TTL=57","Reply from 2606:4700::1: time=12ms \r\n"})
            assertEquals(s,12,Ping.time(s,true));
        assertEquals(1,Ping.time("Reply from ::1: time<1ms ",true));
        for(String s:new String[]{"Request timed out.\r\n Packets: Sent = 1, Received = 0, Lost = 1 (100% loss),","Reply from 10.0.0.1: Destination host unreachable.\r\n Packets: Sent = 1, Received = 1, Lost = 0 (0% loss),","Пакетов: отправлено = 1, получено = 0, потеряно = 1\r\n    (100% потерь)"})
            assertEquals(s,-1,Ping.time(s,true));
    }
    @Test public void tcpMeasuresOnlyAnOpenPort()throws Exception{
        int port;
        try(ServerSocket s=new ServerSocket(0,20,InetAddress.getByName("127.0.0.1"))){port=s.getLocalPort();assertTrue(Ping.run(server("127.0.0.1",port),Ping.TCP,1000,3,()->false)>0);}
        try{Ping.run(server("127.0.0.1",port),Ping.TCP,1000,3,()->false);fail();}catch(java.io.IOException e){assertEquals("Соединение отклонено.",App.probeHint(e));}
    }
    @Test public void aChainAlwaysUsesHttps()throws Exception{
        App a=app();a.data=data(server("a.example.org",443),server("b.example.org",444));
        assertEquals(Ping.HTTPS,Ping.method(a));a.prefs.edit().putInt(Ping.METHOD,Ping.TCP).commit();assertEquals(Ping.TCP,Ping.method(a));
        a.data.hop=new ArrayList<>(a.data.entries.keySet()).get(1);assertEquals(Ping.HTTPS,Ping.method(a));
        a.prefs.edit().putInt(Ping.METHOD,99).commit();assertEquals(Ping.HTTPS,Ping.chosen(a));
    }
    @Test public void theChainOfARunningTunnelCountsAfterTheSecondCode()throws Exception{
        App a=app();a.data=data(server("a.example.org",443),server("b.example.org",444));a.data.hop=new ArrayList<>(a.data.entries.keySet()).get(1);a.state=App.ON;
        a.prefs.edit().putInt(Ping.METHOD,Ping.TCP).commit();assertTrue(Ping.barrier(a).contains("цепочка"));a.decoy(true);assertNotNull(a.live().hop);assertTrue(a.data.hop.isEmpty());assertEquals(Ping.HTTPS,Ping.method(a));
        assertNull("an empty Vela speaks of the hidden chain",Ping.barrier(a));
    }
    @Test public void aStoppedCheckMakesNoFurtherAttempt()throws Exception{
        try(ServerSocket s=new ServerSocket(0,20,InetAddress.getByName("127.0.0.1"))){
            int[] asked={0};Ping.run(server("127.0.0.1",s.getLocalPort()),Ping.TCP,1000,5,()->asked[0]++>=2);
            s.setSoTimeout(200);int came=0;try{while(true){s.accept().close();came++;}}catch(SocketTimeoutException end){}assertEquals(2,came);
        }
    }
    @Test public void aDirectAnswerNeverReachesAutoSelect()throws Exception{
        App a=app();a.state=App.OFF;
        try(ServerSocket s=new ServerSocket(0,20,InetAddress.getByName("127.0.0.1"))){
            a.data=data(server("127.0.0.1",s.getLocalPort()));String id=a.data.selected;a.ping.put(id,777L);
            a.prefs.edit().putInt(Ping.METHOD,Ping.TCP).commit();assertEquals("—",a.delay(id));
            a.check(a.data.entries.values());
            for(int i=0;i<300&&!a.tasks.isEmpty();i++){ShadowLooper.idleMainLooper();Thread.sleep(10);}
            assertTrue(a.quick.get(id)>0);assertEquals(a.quick.get(id),a.shown(id));
            assertEquals(777L,(long)a.ping.get(id));assertTrue(a.quality.samples.isEmpty());assertTrue(a.pingAt.isEmpty());
            a.prefs.edit().putInt(Ping.METHOD,Ping.HTTPS).commit();assertEquals("777 мс",a.delay(id));
        }
    }
    @Test public void udpServersAreKnown()throws Exception{
        assertFalse(Ping.udp(server("a.example.org",443)));
        assertTrue(Ping.udp(Profile.parse("hysteria2://secret@a.example.org:443?sni=a.example.org#H")));
        assertTrue(Ping.udp(Profile.parse("tuic://3b1f7c5a-0000-4000-8000-000000000001:secret@a.example.org:443?sni=a.example.org&alpn=h3#T")));
    }
    @Test public void everythingHasEnglish(){
        for(String[] l:new String[][]{Ping.NAMES,Ping.ABOUT,Ping.WAITS,Ping.COUNTS,{Ping.NO_TOOL,Ping.SILENT}})for(String s:l)assertFalse(s,Lang.english(s).matches("(?s).*[а-яёА-ЯЁ].*"));
    }
}
