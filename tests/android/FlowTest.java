package io.vela.client;

import org.junit.Test;
import static org.junit.Assert.*;

/** The speed graph after another app was on the screen. */
public class FlowTest {
    private final long[][] s=new long[2][50];
    @Test public void remembersTrafficOfTheTimeInAnotherApp(){
        Flow f=new Flow();f.add(100000,0,0);f.add(110000,10_000_000,500_000);f.add(120000,30_000_000,500_000);f.add(121000,30_000_000,500_000);
        f.fill(s,121000);
        assertEquals("Nothing now",0,s[0][49]);assertEquals(2_000_000,s[0][48]);assertEquals(2_000_000,s[0][39]);
        assertEquals("Not one tall spike",1_000_000,s[0][38]);assertEquals(50_000,s[1][30]);assertEquals(0,s[0][28]);assertEquals(0,s[0][0]);
    }
    @Test public void lastSpeedHoldsOnlyUntilTheNextReading(){
        Flow f=new Flow();f.add(1000,0,0);f.fill(s,1000);assertEquals(0,s[0][49]);
        f.add(2000,4096,10);f.fill(s,2900);assertEquals(4096,s[0][49]);
        f.fill(s,9000);assertEquals("Readings stopped",0,s[0][49]);assertEquals(4096,s[0][42]);
    }
    @Test public void newSessionStartsClean(){
        Flow f=new Flow();f.add(1000,0,0);f.add(2000,9000,900);f.add(3000,100,1);f.fill(s,3000);
        for(long v:s[0])assertEquals(0,v);
        for(int i=0;i<300;i++)f.add(4000+i*1000,100+i*7L,1);
        f.fill(s,303000);for(long v:s[0])assertEquals(7,v);
    }
}
