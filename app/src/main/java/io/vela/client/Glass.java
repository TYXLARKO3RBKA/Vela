package io.vela.client;

import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.View;
import java.util.*;

/**
 * Liquid glass. One small blurred copy of the wallpaper serves every card, and each card shows the part that lies
 * behind it. That needs no special graphics support, so it looks the same on Android 9 and on new phones.
 * Text stays readable on any photo: every point of the glass is checked against the colours of the text.
 */
final class Glass {
    static final String ON="glass",CLEAR="glassClear",BLUR="glassBlur",DOCK="dock",HAZE="glassHaze",KEYS="glassKeys",PANEL="glassSheet",MATTE="glassMatte";
    static final int CARD=0,SOFT=1,TINT=2,SOLID=3,SHEET=4;
    /** Side of a cell of the copy in dp. The picture is stretched smoothly, also in a wide window. */
    private static final float CELL=6.5f,OLD=9;
    static int columns(float dp){return Math.max(40,Math.min(200,Math.round(dp/CELL)));}
    private static final int FINE=3;
    static boolean on(App app){return !app.lite()&&app.prefs.getInt(ON,0)==1;}
    static boolean dock(App app){return !app.lite()&&app.prefs.getInt(DOCK,0)==1;}
    static int clear(SharedPreferences p){return Math.max(0,Math.min(100,p.getInt(CLEAR,60)));}
    static int blur(SharedPreferences p){return Math.max(0,Math.min(100,p.getInt(BLUR,45)));}

    /** Buttons and windows are solid until the user asks for more. */
    static int keys(SharedPreferences p){return Math.max(0,Math.min(100,p.getInt(KEYS,0)));}
    static int panel(SharedPreferences p){return Math.max(0,Math.min(100,p.getInt(PANEL,0)));}
    /** Alpha of a window. Without a blur behind it the window stays denser, or two texts would mix. */
    static int sheet(int percent,boolean dark,boolean blurred){
        int full=blurred?dark?0xcc:0xdc:0xfa,least=blurred?dark?0x8c:0x9c:0xe0;
        return full-Math.round((full-least)*percent/100f);
    }

    private final Art a;
    private final Backdrop back;
    private final LivePaper movie;
    private final Set<Pane> panes=new LinkedHashSet<>();
    /** Even surfaces without the shine and the bright rim. */
    boolean matte;
    private int clear,blur,keys,version,columns,rows,high;
    private float cell;
    private Bitmap fine;
    private int[] dots;
    private BitmapShader through,frosted,tinted;
    /** The wallpaper as it is seen beside the cards and through them. */
    private int[] open,covered;
    /** The blurred wallpaper for the pages with lists. Null without wallpaper. */
    Bitmap haze;
    Runnable changed;
    private long last;
    private boolean queued;
    private final Runnable work=this::update;
    private final Matrix matrix=new Matrix();
    private final int[] spot=new int[2],origin=new int[2];

