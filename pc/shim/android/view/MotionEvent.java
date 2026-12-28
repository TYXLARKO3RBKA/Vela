package android.view;

public final class MotionEvent {
    public static final int ACTION_DOWN=0,ACTION_UP=1,ACTION_MOVE=2,ACTION_CANCEL=3,ACTION_OUTSIDE=4,ACTION_POINTER_DOWN=5,ACTION_POINTER_UP=6;
    private final int action;private float x,y;private final long time;
    private final float rawX,rawY;
    private MotionEvent(int a,float x,float y,float rx,float ry,long t){action=a;this.x=x;this.y=y;rawX=rx;rawY=ry;time=t;}
    public static MotionEvent of(int action,float x,float y){return new MotionEvent(action,x,y,x,y,android.os.SystemClock.uptimeMillis());}
    MotionEvent at(float x,float y){return new MotionEvent(action,x,y,rawX,rawY,time);}
    MotionEvent as(int a){return new MotionEvent(a,x,y,rawX,rawY,time);}
    public int getActionMasked(){return action;}
    public int getAction(){return action;}
    public int getActionIndex(){return 0;}
    public int getPointerCount(){return 1;}
    public int getPointerId(int i){return 0;}
    public int findPointerIndex(int id){return 0;}
    public float getX(){return x;}
    public float getY(){return y;}
    public float getX(int i){return x;}
    public float getY(int i){return y;}
    public float getRawX(){return rawX;}
    public float getRawY(){return rawY;}
    public long getEventTime(){return time;}
    public int getFlags(){return 0;}
}
