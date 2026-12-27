package io.vela.client;

import java.awt.*;
import java.awt.geom.Path2D;
import java.util.Locale;
import java.util.prefs.Preferences;
import javax.swing.*;
import static io.vela.client.Material.*;
import static io.vela.client.Desktop.tr;

/** Reuse the same graph for the active tunnel and the settings preview. */
final class SpeedGraph {
    int background,content;
    boolean bits;
    SpeedGraph(Preferences p){
        background=Rate.percent(p.getInt(Rate.BACKGROUND,100));
        content=Rate.percent(p.getInt(Rate.CONTENT,0));
        bits=p.getBoolean(Rate.BITS,true);
    }
    void save(Preferences p){
        p.putInt(Rate.BACKGROUND,background);p.putInt(Rate.CONTENT,content);p.putBoolean(Rate.BITS,bits);
    }
    void paint(Graphics2D g,Material m,int w,int h,long[] down,long[] up,long seconds){
        if(content==100)return;
        if(background<100)box(g,opacity(m.card,Rate.alpha(background)),0,0,w,h,Math.min(26,h/3));
        Graphics2D layer=(Graphics2D)g.create();smooth(layer);
        float inherited=layer.getComposite() instanceof AlphaComposite?((AlphaComposite)layer.getComposite()).getAlpha():1f;
        layer.setComposite(AlphaComposite.SrcOver.derive(inherited*Rate.alpha(content)/255f));
        boolean timer=seconds>=0&&w>=380;
        int cell=(w-(timer?92:0))/2;
        long max=1024;
        for(int i=0;i<down.length;i++)max=Math.max(max,Math.max(down[i],up[i]));
        if(timer)text(layer,String.format(Locale.ROOT,"%02d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60),
            w-52,22,medium,14,m.muted,true,95);
        for(int j=0;j<2;j++){
            long[] line=j==0?down:up;Color color=j==0?m.primary:m.good;
            int x=j*cell+14;
            icon(layer,j==0?"down":"up",color,x+7,20,16);
            String value=Rate.label(line[line.length-1],bits,Desktop.english);
            int size=cell<154?12:14;
            while(size>10&&width(layer,value,medium,size)>cell-36)size--;
            text(layer,value,x+21,20,medium,size,color,false,cell-36);
            Path2D points=new Path2D.Double();stroke(layer,2);layer.setColor(color);
            boolean gap=true;
            for(int i=0;i<line.length;i++){
                if(line[i]<0){gap=true;continue;}
                double px=16+(w-32.)*i/(line.length-1),py=h-11-(h-45.)*line[i]/max;
                if(gap)points.moveTo(px,py);else points.lineTo(px,py);
                gap=false;
            }
            layer.draw(points);
        }
        layer.dispose();
    }
    static final class Editor extends JPanel {
        final SpeedGraph draft;
        final JSlider[] sliders=new JSlider[2];
        final long[][] series=new long[2][44];
        Editor(Preferences prefs,Material m){
            draft=new SpeedGraph(prefs);
            setLayout(new BoxLayout(this,BoxLayout.Y_AXIS));setOpaque(false);
            setPreferredSize(new Dimension(424,326));Rate.example(series);
            JPanel preview=new JPanel(){
                protected void paintComponent(Graphics raw){
                    Graphics2D g=(Graphics2D)raw.create();smooth(g);
                    box(g,m.bg,0,0,getWidth(),getHeight(),24);
                    g.translate(10,9);draft.paint(g,m,getWidth()-20,getHeight()-18,series[0],series[1],-1);g.dispose();
                }
            };
            preview.setOpaque(false);line(preview,101);
            String[] labels={"Прозрачность фона","Прозрачность цифр и линий"};
            for(int i=0;i<2;i++){
                int k=i;
                int value=i==0?draft.background:draft.content;
                JLabel label=new JLabel(tr(labels[i])+"  ·  "+value+"%");
                label.setFont(medium.deriveFont(15f));label.setForeground(m.ink);line(label,27);
                JSlider slider=sliders[i]=new JSlider(0,100,value);
                slider.setOpaque(false);slider.setForeground(m.primary);
                slider.getAccessibleContext().setAccessibleName(tr(labels[i]));label.setLabelFor(slider);
                slider.setUI(new javax.swing.plaf.basic.BasicSliderUI(slider){
                    protected Dimension getThumbSize(){return new Dimension(20,24);}
                    public void paintTrack(Graphics raw){
                        Graphics2D g=(Graphics2D)raw.create();smooth(g);
                        int y=trackRect.y+trackRect.height/2;
                        box(g,m.soft,trackRect.x,y-3,trackRect.width,6,3);
                        box(g,m.primary,trackRect.x,y-3,Math.max(0,thumbRect.getCenterX()-trackRect.x),6,3);g.dispose();
                    }
                    public void paintThumb(Graphics raw){
                        Graphics2D g=(Graphics2D)raw.create();smooth(g);
                        dot(g,m.primary,thumbRect.getCenterX(),thumbRect.getCenterY(),9);g.dispose();
                    }
                });
                slider.addChangeListener(e->{
                    int v=slider.getValue();
                    if(k==0)draft.background=v;else draft.content=v;
                    label.setText(tr(labels[k])+"  ·  "+v+"%");preview.repaint();
                });
                line(slider,36);
            }
            JLabel help=new JLabel(tr("При 100% прозрачности цифр и линий график скрыт."));
            help.setFont(normal.deriveFont(12f));help.setForeground(m.muted);line(help,27);
            JPanel options=new JPanel(new GridLayout(1,2,10,0));options.setOpaque(false);
            ButtonGroup group=new ButtonGroup();
            for(String unit:new String[]{"бит/с","Б/с"}){
                boolean isBits=unit.equals("бит/с");
                JToggleButton b=new JToggleButton(tr(unit),isBits==draft.bits){
                    protected void paintComponent(Graphics raw){
                        Graphics2D g=(Graphics2D)raw.create();smooth(g);
                        int w=getWidth(),h=getHeight();box(g,isSelected()?m.primary:m.tint,0,0,w,h,h/2.);
                        text(g,getText(),w/2.,h/2.,medium,15,isSelected()?m.on:m.ink,true,w-10);
                        if(hasFocus()){stroke(g,1);g.setColor(isSelected()?m.on:m.primary);g.drawRoundRect(4,4,w-9,h-9,h-9,h-9);}
                        g.dispose();
                    }
                };
                b.setContentAreaFilled(false);b.setOpaque(false);b.setBorderPainted(false);
                b.addActionListener(e->{draft.bits=isBits;preview.repaint();});
                group.add(b);options.add(b);
            }
            add(Box.createVerticalStrut(10));line(options,46);
        }
        void line(JComponent c,int height){
            c.setAlignmentX(LEFT_ALIGNMENT);c.setMinimumSize(new Dimension(0,height));
            c.setMaximumSize(new Dimension(Integer.MAX_VALUE,height));c.setPreferredSize(new Dimension(300,height));add(c);
        }
    }
}
