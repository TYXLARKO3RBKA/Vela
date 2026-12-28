package android.content.res;

import java.io.*;

public final class AssetManager {
    public InputStream open(String name)throws IOException{InputStream in=AssetManager.class.getResourceAsStream("/assets/"+name);if(in==null)throw new FileNotFoundException(name);return in;}
}
