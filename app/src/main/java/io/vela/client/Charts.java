package io.vela.client;
import android.view.View;
import android.os.SystemClock;
import android.graphics.*;
import android.widget.*;
import java.util.*;
import java.io.*;

final class Charts {
    static final class Speed extends View {
        final Ui ui;
        long at,rx,tx;
        private final Path trace=new Path();
        final long[][] series=new long[2][50];
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean bits;
        int contentAlpha;
        Speed(Ui ui){
            super(ui);this.ui=ui;applySettings();
        }
        private boolean keep;
        /** A tile keeps its place before the first traffic, or the layout would have a hole. */
        void keep(boolean on){keep=on;applySettings();}
        void applySettings(){
            style(keep&&!ui.app.prefs.contains(Rate.BACKGROUND)?0:Backdrop.graph(ui.app),ui.app.prefs.getInt(Rate.CONTENT,0),
                ui.app.prefs.getBoolean(Rate.BITS,true));
            setVisibility((keep||ui.app.started!=0)&&contentAlpha>0?VISIBLE:GONE);
        }
        void style(int background,int content,boolean showBits){
            contentAlpha=Rate.alpha(content);bits=showBits;
            int alpha=Rate.alpha(background);
            setBackground(alpha==0||contentAlpha==0?null:ui.a.round((ui.a.card&0xffffff)|(alpha<<24),20));
            invalidate();
        }
        void sample(){
            App app=ui.app;
            if(app.started==0){
                if(at!=0)for(long[] s:series)Arrays.fill(s,0);
                setVisibility(keep&&contentAlpha>0?VISIBLE:GONE);at=0;return;
            }
            setVisibility(contentAlpha==0?GONE:VISIBLE);
            long now=SystemClock.elapsedRealtime();
            if(contentAlpha==0){at=0;return;}
            if(at!=0&&now-at>3500){at=0;for(long[] s:series)Arrays.fill(s,0);}
            if(now-at<850)return;
            for(int i=0;i<2;i++){
                long[] s=series[i];System.arraycopy(s,1,s,0,s.length-1);
                s[s.length-1]=at==0?0:Rate.perSecond(i==0?app.rx-rx:app.tx-tx,now-at);
            }
            rx=app.rx;tx=app.tx;at=now;invalidate();
        }
        protected void onDraw(Canvas c){
            if(contentAlpha==0)return;
            float pad=ui.d(14),w=getWidth()-2*pad,h=getHeight()-ui.d(39);
            long max=1024;for(long[] s:series)for(long value:s)max=Math.max(max,value);
            for(int line=0;line<2;line++){
                long[] s=series[line];paint.setColor(line==0?ui.a.primary:ui.a.good);
                paint.setStyle(Paint.Style.FILL);paint.setTextSize(ui.d(13));
                paint.setAlpha(contentAlpha);
                String label=(line==0?"↓  ":"↑  ")+Rate.label(s[s.length-1],bits,ui.app.prefs.getBoolean("en",false));
                float need=paint.measureText(label);
                if(need>w*.48f)paint.setTextSize(paint.getTextSize()*w*.48f/need);
                c.drawText(label,pad+line*w*.51f,ui.d(21),paint);
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(ui.d(2));paint.setStrokeJoin(Paint.Join.ROUND);
                Path p=trace;p.rewind();
                for(int i=0;i<s.length;i++){
                    float x=pad+i*w/(s.length-1),y=getHeight()-ui.d(10)-s[i]*h/max;
                    if(i==0)p.moveTo(x,y);else p.lineTo(x,y);
                }
                c.drawPath(p,paint);
            }
        }
    }
    static String country(String name){
        int[] codes=name.codePoints().toArray();
        for(int i=1;i<codes.length;i++){
            int a=codes[i-1]-0x1f1e6,b=codes[i]-0x1f1e6;
            if(a>=0&&a<26&&b>=0&&b<26)return ""+(char)('A'+a)+(char)('A'+b);
        }
        if(name.matches("^[A-Z]{2}([ #·_-].*)?$"))return name.substring(0,2);
        return "";
    }
    static class MapView extends View {
        final Path land=new Path(),marked=new Path();
        final Map<String,PointF> dots=new HashMap<>();
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Ui ui;
        MapView(Ui ui,Set<String> countries){
            super(ui);this.ui=ui;setBackground(ui.a.round(ui.a.tint,18));
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(ui.getAssets().open("world.bin")))){
                while(true){
                    String code=""+(char)in.readUnsignedByte()+(char)in.readUnsignedByte();
                    float cx=180+in.readShort()/100f,cy=90-in.readShort()/100f;
                    boolean selected=countries.contains(code);
                    Path shape=selected?marked:land;
                    if(selected)dots.put(code,new PointF(cx,cy));
                    int n=in.readUnsignedShort();
                    for(int i=0;i<n;i++){
                        float x=180+in.readShort()/100f,y=90-in.readShort()/100f;
                        if(i==0)shape.moveTo(x,y);else shape.lineTo(x,y);
                    }
                    shape.close();
                }
            }catch(IOException end){}
        }
        protected void onDraw(Canvas c){
            float k=Math.min(getWidth()/370f,getHeight()/161f);
            c.save();c.translate(getWidth()/2f-180*k,getHeight()/2f-76*k);c.scale(k,k);
            p.setColor(ui.a.edge);c.drawPath(land,p);p.setColor(Art.mix(ui.a.primary,ui.a.card,.45f));c.drawPath(marked,p);
            for(PointF center:dots.values()){
                p.setColor(ui.a.card);c.drawCircle(center.x,center.y,4,p);
                p.setColor(ui.a.primary);c.drawCircle(center.x,center.y,2.8f,p);
            }
            c.restore();
        }
    }
}
