package android.graphics;

public final class Color {
    public static final int TRANSPARENT=0,BLACK=0xff000000,WHITE=0xffffffff;
    public static int alpha(int c){return c>>>24;}
    public static int red(int c){return c>>16&255;}
    public static int green(int c){return c>>8&255;}
    public static int blue(int c){return c&255;}
    public static int rgb(int r,int g,int b){return 0xff000000|r<<16|g<<8|b;}
    public static int argb(int a,int r,int g,int b){return a<<24|r<<16|g<<8|b;}
    private static double linear(int v){double x=v/255d;return x<=.04045?x/12.92:Math.pow((x+.055)/1.055,2.4);}
    public static float luminance(int c){return (float)(.2126*linear(red(c))+.7152*linear(green(c))+.0722*linear(blue(c)));}
    public static int parseColor(String s){
        if(s==null||!s.matches("#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})"))throw new IllegalArgumentException("Unknown color");
        long v=Long.parseLong(s.substring(1),16);return (int)(s.length()==7?v|0xff000000L:v);
    }
}
