package io.vela.client;

import android.graphics.*;
import java.util.Random;

/** Vector landscape in a 360 × 144 viewport. Hills, clouds and particles are independent layers. */
final class Alpine {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path cloud=new Path(),trees=new Path(),snow=new Path(),slope=new Path();
    private final float[] px=new float[80],py=new float[80],size=new float[80];
    private final int[] ridge=new int[5];
    private final Shader shade=new LinearGradient(0,0,360,0,
        new int[]{0xc2060c22,0x77070d29,0x00080d26,0x10080d26,0xb40a1232},
        new float[]{0,.29f,.44f,.56f,1},Shader.TileMode.CLAMP);
    private Shader sky,halo;
    private Daylight light;
    private int minute=-1,rise=-1,set=-1,weather=-1;
    Alpine(){
        cloud.moveTo(-44,0);
        cloud.quadTo(-43,-3,-30,-4);cloud.quadTo(-24,-12,-14,-8);
        cloud.cubicTo(-9,-25,11,-24,14,-10);
        cloud.quadTo(24,-14,31,-5);cloud.quadTo(46,-4,52,0);
        cloud.quadTo(-4,3,-44,0);cloud.close();
        Random random=new Random(940);
        for(int i=0;i<80;i++){
            px[i]=random.nextFloat()*390;py[i]=random.nextFloat()*164;size[i]=.45f+random.nextFloat()*.7f;
        }
        for(float x=0;x<366;x+=2+random.nextFloat()*3){
            float ground=126+11*(float)Math.sin((x-52)/75)-Math.max(0,x-285)*.22f;
            float height=(4+random.nextFloat()*15)*(.23f+.77f*Math.abs(x-183)/183);
            for(int j=0;j<3;j++){
                float half=height*(.13f+j*.05f),y=ground-height+j*height*.22f;
                trees.moveTo(x,y);trees.lineTo(x+half,y+height*.56f);
                trees.lineTo(x-half,y+height*.56f);trees.close();
            }
            trees.addRect(x-.45f,ground-height*.22f,x+.45f,ground+3,Path.Direction.CW);
            trees.addRect(x,ground-1,x+5,150,Path.Direction.CW);
        }
        // Snow follows the far summit at x=240 and the near summit at x=160.
        cap(240,58,1.08f);cap(160,65,.95f);
    }
    private void cap(float x,float y,float k){
        snow.moveTo(x-25*k,y+10*k);snow.lineTo(x,y);snow.lineTo(x+26*k,y+12*k);
        snow.lineTo(x+10*k,y+8*k);snow.lineTo(x+12*k,y+12*k);snow.lineTo(x+3*k,y+7*k);
        snow.lineTo(x-4*k,y+14*k);snow.lineTo(x-5*k,y+8*k);snow.lineTo(x-12*k,y+11*k);
        snow.lineTo(x-11*k,y+7*k);snow.close();
        slope.moveTo(x,y);slope.lineTo(x+27*k,y+12*k);slope.lineTo(x+38*k,y+24*k);
        slope.lineTo(x+5*k,y+11*k);slope.lineTo(x-1*k,y+9*k);slope.close();
    }
    private void tune(int now,int sunrise,int sunset,int effect){
        if(now==minute&&rise==sunrise&&set==sunset&&weather==effect)return;
        minute=now;rise=sunrise;set=sunset;weather=effect;
        light=new Daylight(minute,rise,set);
        boolean overcast=effect>=Weather.RAIN;
        int haze=effect==Weather.RAIN?0xff263c5c:effect==Weather.FOG?0xff93adbd:0xff819cbd;
        int top=Art.mix(0xff000000|light.color[0],haze,overcast?.50f:0);
        int base=Art.mix(0xff000000|light.color[1],haze,overcast?.48f:0);
        sky=new LinearGradient(0,0,0,90,top,base,Shader.TileMode.CLAMP);
        int tint=light.moon?0x65c9deff:0x9fffe197;
        halo=new RadialGradient(360*light.x,144*light.y,56,tint,tint&0xffffff,Shader.TileMode.CLAMP);
        for(int i=0;i<5;i++)ridge[i]=Art.mix(0xff000000|light.color[i+2],haze,overcast?.27f:0);
    }
    private void bank(Canvas c,float t,int row,int alpha){
        for(int i=0;i<6;i++){
            float x=(i*93+row*36+14+t*(row+1)*1.4f)%550-90;
            float y=21+(i*17+row*19)%37;
            c.save();c.translate(x,y);c.scale(.7f+.2f*(i%4),.35f+.17f*((i+row)%3));
            p.setColor(Color.WHITE);p.setAlpha(alpha);c.drawPath(cloud,p);c.restore();
        }
    }
    void draw(Canvas c,Path[] hills,int minute,int sunrise,int sunset,int condition,float t){
        tune(minute,sunrise,sunset,condition);
        p.setColor(Color.WHITE);p.setShader(sky);c.drawRect(0,0,360,144,p);p.setShader(null);
        float x=light.x*360,y=light.y*144;
        if(light.stars>0&&condition<=Weather.CLOUD){
            for(int i=0;i<57;i++){
                p.setColor(Color.WHITE);p.setAlpha((int)(light.stars*(143+93*Math.sin(t*.92+i))));
                c.drawCircle(px[i],py[i]*.42f,size[i]*.64f,p);
            }
        }
        p.setAlpha(condition>=Weather.RAIN?60:255);p.setShader(halo);c.drawCircle(x,y,56,p);p.setShader(null);
        p.setColor(light.moon?0xffe6f4ff:0xfffff5cb);
        p.setAlpha(condition>=Weather.RAIN?62:255);c.drawCircle(x,y,11.8f,p);
        if(condition!=Weather.CLEAR)bank(c,t,0,condition>=Weather.RAIN?61:37);
        if(condition>=Weather.RAIN)bank(c,t,1,38);
        for(int j=0;j<5;j++){
            p.setColor(ridge[j]);c.drawPath(hills[j],p);
            if(j==0||j==1){
                c.save();c.clipPath(hills[j]);c.clipRect(j==0?207:122,40,j==0?288:205,100);
                p.setColor(0xffebf6ff);p.setAlpha(condition==Weather.SNOW?215:110);c.drawPath(snow,p);
                p.setColor(ridge[3]);p.setAlpha(96);c.drawPath(slope,p);c.restore();
            }
            if(j==1||j==3){
                int fog=condition==Weather.FOG?104:24;
                for(int i=0;i<4;i++){
                    p.setColor(0xffe4f6ff);p.setAlpha(fog);
                    float dx=(i*161+t*(j==1?3.2f:5))%640-135;
                    c.drawOval(dx-118,65+j*12+i%2*4,dx+118,76+j*12+i%2*4,p);
                }
            }
        }
        p.setColor(Art.mix(ridge[4],0xff040924,.39f));c.drawPath(trees,p);
        if(condition==Weather.RAIN||condition==Weather.SNOW){
            boolean rain=condition==Weather.RAIN;
            for(int i=0;i<px.length;i++){
                float k=size[i],v=(py[i]+t*k*(rain?109:15))%164-10;
                float u=(px[i]+(rain?-v*.28f:(float)Math.sin(t*k+i)*5)+390)%390-10;
                p.setColor(Color.WHITE);p.setAlpha((int)((rain?107:210)*k));
                if(rain){p.setStrokeWidth(.55f);c.drawLine(u,v,u-2.2f*k,v+8*k,p);}
                else c.drawCircle(u,v,k*1.25f,p);
            }
        }
        p.setColor(Color.WHITE);p.setShader(shade);c.drawRect(0,0,360,144,p);p.setShader(null);
    }
}
