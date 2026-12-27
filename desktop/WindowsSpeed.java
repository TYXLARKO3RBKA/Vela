package io.vela.client;

import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import javax.swing.*;

/** Non-elevated, read-only adapter statistics. Only the Vela TUN alias is queried. */
final class WindowsSpeed extends JComponent {
    private static final String COUNTERS=
        "$ErrorActionPreference='Stop'; while([Console]::ReadLine() -eq 'GET') { try { "+
        "$nic=[System.Net.NetworkInformation.NetworkInterface]::GetAllNetworkInterfaces() | "+
        "Where-Object { $_.Name -eq 'vela0' } | Select-Object -First 1; "+
        "$s=$nic.GetIPStatistics(); [Console]::WriteLine(('{0} {1}' -f $s.BytesReceived,$s.BytesSent)) "+
        "} catch { [Console]::WriteLine('-1 -1') } }";
    final Desktop owner;
    final Material colors=new Material(true,0,0);
    final long[] down=new long[44],up=new long[44];
    long previous=-1,rx,tx;
    SpeedGraph graph;
    private volatile long generation;
    private volatile Process worker;
    WindowsSpeed(Desktop d){
        owner=d;graph=new SpeedGraph(d.store);
        colors.bg=Desktop.BG;colors.card=Desktop.CARD;colors.ink=Desktop.TEXT;colors.primary=Desktop.BLUE;
        setPreferredSize(new Dimension(292,76));setOpaque(false);setVisible(false);
        setName(Desktop.tr("График скорости"));
    }
    void settings(){
        SpeedGraph.Editor edit=new SpeedGraph.Editor(owner.store,colors);
        edit.setBorder(BorderFactory.createEmptyBorder(8,12,8,12));edit.setPreferredSize(new Dimension(430,345));
        edit.setBackground(colors.card);edit.setOpaque(true);
        if(JOptionPane.showConfirmDialog(owner,edit,Desktop.tr("График скорости"),
            JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE)==JOptionPane.OK_OPTION){
            edit.draft.save(owner.store);graph=edit.draft;sync();repaint();
        }
    }
    synchronized void sync(){
        boolean show=owner.working&&!owner.stopping&&owner.benchmark!=null&&(owner.tablet!=null||graph.content<100);
        if(show==isVisible())return;
        setVisible(show);revalidate();long id=++generation;
        Process p=worker;
        if(p!=null)p.destroyForcibly();
        if(!show)return;
        previous=-1;Arrays.fill(down,-1);Arrays.fill(up,-1);
        Thread t=new Thread(()->read(id),"vela-windows-speed");
        t.setDaemon(true);t.start();
    }
    private void read(long id){
        Process ps=null;
        try{
            String exe=System.getenv("SystemRoot")+"\\System32\\WindowsPowerShell\\v1.0\\powershell.exe";
            ps=new ProcessBuilder(exe,"-NoLogo","-NoProfile","-NonInteractive","-Command",COUNTERS)
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            synchronized(this){if(id!=generation)return;worker=ps;}
            try(BufferedReader in=new BufferedReader(new InputStreamReader(ps.getInputStream(),StandardCharsets.US_ASCII));
                PrintWriter out=new PrintWriter(ps.getOutputStream(),true)){
                while(id==generation){
                    out.println("GET");String value=in.readLine();if(value==null)break;
                    long at=System.nanoTime();
                    SwingUtilities.invokeLater(()->{if(generation==id)accept(value,at);});
                    Thread.sleep(1000);
                }
            }
        }catch(InterruptedException ex){Thread.currentThread().interrupt();}
        catch(IOException ignored){}
        finally{
            if(ps!=null)ps.destroyForcibly();
            synchronized(this){if(worker==ps)worker=null;}
            SwingUtilities.invokeLater(()->{if(generation==id)accept("-1 -1",System.nanoTime());});
        }
    }
    void accept(String value,long at){
        long received=-1,sent=-1;
        try{
            String[] parts=value.trim().split(" ");
            if(parts.length==2){received=Long.parseLong(parts[0]);sent=Long.parseLong(parts[1]);}
        }catch(NumberFormatException ignored){}
        long elapsed=(at-previous)/1000000;
        boolean valid=received>=0&&sent>=0,delta=previous!=-1&&valid&&elapsed>0&&received>=rx&&sent>=tx;
        System.arraycopy(down,1,down,0,43);System.arraycopy(up,1,up,0,43);
        down[43]=delta?Rate.perSecond(received-rx,elapsed):-1;
        up[43]=delta?Rate.perSecond(sent-tx,elapsed):-1;
        if(owner.tablet!=null){
            Tablet t=owner.tablet;
            if(delta){t.rx+=received-rx;t.tx+=sent-tx;}
            System.arraycopy(down,0,t.down,0,44);System.arraycopy(up,0,t.up,0,44);t.page.repaint();
        }
        previous=valid?at:-1;rx=received;tx=sent;repaint();
    }
    protected void paintComponent(Graphics raw){
        Graphics2D g=(Graphics2D)raw.create();Material.smooth(g);
        graph.paint(g,colors,getWidth(),getHeight(),down,up,-1);g.dispose();
    }
}
