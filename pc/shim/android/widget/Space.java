package android.widget;

public class Space extends android.view.View {
    public Space(android.content.Context c){super(c);}
    @Override public void draw(android.graphics.Canvas c){}
    @Override protected void onMeasure(int w,int h){
        int a=MeasureSpec.getMode(w)==MeasureSpec.EXACTLY?MeasureSpec.getSize(w):0,b=MeasureSpec.getMode(h)==MeasureSpec.EXACTLY?MeasureSpec.getSize(h):0;setMeasuredDimension(a,b);
    }
}
