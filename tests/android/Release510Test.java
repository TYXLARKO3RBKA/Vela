package io.vela.client;

import static org.junit.Assert.*;
import android.graphics.*;
import android.view.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Release510Test {
    private App app(){return (App)RuntimeEnvironment.getApplication();}
    private static int[] flood(int main,int other){int[] d=new int[960];for(int i=0;i<d.length;i++)d[i]=i%3==0?other:main;return d;}
    @Test public void aPhotoGivesReadableColours(){
        float[] v=new float[3];
        for(int h=0;h<360;h+=15){
            int seed=Tint.seed(flood(Tint.hsv(h,.8f,.8f),0xff808080));Tint.hsv(seed,v);
            double far=Math.abs(((v[0]-h+540)%360)-180);assertTrue(h+" "+v[0],far<8);
            for(int mode=1;mode<=2;mode++){
                Art a=new Art(app(),app(),Art.PAPER,mode,new int[]{seed});
                assertTrue(HomeStyle.contrast(a.primary,a.bg)>=4.5);assertTrue(HomeStyle.contrast(a.onPrimary,a.primary)>=4.5);assertTrue(HomeStyle.contrast(a.ink,a.card)>=7);
            }
        }
        for(int flat:new int[]{0xff000000,0xffffffff,0xff777777}){Tint.hsv(Tint.seed(flood(flat,flat)),v);assertTrue(v[1]<.25);}
        // A colour from somebody else's code may be anything.
        assertTrue(Tint.contrast(Tint.anchor(0xffffff00),0xffffffff)>=6);assertTrue(Tint.contrast(Tint.anchor(0xffffffff),0xffffffff)>=6);
    }
    @Test public void anOldLayoutStillOpensAndStaysReadableForOlderVersions(){
        Map<String,Board.Spot> made=Board.preset(0,new HashMap<>());assertFalse(made.get("mate").shown);
        String old=Board.write(made);assertFalse(old.contains("mate"));
        Map<String,Board.Spot> back=Board.read(old);assertNotNull(back);assertFalse(back.get("mate").shown);assertEquals(old,Board.write(back));
        back.get("mate").shown=true;String now=Board.write(back);assertTrue(now.contains("mate:"));assertTrue(Board.read(now).get("mate").shown);
        assertNull(Board.read(old.substring(old.indexOf(';')+1)));
    }
    @Test public void stylesCarryTheNewSettings(){
        android.content.SharedPreferences p=app().prefs;
        p.edit().putInt("palette",Art.PAPER).putInt(Art.SEED,0xff336699).putInt(Fonts.KEY,2).putInt(Art.CORNERS,0).putInt("full.shape",Power.HEART).commit();
        Map<String,Object> look=Looks.decode(Looks.code(Looks.take(p)));assertNotNull(look);
        assertEquals(2,look.get(Fonts.KEY));assertEquals(0,look.get(Art.CORNERS));assertEquals(Power.HEART,look.get("full.shape"));assertEquals(0xff336699,look.get(Art.SEED));
        assertNull(Looks.read("1|palette=12"));assertNull(Looks.read("1|font=4"));assertNull(Looks.read("1|full.shape=8"));assertNotNull(Looks.read("1|palette=4|full.shape=3"));
    }
    @Test public void theSailorMovesOwnBlocksDownAndBack(){
        app().prefs.edit().putBoolean("simple",false).putString("full.board",Board.write(Board.preset(0,new HashMap<>()))).commit();
        Main ui=Robolectric.buildActivity(Main.class).setup().get();String before=app().prefs.getString("full.board","");
        assertFalse(ui.mateShown());ui.showMate(true);assertTrue(ui.mateShown());
        Map<String,Board.Spot> m=Board.read(app().prefs.getString("full.board",""));assertEquals(0,m.get("mate").y);
        for(String k:Board.KEYS)if(!k.equals("mate")&&m.get(k).shown)assertTrue(k,m.get(k).y>=72);
        ui.showMate(false);assertFalse(ui.mateShown());assertEquals(before,app().prefs.getString("full.board",""));
    }
    @Test public void theSailorFollowsTheConnection(){
        int[][] all={{App.OFF,Mate.SLEEP},{App.STARTING,Mate.WAIT},{App.VERIFY,Mate.WAIT},{App.ON,Mate.SAIL},{App.UNREACHABLE,Mate.SAD},{App.HOLD,Mate.SAD},{App.PAUSED,Mate.REST},{App.STOPPING,Mate.SLEEP}};
        for(int[] one:all)assertEquals(one[1],Mate.mood(one[0]));
        Mate m=new Mate(new Art(app(),app()));m.layout(0,0,720,144);
        Bitmap b=Bitmap.createBitmap(720,144,Bitmap.Config.ARGB_8888);
        for(int hat=0;hat<Mate.WEARS.length;hat++)for(int[] one:all){m.dress(hat,hat%2);m.show(one[0]);m.draw(new Canvas(b));}
        // A narrow block and no size at all.
        m.layout(0,0,150,200);m.draw(new Canvas(b));m.layout(0,0,0,0);m.draw(new Canvas(b));
        for(int i=0;i<5;i++)assertFalse(Lang.english(Mate.words(i)).matches(".*[а-яё].*"));
    }
    @Test public void everyShapeIsClosedAroundTheSign(){
        for(int n=0;n<Power.SHAPES.length;n++){
            Path p=new Path();Power.outline(p,n);RectF r=new RectF();p.computeBounds(r,true);
            assertTrue(n+" "+r,r.left>=-92&&r.right<=92&&r.top>=-92&&r.bottom<=92&&r.width()>125&&r.height()>125);assertTrue(Math.abs(r.centerX())<2);
        }
        app().prefs.edit().putInt("full.shape",99).commit();new Power(new Art(app(),app()));
    }
    @Test public void theFontFilesHaveCyrillicAndWeights()throws Exception{
        try(java.util.zip.ZipFile z=new java.util.zip.ZipFile(System.getProperty("vela.apk"))){
            for(int n=1;n<Fonts.FILES.length;n++){
                java.io.File f=java.io.File.createTempFile("font",".ttf");java.nio.file.Files.write(f.toPath(),z.getInputStream(z.getEntry("assets/fonts/"+Fonts.FILES[n]+".ttf")).readAllBytes());
                assertNotNull(z.getEntry("assets/notices/OFL-"+Fonts.FILES[n]+".txt"));int[] ink=new int[3];
                for(int i=0;i<3;i++){
                    Typeface t=new Typeface.Builder(f).setFontVariationSettings("'wght' "+Fonts.WEIGHTS[n][i]).build();assertNotNull(t);
                    Paint p=new Paint();p.setTypeface(t);p.setTextSize(60);for(String c:new String[]{"Ж","ё","щ","Q","5","·"})assertTrue(Fonts.FILES[n]+c,p.hasGlyph(c));
                    Bitmap b=Bitmap.createBitmap(500,90,Bitmap.Config.ARGB_8888);new Canvas(b).drawText("Подключено",5,65,p);
                    for(int x=0;x<500;x++)for(int y=0;y<90;y++)if(Color.alpha(b.getPixel(x,y))>127)ink[i]++;
                }
                assertTrue(Fonts.FILES[n]+Arrays.toString(ink),ink[0]>0&&ink[1]>ink[0]&&ink[2]>ink[1]);f.delete();
            }
        }
    }
    @Test public void aMissingFontFallsBackToTheUsualOne(){
        // These tests have no assets, as a damaged installation would.
        app().prefs.edit().putInt(Fonts.KEY,1).commit();Main ui=Robolectric.buildActivity(Main.class).setup().get();
        assertNotNull(ui.label("x",12,0,true).getTypeface());ui.fontPanel();ui.cornerPanel();ui.matePanel();ui.stylePanel();
        Fonts.use(null,0);
    }
}
