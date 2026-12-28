package android.view;

public class Gravity {
    public static final int CENTER_HORIZONTAL=1,LEFT=3,RIGHT=5,FILL_HORIZONTAL=7,CENTER_VERTICAL=16,CENTER=17,TOP=48,BOTTOM=80,FILL_VERTICAL=112,START=0x800003,END=0x800005,NO_GRAVITY=0;
    public static float x(int g){int h=g&7;return h==CENTER_HORIZONTAL?.5f:h==RIGHT?1:0;}
    public static float y(int g){int v=g&112;return v==CENTER_VERTICAL?.5f:v==BOTTOM?1:0;}
}
