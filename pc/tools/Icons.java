import io.github.humbleui.skija.*;
import io.github.humbleui.types.*;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;

/** Draws the vector icons of the phone version as PNG and ICO. Runs while the desktop version is built. */
public final class Icons {
    static File res;static final Map<String,String> COLORS=new HashMap<>();
    static Element xml(String path)throws Exception{return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new File(res,path)).getDocumentElement();}
    static float num(Element e,String k,float or){String s=e.getAttribute("android:"+k);return s.isEmpty()?or:Float.parseFloat(s.replaceAll("[a-z]+$",""));}
    static int color(String s){
        if(s.startsWith("@color/"))s=COLORS.get(s.substring(7));
        long v=Long.parseLong(s.substring(1),16);return (int)(s.length()==7?v|0xff000000L:v);
    }
    static void vector(Canvas c,Element e,float size){
        c.save();c.scale(size/num(e,"viewportWidth",24),size/num(e,"viewportHeight",24));group(c,e);c.restore();
    }
    static void group(Canvas c,Element g){
        for(Node n=g.getFirstChild();n!=null;n=n.getNextSibling())if(n instanceof Element){
            Element e=(Element)n;
            if(e.getTagName().equals("group")){c.save();c.translate(num(e,"translateX",0),num(e,"translateY",0));c.scale(num(e,"scaleX",1),num(e,"scaleY",1));group(c,e);c.restore();continue;}
            io.github.humbleui.skija.Path p=io.github.humbleui.skija.Path.makeFromSVGString(e.getAttribute("android:pathData"));
            if(!e.getAttribute("android:fillColor").isEmpty())c.drawPath(p,new Paint().setAntiAlias(true).setColor(color(e.getAttribute("android:fillColor"))));
            if(!e.getAttribute("android:strokeColor").isEmpty())c.drawPath(p,new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeCap(PaintStrokeCap.ROUND).setStrokeWidth(num(e,"strokeWidth",1)).setColor(color(e.getAttribute("android:strokeColor"))));
        }
    }
    static byte[] icon(String name,int size)throws Exception{
        Element e=xml("mipmap-anydpi-v26/"+name+".xml");
        try(Surface s=Surface.makeRasterN32Premul(size,size)){
            Canvas c=s.getCanvas();c.clear(0);float m=size*.035f;
            c.clipRRect(RRect.makeXYWH(m,m,size-2*m,size-2*m,size*.235f),true);
            c.clear(color(((Element)e.getElementsByTagName("background").item(0)).getAttribute("android:drawable")));
            // The launcher shows the middle 72 of 108 points.
            float full=(size-2*m)*1.5f;c.translate(m-full/6,m-full/6);
            vector(c,xml("drawable/"+((Element)e.getElementsByTagName("foreground").item(0)).getAttribute("android:drawable").replace("@drawable/","")+".xml"),full);
            return png(s);
        }
    }
    static byte[] png(Surface s){return EncoderPNG.encode(s.makeImageSnapshot()).getBytes();}
    static byte[] ico(String name)throws Exception{
        int[] sizes={16,24,32,48,64,128,256};List<byte[]> all=new ArrayList<>();int at=6+16*sizes.length;
        ByteArrayOutputStream out=new ByteArrayOutputStream();ByteBuffer head=ByteBuffer.allocate(at).order(ByteOrder.LITTLE_ENDIAN);
        head.putShort((short)0).putShort((short)1).putShort((short)sizes.length);
        for(int n:sizes){byte[] b=icon(name,n);all.add(b);head.put((byte)n).put((byte)n).putShort((short)0).putShort((short)1).putShort((short)32).putInt(b.length).putInt(at);at+=b.length;}
        out.write(head.array());for(byte[] b:all)out.write(b);return out.toByteArray();
    }
    public static void main(String[] a)throws Exception{
        res=new File(a[0]);java.nio.file.Path to=java.nio.file.Path.of(a[1]);Files.createDirectories(to);
        for(String f:new String[]{"values/color.xml","values/icons.xml"}){NodeList l=xml(f).getElementsByTagName("color");for(int i=0;i<l.getLength();i++)COLORS.put(((Element)l.item(i)).getAttribute("name"),l.item(i).getTextContent());}
        for(String n:new String[]{"launcher","alpine","orbit","dawn","mono"}){Files.write(to.resolve(n+".png"),icon(n,512));Files.write(to.resolve(n+".ico"),ico(n));}
        for(String n:new String[]{"sail","disconnect"})try(Surface s=Surface.makeRasterN32Premul(96,96)){s.getCanvas().clear(0);vector(s.getCanvas(),xml("drawable/"+n+".xml"),96);Files.write(to.resolve(n+".png"),png(s));}
    }
}
