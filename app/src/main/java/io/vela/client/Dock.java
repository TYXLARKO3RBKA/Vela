package io.vela.client;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.view.animation.PathInterpolator;

/** The floating menu. The chosen item opens and shows its name, and a drop of light flows over to it. */
final class Dock extends ViewGroup {
    private static final int HIGH=60,SIDE=58,IN=6;
    private final Art a;
    private final View[] links=new View[3],on=new View[3],off=new View[3],words=new View[3];
    private final float[] open=new float[3],before=new float[3];
    private final Drawable back;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private int count,chosen=-1;
    private float left,right,oldLeft,oldRight,squash;
    private ValueAnimator flow;
    Dock(Art art){
        super(art.ctx);a=art;setWillNotDraw(false);setClipChildren(true);
        back=a.round(a.card,HIGH/2f);back.setCallback(this);
        setOutlineProvider(new ViewOutlineProvider(){public void getOutline(View v,Outline o){Rect b=back.getBounds();o.setRoundRect(b,b.height()/2f);}});
        setElevation(a.dp(a.glass==null?7:3));
    }
    @Override protected boolean verifyDrawable(Drawable d){return d==back||super.verifyDrawable(d);}
    /** An item with its two icons and its name. */
    void item(View link,View active,View idle,View word){
        links[count]=link;on[count]=active;off[count]=idle;words[count++]=word;addView(link,new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.MATCH_PARENT));
    }
    void choose(int next){
        if(next==chosen)return;
        boolean first=chosen<0||getWidth()==0||!isShown()||!ValueAnimator.areAnimatorsEnabled();chosen=next;
        for(int i=0;i<count;i++)links[i].setSelected(i==next);
        if(flow!=null)flow.cancel();
        if(first){for(int i=0;i<count;i++)open[i]=i==next?1:0;squash=0;arrange();left=links[next].getLeft();right=links[next].getRight();invalidate();return;}
        System.arraycopy(open,0,before,0,3);oldLeft=left;oldRight=right;
        PathInterpolator soft=new PathInterpolator(.3f,0,.1f,1);
        flow=ValueAnimator.ofFloat(0,1);flow.setDuration(a.ms(470));flow.setInterpolator(new android.view.animation.LinearInterpolator());
        flow.addUpdateListener(v->{
            float t=(float)v.getAnimatedValue(),grow=spring(t);
            for(int i=0;i<count;i++)open[i]=before[i]+((i==chosen?1:0)-before[i])*grow;
            arrange();
            // The edge in front runs ahead, the one behind catches up. In between the drop is long and thin.
            float ahead=soft.getInterpolation(Math.min(1,t*1.5f)),behind=soft.getInterpolation(Math.max(0,(t-.16f)/.84f));
            boolean forward=links[chosen].getLeft()>oldLeft;
            left=oldLeft+(links[chosen].getLeft()-oldLeft)*(forward?behind:ahead);
            right=oldRight+(links[chosen].getRight()-oldRight)*(forward?ahead:behind);
            squash=(float)Math.sin(Math.PI*Math.min(1,t*1.15f))*.17f;invalidate();
        });
        flow.start();
    }
    /** A soft spring: a little too far, then back. */
    static float spring(float t){return t<=0?0:t>=1?1:(float)(1-Math.exp(-6.2*t)*Math.cos(7.2*t)*(1-t*t*t));}
    @Override protected void onMeasure(int ws,int hs){
        int free=MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED),high=a.dp(HIGH),widest=0;
        for(int i=0;i<count;i++){links[i].measure(free,MeasureSpec.makeMeasureSpec(high,MeasureSpec.EXACTLY));widest=Math.max(widest,links[i].getMeasuredWidth());}
        setMeasuredDimension(Math.min(MeasureSpec.getMode(ws)==MeasureSpec.UNSPECIFIED?Integer.MAX_VALUE:MeasureSpec.getSize(ws),a.dp(IN*2+SIDE*2)+Math.round(widest*1.1f)),high);
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        arrange();if(chosen>=0&&(flow==null||!flow.isRunning())){left=links[chosen].getLeft();right=links[chosen].getRight();}
    }
    /** Places the items without a new measuring of the whole screen. */
    private void arrange(){
        float total=0;float[] wide=new float[3];
        for(int i=0;i<count;i++){wide[i]=a.dp(SIDE)+(Math.max(a.dp(SIDE),links[i].getMeasuredWidth())-a.dp(SIDE))*Math.max(0,open[i]);total+=wide[i];}
        float x=(getWidth()-total)/2;int high=getHeight();
        back.setBounds(Math.round(x-a.dp(IN)),0,Math.round(x+total+a.dp(IN)),high);
        for(int i=0;i<count;i++){
            links[i].layout(Math.round(x),0,Math.round(x+wide[i]),high);x+=wide[i];
            float part=Math.max(0,Math.min(1,open[i]));
            on[i].setAlpha(part);off[i].setAlpha(1-part);words[i].setAlpha(part*part);
            float jelly=1+.16f*(float)Math.sin(Math.PI*part)*(i==chosen?1:0);on[i].setScaleX(jelly);on[i].setScaleY(jelly);off[i].setScaleX(jelly);off[i].setScaleY(jelly);
        }
        invalidateOutline();
    }
    @Override protected void onDraw(Canvas c){
        back.draw(c);
        if(chosen<0)return;
        float in=a.dp(IN),high=(getHeight()-2*in)*(1-squash),top=(getHeight()-high)/2,round=high/2;
        pen.setStyle(Paint.Style.FILL);pen.setColor(a.glass==null?a.soft:a.primary);if(a.glass!=null)pen.setAlpha(a.dark?66:46);
        c.drawRoundRect(left,top,right,top+high,round,round,pen);
        if(a.glass!=null&&!a.glass.matte){
            float line=a.dp(1);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(line);pen.setColor(0xffffffff);pen.setAlpha(a.dark?52:150);
            c.drawRoundRect(left+line/2,top+line/2,right-line/2,top+high-line/2,round,round,pen);
        }
        pen.setAlpha(255);
    }
    @Override protected void onDetachedFromWindow(){if(flow!=null)flow.cancel();super.onDetachedFromWindow();}
}
