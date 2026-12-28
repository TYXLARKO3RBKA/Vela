package android.view;

import android.graphics.Insets;

public final class WindowInsets {
    public static final class Type {public static int systemBars(){return 7;}public static int displayCutout(){return 128;}public static int ime(){return 8;}}
    private static final Insets NONE=new Insets(0,0,0,0);
    public Insets getInsets(int types){return NONE;}
    public int getSystemWindowInsetLeft(){return 0;}
    public int getSystemWindowInsetTop(){return 0;}
    public int getSystemWindowInsetRight(){return 0;}
    public int getSystemWindowInsetBottom(){return 0;}
}
