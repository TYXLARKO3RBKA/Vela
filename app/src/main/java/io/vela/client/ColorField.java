package io.vela.client;

import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** One-finger palette. Saturation and brightness are in the square, the hue is in the strip below. */
final class ColorField extends View {
    interface Pick{void color(int value);}
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG),ring=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box=new RectF(),strip=new RectF();
    private final float[] hsv={210,.5f,1};
    private final float density;
    private final Pick pick;
    private Shader across,down,rainbow;
    private int part;
    ColorField(Art a,Pick pick){
        super(a.ctx);this.pick=pick;density=a.ctx.getResources().getDisplayMetrics().density;
        ring.setStyle(Paint.Style.STROKE);
    }
    /** Grey and black have no hue of their own. The strip then keeps its place. */
    void show(int color){
        float[] next=new float[3];Tint.hsv(color,next);
        if(next[1]<.004f||next[2]<.004f)next[0]=hsv[0];
        if(next[2]<.004f)next[1]=hsv[1];
        if(next[0]!=hsv[0])across=null;
        System.arraycopy(next,0,hsv,0,3);invalidate();
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        // Side margins keep the round handles inside the view.
        float edge=12*density,bar=26*density;
        strip.set(edge,h-bar-edge/2,w-edge,h-edge/2);box.set(edge,edge/2,w-edge,strip.top-16*density);
        down=new LinearGradient(0,box.top,0,box.bottom,0x00000000,0xff000000,Shader.TileMode.CLAMP);
        int[] hues=new int[13];for(int i=0;i<13;i++)hues[i]=Tint.hsv(i*30,1,1);
        rainbow=new LinearGradient(strip.left,0,strip.right,0,hues,null,Shader.TileMode.CLAMP);
        across=null;
    }
    @Override protected void onDraw(Canvas c){
        if(box.width()<1||box.height()<1)return;
        if(across==null)across=new LinearGradient(box.left,0,box.right,0,0xffffffff,Tint.hsv(hsv[0],1,1),Shader.TileMode.CLAMP);
        float corner=20*density;
        paint.setColor(0xffffffff);
        for(Shader s:new Shader[]{across,down}){paint.setShader(s);c.drawRoundRect(box,corner,corner,paint);}
        paint.setShader(rainbow);c.drawRoundRect(strip,strip.height()/2,strip.height()/2,paint);paint.setShader(null);
        handle(c,box.left+hsv[1]*box.width(),box.bottom-hsv[2]*box.height(),Tint.hsv(hsv[0],hsv[1],hsv[2]));
        handle(c,strip.left+hsv[0]/360*strip.width(),strip.centerY(),Tint.hsv(hsv[0],1,1));
    }
    private void handle(Canvas c,float x,float y,int color){
        float r=11*density;
        paint.setColor(color);c.drawCircle(x,y,r,paint);
        ring.setStrokeWidth(5*density);ring.setColor(0x55000000);c.drawCircle(x,y,r,ring);
        ring.setStrokeWidth(3*density);ring.setColor(0xffffffff);c.drawCircle(x,y,r,ring);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                part=e.getY()<(box.bottom+strip.top)/2?1:2;
                // The sheet must not scroll while the finger picks a colour.
                if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
                move(e.getX(),e.getY());return true;
            case MotionEvent.ACTION_MOVE:if(part!=0)move(e.getX(),e.getY());return true;
            case MotionEvent.ACTION_UP:if(part!=0){move(e.getX(),e.getY());part=0;performClick();}return true;
            case MotionEvent.ACTION_CANCEL:part=0;return true;
            default:return true;
        }
    }
    @Override public boolean performClick(){super.performClick();return true;}
    private static float share(float v,float from,float size){return size<=0?0:Math.max(0,Math.min(1,(v-from)/size));}
    private void move(float x,float y){
        if(part==1){hsv[1]=share(x,box.left,box.width());hsv[2]=1-share(y,box.top,box.height());}
        else{hsv[0]=Math.min(359.9f,360*share(x,strip.left,strip.width()));across=null;}
        invalidate();pick.color(Tint.hsv(hsv[0],hsv[1],hsv[2]));
    }
}
