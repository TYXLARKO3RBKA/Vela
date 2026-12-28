package android.view;

public class WindowManager {
    public static class LayoutParams extends ViewGroup.LayoutParams {
        public static final int FLAG_DIM_BEHIND=2,FLAG_BLUR_BEHIND=4,FLAG_NOT_FOCUSABLE=8,FLAG_KEEP_SCREEN_ON=128,FLAG_SECURE=8192;
        public static final int SOFT_INPUT_STATE_VISIBLE=4,SOFT_INPUT_STATE_ALWAYS_VISIBLE=5,SOFT_INPUT_ADJUST_RESIZE=16;
        public int flags,gravity=Gravity.CENTER;public float dimAmount;public int blur;
        public LayoutParams(){super(MATCH_PARENT,MATCH_PARENT);}
        public void setBlurBehindRadius(int r){blur=r;}
    }
    public Display getDefaultDisplay(){return new Display();}
    public boolean isCrossWindowBlurEnabled(){return true;}
}
