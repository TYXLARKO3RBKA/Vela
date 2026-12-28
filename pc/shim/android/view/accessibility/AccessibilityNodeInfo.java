package android.view.accessibility;

public class AccessibilityNodeInfo {
    public static final class AccessibilityAction {
        public static final AccessibilityAction ACTION_CLICK=new AccessibilityAction(16,null),ACTION_SCROLL_FORWARD=new AccessibilityAction(4096,null),ACTION_SCROLL_BACKWARD=new AccessibilityAction(8192,null);
        public AccessibilityAction(int id,CharSequence s){}
    }
    public static final class CollectionItemInfo {}
    public static final int ACTION_CLICK=16,ACTION_LONG_CLICK=32,ACTION_SCROLL_FORWARD=4096,ACTION_SCROLL_BACKWARD=8192;
    public void setClassName(CharSequence s){}
    public void setCheckable(boolean on){}
    public void setChecked(boolean on){}
    public void setSelected(boolean on){}
    public void setHeading(boolean on){}
    public void setContentDescription(CharSequence s){}
    public void setText(CharSequence s){}
    public void addAction(AccessibilityAction a){}
    public void addAction(int a){}
    public void setClickable(boolean on){}
}
