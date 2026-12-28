package io.vela.client;

import android.graphics.*;
import java.util.Random;

/** Live wallpapers in the spirit of a Linux terminal. A scene gets colours that already keep text readable
 * and never draws anything brighter than them, so every scene is safe behind the interface. */
abstract class Scenes {
    static final String[] NAMES={"Матрица","Трубы","Аквариум","Пончик","Жизнь","Огонь","Звёзды","Сеть","Сакура","Море Vela","Эквалайзер"};
    static final int TRAFFIC=10,HUES=4;
    static Scenes make(int kind,float density){
        Scenes s;
        switch(kind){
            case 0:s=new Matrix();break;case 1:s=new Pipes();break;case 2:s=new Aquarium();break;case 3:s=new Donut();break;
            case 4:s=new Life();break;case 5:s=new Fire();break;case 6:s=new Stars();break;case 7:s=new Net();break;
            case 8:s=new Petals();break;case 9:s=new Sea();break;default:s=new Bars();
        }
        s.dp=density;return s;
    }
    /** Fire is warm and the sea is blue in every palette. Minus one leaves the hue to the palette. */
    static float hue(int kind,int which,float palette){
        if(kind==5)return which==1?12:which==3?44:-1;
        if(kind!=9)return -1;
        boolean near=palette>165&&palette<290;
        return which==0?(near?-1:226):which==1?338:which==2?(near&&Math.abs(palette-196)<28?226:196):48;
    }
    float dp;
    int w,h,bg;
    final int[] hue=new int[HUES];
    double t;
    /** Current speed of the tunnel, from 0 to 1. Only the equalizer uses it. */
    float traffic;
    final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    /** Milliseconds between frames. */
    int frame(){return 42;}
    void size(int width,int height){if(w==width&&h==height)return;w=width;h=height;resized();}
    void resized(){}
    abstract void draw(Canvas c,float passed);
    void drop(){}
    /** A still picture needs something to show before the first step. */
    void demo(){}
    int shade(int which,double k){return Tint.mix(bg,hue[which&3],k<0?0:k>1?1:k);}
    static double hash(int a,int b){
        int x=a*374761393+b*668265263;x=(x^(x>>>13))*1274126177;return ((x^(x>>>16))&0x7fffffff)/2147483647d;
    }
    static double cycle(double x,double period){x%=period;return x<0?x+period:x;}
    void solid(int color){pen.setStyle(Paint.Style.FILL);pen.setColor(color);}
    void line(int color,float width){pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(width);pen.setColor(color);}

