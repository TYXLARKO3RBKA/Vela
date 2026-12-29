package io.vela.client;

/** Colour maths for custom themes and wallpaper. Plain integers, so it is tested without Android. */
final class Tint {
    static final int BLACK=0xff000000,WHITE=0xffffffff;
    private Tint(){}
    private static double linear(int c){double v=c/255d;return v<=.04045?v/12.92:Math.pow((v+.055)/1.055,2.4);}
    static double light(int c){return .2126*linear(c>>16&255)+.7152*linear(c>>8&255)+.0722*linear(c&255);}
    static double contrast(int x,int y){
        double l=light(x)+.05,r=light(y)+.05;return Math.max(l,r)/Math.min(l,r);
    }
    static int mix(int a,int b,double f){
        int out=0xff;
        for(int s=16;s>=0;s-=8)out=out<<8|(int)Math.round((a>>s&255)*(1-f)+(b>>s&255)*f);
        return out;
    }
    static int pole(int bg){return contrast(BLACK,bg)>=contrast(WHITE,bg)?BLACK:WHITE;}
    /** Moves a colour towards black or white only as far as the given backgrounds require. */
    static int push(int color,int pole,double need,int... on){
        for(int i=0;i<20;i++){
            int c=mix(color,pole,i/20d);
            boolean ok=true;for(int bg:on)ok&=contrast(c,bg)>=need;
            if(ok)return c;
        }
        return pole;
    }
    /** Background, cards and accent in. Six editor colours out, always readable: background, cards, accent, text, success, error. */
    static int[] theme(int bg,int card,int accent){
        bg|=BLACK;accent|=BLACK;
        int face=card|BLACK,pole=0;
        // A black background with white cards leaves no common text colour. The cards then move towards the background.
        for(int i=0;i<=20&&pole==0;i++){
            face=mix(card,bg,i/20d);
            double dark=Math.min(contrast(BLACK,bg),contrast(BLACK,face)),bright=Math.min(contrast(WHITE,bg),contrast(WHITE,face));
            if(Math.max(dark,bright)>=4.5)pole=dark>=bright?BLACK:WHITE;
        }
        int ink=pole;
        for(int i=7;i>0&&ink==pole;i--){
            int c=mix(pole,accent,i*.02);
            if(Math.min(contrast(c,bg),contrast(c,face))>=(i>3?7:4.5))ink=c;
        }
        int primary=pole;
        for(int i=0;i<20&&primary==pole;i++){
            int c=mix(accent,pole,i/20d);
            if(contrast(c,bg)>=3&&contrast(c,face)>=3&&contrast(c,mix(face,c,.20))>=3)primary=c;
        }
        boolean day=pole==BLACK;
        return new int[]{bg,face,primary,ink,push(day?0xff087651:0xff80dfbb,pole,3.5,bg,face),push(day?0xffb83732:0xffffb4ae,pole,3.5,bg,face)};
    }
    /** Paler by day, deeper at night. The hue stays. */
    private static int fade(int color,double keep,boolean day){
        float[] v=new float[3];hsv(color,v);
        return day?hsv(v[0],(float)(v[1]*keep),(float)(1-(1-v[2])*keep))
                :hsv(v[0],(float)Math.min(1,v[1]*(1.9-.9*keep)),(float)(v[2]*keep));
    }
    /** The liveliest drop colour that still leaves readable the text drawn without a card. {@code text} is a colour, {@code need} its contrast. */
    static int drop(int bg,int accent,int[] text,double[] need){
        boolean day=light(text[0])<light(bg);
        int found=bg;
        for(int i=25;i>0;i--){
            int c=fade(accent,i/25d,day);
            if(fits(c,text,need)){found=c;break;}
        }
        if(contrast(found,bg)>=1.12)return found;
        int best=found;
        for(int c:new int[]{mix(bg,day?WHITE:BLACK,.35),mix(bg,text[0],.10),mix(bg,text[0],.05)})
            if(contrast(c,bg)>contrast(best,bg)&&fits(c,text,need))best=c;
        return best;
    }
    private static boolean fits(int c,int[] text,double[] need){
        for(int i=0;i<text.length;i++)if(contrast(text[i],c)<need[i])return false;
        return true;
    }
    /** Drops for a built-in palette: its hue, bright by day and deep at night. */
    static int vivid(int seed,boolean dark){
        float[] v=new float[3];hsv(seed,v);
        return hsv(v[0],Math.min(dark?.62f:.5f,v[1]*1.15f),dark?.58f:1);
    }
    /** The main colour of a picture. The liveliest hue wins, a grey picture gives a calm grey. */
    static int seed(int[] pixels){
        double[] mass=new double[24];float[] v=new float[3];double all=0;
        for(int p:pixels){hsv(p,v);double w=v[1]*v[2]*(v[1]<.12f||v[2]<.1f?.1:1);mass[(int)(v[0]/15)%24]+=w;all+=w;}
        int best=0;double most=-1;
        for(int i=0;i<24;i++){double m=mass[i]+.6*(mass[(i+1)%24]+mass[(i+23)%24]);if(m>most){most=m;best=i;}}
        if(all<pixels.length*.03)return 0xff4b545d;
        double sum=0,turn=0,rich=0;
        for(int p:pixels){
            hsv(p,v);double far=((v[0]-best*15-7.5+540)%360)-180,w=v[1]*v[2];
            if(Math.abs(far)<=23){sum+=w;turn+=far*w;rich+=v[1]*w;}
        }
        return anchor(hsv((float)(best*15+7.5+turn/sum),(float)Math.max(.34,Math.min(.8,rich/sum)),.72f));
    }
    /** Darkens a colour until white text on it and the colour itself on a light background are readable. */
    static int anchor(int color){
        color|=BLACK;for(int i=0;i<40&&contrast(color,WHITE)<6;i++)color=mix(color,BLACK,.06);
        return color;
    }
    /** How strongly to cover a photo with the background, in percent, so that text is readable on nine tenths of it. */
    static int shade(int[] pixels,int bg,int ink){
        for(int s=20;s<85;s+=5){
            int bad=0;
            for(int p:pixels)if(contrast(mix(p,bg,s/100d),ink)<4.5)bad++;
            if(bad*10<=pixels.length)return s;
        }
        return 85;
    }
    static int hsv(float h,float s,float v){
        h=((h%360)+360)%360/60;
        int i=(int)h,out=0xff;float f=h-i;
        float p=v*(1-s),q=v*(1-s*f),t=v*(1-s*(1-f));
        float[] c=i==0?new float[]{v,t,p}:i==1?new float[]{q,v,p}:i==2?new float[]{p,v,t}:i==3?new float[]{p,q,v}:i==4?new float[]{t,p,v}:new float[]{v,p,q};
        for(float x:c)out=out<<8|Math.round(Math.max(0,Math.min(1,x))*255);
        return out;
    }
    static void hsv(int color,float[] out){
        float r=(color>>16&255)/255f,g=(color>>8&255)/255f,b=(color&255)/255f;
        float max=Math.max(r,Math.max(g,b)),d=max-Math.min(r,Math.min(g,b));
        out[0]=d==0?0:max==r?60*((g-b)/d+(g<b?6:0)):max==g?60*((b-r)/d+2):60*((r-g)/d+4);
        out[1]=max==0?0:d/max;out[2]=max;
    }
}
