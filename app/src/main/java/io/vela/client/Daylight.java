package io.vela.client;

/** Device-local solar clock. Each palette is sky, horizon, then five ridges from far to near. */
final class Daylight {
    static final int STILL=0,CYCLE=1,VIDEO=2;
    static final int[] NIGHT={0x101536,0x514888,0x403f76,0x343568,0x24294e,0x191d3a,0x10132b};
    static final int[] DAWN={0x505097,0xffcb88,0xe79c89,0xbf7886,0x885d82,0x554575,0x302d59};
    static final int[] DAY={0x185397,0x96e3f4,0x68b4ce,0x438eb3,0x276592,0x194674,0x102e52};
    static final int[] DUSK={0x552f78,0xff9754,0xdc685e,0xb84761,0x832f5f,0x4c2857,0x281d40};
    final int[] color=new int[7];
    final float x,y,stars;
    final boolean moon;
    Daylight(int minute,int sunrise,int sunset){
        int rise=Math.max(0,Math.min(11,sunrise))*60,set=Math.max(12,Math.min(23,sunset))*60;
        int now=Math.floorMod(minute,1440);
        int start=now<rise?rise-1440:rise;
        double t=now-start,day=set-rise,night=1440-day;
        double dawn=t<=day?t:1440-t,dusk=Math.abs(t-day);
        double light=t<=day?1:0;
        double warm=1-smooth(Math.min(dawn,dusk)/Math.min(t<=day?125.:85.,(t<=day?day:night)/2));
        for(int i=0;i<7;i++)color[i]=blend(light==1?DAY[i]:NIGHT[i],dawn<dusk?DAWN[i]:DUSK[i],warm);
        stars=(float)((1-light)*(1-warm));
        // Extend the sun arc below the horizon, then bring out the moon.
        double fade=Math.min(48,night*.24);
        moon=t>day+fade&&t<1440-fade;
        double p=moon?(t-day-fade)/(night-2*fade):Math.min(1,t>day+fade?0:t/day);
        x=(float)(.424+.181*p);
        y=(float)(.456-.261*Math.sin(p*Math.PI)+(moon?.19-.19*Math.sin(p*Math.PI):.24*Math.max(0,Math.min(t-day,1440-t))/fade));
    }
    static double smooth(double x){x=Math.min(1,Math.max(0,x));return x*x*(3-2*x);}
    static int blend(int a,int b,double t){
        int rgb=0;
        for(int shift=0;shift<=16;shift+=8)rgb|=(int)Math.round(((a>>shift)&255)*(1-t)+((b>>shift)&255)*t)<<shift;
        return rgb;
    }
}
