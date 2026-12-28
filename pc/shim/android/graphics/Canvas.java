package android.graphics;

import io.github.humbleui.skija.*;

public class Canvas {
    private final io.github.humbleui.skija.Canvas c;
    private final Bitmap target;
    public Canvas(io.github.humbleui.skija.Canvas c){this.c=c;target=null;}
    public Canvas(Bitmap b){target=b;c=new io.github.humbleui.skija.Canvas(b.skia);}
    public io.github.humbleui.skija.Canvas skia(){if(target!=null)target.touch();return c;}
    private static io.github.humbleui.types.Rect box(float l,float t,float r,float b){return Path.box(l,t,r,b);}
    public int save(){return c.save();}
    public void restore(){c.restore();}
    public void translate(float x,float y){c.translate(x,y);}
    public void scale(float x,float y){c.scale(x,y);}
    public void scale(float x,float y,float px,float py){c.translate(px,py);c.scale(x,y);c.translate(-px,-py);}
    public void rotate(float z){c.rotate(z);}
    public void rotate(float z,float px,float py){c.translate(px,py);c.rotate(z);c.translate(-px,-py);}
    public boolean clipRect(int l,int t,int r,int b){c.clipRect(box(l,t,r,b));return true;}
    public boolean clipRect(float l,float t,float r,float b){c.clipRect(box(l,t,r,b));return true;}
    public boolean clipPath(Path p){c.clipPath(p.skia(),true);return true;}
    public void drawColor(int color){skia().drawColor(color);}
    public void drawRect(float l,float t,float r,float b,Paint p){skia().drawRect(box(l,t,r,b),p.skia());}
    public void drawRect(RectF r,Paint p){drawRect(r.left,r.top,r.right,r.bottom,p);}
    public void drawRoundRect(float l,float t,float r,float b,float rx,float ry,Paint p){
        if(r<=l||b<=t)return;
        skia().drawRRect(io.github.humbleui.types.RRect.makeLTRB(l,t,r,b,Math.max(0,rx),Math.max(0,ry)),p.skia());
    }
    public void drawRoundRect(RectF r,float rx,float ry,Paint p){drawRoundRect(r.left,r.top,r.right,r.bottom,rx,ry,p);}
    public void drawCircle(float x,float y,float r,Paint p){if(r>0)skia().drawCircle(x,y,r,p.skia());}
    public void drawOval(float l,float t,float r,float b,Paint p){skia().drawOval(box(l,t,r,b),p.skia());}
    public void drawArc(float l,float t,float r,float b,float from,float sweep,boolean center,Paint p){skia().drawArc(l,t,r,b,from,sweep,center,p.skia());}
    public void drawArc(RectF r,float from,float sweep,boolean center,Paint p){drawArc(r.left,r.top,r.right,r.bottom,from,sweep,center,p);}
    public void drawLine(float x,float y,float a,float b,Paint p){skia().drawLine(x,y,a,b,p.skia());}
    public void drawPoint(float x,float y,Paint p){skia().drawPoint(x,y,p.skia());}
    public void drawPath(Path path,Paint p){skia().drawPath(path.skia(),p.skia());}
    public void drawText(String s,float x,float y,Paint p){p.text(skia(),s,x,y);}
    public void drawPicture(Picture p){if(p.skia!=null)skia().drawPicture(p.skia);}
    public void drawBitmap(Bitmap b,Rect from,RectF to,Paint p){
        io.github.humbleui.types.Rect src=from==null?io.github.humbleui.types.Rect.makeWH(b.getWidth(),b.getHeight()):box(from.left,from.top,from.right,from.bottom);
        skia().drawImageRect(b.image(),src,box(to.left,to.top,to.right,to.bottom),p!=null&&p.filter?SamplingMode.LINEAR:SamplingMode.DEFAULT,p==null?null:p.skia(),true);
    }
}
