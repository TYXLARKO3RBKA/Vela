package io.vela.client;

import java.util.Map;
import java.util.Random;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

/** Transparency of buttons and windows. */
@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Release502Test {
    @Test public void buttonsStayReadable(){
        Random dice=new Random(3);int[] wall=new int[900];
        for(int i=0;i<wall.length;i++)wall[i]=0xff000000|(i<300?0xffffff:i<600?0:dice.nextInt(0x1000000));
        App app=(App)RuntimeEnvironment.getApplication();
        for(int palette:new int[]{0,1,2,4,6,7,8,9,10,11})for(int mode=1;mode<3;mode++){
            app.prefs.edit().putInt("palette",palette).putInt("mode",mode).commit();Art a=new Art(app,app);
            double need=Math.min(4.5,Tint.contrast(a.primary,a.onPrimary)*.93)-.06;
            for(int c:Glass.Ink.of(a.onPrimary).cover(wall,30,30,a.primary,.08))assertTrue(palette+" "+mode,Tint.contrast(c,a.onPrimary)>=need);
            double veil=Glass.Ink.of(a.onPrimary).least(wall,a.primary,.08);assertTrue(veil>=.08&&veil<=1);
            for(int c:wall)assertTrue(palette+" "+mode,Tint.contrast(Tint.mix(c,a.primary,veil),a.onPrimary)>=need);
        }
    }
    @Test public void windowsKeepTheirUsualLook(){
        assertEquals(0xfa,Glass.sheet(0,true,false));assertEquals(0xcc,Glass.sheet(0,true,true));assertEquals(0xdc,Glass.sheet(0,false,true));
        assertTrue("Dense without a blur",Glass.sheet(100,true,false)>=0xe0);assertTrue(Glass.sheet(100,true,true)<Glass.sheet(50,true,true));
    }
    @Test public void stylesCarryTransparency(){
        Map<String,Object> look=Looks.read("1|glass=1|glassKeys=40|glassMatte=1|glassSheet=70");assertNotNull(look);
        assertEquals(look,Looks.decode(Looks.code(look)));assertNull(Looks.read("1|glassKeys=101"));
    }
}
