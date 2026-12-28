package android.content.res;

public class ColorStateList {
    public final int color;
    public ColorStateList(int[][] states,int[] colors){color=colors[0];}
    private ColorStateList(int c){color=c;}
    public static ColorStateList valueOf(int c){return new ColorStateList(c);}
}
