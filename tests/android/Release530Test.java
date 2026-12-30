package io.vela.client;

import static org.junit.Assert.*;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.View;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Release530Test {
    private App app(){return (App)RuntimeEnvironment.getApplication();}
    private static String link(int i){return "vless://3b1f7c5a-0000-4000-8000-00000000000"+i+"@s"+i+".example.org:443?type=tcp&security=reality&flow=xtls-rprx-vision&sni=www.example.org&fp=chrome&pbk="+"0".repeat(43)+"&sid=ab12#S"+i;}
    private static Vault.Data data(int n)throws Exception{
        Vault.Data d=new Vault.Data();for(int i=1;i<=n;i++){Vault.Entry e=new Vault.Entry(Profile.parse(link(i)),"","");d.entries.put(e.id,e);if(i==1)d.selected=e.id;}return d;
    }
    @Test public void codesOpenTheRightVelaAndSlowDownGuessing()throws Exception{
        SharedPreferences p=app().prefs;assertFalse(Pin.on(p));assertFalse(Pin.save(p,"1234","1234"));assertFalse(Pin.save(p,"123","4567"));assertFalse(Pin.save(p,"12a4","4567"));
        assertTrue(Pin.save(p,"1234","4567"));assertTrue(Pin.on(p));assertFalse(p.getAll().toString().contains("1234"));
        assertEquals(Pin.OPEN,Pin.check(p,"1234",0,1));assertEquals(Pin.EMPTY,Pin.check(p,"4567",0,1));
        for(int i=0;i<Pin.FREE-1;i++)assertEquals(Pin.WRONG,Pin.check(p,"0000",1000,1));
        assertEquals(Pin.EMPTY,Pin.check(p,"4567",1000,1));assertEquals("the second code must not reset the count",Pin.FREE-1,p.getInt(Pin.MISSES,0));Pin.check(p,"0000",1000,1);
        assertEquals(30,Pin.wait(p,1000,1));assertEquals("the right code waits too",Pin.WRONG,Pin.check(p,"1234",5000,1));
        assertEquals("a restart begins the pause again",30,Pin.wait(p,20000,2));assertEquals(20,Pin.wait(p,30000,2));assertEquals(Pin.OPEN,Pin.check(p,"1234",50001,2));assertEquals(0,Pin.wait(p,50001,2));assertTrue(Pin.remove(p));
    }
    @Test public void theEmptyVelaNeverTouchesTheFile()throws Exception{
        // The key store of the phone is missing here, so any touch of the real vault would throw.
        App a=app();a.vault.decoy=true;assertTrue(a.vault.load().entries.isEmpty());a.vault.save(data(2));assertTrue(a.vault.load().entries.isEmpty());a.vault.decoy=false;
        try{a.vault.save(data(2));fail();}catch(java.security.GeneralSecurityException real){}
    }
    @Test public void habitsBelongToATimeAndANetwork()throws Exception{
        Habit h=new Habit(app().prefs);List<Vault.Entry> all=new ArrayList<>(data(3).entries.values());Vault.Entry one=all.get(0),two=all.get(1),three=all.get(2);
        for(int i=0;i<2;i++)h.add(two.id,40,20,"w");assertSame("too little is known",one,h.best(all,one,20,"w"));
        for(int i=0;i<4;i++){h.add(one.id,200,20,"w");h.add(two.id,40,20,"w");h.add(three.id,i%2==0?20:-1,20,"w");}
        assertSame("fast and steady wins over fast and broken",two,h.best(all,one,21,"w"));assertSame(one,h.best(all,one,9,"w"));assertSame(one,h.best(all,one,20,"c"));
        for(int i=0;i<30;i++)h.add(one.id,45,20,"w");assertSame("a small gain is not worth a change",one,h.best(all,one,20,"w"));
        assertEquals(h.score(two.id,20,"w"),new Habit(app().prefs).score(two.id,20,"w"));String kept=app().prefs.getString(Habit.KEY,"");assertFalse(kept.contains("example"));assertFalse(kept.contains(two.id));
        h.clear();assertEquals(0,new Habit(app().prefs).count());
    }
    @Test public void daysAreCountedOnceAndOpenThings(){
        SharedPreferences p=app().prefs;assertEquals(1,Voyage.sail(p,100));assertEquals(0,Voyage.sail(p,100));assertEquals(0,Voyage.sail(p,90));assertEquals(2,Voyage.sail(p,105));
        assertEquals("Цилиндр",Voyage.gift(3));assertNull(Voyage.gift(4));assertEquals(3,Voyage.next(2));assertEquals(0,Voyage.next(60));
        assertEquals(Mate.WEARS.length,Voyage.HAT.length);assertEquals(Voyage.BOATS.length,Voyage.BOATING.length);assertEquals(Voyage.PLACES.length,Voyage.SIGHT.length);
        for(int i=0;i<6;i++)assertTrue("old hats stay open",Voyage.open(Voyage.HAT,i,0));assertFalse(Voyage.open(Voyage.HAT,8,29));
    }
    @Test public void everyPlaceAndBoatIsDrawn(){
        Mate m=new Mate(new Art(RuntimeEnvironment.getApplication(),app()));m.measure(View.MeasureSpec.makeMeasureSpec(700,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(160,View.MeasureSpec.EXACTLY));m.layout(0,0,700,160);
        Set<Integer> looks=new HashSet<>();
        for(int i=0;i<4;i++){m.world(i,i);m.show(App.ON);Bitmap b=Bitmap.createBitmap(700,160,Bitmap.Config.ARGB_8888);m.draw(new Canvas(b));int[] d=new int[700*160];b.getPixels(d,0,700,0,0,700,160);looks.add(Arrays.hashCode(d));}
        assertEquals(4,looks.size());
    }
    @Test public void leaksAreToldPlainly(){
        Leaks l=new Leaks();assertEquals(Leaks.BAD,l.judge(true,true).get(0).state);
        l.tunnel=Leaks.Seen.read("fl=1\nip=203.0.113.5\nloc=FI\n");assertEquals("203.0.113.5 · FI",l.tunnel.text());l.usual=Leaks.Seen.read("ip=203.0.113.5\nloc=FI");
        assertTrue(l.judge(true,true).stream().noneMatch(x->x.state==Leaks.BAD));
        l.six=Leaks.Seen.read("ip=2001:db8::1\nloc=RU");assertEquals(1,l.judge(true,true).stream().filter(x->x.state==Leaks.BAD).count());l.six=null;
        l.usual=Leaks.Seen.read("ip=198.51.100.7\nloc=RU");assertEquals(1,l.judge(true,true).stream().filter(x->x.state==Leaks.BAD).count());
        assertTrue("on Android the usual address is the real one",l.judge(false,true).stream().noneMatch(x->x.state==Leaks.BAD));l.usual=l.tunnel;assertEquals(Leaks.BAD,l.judge(false,true).get(1).state);
        assertEquals(Leaks.UNKNOWN,l.judge(true,false).get(1).state);assertNull(Leaks.Seen.read("ip=<b>\n"));
    }
    @Test public void entriesForAChainAreOnePerHostAndNeverTheExit()throws Exception{
        Vault.Data d=data(5);List<String> ids=new ArrayList<>(d.entries.keySet());d.hop=ids.get(1);Map<String,Long> ping=new HashMap<>();ping.put(ids.get(4),30L);ping.put(ids.get(2),-1L);
        List<Vault.Entry> c=Rescue.candidates(d,ping);assertEquals(3,c.size());assertEquals(ids.get(4),c.get(0).id);assertEquals(ids.get(2),c.get(2).id);
    }
}
