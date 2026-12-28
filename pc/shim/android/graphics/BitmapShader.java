package android.graphics;

import io.github.humbleui.skija.*;

public class BitmapShader extends Shader {
    public BitmapShader(Bitmap b,TileMode x,TileMode y){
        base=b.image().makeShader(x.skia(),y.skia(),SamplingMode.LINEAR,Matrix33.IDENTITY);
    }
}
