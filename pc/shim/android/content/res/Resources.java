package android.content.res;

import android.graphics.*;
import android.util.DisplayMetrics;
import java.io.*;
import java.util.*;

public class Resources {
    public static class NotFoundException extends RuntimeException {}
    public static final DisplayMetrics METRICS=new DisplayMetrics();
    public static final Configuration CONFIG=new Configuration();
    private static final AssetManager ASSETS=new AssetManager();
    /** Names of pictures by their number. Filled by the generated R class. */
    public static final Map<Integer,String> NAMES=new HashMap<>();
    private final Map<Integer,Bitmap> pictures=new HashMap<>();
    public DisplayMetrics getDisplayMetrics(){return METRICS;}
    public Configuration getConfiguration(){return CONFIG;}
    public AssetManager getAssets(){return ASSETS;}
    public Bitmap picture(int id){
        return pictures.computeIfAbsent(id,k->{try(InputStream in=Resources.class.getResourceAsStream("/res/"+NAMES.get(id)+".png")){return in==null?null:BitmapFactory.decodeStream(in,null,null);}catch(IOException e){return null;}});
    }
}
