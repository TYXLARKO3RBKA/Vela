package android.graphics;

import io.github.humbleui.skija.PathBuilder;
import io.github.humbleui.types.*;

public class Path {
    public enum Direction {CW,CCW}
    private PathBuilder build=new PathBuilder();
    private io.github.humbleui.skija.Path ready;
    private PathBuilder b(){if(ready!=null){ready.close();ready=null;}return build;}
    public io.github.humbleui.skija.Path skia(){if(ready==null)ready=build.snapshot();return ready;}
    public void reset(){b().reset();}
    public void rewind(){reset();}
    public void moveTo(float x,float y){b().moveTo(x,y);}
    public void lineTo(float x,float y){b().lineTo(x,y);}
    public void quadTo(float a,float b,float x,float y){b().quadTo(a,b,x,y);}
    public void cubicTo(float a,float b,float c,float d,float x,float y){b().cubicTo(a,b,c,d,x,y);}
    public void close(){b().closePath();}
    static io.github.humbleui.types.Rect box(float l,float t,float r,float b){return io.github.humbleui.types.Rect.makeLTRB(Math.min(l,r),Math.min(t,b),Math.max(l,r),Math.max(t,b));}
    public void addRect(float l,float t,float r,float b,Direction d){b().addRect(box(l,t,r,b));}
    public void addOval(float l,float t,float r,float b,Direction d){b().addOval(box(l,t,r,b));}
    public void addCircle(float x,float y,float r,Direction d){b().addCircle(x,y,r);}
    public void addRoundRect(float l,float t,float r,float b,float rx,float ry,Direction d){
        io.github.humbleui.types.Rect q=box(l,t,r,b);b().addRRect(RRect.makeLTRB(q.getLeft(),q.getTop(),q.getRight(),q.getBottom(),Math.max(0,rx),Math.max(0,ry)));
    }
    public void addRoundRect(RectF r,float rx,float ry,Direction d){addRoundRect(r.left,r.top,r.right,r.bottom,rx,ry,d);}
    public void addRoundRect(RectF r,float[] corners,Direction d){
        io.github.humbleui.types.Rect q=box(r.left,r.top,r.right,r.bottom);b().addRRect(RRect.makeComplexLTRB(q.getLeft(),q.getTop(),q.getRight(),q.getBottom(),corners.clone()));
    }
}
