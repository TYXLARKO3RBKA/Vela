package io.vela.client;

import static org.junit.Assert.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,manifest=Config.NONE)
public class Release520Test {
    private static long[] run(int seconds,long down,long up){
        Flow f=new Flow();for(int i=0;i<=seconds;i++)f.add(1000000+i*1000L,down*i,up*i);return f.lately(1000000+seconds*1000L,Chain.WINDOW);
    }
    @Test public void aSilentChainIsToldFromAWorkingOne(){
        assertEquals(true,Chain.silent(run(20,0,500)));
        assertEquals("answers of the local stack are no traffic",true,Chain.silent(run(20,120,600)));
        assertEquals(false,Chain.silent(run(20,9000,600)));
        assertEquals("only names are asked",false,Chain.silent(run(20,150,110)));
    }
    @Test public void withoutEnoughTrafficNothingIsSaid(){
        assertNull(Chain.silent(run(20,0,0)));assertNull(Chain.silent(run(20,0,50)));
        assertNull("too early",Chain.silent(run(8,0,5000)));
        assertNull("a big upload",Chain.silent(run(20,3000,900000)));
        Flow old=new Flow();for(int i=0;i<=20;i++)old.add(i*1000L,0,i*500L);assertNull("old readings",old.lately(60000,Chain.WINDOW));
    }
    @Test public void aLaterFailureIsSeenAndForgotten(){
        Flow f=new Flow();long down=0,up=0,now=0;
        for(int i=0;i<60;i++){f.add(now+=1000,down+=20000,up+=800);}assertEquals(false,Chain.silent(f.lately(now,Chain.WINDOW)));
        for(int i=0;i<35;i++){f.add(now+=1000,down,up+=300);}assertEquals(true,Chain.silent(f.lately(now,Chain.WINDOW)));
        for(int i=0;i<8;i++){f.add(now+=1000,down+=20000,up+=800);}assertEquals(false,Chain.silent(f.lately(now,Chain.WINDOW)));
    }
}
