package android.view;

/** Keys that are not text. Codes match Android where Android has them. */
public class KeyEvent {
    public static final int KEYCODE_BACK=4,KEYCODE_DPAD_UP=19,KEYCODE_DPAD_DOWN=20,KEYCODE_DPAD_LEFT=21,KEYCODE_DPAD_RIGHT=22,KEYCODE_TAB=61,KEYCODE_SPACE=62,
        KEYCODE_ENTER=66,KEYCODE_DEL=67,KEYCODE_PAGE_UP=92,KEYCODE_PAGE_DOWN=93,KEYCODE_FORWARD_DEL=112,KEYCODE_MOVE_HOME=122,KEYCODE_MOVE_END=123,
        KEYCODE_A=29,KEYCODE_C=31,KEYCODE_V=50,KEYCODE_X=52,KEYCODE_Z=54;
    public final int code;public final boolean ctrl,shift;
    public KeyEvent(int code,boolean ctrl,boolean shift){this.code=code;this.ctrl=ctrl;this.shift=shift;}
    public int getKeyCode(){return code;}
}