    /** Falling glyphs. */
    static final class Matrix extends Scenes {
        private static final String GLYPHS="ｱｲｳｴｵｶｷｸｹｺｻｼｽｾｿﾀﾁﾂﾃﾄﾅﾆﾇﾈﾉﾊﾋﾌﾍﾎﾏﾐﾑﾒﾓﾔﾕﾖﾗﾘﾙﾚﾛﾜﾝ0123456789VELA<>*+=:";
        private static final String[] ONE=new String[GLYPHS.length()];
        static{for(int i=0;i<ONE.length;i++)ONE[i]=GLYPHS.substring(i,i+1);}
        int frame(){return 70;}
        void draw(Canvas c,float passed){
            float cw=14*dp,ch=17*dp;int columns=(int)Math.ceil(w/cw),rows=(int)Math.ceil(h/ch)+1;
            pen.setTypeface(Typeface.MONOSPACE);pen.setTextAlign(Paint.Align.CENTER);pen.setTextSize(14*dp);pen.setStyle(Paint.Style.FILL);
            for(int x=0;x<columns;x++)for(int lane=0;lane<2;lane++){
                int id=x*2+lane;
                int tail=8+(int)(hash(id,1)*14),loop=rows+tail+(int)(hash(id,2)*rows);
                int head=(int)cycle(hash(id,3)*loop+t*(6+9*hash(id,4)),loop);
                for(int i=0;i<tail;i++){
                    int y=head-i;if(y<0||y>=rows)continue;
                    double k=1-(double)i/tail;
                    pen.setColor(shade(0,i==0?1:.12+.70*k*k));
                    int beat=(int)(t*(i==0?9:.7+hash(id,y)*1.6));
                    c.drawText(ONE[(int)(hash(id*131+y,beat)*ONE.length)%ONE.length],(x+.5f)*cw,(y+.8f)*ch,pen);
                }
            }
        }
    }
    /** Pipes grow, turn and fill the screen, then fade away. */
    static final class Pipes extends Scenes {
        private static final int COUNT=5;
        private static final int[] DX={0,1,0,-1},DY={-1,0,1,0};
        private final Random dice=new Random(7);
        private final int[] px=new int[COUNT],py=new int[COUNT],pd=new int[COUNT],pc=new int[COUNT];
        private Bitmap board;private Canvas ink;
        private boolean[] busy;
        private int columns,rows,drawn;private float cell,fade=1,wait;private boolean leaving;private int painted;
        int frame(){return 50;}
        void resized(){drop();}
        void drop(){board=null;ink=null;busy=null;}
        private void start(){
            cell=Math.max(18*dp,Math.min(w,h)/20f);columns=(int)Math.ceil(w/cell);rows=(int)Math.ceil(h/cell);
            // Half resolution. The pipes are thick and the picture stays light.
            board=Bitmap.createBitmap(Math.max(1,w/2),Math.max(1,h/2),Bitmap.Config.ARGB_8888);ink=new Canvas(board);ink.scale(.5f,.5f);
            clear();for(int i=0;i<90;i++)step();
        }
        private void clear(){
            busy=new boolean[columns*rows];drawn=0;fade=1;leaving=false;painted=hue[0]^bg;ink.drawColor(bg);
            for(int i=0;i<COUNT;i++)spawn(i);
        }
        private void spawn(int i){px[i]=dice.nextInt(columns);py[i]=dice.nextInt(rows);pd[i]=dice.nextInt(4);pc[i]=dice.nextInt(HUES*2);}
        private void step(){
            for(int i=0;i<COUNT;i++){
                int x=px[i],y=py[i],turn=pd[i];
                if(dice.nextInt(5)==0)turn=(turn+(dice.nextBoolean()?1:3))&3;
                int nx=x+DX[turn],ny=y+DY[turn];
                if(nx<0||ny<0||nx>=columns||ny>=rows){turn=(turn+1+dice.nextInt(3))&3;nx=x+DX[turn];ny=y+DY[turn];}
                if(nx<0||ny<0||nx>=columns||ny>=rows){spawn(i);continue;}
                int color=shade(pc[i],pc[i]<HUES?.92:.58);
                float x0=(x+.5f)*cell,y0=(y+.5f)*cell,x1=(nx+.5f)*cell,y1=(ny+.5f)*cell;
                pen.setStrokeCap(Paint.Cap.ROUND);
                line(bg,cell*.52f);ink.drawLine((x0+x1)/2,(y0+y1)/2,x1,y1,pen);
                line(color,cell*.36f);ink.drawLine(x0,y0,x1,y1,pen);
                line(Tint.mix(color,bg,.45),cell*.09f);ink.drawLine(x0,y0,x1,y1,pen);
                if(turn!=pd[i]){solid(color);ink.drawCircle(x0,y0,cell*.27f,pen);solid(Tint.mix(color,bg,.45));ink.drawCircle(x0,y0,cell*.10f,pen);}
                px[i]=nx;py[i]=ny;pd[i]=turn;
                int at=ny*columns+nx;if(!busy[at]){busy[at]=true;drawn++;}
                if(dice.nextInt(70)==0)spawn(i);
            }
        }
        void draw(Canvas c,float passed){
            if(board==null)start();
            // The palette or the tab has changed.
            if(painted!=(hue[0]^bg)&&passed>0&&!leaving)leaving=true;
            if(leaving){fade-=passed*1.1f;if(fade<=0)clear();}
            else if(passed>0){
                wait+=passed;
                for(int n=0;wait>.055f&&n<4;n++){wait-=.055f;step();}
                if(drawn>columns*rows*.62)leaving=true;
            }
            pen.setFilterBitmap(true);pen.setColor(0xff000000);pen.setAlpha(Math.round(255*Math.max(0,Math.min(1,fade))));
            place.set(0,0,w,h);c.drawBitmap(board,null,place,pen);pen.setAlpha(255);
        }
    }
    final RectF place=new RectF();
    /** Text fish, weeds and bubbles. */
    static final class Aquarium extends Scenes {
        private static final String[] RIGHT={"><(((º>","><>","><((°>",">=>","><{{{o>","·°><(((('>"};
        private static final String[] LEFT={"<º)))><","<><","<°))><","<=<","<o}}}><","<'))))><°·"};
        int frame(){return 60;}
        void draw(Canvas c,float passed){
            pen.setTypeface(Typeface.MONOSPACE);pen.setTextAlign(Paint.Align.CENTER);pen.setStyle(Paint.Style.FILL);
            float unit=9*dp;
            pen.setTextSize(15*dp);
            StringBuilder s=new StringBuilder();int n=(int)Math.ceil(w/unit)+2;
            for(int row=0;row<2;row++){
                s.setLength(0);
                for(int i=0;i<n;i++){double v=Math.sin(i*.55+t*(row==0?1.1:-.8)+row*2);s.append(v>.55?'^':v>-.35?'~':'-');}
                pen.setColor(shade(1,row==0?.85:.45));c.drawText(s.toString(),w/2f,(row==0?26:42)*dp,pen);
            }
            int weeds=Math.max(5,(int)(w/(62*dp)));
            for(int i=0;i<weeds;i++){
                float x=(float)((i+.2+.6*hash(i,11))*w/weeds);int tall=4+(int)(hash(i,12)*8);
                for(int j=0;j<tall;j++){
                    float sway=(float)(Math.sin(t*.9+i*1.7+j*.45)*j*.55*dp);
                    pen.setColor(shade(2,.9-.055*j));c.drawText((j+(int)(t*.8+i))%2==0?"(":")",x+sway,h-(j+.6f)*13*dp,pen);
                }
            }
            for(int i=0;i<24;i++){
                double life=5+6*hash(i,21),phase=cycle(t+hash(i,22)*life,life)/life;
                int turn=(int)Math.floor((t+hash(i,22)*life)/life);
                float x=(float)(hash(i,turn+31)*w+Math.sin(t*2+i)*4*dp),y=(float)(h-phase*(h-50*dp));
                pen.setTextSize((phase<.33?10:phase<.66?13:16)*dp);pen.setColor(shade(1,.30+.45*hash(i,23)));
                c.drawText(phase<.33?".":phase<.66?"o":"O",x,y,pen);
            }
            int fish=Math.max(9,Math.min(16,(int)(h/(62*dp))));
            for(int i=0;i<fish;i++){
                double near=hash(i,41);boolean right=hash(i,42)<.5;
                int kind=(int)(hash(i,43)*RIGHT.length)%RIGHT.length;String body=(right?RIGHT:LEFT)[kind];
                float size=(float)(13+13*near)*dp,span=body.length()*size*.62f;
                double road=w+2*span+60*dp,x=cycle(hash(i,44)*road+t*(13+30*near)*dp,road)-span;
                float y=(float)(64*dp+(h-150*dp)*((i+.5)/fish)+Math.sin(t*.7+i)*7*dp);
                pen.setTextSize(size);pen.setColor(shade(i,.45+.55*near));
                c.drawText(body,(float)(right?x:w-x),y,pen);
            }
        }
    }
    /** The spinning torus of letters. */
    static final class Donut extends Scenes {
        private static final String RAMP=".,-~:;=!*#$@";
        private static final int COLUMNS=54,ROWS=30,AROUND=84,ALONG=220;
        private static final float[] CI=new float[AROUND],SI=new float[AROUND],CJ=new float[ALONG],SJ=new float[ALONG];
        static{
            for(int i=0;i<AROUND;i++){CI[i]=(float)Math.cos(i*2*Math.PI/AROUND);SI[i]=(float)Math.sin(i*2*Math.PI/AROUND);}
            for(int j=0;j<ALONG;j++){CJ[j]=(float)Math.cos(j*2*Math.PI/ALONG);SJ[j]=(float)Math.sin(j*2*Math.PI/ALONG);}
        }
        private final float[] depth=new float[COLUMNS*ROWS];
        private final byte[] light=new byte[COLUMNS*ROWS];
        private final char[][] text=new char[3][COLUMNS];
        int frame(){return 60;}
        /** Brightness 1..12 for every cell the torus covers, 0 elsewhere. */
        static void render(double a,double b,float[] depth,byte[] light){
            java.util.Arrays.fill(depth,0);java.util.Arrays.fill(light,(byte)0);
            float ca=(float)Math.cos(a),sa=(float)Math.sin(a),cb=(float)Math.cos(b),sb=(float)Math.sin(b);
            for(int i=0;i<AROUND;i++){
                float ring=2+CI[i],up=SI[i];
                for(int j=0;j<ALONG;j++){
                    float x=ring*CJ[j],z0=ring*SJ[j];
                    float y1=up*ca-z0*sa,z1=up*sa+z0*ca,x2=x*cb-y1*sb,y2=x*sb+y1*cb,near=1/(z1+5.4f);
                    int col=(int)(COLUMNS/2f+COLUMNS*.78f*near*x2),row=(int)(ROWS/2f-ROWS*.80f*near*y2);
                    if(col<0||row<0||col>=COLUMNS||row>=ROWS)continue;
                    int at=row*COLUMNS+col;if(near<=depth[at])continue;
                    // The normal turned in the same way, lit from above and from the viewer.
                    float nx=CI[i]*CJ[j],nz0=CI[i]*SJ[j],ny1=SI[i]*ca-nz0*sa,nz=SI[i]*sa+nz0*ca,ny=nx*sb+ny1*cb;
                    float l=(ny-nz)*.7071f;
                    depth[at]=near;light[at]=(byte)(l<=0?1:1+Math.min(11,(int)(l*11.5f)));
                }
            }
        }
        void draw(Canvas c,float passed){
            render(1+t*.75,t*.42,depth,light);
            pen.setTypeface(Typeface.MONOSPACE);pen.setTextAlign(Paint.Align.LEFT);pen.setStyle(Paint.Style.FILL);
            pen.setTextSize(20*dp);float advance=pen.measureText("@");if(advance<=0)advance=12*dp;
            float cell=Math.min(w*1.04f,h*.66f)/COLUMNS;pen.setTextSize(20*dp*cell/advance);
            float high=cell*1.86f,left=(w-COLUMNS*cell)/2,top=h*.45f-ROWS*high/2;
            for(int r=0;r<ROWS;r++){
                boolean[] any=new boolean[3];
                for(char[] part:text)java.util.Arrays.fill(part,' ');
                for(int x=0;x<COLUMNS;x++){
                    int v=light[r*COLUMNS+x];if(v==0)continue;
                    int level=v<5?0:v<9?1:2;text[level][x]=RAMP.charAt(v-1);any[level]=true;
                }
                for(int k=0;k<3;k++)if(any[k]){pen.setColor(shade(k==2?0:k==1?0:3,k==0?.45:k==1?.72:1));c.drawText(new String(text[k]),left,top+(r+.8f)*high,pen);}
            }
        }
    }
    /** Base for pictures made of square cells. */
    abstract static class Cells extends Scenes {
        int columns,rows,want;float cell;
        int[] pixels;private Bitmap grid;
        void resized(){grid=null;pixels=null;}
        void drop(){grid=null;pixels=null;}
        abstract void begin();
        abstract void fill(float passed);
        void draw(Canvas c,float passed){
            if(pixels==null){
                cell=Math.max(want*dp,(float)Math.sqrt((double)w*h/22000));
                columns=Math.max(4,(int)Math.ceil(w/cell));rows=Math.max(4,(int)Math.ceil(h/cell));
                pixels=new int[columns*rows];grid=Bitmap.createBitmap(columns,rows,Bitmap.Config.ARGB_8888);begin();
            }
            fill(passed);
            grid.setPixels(pixels,0,columns,0,0,columns,rows);
            place.set(0,0,columns*cell,rows*cell);pen.setFilterBitmap(false);pen.setAlpha(255);c.drawBitmap(grid,null,place,pen);
        }
    }
    /** Conway's Game of Life. Dead cells leave a fading trace. */
    static final class Life extends Cells {
        private final Random dice=new Random(23);
        private boolean[] now,next;private float[] heat;private int[] tone;
        private float wait;private int still,before,age;
        Life(){want=9;}
        int frame(){return 60;}
        void begin(){
            now=new boolean[columns*rows];next=new boolean[columns*rows];heat=new float[columns*rows];tone=new int[columns*rows];
            seed();for(int i=0;i<26;i++)turn();
        }
        void seed(){
            age=still=0;
            for(int y=0;y<rows;y++)for(int x=0;x<=columns/2;x++){
                boolean on=dice.nextInt(100)<27;int a=y*columns+x,b=y*columns+columns-1-x;
                now[a]=now[b]=on;int k=dice.nextInt(HUES);tone[a]=tone[b]=k;
            }
        }
        /** The edges are joined, so gliders never leave. Returns the population. */
        static int step(boolean[] now,boolean[] next,int[] tone,int columns,int rows){
            int alive=0;
            for(int y=0;y<rows;y++){
                int up=(y+rows-1)%rows*columns,mid=y*columns,down=(y+1)%rows*columns;
                for(int x=0;x<columns;x++){
                    int l=(x+columns-1)%columns,r=(x+1)%columns,n=0,first=-1;
                    int[] around={up+l,up+x,up+r,mid+l,mid+r,down+l,down+x,down+r};
                    for(int at:around)if(now[at]){n++;if(first<0)first=at;}
                    boolean on=n==3||n==2&&now[mid+x];
                    if(on&&!now[mid+x]&&first>=0)tone[mid+x]=tone[first];
                    next[mid+x]=on;if(on)alive++;
                }
            }
            return alive;
        }
        private void turn(){
            int alive=step(now,next,tone,columns,rows);boolean[] swap=now;now=next;next=swap;
            still=Math.abs(alive-before)<=2?still+1:0;before=alive;
            if(++age>700||still>45||alive<columns*rows/90)seed();
            for(int i=0;i<heat.length;i++)heat[i]=now[i]?Math.min(1,heat[i]+.34f):heat[i]*.80f;
        }
        void fill(float passed){
            wait+=passed;
            for(int n=0;wait>.12f&&n<3;n++){wait-=.12f;turn();}
            for(int i=0;i<pixels.length;i++)pixels[i]=heat[i]<.04f?bg:shade(tone[i],now[i]?.45+.55*heat[i]:heat[i]*.42);
        }
    }
    /** Pixel fire from old games. */
    static final class Fire extends Cells {
        private final Random dice=new Random(5);
        private int[] heat;private final int[] ramp=new int[37];private float wait;
        Fire(){want=5;}
        int frame(){return 50;}
        void begin(){
            heat=new int[columns*rows];
            for(int x=0;x<columns;x++)heat[(rows-1)*columns+x]=36;
            for(int i=0;i<rows;i++)burn(1.3f);
        }
        private void burn(float height){
            // Tall screens need slower cooling, otherwise the flames end near the edge.
            float cool=36f/(rows*.42f*height);
            for(int y=1;y<rows;y++)for(int x=0;x<columns;x++){
                int v=heat[y*columns+x],side=dice.nextInt(3)-1,to=(y-1)*columns+Math.max(0,Math.min(columns-1,x+side));
                heat[to]=v==0?0:Math.max(0,v-(dice.nextFloat()<cool*1.02f?1+(dice.nextInt(9)==0?1:0):0));
            }
        }
        void fill(float passed){
            wait+=passed;
            for(int n=0;wait>.05f&&n<2;n++){wait-=.05f;burn((float)(1+.28*Math.sin(t*.5)+.12*Math.sin(t*1.3)));}
            for(int i=0;i<37;i++){double k=i/36d;ramp[i]=i==0?bg:k<.45?shade(1,k*1.9):Tint.mix(shade(1,.86+.14*k),hue[3],(k-.45)*1.7);}
            for(int i=0;i<pixels.length;i++)pixels[i]=ramp[heat[i]];
        }
    }
    /** Flight through the stars. */
    static final class Stars extends Scenes {
        private static final int COUNT=170;
        int frame(){return 33;}
        void draw(Canvas c,float passed){
            pen.setStrokeCap(Paint.Cap.ROUND);
            float cx=w/2f,cy=h*.42f,reach=(float)Math.hypot(w,h)*.62f;
            for(int i=0;i<COUNT;i++){
                double pace=.10+.10*hash(i,3),life=hash(i,2)+t*pace;int turn=(int)Math.floor(life);double p=life-turn;
                double angle=hash(i,turn*7+5)*2*Math.PI,far=.10+.90*hash(i,turn*7+6);
                double z=1.02-p,r=far*.16/z,back=far*.16/(z+.018+.03*p);
                if(r>1.5)continue;
                float dx=(float)Math.cos(angle)*reach,dy=(float)Math.sin(angle)*reach;
                line(shade(i%7==0?1:i%5==0?3:0,Math.min(1,.10+p*1.25)),(float)(.7+2.6*p*p)*dp);
                c.drawLine(cx+dx*(float)back,cy+dy*(float)back,cx+dx*(float)r,cy+dy*(float)r+.1f,pen);
            }
        }
    }
    /** Drifting nodes join when they come close. A signal sometimes runs along a link. */
    static final class Net extends Scenes {
        private float[] x,y;
        int frame(){return 42;}
        void draw(Canvas c,float passed){
            int n=Math.max(18,Math.min(46,(int)((double)w*h/(8200*dp*dp))));
            if(x==null||x.length!=n){x=new float[n];y=new float[n];}
            for(int i=0;i<n;i++){
                x[i]=(float)(w*(.5+.56*Math.sin(t*(.035+.06*hash(i,1))+hash(i,2)*6.283)));
                y[i]=(float)(h*(.5+.55*Math.sin(t*(.030+.05*hash(i,3))+hash(i,4)*6.283)));
            }
            float reach=118*dp;pen.setStrokeCap(Paint.Cap.ROUND);
            for(int i=0;i<n;i++)for(int j=i+1;j<n;j++){
                float dx=x[j]-x[i],dy=y[j]-y[i],q=(dx*dx+dy*dy)/(reach*reach);
                if(q>=1)continue;
                double k=1-Math.sqrt(q);
                line(shade(i,.10+.75*k),(float)(.8+1.5*k)*dp);c.drawLine(x[i],y[i],x[j],y[j],pen);
                double run=cycle(t*.42+hash(i,j+60)*5,5);
                if(run<1){solid(shade(1,1));c.drawCircle(x[i]+dx*(float)run,y[i]+dy*(float)run,2.6f*dp,pen);}
            }
            for(int i=0;i<n;i++){
                float r=(float)(2.4+3.2*hash(i,5))*dp;
                solid(shade(i,.28));c.drawCircle(x[i],y[i],r*(float)(1.9+.3*Math.sin(t*1.4+i)),pen);
                solid(shade(i,1));c.drawCircle(x[i],y[i],r,pen);
            }
        }
    }
    /** Falling petals. */
    static final class Petals extends Scenes {
        private final Path petal=new Path();
        Petals(){
            petal.moveTo(0,1);petal.cubicTo(-.95f,.45f,-.75f,-.75f,-.16f,-1);petal.lineTo(0,-.74f);petal.lineTo(.16f,-1);petal.cubicTo(.75f,-.75f,.95f,.45f,0,1);petal.close();
        }
        int frame(){return 33;}
        void draw(Canvas c,float passed){
            int n=Math.max(26,Math.min(54,(int)((double)w*h/(7600*dp*dp))));float edge=26*dp;
            for(int i=0;i<n;i++){
                double near=(i+.5)/n,speed=(20+34*near)*dp,tall=h+2*edge,wide=w+2*edge;
                double y=cycle(hash(i,1)*tall+t*speed,tall)-edge;
                double x=cycle(hash(i,2)*wide+t*(9+13*near)*dp+Math.sin(t*(.5+.5*hash(i,3))+i)*(14+16*near)*dp,wide)-edge;
                float r=(float)(4.5+8.5*near)*dp;double spin=t*(30+60*hash(i,4))*(hash(i,5)<.5?-1:1)+i*47;
                c.save();c.translate((float)x,(float)y);c.rotate((float)spin);
                // The petal turns in the air, so it looks narrower for a moment.
                c.scale(r*(float)(.35+.65*Math.abs(Math.cos(t*(.8+hash(i,6))+i))),r);
                solid(shade(i%4==3?3:0,.35+.65*near));c.drawPath(petal,pen);c.restore();
            }
        }
    }
    /** The boat of Vela on endless waves. */
    static final class Sea extends Scenes {
        private final Path wave=new Path(),sail=new Path(),jib=new Path(),hull=new Path();
        Sea(){
            sail.moveTo(-1,-13);sail.quadTo(-9,-7,-11,3);sail.lineTo(-1,3);sail.close();
            jib.moveTo(2,-9);jib.lineTo(2,3);jib.lineTo(9,3);jib.close();
            hull.moveTo(-13,5);hull.lineTo(12,5);hull.quadTo(9,10,4,10);hull.lineTo(-7,10);hull.quadTo(-11,9,-13,5);hull.close();
        }
        private double height(int layer,double x){
            double a=(7+3.2*layer)*dp,l=(120+38*layer)*dp,v=layer%2==0?.55:-.42;
            return Math.sin(x/l*6.283+t*v*(1+.12*layer))*a+Math.sin(x/(l*.41)*6.283-t*v*1.7+layer)*a*.32;
        }
        void draw(Canvas c,float passed){
            for(int i=0;i<46;i++){
                float r=(float)(.7+1.3*hash(i,3))*dp;solid(shade(1,.22+.5*Math.abs(Math.sin(t*.8+i))));
                c.drawCircle((float)(hash(i,1)*w),(float)(hash(i,2)*h*.55),r,pen);
            }
            float mx=w*.76f,my=h*.17f,mr=Math.min(w,h)*.085f;
            solid(shade(3,.20));c.drawCircle(mx,my,mr*(1.42f+.05f*(float)Math.sin(t)),pen);solid(shade(3,.80));c.drawCircle(mx,my,mr,pen);
            for(int layer=0;layer<5;layer++){
                float level=h*(.60f+.085f*layer);
                if(layer==3){
                    double road=w+150*dp,x=cycle(road*.42+t*17*dp,road)-75*dp,y=level+height(3,x);
                    double lean=(height(3,x+9*dp)-height(3,x-9*dp))/(18*dp);float z=4.1f*dp;
                    c.save();c.translate((float)x,(float)y-8f*z);c.rotate((float)Math.toDegrees(Math.atan(lean))*.45f+(float)Math.sin(t*1.3)*2.4f);c.scale(z,z);
                    solid(shade(0,.82));c.drawPath(sail,pen);solid(shade(1,.95));c.drawPath(jib,pen);solid(shade(0,1));c.drawPath(hull,pen);c.restore();
                }
                wave.reset();wave.moveTo(-dp,h+dp);
                for(float x=-dp;x<=w+9*dp;x+=9*dp)wave.lineTo(x,level+(float)height(layer,x));
                wave.lineTo(w+9*dp,h+dp);wave.close();solid(shade(layer%2==0?0:2,.26+.10*layer));c.drawPath(wave,pen);
            }
        }
    }
    /** Bars follow the real speed of the tunnel. Without traffic they breathe slowly. */
    static final class Bars extends Scenes {
        private float power;private float[] level;
        void demo(){power=.62f;}
        int frame(){return 40;}
        void draw(Canvas c,float passed){
            int n=Math.max(12,(int)(w/(15*dp)));if(level==null||level.length!=n)level=new float[n];
            power+=(traffic-power)*Math.min(1,passed*3);
            float gap=w/(float)n,base=h*.80f;
            for(int i=0;i<n;i++){
                double x=(i+.5)/n,mid=1-Math.abs(x-.5)*1.1;
                double idle=.10+.055*Math.sin(t*1.1+i*.42)+.035*Math.sin(t*.7-i*.23);
                double beat=.35+.65*Math.abs(Math.sin(t*(2.1+3.4*hash(i,1))+hash(i,2)*6.283)*Math.sin(t*(1.1+1.7*hash(i,3))+i));
                float aim=(float)(idle*mid+power*.62*beat*mid);
                level[i]=passed==0?aim:aim>level[i]?level[i]+(aim-level[i])*Math.min(1,passed*13):level[i]+(aim-level[i])*Math.min(1,passed*4.5f);
                float tall=level[i]*h,half=gap*.32f,cell=9*dp;int cells=Math.max(1,Math.round(tall/cell));
                for(int j=0;j<cells;j++){
                    double k=(double)j*cell/(h*.55);
                    solid(k<.45?Tint.mix(shade(0,.62),hue[1],k*1.2):Tint.mix(hue[1],hue[3],Math.min(1,(k-.45)*2)));
                    c.drawRoundRect((i+.5f)*gap-half,base-(j+1)*cell+2*dp,(i+.5f)*gap+half,base-j*cell,2*dp,2*dp,pen);
                }
                for(int j=0;j<cells/3;j++){
                    solid(shade(0,.34*(1-3.0*j/cells)));
                    c.drawRoundRect((i+.5f)*gap-half,base+j*cell+4*dp,(i+.5f)*gap+half,base+(j+1)*cell+2*dp,2*dp,2*dp,pen);
                }
            }
        }
    }
}