    Glass(Art art,Backdrop wallpaper,LivePaper film,SharedPreferences p){
        a=art;back=wallpaper;movie=film;clear=clear(p);blur=blur(p);keys=keys(p);matte=p.getInt(MATTE,0)==1;
        back.glass=this;if(movie!=null)movie.glass=this;
    }
    void look(int clearness,int blurring,int buttons){clear=clearness;blur=blurring;keys=buttons;version++;update();}
    boolean sheer(){return keys>0;}
    private double solid(){return 1-keys*.0092;}
    /** The accent of a button that has no wallpaper of its own behind it, as in a window. */
    private int flat(){return keys==0?a.primary:Ink.of(a.onPrimary).cover(new int[]{a.card},1,1,a.primary,solid())[0];}
    /** How opaque a painted button must be, so that its text is readable over every part of the wallpaper. */
    float veil(int color,int text,boolean onCard){
        if(keys==0)return 1;
        int[] behind=onCard?covered:open;if(behind==null)behind=new int[]{onCard?a.card:a.bg};
        return (float)Ink.of(text).least(behind,color,solid());
    }
    /** Asks for a fresh copy. Moving wallpaper asks on every frame, so the copy is made only now and then. */
    void later(int pause){
        if(queued)return;
        queued=true;back.postDelayed(work,Math.max(0,last+pause-android.os.SystemClock.uptimeMillis()));
    }
    void stop(){back.removeCallbacks(work);if(over!=null)over.removeCallbacks(overWork);over=under=null;queued=false;panes.clear();}
    private void update(){
        queued=false;last=android.os.SystemClock.uptimeMillis();
        // The drawn wallpaper is hidden while a video plays, so the size comes from the place of both.
        View host=back.getParent() instanceof View?(View)back.getParent():back;
        int w=host.getWidth(),h=host.getHeight();
        if(w<8||h<8)return;
        high=h;
        int across=columns(w/unit());cell=w/(float)across;int down=(int)Math.ceil(h/cell);
        if(fine==null||rows!=down||columns!=across){
            columns=across;rows=down;fine=Bitmap.createBitmap(columns*FINE,rows*FINE,Bitmap.Config.ARGB_8888);dots=new int[columns*FINE*rows*FINE];
        }
        Canvas c=new Canvas(fine);c.drawColor(a.bg);c.save();c.scale(FINE/cell,FINE/cell);
        boolean seen;
        try{seen=movie!=null&&movie.copy(c,w,h)||back.copy(c,w,h);}catch(RuntimeException unsupported){seen=false;}
        c.restore();
        if(seen){
            fine.getPixels(dots,0,columns*FINE,0,0,columns*FINE,rows*FINE);
            int[] soft=soften(dots,columns,rows,FINE,blur,OLD*unit()/cell);
            Ink ink=new Ink(a.ink,a.muted,a.primary);
            through=shader(soft,columns,rows);open=soft;covered=ink.cover(soft,columns,rows,a.card,thick());frosted=shader(covered,columns,rows);
            tinted=keys==0?null:shader(Ink.of(a.onPrimary).cover(soft,columns,rows,a.primary,solid()),columns,rows);
            haze=Bitmap.createBitmap(ink.cover(soft,columns,rows,a.bg,.24),columns,rows,Bitmap.Config.ARGB_8888);
        }else{through=frosted=tinted=null;open=covered=null;haze=null;}
        version++;moved();if(changed!=null)changed.run();
    }
    private float unit(){return a.dp(100)/100f;}
    /** The least part of plain colour in the glass. The text may ask for more. */
    private double thick(){return 1-clear*.0092;}
    private static BitmapShader shader(int[] pixels,int columns,int rows){
        // A new picture every time: the previous one may still be on its way to the screen.
        return new BitmapShader(Bitmap.createBitmap(pixels,columns,rows,Bitmap.Config.ARGB_8888),Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
    }
    /** Averages the fine picture into cells, blurs it and makes the colours a little richer, as real glass does. */
    static int[] soften(int[] fine,int columns,int rows,int step,int blur){return soften(fine,columns,rows,step,blur,1);}
    static int[] soften(int[] fine,int columns,int rows,int step,int blur,float size){
        float[][] rgb=new float[3][columns*rows];
        for(int y=0,at=0;y<rows;y++)for(int x=0;x<columns;x++,at++){
            int r=0,g=0,b=0;
            for(int j=0;j<step;j++)for(int i=0;i<step;i++){int p=fine[(y*step+j)*columns*step+x*step+i];r+=p>>16&255;g+=p>>8&255;b+=p&255;}
            float n=step*step;rgb[0][at]=r/n;rgb[1][at]=g/n;rgb[2][at]=b/n;
        }
        float radius=(.5f+blur*.035f)*size;
        for(float[] plane:rgb)for(int pass=0;pass<2;pass++){box(plane,columns,rows,1,columns,radius);box(plane,rows,columns,columns,1,radius);}
        int[] out=new int[columns*rows];
        for(int i=0;i<out.length;i++){
            float r=rgb[0][i],g=rgb[1][i],b=rgb[2][i],grey=.3f*r+.59f*g+.11f*b;
            out[i]=0xff000000|sharp(grey+(r-grey)*1.28f)<<16|sharp(grey+(g-grey)*1.28f)<<8|sharp(grey+(b-grey)*1.28f);
        }
        return out;
    }
    private static int sharp(float v){return v<0?0:v>255?255:Math.round(v);}
    /** One direction of a box blur. The radius may be a fraction, so the slider has no steps. */
    private static void box(float[] v,int length,int lines,int next,int jump,float radius){
        int whole=(int)radius;float part=radius-whole,sum=1+2*radius;float[] old=new float[length];
        for(int line=0;line<lines;line++){
            for(int i=0;i<length;i++)old[i]=v[line*jump+i*next];
            for(int i=0;i<length;i++){
                float s=0;
                for(int k=-whole;k<=whole;k++)s+=old[Math.max(0,Math.min(length-1,i+k))];
                s+=part*(old[Math.max(0,i-whole-1)]+old[Math.min(length-1,i+whole+1)]);
                v[line*jump+i*next]=s/sum;
            }
        }
    }
    /** Contrast limits of the text that lies on the glass. */
    static final class Ink {
        private static final double[] NEED={6,4.2,3.4};
        private static final float[] LINEAR=new float[256];
        static{for(int i=0;i<256;i++){double v=i/255d;LINEAR[i]=(float)(v<=.04045?v/12.92:Math.pow((v+.055)/1.055,2.4));}}
        private final double[] text=new double[3],limit;
        /** One text on a button. It is large or bold, so the usual limit is enough. */
        static Ink of(int text){return new Ink(text,text,text,new double[]{4.5,4.5,4.5});}
        Ink(int ink,int muted,int primary){this(ink,muted,primary,NEED);}
        private Ink(int ink,int muted,int primary,double[] limits){limit=limits;text[0]=light(ink);text[1]=light(muted);text[2]=light(primary);}
        static double light(int c){return .2126*LINEAR[c>>16&255]+.7152*LINEAR[c>>8&255]+.0722*LINEAR[c&255];}
        private boolean fits(int c,double[] need){
            double l=light(c)+.05;
            for(int i=0;i<3;i++){double t=text[i]+.05;if(Math.max(l,t)/Math.min(l,t)<need[i])return false;}
            return true;
        }
        private double[] needs(int plain){
            double l=light(plain)+.05;double[] need=new double[3];
            // A palette may be paler than the limits. Then the glass is as readable as the plain card.
            for(int i=0;i<3;i++){double t=text[i]+.05;need[i]=Math.min(limit[i],Math.max(l,t)/Math.min(l,t)*.93);}
            return need;
        }
        private double dense(int under,int plain,double lo,double[] need){
            if(fits(Tint.mix(under,plain,lo),need))return lo;
            double hi=1;for(int k=0;k<6;k++){double m=(lo+hi)/2;if(fits(Tint.mix(under,plain,m),need))hi=m;else lo=m;}
            return hi;
        }
        /** One cover that suits the whole picture. */
        double least(int[] picture,int plain,double start){
            double[] need=needs(plain);double most=start;int step=Math.max(1,picture.length/900);
            for(int i=0;i<picture.length&&most<1;i+=step)most=dense(picture[i],plain,most,need);
            return most;
        }
        /** Covers the picture with a plain colour, more than asked where the text needs it. The cover changes smoothly, so no border is seen. */
        int[] cover(int[] picture,int columns,int rows,int plain,double least){
            double[] need=needs(plain);
            float[] must=new float[picture.length];
            for(int i=0;i<must.length;i++)must[i]=(float)dense(picture[i],plain,least,need);
            float[] even=must.clone();
            for(int pass=0;pass<2;pass++){box(even,columns,rows,1,columns,2);box(even,rows,columns,columns,1,2);}
            int[] out=new int[picture.length];
            for(int i=0;i<out.length;i++)out[i]=Tint.mix(picture[i],plain,Math.min(1,Math.max(must[i],even[i])));
            return out;
        }
    }
    /** Cards that moved or got a new picture behind them are drawn again. Call it while scrolling. */
    void moved(){
        for(Iterator<Pane> i=panes.iterator();i.hasNext();){
            Pane p=i.next();View v=p.owner();
            if(v==null||!v.isAttachedToWindow()){i.remove();continue;}
            v.getLocationInWindow(spot);
            if(p.drawn==version&&p.x==spot[0]&&p.y==spot[1])continue;
            // Far cards wait until they come to the screen.
            if(spot[1]+v.getHeight()<-high/4||spot[1]>high*5/4)continue;
            p.invalidateSelf();
        }
        follow();
    }
    // ---- Glass that floats over the page ---------------------------------------
    /** Cards slide under the menu, so it needs a picture of them and not only of the wallpaper. */
    private static final int LIVE=4,STEP=2,REST=Host.PC?24:55;
    private View over,under;
    private BitmapShader overThrough,overFrosted;
    private Bitmap shot;private int[] shotDots;
    private float overCell;private final int[] overAt=new int[2];
    private boolean overQueued;private long overLast;
    private final Runnable overWork=this::peek;
    void over(View pane,View page){over=pane;under=page;}
    private void follow(){
        if(over==null||overQueued||!over.isShown())return;
        overQueued=true;over.postDelayed(overWork,Math.max(0,overLast+REST-android.os.SystemClock.uptimeMillis()));
    }
    private void peek(){
        overQueued=false;overLast=android.os.SystemClock.uptimeMillis();
        if(over==null||!over.isAttachedToWindow()||over.getWidth()<8||!under.isShown())return;
        float side=LIVE*unit();int edge=Math.round(3*side);
        int wide=(int)Math.ceil((over.getWidth()+2*edge)/side),tall=(int)Math.ceil((over.getHeight()+2*edge)/side);
        int[] at=new int[2],page=new int[2],wall=new int[2];over.getLocationInWindow(at);under.getLocationInWindow(page);back.getLocationInWindow(wall);
        at[0]-=edge;at[1]-=edge;
        try{
            if(shot==null||shot.getWidth()!=wide*STEP||shot.getHeight()!=tall*STEP){shot=Bitmap.createBitmap(wide*STEP,tall*STEP,Bitmap.Config.ARGB_8888);shotDots=new int[wide*STEP*tall*STEP];}
            Canvas c=new Canvas(shot);c.drawColor(a.bg);c.scale(STEP/side,STEP/side);
            if(haze!=null){
                RectF place=new RectF(0,0,cell*columns,cell*rows);place.offset(wall[0]-at[0],wall[1]-at[1]);c.drawBitmap(haze,null,place,new Paint(Paint.FILTER_BITMAP_FLAG));
            }
            c.translate(page[0]-at[0]-under.getScrollX(),page[1]-at[1]-under.getScrollY());
            under.draw(c);
            shot.getPixels(shotDots,0,wide*STEP,0,0,wide*STEP,tall*STEP);
            int[] soft=soften(shotDots,wide,tall,STEP,blur,1.15f);
            overThrough=shader(soft,wide,tall);overFrosted=shader(new Ink(a.ink,a.muted,a.primary).cover(soft,wide,tall,a.card,Math.min(.9,thick()+.1)),wide,tall);
            overCell=side;overAt[0]=at[0];overAt[1]=at[1];
        }catch(RuntimeException picture){overThrough=overFrosted=null;over=null;return;} // The wallpaper alone, as before.
        over.invalidate();
    }

    Pane pane(int kind,int color,float top,float bottom){return new Pane(this,a,kind,color,a.dp(top),a.dp(bottom));}

    /** One piece of glass: the wallpaper behind it, a tint, light that bends at the rim and shine along the edge. */
    static final class Pane extends Drawable {
        private final Glass glass;
        private final Art a;
        private final int kind,color;
        private final float top,bottom;
        private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
        private final Path shape=new Path();
        private final RectF box=new RectF();
        private LinearGradient edge,shine;
        private int alpha=255,drawn=-1,x,y;
        private Boolean inside;
        private static final int RINGS=7;
        private BitmapShader near;private float step;private int fromX,fromY;
        /** 0 leaves the tint as it is, 1 replaces it with the accent. For a selected row. */
        float glow;
        Pane(Glass glass,Art a,int kind,int color,float top,float bottom){this.glass=glass;this.a=a;this.kind=kind;this.color=color;this.top=top;this.bottom=bottom;}
        View owner(){
            Drawable.Callback c=getCallback();
            while(c instanceof Drawable)c=((Drawable)c).getCallback();
            return c instanceof View?(View)c:null;
        }
        /** Glass inside glass only adds its tint, or the same picture would be drawn twice. */
        private boolean nested(View v){
            if(inside==null){
                inside=false;
                android.view.ViewParent p=v.getParent();
                for(int i=0;i<6&&p instanceof View&&!inside;i++,p=p.getParent())inside=held(((View)p).getBackground())!=null;
            }
            return inside;
        }
        static Pane held(Drawable d){
            if(d instanceof LayerDrawable&&((LayerDrawable)d).getNumberOfLayers()>0)d=((LayerDrawable)d).getDrawable(0);
            return d instanceof Pane&&((Pane)d).kind!=SOLID?(Pane)d:null;
        }
        @Override protected void onBoundsChange(Rect b){edge=shine=null;inside=null;}
        private void trace(float in){
            Rect b=getBounds();box.set(b.left+in,b.top+in,b.right-in,b.bottom-in);
            float half=Math.min(box.width(),box.height())/2,t=Math.max(0,Math.min(half,top-in)),l=Math.max(0,Math.min(half,bottom-in));
            shape.rewind();shape.addRoundRect(box,new float[]{t,t,t,t,l,l,l,l},Path.Direction.CW);
        }
        private int fade(int color,double part){return color&0xffffff|(int)Math.round(Math.max(0,Math.min(1,part))*alpha)<<24;}
        @Override public void draw(Canvas c){
            Rect b=getBounds();if(b.width()<2||b.height()<2||alpha==0)return;
            View v=owner();boolean here=v!=null&&glass.back.isAttachedToWindow()&&v.getRootView()==glass.back.getRootView();
            boolean inner=(kind==SOFT||kind==TINT)&&v!=null&&nested(v);
            trace(0);pen.setStyle(Paint.Style.FILL);pen.setShader(null);
            boolean lens=here&&!inner&&kind!=SHEET&&(kind==SOLID?glass.tinted:glass.frosted)!=null;
            float scale=1;
            if(lens){
                v.getLocationInWindow(glass.spot);x=glass.spot[0];y=glass.spot[1];drawn=glass.version;glass.panes.add(this);
                glass.back.getLocationInWindow(glass.origin);
                for(View p=v;p!=null;p=p.getParent() instanceof View?(View)p.getParent():null)scale*=p.getScaleX();
                if(!(scale>.05f))scale=1;
                boolean live=v==glass.over&&glass.overFrosted!=null;
                near=live?glass.overThrough:glass.through;BitmapShader face=live?glass.overFrosted:kind==SOLID?glass.tinted:glass.frosted;
                step=live?glass.overCell:glass.cell;fromX=live?glass.overAt[0]:glass.origin[0];fromY=live?glass.overAt[1]:glass.origin[1];
                place(face,scale,1,1);pen.setShader(face);pen.setColor(fade(WHITE,1));c.drawPath(shape,pen);pen.setShader(null);
            }else if(kind==SHEET){pen.setColor(color);pen.setAlpha(Math.round((color>>>24)*alpha/255f));c.drawPath(shape,pen);}
            else if(kind==SOLID){pen.setColor(fade(glass.flat(),1));c.drawPath(shape,pen);}
            else if(!inner||kind==CARD){pen.setColor(fade(a.card,1));c.drawPath(shape,pen);}
            if(kind==SOFT||kind==TINT){pen.setColor(fade(a.primary,kind==SOFT?a.dark?.24:.17:a.dark?.15:.11));c.drawPath(shape,pen);}
            if(glow>0){pen.setColor(fade(a.primary,(a.dark?.34:.26)*glow));c.drawPath(shape,pen);}
            float unit=a.dp(100)/100f;boolean big=b.height()>=34*unit&&b.width()>=34*unit;
            if(glass.matte){pen.setAlpha(255);return;}
            // The rim bends light: the closer to the edge, the deeper from inside the card the picture comes.
            // Thin rings with a growing shift make one smooth curve without a border of its own.
            if(lens&&big){
                float band=Math.min(9.5f*unit,Math.min(b.width(),b.height())*.2f),deep=Math.min(30*unit,Math.min(b.width(),b.height())*.42f),ring=band/RINGS;
                pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(ring+.6f);pen.setShader(near);
                for(int i=0;i<RINGS;i++){
                    float t=(i+.5f)/RINGS,bend=(1-t)*(1-t),shift=2*deep*bend;
                    place(near,scale,b.width()/(b.width()-shift),b.height()/(b.height()-shift));
                    trace(ring*(i+.5f));pen.setColor(fade(WHITE,((a.dark?.46:.4)*bend+.015)*(kind==SOLID?glass.keys/100.:1)));c.drawPath(shape,pen);
                }
                pen.setShader(null);
            }
            if(edge==null){
                int light=0xffffff,strong=a.dark?0x8a:0xe6,weak=a.dark?0x12:0x55,low=a.dark?0x4a:0x9c;
                edge=new LinearGradient(b.left,b.top,b.left+b.width()*.62f,b.bottom,new int[]{light|strong<<24,light|weak<<24,light|weak<<24,light|low<<24},new float[]{0,.36f,.68f,1},Shader.TileMode.CLAMP);
                shine=new LinearGradient(0,b.top,0,b.top+b.height()*.55f,light|(a.dark?0x17:0x38)<<24,light,Shader.TileMode.CLAMP);
            }
            if(!inner&&big){trace(0);pen.setStyle(Paint.Style.FILL);pen.setShader(shine);pen.setColor(fade(WHITE,1));c.drawPath(shape,pen);pen.setShader(null);}
            pen.setStyle(Paint.Style.STROKE);float thin=Math.max(1,1.1f*unit);pen.setStrokeWidth(thin);
            if(!a.dark&&!inner&&kind!=SOLID){trace(thin/2);pen.setColor(fade(a.ink,.10));c.drawPath(shape,pen);}
            trace(thin/2+(a.dark||inner?0:thin*.6f));pen.setShader(edge);pen.setColor(fade(WHITE,inner?.45:1));c.drawPath(shape,pen);
            pen.setShader(null);pen.setAlpha(255);
        }
        /** Puts the shared picture where the wallpaper is. A zoom around the middle of the card bends the rim. */
        private void place(BitmapShader s,float scale,float wide,float high){
            Matrix m=glass.matrix;Rect b=getBounds();
            m.setScale(step,step);
            m.postTranslate(fromX-x,fromY-y);m.postScale(1/scale,1/scale);
            if(wide!=1||high!=1)m.postScale(wide,high,b.exactCenterX(),b.exactCenterY());
            s.setLocalMatrix(m);
        }
        private static final int WHITE=0xffffffff;
        @Override public void setAlpha(int value){if(alpha!=value){alpha=value;invalidateSelf();}}
        @Override public int getAlpha(){return alpha;}
        @Override public void setColorFilter(ColorFilter f){}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        @Override public void getOutline(Outline o){Rect b=getBounds();o.setRoundRect(b,Math.min(Math.min(b.width(),b.height())/2f,Math.min(top,bottom)));}
    }
}
