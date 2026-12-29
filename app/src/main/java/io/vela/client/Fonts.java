package io.vela.client;

import android.content.Context;
import android.graphics.Typeface;
import android.widget.TextView;

/** Letters of the interface. The files are inside the app, every one has Cyrillic. */
final class Fonts {
    static final String KEY="font";
    static final String[] NAMES={"Обычный","Округлый","Пиксельный","Печатный"};
    static final String[] FILES={"","nunito","pixel","mono"};
    /** Pixel letters are narrow and small, letters of one width take more place than the usual ones. */
    private static final float[] SCALE={1,1,1.2f,.92f};
    /** Usual, medium and heavy. Heavy pixel letters would stick together. */
    static final int[][] WEIGHTS={{},{400,650,900},{340,430,500},{400,650,800}};
    private static final Typeface[][] READY=new Typeface[FILES.length][];
    private static int chosen;
    /** Null means that a view keeps the font of the system. */
    static Typeface text;
    static Typeface medium,heavy;
    static float scale=1;
    static{use(null,0);}
    private Fonts(){}
    static int choice(App app){return Tuning.index(app.prefs,KEY,NAMES.length);}
    static void use(Context c,int n){
        Typeface[] set=load(c,n);if(set==null){n=0;set=load(c,0);}
        chosen=n;text=set[0];medium=set[1];heavy=set[2];scale=SCALE[n];
    }
    /** Usual, medium and heavy letters. Null when the file cannot be read. */
    static synchronized Typeface[] load(Context c,int n){
        if(READY[n]!=null)return READY[n];
        if(n==0)return READY[0]=new Typeface[]{null,Typeface.create("sans-serif-medium",Typeface.NORMAL),Typeface.create(Typeface.DEFAULT,900,false)};
        Typeface[] set=new Typeface[3];int[] weights=WEIGHTS[n];
        try{
            for(int i=0;i<3;i++){
                set[i]=new Typeface.Builder(c.getAssets(),"fonts/"+FILES[n]+".ttf").setFontVariationSettings("'wght' "+weights[i]).build();
                if(set[i]==null)return null;
            }
        }catch(RuntimeException broken){return null;}
        return READY[n]=set;
    }
    /** The system font has every weight, the others have one heavy face. */
    static Typeface bold(int weight){return chosen==0?Typeface.create(Typeface.DEFAULT,weight,false):heavy;}
    static <T extends TextView> T on(T view){if(text!=null)view.setTypeface(text);return view;}
}
