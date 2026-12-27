package io.vela.client;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.prefs.Preferences;
import java.time.*;
import java.time.format.DateTimeFormatter;

/** Java2D port of Android Art, Welcome, HomeStyle and Power. Coordinates are logical pixels. */
final class Material {
    static final Font normal=face("Regular"),medium=face("Medium"),heavy=face("Black");
    static final Color white=Color.WHITE,clear=new Color(0,true);
    static Font face(String name){
        try(InputStream f=Material.class.getResourceAsStream("/assets/Roboto-"+name+".ttf")){
            return Font.createFont(Font.TRUETYPE_FONT,f);
        }catch(Exception e){return new Font("SansSerif",name.equals("Regular")?0:1,15);}
    }
    static void smooth(Graphics2D g){
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    }
    static Color c(int hex){return new Color(hex);}
    static Color opacity(Color c,int alpha){return new Color(c.getRed(),c.getGreen(),c.getBlue(),alpha);}
    static Color mix(Color a,Color b,double x){
        x=Math.min(1,Math.max(0,x));
        return new Color((int)Math.round(a.getRed()*(1-x)+b.getRed()*x),(int)Math.round(a.getGreen()*(1-x)+b.getGreen()*x),
            (int)Math.round(a.getBlue()*(1-x)+b.getBlue()*x),(int)Math.round(a.getAlpha()*(1-x)+b.getAlpha()*x));
    }
    static double chan(int v){double a=v/255.;return a<.04045?a/12.92:Math.pow((a+.055)/1.055,2.4);}
    static Color contrast(Color v){return .2126*chan(v.getRed())+.7152*chan(v.getGreen())+.0722*chan(v.getBlue())>.179?c(0x12141a):white;}
    static final int[] seeds={0x185daa,0x006d65,0x6650a4,0xb35425,0x703049};
    Color bg,card,ink,muted,primary,on,soft,tint,edge,good,bad,idle,active,glyph;
    final boolean dark,peony;
    Material(boolean dark,int palette,int custom){
        this.dark=dark;peony=palette==4;
        if(peony){
            bg=c(dark?0x171122:0xffe2ec);card=c(dark?0x282039:0xfff7fa);
            ink=c(dark?0xf6eaff:0x391625);muted=c(dark?0xd0bedc:0x775460);
            primary=c(dark?0xd7b8ff:0x703049);on=c(dark?0x351f50:0xffedf4);
            soft=c(dark?0x483659:0xf6c4d6);tint=c(dark?0x362a46:0xffdae7);
            edge=c(dark?0x584765:0xedc4d2);
            idle=c(dark?0xd5b6fb:0x623847);active=c(dark?0xffc3db:0xa52560);glyph=c(dark?0x3d255c:0xffd6e5);
        }else{
            Color seed=c(palette<0||palette>=seeds.length?custom:seeds[palette]);
            bg=mix(c(dark?0x0f1115:0xffffff),seed,dark?.075:.068);
            card=dark?mix(c(0x1a1c20),seed,.10):white;
            ink=mix(c(dark?0xf1f3f8:0x15191d),seed,.05);
            muted=mix(c(dark?0xc7c9d0:0x565c62),seed,.14);
            primary=dark?mix(white,seed,.36):contrast(seed)==white?seed:mix(seed,Color.BLACK,.46);
            soft=mix(card,primary,dark?.25:.19);tint=mix(card,primary,dark?.135:.09);
            on=contrast(primary);edge=mix(card,primary,.25);idle=primary;
            active=mix(primary,dark?white:Color.BLACK,.29);glyph=on;
        }
        good=c(dark?0x83e7c6:0x126249);bad=c(dark?0xffafa5:0xb83732);
    }
    static void stroke(Graphics2D g,double w){g.setStroke(new BasicStroke((float)w,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));}
    static void box(Graphics2D g,Color col,double x,double y,double w,double h,double r){
        g.setColor(col);g.fill(new RoundRectangle2D.Double(x,y,w,h,r*2,r*2));
    }
    static void dot(Graphics2D g,Color col,double x,double y,double r){g.setColor(col);g.fill(new Ellipse2D.Double(x-r,y-r,r*2,r*2));}
    static void line(Graphics2D g,double... coords){
        Path2D p=new Path2D.Double();p.moveTo(coords[0],coords[1]);
        for(int i=2;i<coords.length;i+=2)p.lineTo(coords[i],coords[i+1]);g.draw(p);
    }
    static int width(Graphics2D g,String s,Font f,double size){return (int)Math.ceil(f.deriveFont((float)size).getStringBounds(s,g.getFontRenderContext()).getWidth());}
    static int text(Graphics2D g,String value,double x,double y,Font face,double size,Color color,boolean center,double max){
        if(value==null||max<=0)return 0;
        Font font=face.deriveFont((float)size);g.setFont(font);g.setColor(color);
        FontMetrics fm=g.getFontMetrics();int w=fm.stringWidth(value);
        if(w>max){
            int left=0,right=value.length();
            while(left<right){
                int middle=(left+right+1)/2;
                if(fm.stringWidth(value.substring(0,middle)+"…")<=max)left=middle;else right=middle-1;
            }
            if(left>0&&Character.isHighSurrogate(value.charAt(left-1)))left--;
            value=value.substring(0,left)+"…";w=fm.stringWidth(value);
        }
        g.drawString(value,(float)(x-(center?w/2.:0)),(float)(y+(fm.getAscent()-fm.getDescent())*.5));return w;
    }
    static void icon(Graphics2D graphics,String key,Color fg,double x,double y,double size){
        Graphics2D g=(Graphics2D)graphics.create();g.translate(x-size/2,y-size/2);g.scale(size/24,size/24);
        g.setColor(fg);stroke(g,1.9);Path2D p=new Path2D.Double();
        switch(key){
            case "logo":
                g.fill(new Polygon(new int[]{1,23,19,5},new int[]{18,18,22,22},4));
                p.moveTo(3,16);p.quadTo(4,8,12,1);p.lineTo(12,16);p.closePath();g.fill(p);
                g.setColor(mix(fg,c(0xff9fca),.58));g.fill(new Polygon(new int[]{14,21,14},new int[]{5,16,16},3));break;
            case "gear":
                g.draw(new Ellipse2D.Double(8.6,8.6,6.8,6.8));
                for(int i=0;i<32;i++){
                    int j=i%4;double a=(i/4)*Math.PI/4+new double[]{-.26,-.15,.15,.26}[j],r=j==1||j==2?10:7.9;
                    double u=12+r*Math.cos(a),v=12+r*Math.sin(a);
                    if(i==0)p.moveTo(u,v);else p.lineTo(u,v);
                }p.closePath();g.draw(p);break;
            case "power":stroke(g,2.2);g.drawArc(3,3,18,18,51,-282);line(g,12,2,12,12);break;
            case "plus":line(g,4,12,20,12);line(g,12,4,12,20);break;
            case "close":line(g,6,6,18,18);line(g,6,18,18,6);break;
            case "server":for(int i:new int[]{3,14}){g.drawRoundRect(2,i,20,7,4,4);line(g,6,i+3.5,7,i+3.5);}break;
            case "globe":g.drawOval(3,3,18,18);g.drawOval(8,3,8,18);line(g,3,12,21,12);break;
            case "check":stroke(g,2.4);line(g,4,12,9.5,17.5,20.5,6.5);break;
            case "more":for(int i=0;i<3;i++)dot(g,fg,12,5.5+i*6.5,1.8);break;
            case "ping":line(g,2,13,6.5,13,10,4,14,20,17.5,11,22,11);break;
            case "up":case "down":if(key.equals("up"))g.rotate(Math.PI,12,12);line(g,12,3,12,20);line(g,5,13,12,20,19,13);break;
            case "next":line(g,9,6,15,12,9,18);break;
            case "paste":g.drawRoundRect(4,5,16,17,5,5);box(g,fg,8,2,8,5,1.5);line(g,8,12,16,12);line(g,8,16,13,16);break;
            case "qr":g.drawRoundRect(3,3,6,6,2,2);g.drawRoundRect(15,3,6,6,2,2);g.drawRoundRect(3,15,6,6,2,2);line(g,15,16,15,14,18,14);line(g,21,15,21,19,18,19,18,21);line(g,14,20,14,21);break;
            case "file":line(g,5,2.5,14,2.5,19,7.5,19,21.5,5,21.5,5,2.5);line(g,13,3,13,9,19,9);line(g,9,13,15,13);line(g,9,17,13,17);break;
            case "refresh":g.drawArc(3,3,18,18,-5,-298);line(g,19,3,19,7,14,7);break;
            case "trash":line(g,3,6,21,6);g.drawRoundRect(9,2,6,4,3,3);line(g,6,6,7,21,17,21,18,6);line(g,10,10,10,16);line(g,14,10,14,16);break;
            case "edit":line(g,3,21,4,16,17,3,21,7,8,20,3,21);line(g,14,6,18,10);break;
            case "moon":p.moveTo(11,2.8);p.curveTo(-1,4,1,22,13,21);p.quadTo(19,20,21,13);p.curveTo(14,17,7,9,11,2.8);g.draw(p);break;
            case "palette":g.drawOval(3,2,13,13);g.drawOval(8,7,13,13);break;
            case "apps":for(int i=0;i<4;i++)g.drawRoundRect(3+10*(i%2),3+10*(i/2),7,7,3,3);break;
            case "shield":p.moveTo(12,2);p.lineTo(21,5.5);p.lineTo(21,10);p.quadTo(21,18,12,22);p.quadTo(3,18,3,10);p.lineTo(3,5.5);p.closePath();g.draw(p);line(g,8,11.8,10.8,14.4,16.3,9);break;
            case "bolt":line(g,14,2,4,14,11,14,10,22,20,10,13,10,14,2);break;
            case "person":g.drawOval(8,3,8,8);p.moveTo(4,21);p.curveTo(4,12,20,12,20,21);g.draw(p);break;
            case "info":g.drawOval(3,3,18,18);line(g,12,11,12,16.5);dot(g,fg,12,7.5,1.2);break;
            case "link":g.rotate(-Math.PI/4,12,12);g.drawArc(1,7,11,10,-68,-224);g.drawArc(12,7,11,10,-248,-224);line(g,8,12,16,12);break;
            case "star":for(int i=0;i<10;i++){double a=i*Math.PI/5,r=i%2==0?10:5;double u=12+r*Math.sin(a),v=12-r*Math.cos(a);if(i==0)p.moveTo(u,v);else p.lineTo(u,v);}p.closePath();g.fill(p);break;
            case "search":g.drawOval(3,3,14,14);line(g,15.5,15.5,21,21);break;
        }
        g.dispose();
    }
    static final Path2D flower=new Path2D.Double(),spark=new Path2D.Double();
    static final Path2D[] hills=new Path2D[5],numbers=new Path2D[10];
    static {
        for(int i=0;i<360;i++){
            double a=i*Math.PI/180,r=78+4.7*Math.cos(a*12+.5),x=r*Math.cos(a),y=r*Math.sin(a);
            if(i==0)flower.moveTo(x,y);else flower.lineTo(x,y);
        }flower.closePath();
        spark.moveTo(0,-1);spark.quadTo(.13,-.15,1,0);spark.quadTo(.13,.13,0,1);spark.quadTo(-.12,.13,-1,0);spark.quadTo(-.13,-.13,0,-1);spark.closePath();
        for(int i=0;i<10;i++)numbers[i]=number(i);
        makeMountains();
    }
    private static void makeMountains(){
        // Each profile uses a different horizon and a deterministic, uneven crest.
        float[][] maps={{77,83,79,76,80,74,71,79,82,75,72,65,58,66,74,61,64,69,67},
            {86,91,92,98,93,85,79,74,65,70,78,87,83,90,81,75,73,81,89},
            {101,97,103,109,102,95,89,82,87,92,95,101,96,98,93,82,86,80,78},
            {96,102,105,109,114,118,116,107,114,112,107,104,97,104,99,97,96,93,85},
            {108,112,120,118,121,125,124,119,124,128,124,119,121,118,115,107,104,109,103}};
        Random rand=new Random(423);
        for(int j=0;j<5;j++){
            float[] shape=maps[j];Path2D p=hills[j]=new Path2D.Double();p.moveTo(0,144);
            for(int i=0;i<shape.length-1;i++){
                for(int k=0;k<8;k++){
                    float f=k/8f;
                    p.lineTo((i+f)*20,shape[i]+f*(shape[i+1]-shape[i])+(rand.nextFloat()-.5f)*(j==4?2.3f:1.55f));
                }
            }
            p.lineTo(360,shape[shape.length-1]);p.lineTo(360,144);p.closePath();
        }
    }
    private static Path2D number(int n) {
        Path2D p=new Path2D.Double();
        switch(n){
            case 0:p.append(new RoundRectangle2D.Double(9.5,9,29,40,29,32),false);break;
            case 1:p.moveTo(13,19);p.lineTo(27,9);p.lineTo(27,49);break;
            case 2:p.moveTo(10,17);p.curveTo(16,3,39,8,37,21);p.curveTo(36,30,18,35,10,49);p.lineTo(39,49);break;
            case 3:p.moveTo(12,13);p.curveTo(22,4,43,9,34,23);p.quadTo(30,28,21,28);p.curveTo(45,28,44,49,24,49);p.quadTo(15,49,10,44);break;
            case 4:p.moveTo(28,9);p.lineTo(9,35);p.lineTo(40,35);p.moveTo(32,9);p.lineTo(32,49);break;
            case 5:p.moveTo(36,9);p.lineTo(13,9);p.lineTo(11,27);p.curveTo(47,12,47,51,23,49);p.quadTo(15,49,10,45);break;
            case 6:p.moveTo(30,9);p.quadTo(9,17,10,36);p.curveTo(10,53,38,54,38,36);p.curveTo(38,19,10,21,10,36);break;
            case 7:p.moveTo(10,9);p.lineTo(38,9);p.quadTo(19,31,18,49);break;
            case 8:p.append(new Ellipse2D.Double(11,9,26,19),false);p.append(new Ellipse2D.Double(9,28,30,21),false);break;
            case 9:p.moveTo(17,49);p.quadTo(38,41,38,22);p.curveTo(38,5,10,4,10,22);p.curveTo(10,39,38,37,38,22);break;
        }
        return p;
    }
    void daylight(Graphics2D g,int w,int h,Daylight light){
        g.setPaint(new GradientPaint(0,0,c(light.color[0]),0,h*.57f,c(light.color[1])));
        g.fillRect(0,0,w,h);
        float x=w*light.x,y=h*light.y,r=h*.087f;
        Color glow=c(light.moon?0xc9deff:0xffe197);
        g.setPaint(new RadialGradientPaint(x,y,r*5,new float[]{0,1},new Color[]{opacity(glow,155),opacity(glow,0)}));
        g.fillRect(0,0,w,h);
        dot(g,c(light.moon?0xdeeeff:0xfff4c9),x,y,r);
        for(int i=0;i<Math.max(42,w/14);i++){
            dot(g,opacity(white,(int)(light.stars*(120+i%6*20))),w*((i*73+9)%347)/347.,h*((i*19+5)%50)/100.,h*(.003+.002*(i%3)));
        }
        Graphics2D ridges=(Graphics2D)g.create();ridges.scale(w/360.,h/144.);
        for(int i=0;i<5;i++){ridges.setColor(c(light.color[i+2]));ridges.fill(hills[i]);}
        ridges.dispose();
        Color dark=c(0x0c1033);
        g.setPaint(new LinearGradientPaint(0,0,w,0,new float[]{0,.425f,.60f,1},new Color[]{opacity(dark,153),opacity(dark,0),opacity(dark,0),opacity(dark,168)}));
        g.fillRect(0,0,w,h);
    }
    void banner(Graphics2D graphics,int w,int h,Preferences pref,BufferedImage wall,LocalDateTime now,boolean en){
        Graphics2D g=(Graphics2D)graphics.create();
        Shape shape=new RoundRectangle2D.Double(0,0,w,h,68,68);
        g.clip(shape);
        int scene=pref.getInt("scene",0);
        if(scene==Daylight.CYCLE){
            daylight(g,w,h,new Daylight(now.getHour()*60+now.getMinute(),pref.getInt("sunrise",6),pref.getInt("sunset",19)));
        }else if(wall==null){
            Color hi=c(0x382864),low=c(0x8261ae);
            g.setPaint(new GradientPaint(0,0,peony?hi:mix(hi,primary,.38),w*.45f,h,peony?low:mix(low,primary,.34)));
            g.fillRect(0,0,w,h);
            double s=h/144.;
            Random stars=new Random(88);
            for(int j=0;j<Math.max(30,w/13);j++){
                double x=(.02+.96*stars.nextDouble())*w,y=(6+stars.nextDouble()*64)*s;
                if(x>30&&x<235*s&&y>20*s||x>w-140*s)continue;
                dot(g,opacity(white,106),x,y,s*(.42+j%3*.22));
            }
            Graphics2D ridges=(Graphics2D)g.create();ridges.scale(w/360.,s);
            int[] tones={0x69559c,0x524081,0x45316d,0x342350,0x221836};
            for(int i=0;i<hills.length;i++){
                ridges.setColor(peony?c(tones[i]):mix(c(tones[i]),primary,.25));
                ridges.fill(hills[i]);
            }
            ridges.dispose();
            for(int j=0;j<3;j++){
                Graphics2D star=(Graphics2D)g.create();double z=(j==0?6:j==1?2.6:3.3)*s;
                star.translate(w*(j==0?.572:j==1?.533:.617),s*(j==0?31:j==1?44:62));star.scale(z,z);star.setColor(opacity(white,194));star.fill(spark);star.dispose();
            }
        }else{
            double z=Math.max(w/(double)wall.getWidth(),h/(double)wall.getHeight());
            int a=(int)Math.ceil(wall.getWidth()*z),b=(int)Math.ceil(wall.getHeight()*z);
            g.drawImage(wall,(w-a)/2,(h-b)/2,a,b,null);
            g.setColor(opacity(c(0x070812),scene==2?pref.getInt("clipShade",40)*255/100:pref.getInt("shade",105)));g.fillRect(0,0,w,h);
        }
        int hour=now.getHour(),greet=pref.getInt("greeting",0),calendar=pref.getInt("date",0),clock=pref.getInt("clock",0);
        boolean who=!pref.getBoolean("hideName",false);
        int period=hour<5||hour>=22?0:hour<12?1:hour<17?2:3;
        String hello=greet==3?"":greet==2?pref.get("phrase",""):(greet==0?
            new String[]{"Good night","Good morning","Good afternoon","Good evening"}:
            new String[]{"Доброй ночи","Доброе утро","Добрый день","Добрый вечер"})[period]+(who?",":"");
        String nick=pref.get("nick","Guest");
        String date=now.format(DateTimeFormatter.ofPattern(calendar==1?"dd.MM.yyyy":"EEE, d MMMM",en?Locale.ENGLISH:Locale.forLanguageTag("ru"))).replaceFirst("\\.,",",");
        date=Character.toUpperCase(date.charAt(0))+date.substring(1);
        boolean inline=clock==1,hasText=who||!hello.isEmpty()||calendar!=2;
        double scale=Math.min(h/144.,w/338.),left=24*scale;
        double k=inline?Math.min(h/86.,w*(hasText?.00186:.0036)):Math.min(h/157.,w*.00268);
        double width=(inline?218:100)*k,right=clock==2?w-left:hasText?w-left-width:(w-width)/2;
        if(clock!=2){
            String time=now.format(DateTimeFormatter.ofPattern("HHmm",Locale.ROOT));
            Graphics2D digits=(Graphics2D)g.create();
            digits.translate(right,(h-(inline?58:118)*k)/2);digits.scale(k,k);
            for(int i=0;i<4;i++){
                Graphics2D d=(Graphics2D)digits.create();
                d.translate(inline?i*50+(i>1?18:0):i%2*50,inline?0:i/2*60);
                int n=time.charAt(i)-'0';stroke(d,n==8?15:17);
                d.setColor(mix(primary,white,i==0||i==3?.88:dark?.09:.51));d.draw(numbers[n]);d.dispose();
            }
            if(inline){dot(digits,white,108,19,5);dot(digits,white,108,40,5);}
            digits.dispose();
        }
        double max=right-left-12,total=(hello.isEmpty()?0:26)+(who?43:0)+(calendar==2?0:35);
        g.translate(left,(h-total*scale)/2);g.scale(scale,scale);max/=scale;
        int y=0;
        if(!hello.isEmpty()){text(g,hello,0,13,medium,17,mix(primary,white,.82),false,max);y+=26;}
        if(who){
            double fs=Math.max(22,Math.min(35,35*(max-26)/Math.max(1,width(g,nick,heavy,35))));
            int len=text(g,nick,-1,y+19,heavy,fs,mix(ink,white,.94),false,max-27);
            icon(g,"edit",opacity(white,190),len+14,y+23,16);y+=43;
        }
        if(calendar!=2){
            int chip=(int)Math.min(max,width(g,date,medium,12.5)+24);
            box(g,opacity(mix(c(0x0a0c15),primary,.20),164),0,y+7,chip,26,13);
            text(g,date,chip/2.,y+20,medium,12.5,mix(primary,white,.85),true,chip-12);
        }
        g.dispose();
        // Cover the pixel-aligned Java2D clip with an antialiased edge.
        Graphics2D trim=(Graphics2D)graphics.create();
        Area outside=new Area(new Rectangle(0,0,w,h));
        outside.subtract(new Area(new RoundRectangle2D.Double(1,1,w-2,h-2,66,66)));
        trim.setColor(bg);trim.fill(outside);trim.dispose();
    }
    int buttonShape;
    void power(Graphics2D graphics,double x,double y,double size,String kind,double angle,double progress,boolean moving,String badge){
        Graphics2D g=(Graphics2D)graphics.create();g.translate(x,y);g.scale(size/166,size/166);
        boolean small=!kind.equals("power");
        g.setPaint(new RadialGradientPaint(0,8,108,new float[]{0,.53f,.78f,1},new Color[]{new Color(0x58501d3a,true),new Color(0x40501d3a,true),new Color(0x14501d3a,true),new Color(0x00501d3a,true)}));
        g.fillOval(-108,-100,216,216);
        Graphics2D spin=(Graphics2D)g.create();spin.rotate(Math.toRadians(angle));
        spin.setColor(small?mix(soft,card,.17):mix(idle,active,progress));if(!small&&buttonShape==1)spin.fill(new Ellipse2D.Double(-79,-79,158,158));
        else if(!small&&buttonShape==2)spin.fill(new RoundRectangle2D.Double(-71,-71,142,142,78,78));
        else spin.fill(flower);
        if(moving){spin.setColor(small?primary:glyph);stroke(spin,3.2);spin.drawArc(-63,-63,126,126,100,-87);}
        spin.dispose();
        if(small)icon(g,kind,primary,0,0,100);
        else{
            g.setColor(mix(glyph,dark?c(0x3e1a36):white,progress));stroke(g,10.4);
            g.drawArc(-29,-26,58,58,46,-272);line(g,0,-32,0,-2);
            if(!badge.isEmpty()){
                g.translate(76,-73);g.rotate(.22+Math.sin(Math.toRadians(angle))*.055);
                box(g,badge.equals("!")?bad:mix(mix(primary,c(0x0a0c15),.67),mix(good,c(0x080e17),.69),progress),-26,-13,52,26,13);
                text(g,badge,0,0,heavy,13.5,badge.equals("!")?contrast(bad):mix(mix(primary,white,.79),mix(good,white,.45),progress),true,46);
            }
        }
        g.dispose();
    }
}
