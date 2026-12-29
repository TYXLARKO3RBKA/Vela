package io.vela.client;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.*;

/** The home screen with blocks where the user put them. While editing, a finger moves blocks instead of pressing them. */
final class Board extends ViewGroup {
    /** Drawing order: the power button is always on top, so nothing can cover it. */
    static final String[] KEYS={"landscape","mate","graph","stats","list","status","server","refresh","ping","power"};
    static final String[] NAMES={"Горы и часы","Морячок","График скорости","Пинг и трафик","Список серверов","Состояние","Выбранный сервер","Обновить подписку","Проверить пинг","Кнопка VPN"};
    /** For the narrow buttons that bring a hidden block back. */
    static final String[] SHORT={"Часы","Морячок","График","Трафик","Серверы","Статус","Сервер","Обновить","Пинг","VPN"};
    private static final List<String> WIDE=Arrays.asList("landscape","mate","graph","stats","list","status");
    static final int DEEP=4000;
    static String name(String key){int i=Arrays.asList(KEYS).indexOf(key);return i<0?"":NAMES[i];}
    /** Wide blocks change their width, the others change their scale. */
    static boolean wide(String key){return WIDE.contains(key);}
    static int least(String key){return wide(key)?key.equals("graph")||key.equals("status")?40:55:key.equals("power")?60:70;}
    static int most(String key){return wide(key)?100:key.equals("power")?160:150;}
    /** Limits of a stretched block: width in thousandths of the board, height in dp. The order is that of KEYS. */
    private static final int[][] RANGE={{450,96,340},{240,48,240},{280,60,320},{200,56,460},{330,52,640},{250,28,130},{300,38,96},{120,46,320},{120,46,320},{140,54,440}};
    static int[] range(String key){return RANGE[Arrays.asList(KEYS).indexOf(key)];}
    /** Space between blocks that lie side by side, in dp. */
    static final int GAP=10;
    static final class Spot {
        /** Centre in thousandths of the width, top in dp, size in percent. */
        int x,y,size;boolean shown;
        /** Own width in thousandths and own height in dp. Zero means that the block has its natural size. */
        int w,h;
        Spot(int x,int y,int size,boolean shown){this.x=x;this.y=y;this.size=size;this.shown=shown;}
        boolean tile(){return w>0&&h>0;}
        void tile(int wide,int high){w=wide;h=high;size=100;}
    }
    static String write(Map<String,Spot> spots){
        StringBuilder s=new StringBuilder();
        for(String key:KEYS){
            // Older versions do not know the sailor, so a hidden one is not written.
            Spot p=spots.get(key);if(p==null||key.equals("mate")&&!p.shown)continue;
            if(s.length()>0)s.append(';');
            s.append(key).append(':').append(p.x).append(',').append(p.y).append(',').append(p.size).append(',').append(p.shown?1:0);
            if(p.tile())s.append(',').append(p.w).append(',').append(p.h);
        }
        return s.toString();
    }
    /** Null when the text is not a complete layout. Values outside the limits are pulled back. The button cannot be hidden. */
    static Map<String,Spot> read(String text){
        if(text==null||text.isEmpty()||text.length()>600)return null;
        Map<String,Spot> out=new LinkedHashMap<>();
        for(String part:text.split(";")){
            java.util.regex.Matcher m=java.util.regex.Pattern.compile("([a-z]{4,10}):(-?\\d{1,5}),(-?\\d{1,5}),(\\d{1,4}),([01])(?:,(\\d{1,4}),(\\d{1,4}))?").matcher(part);
            if(!m.matches()||!Arrays.asList(KEYS).contains(m.group(1)))return null;
            String key=m.group(1);
            out.put(key,new Spot(limit(Integer.parseInt(m.group(2)),0,1000),limit(Integer.parseInt(m.group(3)),0,DEEP),
                limit(Integer.parseInt(m.group(4)),least(key),most(key)),key.equals("power")||m.group(5).equals("1")));
            if(m.group(6)!=null){int[] r=range(key);out.get(key).tile(limit(Integer.parseInt(m.group(6)),r[0],1000),limit(Integer.parseInt(m.group(7)),r[1],r[2]));}
        }
        if(!out.containsKey("mate")){
            int low=0;for(Spot p:out.values())low=Math.max(low,p.y);
            out.put("mate",new Spot(500,limit(low,0,DEEP),100,false));
        }
        return out.size()==KEYS.length?out:null;
    }
    static int limit(int v,int lo,int hi){return Math.max(lo,Math.min(hi,v));}

    static final String[] PRESETS={"Плитки","Одной рукой","Крупно","Сбоку","Приборы"};
    /** Free height of the home screen in dp, given to {@link #preset} together with the heights of the blocks. */
    static final String ROOM="room";
    /** Numbers of these layouts in {@link #preset}. */
    static final int[] KINDS={6,0,1,2,3};
    /** Ready layouts. The fifth and the sixth belong to ready styles: the button with the server only, and the usual order without the graph. {@code high} holds the natural height of every block in dp. */
    static Map<String,Spot> preset(int kind,Map<String,Integer> high){
        Map<String,Spot> m=new LinkedHashMap<>();
        for(String key:KEYS)m.put(key,new Spot(500,0,100,!key.equals("mate")));
        int[] y={0};
        class Flow {
            int h(String key){Integer v=high.get(key);return v==null||v<=0?60:v;}
            void put(String key,int gap){Spot p=m.get(key);y[0]+=gap;p.y=y[0];y[0]+=wide(key)?h(key):h(key)*p.size/100;}
            void side(String key,int x,int top,int size){Spot p=m.get(key);p.x=x;p.y=Math.max(0,top);p.size=size;}
            void hide(String key){m.get(key).shown=false;m.get(key).y=y[0];}
        }
        Flow f=new Flow();
        if(kind==6||kind==7){
            // The wide button, two keys beside it, the narrow column of numbers, the servers and the graph below.
            int top=0;
            if(kind==7){tile(m,"landscape",0,1000,0,128);top=128+GAP;}else f.hide("landscape");
            int half=GAP/2,first=kind==7?126:150,second=kind==7?232:276,low=92;
            // A long screen gives its free height to the servers first.
            Integer room=high.get(ROOM);int extra=room==null?0:limit(room-top-first-second-low-GAP*2,0,210);
            second+=extra*7/10;first+=extra*2/10/2*2;low+=extra/10;
            tile(m,"power",0,612,top,first);tile(m,"refresh",638,362,top,first/2-half);tile(m,"ping",638,362,top+first/2+half,first/2-half);
            tile(m,"stats",0,300,top+first+GAP,second);tile(m,"list",326,674,top+first+GAP,second);
            tile(m,"graph",0,1000,top+first+second+GAP*2,low);
            y[0]=top+first+second+GAP*3+low;f.hide("status");f.hide("server");
        }else if(kind==0){
            f.put("landscape",0);f.put("stats",12);f.put("list",10);f.put("graph",10);f.put("status",16);f.put("server",6);
            int top=y[0]+10;f.put("power",6);
            f.side("refresh",115,top+(f.h("power")-f.h("refresh"))/2,100);f.side("ping",885,top+(f.h("power")-f.h("ping"))/2,100);
        }else if(kind==1){
            m.get("power").size=140;f.put("power",16);int low=y[0];
            f.put("status",10);f.put("server",8);f.side("refresh",110,low-f.h("refresh")/2,95);f.side("ping",890,low-f.h("ping")/2,95);
            m.get("status").size=62;f.put("stats",20);f.put("list",10);f.hide("landscape");f.hide("graph");
        }else if(kind==2){
            f.put("landscape",0);int top=y[0]+14;int tall=f.h("power")*86/100;f.side("power",270,top,86);
            int mid=top+tall/2,column=f.h("status")+10+f.h("server")+14+f.h("refresh");int at=Math.max(top,mid-column/2);
            f.side("status",755,at,46);at+=f.h("status")+10;f.side("server",755,at,74);at+=f.h("server")+4;
            f.side("refresh",655,at,95);f.side("ping",855,at,95);
            y[0]=Math.max(top+tall,at+f.h("refresh"));f.put("stats",14);f.put("list",10);f.put("graph",10);
        }else if(kind==4){
            m.get("power").size=125;f.put("power",64);f.put("status",16);f.put("server",10);f.put("list",26);
            for(String key:new String[]{"landscape","graph","stats","refresh","ping"})f.hide(key);
        }else if(kind==5){
            f.put("landscape",0);int side=y[0]+(f.h("power")-f.h("refresh"))/2;f.put("power",0);f.side("refresh",93,side,100);f.side("ping",907,side,100);
            f.put("status",0);f.put("server",8);f.put("stats",4);f.put("list",12);f.hide("graph");
        }else{
            f.put("stats",4);f.put("graph",8);m.get("power").size=88;int top=y[0]+8;f.put("power",8);
            int side=top+(f.h("power")*88/100-f.h("refresh"))/2;f.side("refresh",115,side,100);f.side("ping",885,side,100);
            f.put("status",6);f.put("server",8);f.put("list",18);f.put("landscape",10);
        }
        return m;
    }

    /** Left edge and width in thousandths, top and height in dp. */
    private static void tile(Map<String,Spot> m,String key,int left,int wide,int top,int high){Spot p=m.get(key);p.x=left+wide/2;p.y=top;p.tile(wide,high);}

    private final Art a;
    /** The button fills its block, so nothing of its place is empty. */
    boolean flat;
    /** Told when a finger makes the button much wider or higher than it was. */
    Runnable stretched;
    final Map<String,Spot> spots;
    private final Map<String,View> boxes=new LinkedHashMap<>();
    private View notice;
    private boolean editing,moved;
    String active;
    private Runnable changed;
    private float grabX,grabY,span;private int spanSize,spanWide,spanHigh,mode;
    private float guideX=-1,guideY=-1;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box=new RectF(),other=new RectF();
    Board(Context c,Art art,Map<String,Spot> layout){super(c);a=art;spots=layout;setClipChildren(false);setClipToPadding(false);}
    /** Messages about the connection. They push everything down and never cover a block. */
    void notice(View v){notice=v;addView(v,0,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));}
    /** Sizes in dp, or WRAP_CONTENT. The width of a wide block comes from its size. */
    void put(String key,View v,int width,int height){
        // A stretched block gives its whole place to the content, any other one the usual size.
        android.widget.FrameLayout frame=new android.widget.FrameLayout(getContext()){
            @Override protected void onMeasure(int ws,int hs){
                boolean all=MeasureSpec.getMode(hs)==MeasureSpec.EXACTLY;ViewGroup.LayoutParams p=v.getLayoutParams();
                p.width=all||wide(key)?LayoutParams.MATCH_PARENT:width<0?width:a.dp(width);p.height=all?LayoutParams.MATCH_PARENT:height<0?height:a.dp(height);
                super.onMeasure(ws,hs);
            }
        };
        frame.setClipChildren(false);frame.setClipToPadding(false);
        frame.addView(v,new android.widget.FrameLayout.LayoutParams(wide(key)?LayoutParams.MATCH_PARENT:width<0?width:a.dp(width),height<0?height:a.dp(height)));
        boxes.put(key,frame);frame.setTag(key);
        // Blocks arrive in any order, but are drawn in the order of KEYS.
        int at=notice==null?0:1;
        for(String k:KEYS){if(k.equals(key))break;if(boxes.containsKey(k))at++;}
        addView(frame,Math.min(at,getChildCount()),new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
    }
    View block(String key){return boxes.get(key);}
    void edit(String selected,Runnable listener){editing=true;active=boxes.containsKey(selected)?selected:null;changed=listener;requestLayout();invalidate();}
    void resize(String key,int size){Spot p=spots.get(key);p.size=limit(size,least(key),most(key));requestLayout();invalidate();}
    /** Width in thousandths and height in dp. The left edge and the top stay where they are. */
    void stretch(String key,int wide,int high){
        Spot p=spots.get(key);int[] r=range(key);rect(key,box);float width=Math.max(1,getMeasuredWidth());int left=Math.round(box.left/width*1000);
        // A block that starts on the screen also ends there. Near the right edge it grows to the left.
        int w=limit(wide,r[0],1000);if(left>=0&&left+w>1000)w=Math.max(r[0],1000-left);
        p.tile(w,limit(high,r[1],r[2]));p.x=limit(Math.min(left,1000-w)+w/2,0,1000);
        requestLayout();invalidate();
        if(key.equals("power")&&stretched!=null&&(p.w*width/1000>1.3f*a.dp(p.h)||a.dp(p.h)>1.3f*p.w*width/1000))stretched.run();
    }
    /** Size on the screen now: width in thousandths and height in dp. */
    int[] measure(String key){rect(key,box);return new int[]{Math.round(box.width()/Math.max(1,getMeasuredWidth())*1000),Math.round(box.height()/a.dp(100)*100)};}
    void toggle(String key,boolean on){if(key.equals("power"))return;spots.get(key).shown=on;if(!on&&key.equals(active))active=null;requestLayout();invalidate();}
    private int down(){return (notice==null||notice.getVisibility()==GONE?0:notice.getMeasuredHeight())-a.dp(lift());}
    /** Light mode has no mountains and no graph. When such a block was at the top, the rest moves up into the empty place. */
    private int lift(){
        if(editing)return 0;
        int all=DEEP,here=DEEP;
        for(Map.Entry<String,Spot> e:spots.entrySet())if(e.getValue().shown){
            all=Math.min(all,e.getValue().y);if(boxes.containsKey(e.getKey()))here=Math.min(here,e.getValue().y);
        }
        return here-all;
    }
    private float scale(String key){return wide(key)||spots.get(key).tile()?1:spots.get(key).size/100f;}
    /** Position of a block with its scale. */
    private void rect(String key,RectF out){
        View v=boxes.get(key);Spot p=spots.get(key);float z=scale(key),w=v.getMeasuredWidth()*z,h=v.getMeasuredHeight()*z;
        // Several movements of a finger may come before the block is measured again.
        if(p.tile()){w=Math.round(getMeasuredWidth()*p.w/1000f);h=a.dp(p.h);}
        float left=getMeasuredWidth()*p.x/1000f-w/2,top=down()+a.dp(p.y);
        // The line with the server grows with the timer, but does not leave the screen.
        if(key.equals("server"))left=Math.max(0,Math.min(left,getMeasuredWidth()-w));
        out.set(left,top,left+w,top+h);
    }
    /** The visible part. The power button has empty space for its glow, which may lie over a neighbour. */
    private void core(String key,RectF out){
        rect(key,out);float near=a.dp(6);
        if(key.equals("power")&&!flat)out.inset(out.width()*.12f,out.height()*.09f);
        out.inset(near,near);
    }
    @Override protected void onMeasure(int ws,int hs){
        int width=MeasureSpec.getSize(ws),free=MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED);
        if(notice!=null&&notice.getVisibility()!=GONE)notice.measure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),free);
        int bottom=0,base=down();
        for(Map.Entry<String,View> e:boxes.entrySet()){
            Spot p=spots.get(e.getKey());View v=e.getValue();
            v.setVisibility(p.shown?VISIBLE:GONE);
            if(p.tile())v.measure(MeasureSpec.makeMeasureSpec(Math.round(width*p.w/1000f),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(a.dp(p.h),MeasureSpec.EXACTLY));
            else v.measure(wide(e.getKey())?MeasureSpec.makeMeasureSpec(width*p.size/100,MeasureSpec.EXACTLY):
                MeasureSpec.makeMeasureSpec(Math.round(width/scale(e.getKey())),MeasureSpec.AT_MOST),free);
            if(p.shown)bottom=Math.max(bottom,base+a.dp(p.y)+Math.round(v.getMeasuredHeight()*scale(e.getKey())));
        }
        setMeasuredDimension(width,bottom+a.dp(editing?190:0));
    }
    /** Runs once, when the places of the blocks are known. */
    Runnable settled;
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        if(settled!=null){Runnable run=settled;settled=null;post(run);}
        if(notice!=null)notice.layout(0,0,getMeasuredWidth(),notice.getVisibility()==GONE?0:notice.getMeasuredHeight());
        for(Map.Entry<String,View> e:boxes.entrySet()){
            View v=e.getValue();if(v.getVisibility()==GONE)continue;
            rect(e.getKey(),box);float z=scale(e.getKey());
            int left=Math.round(box.left),top=Math.round(box.top);
            v.layout(left,top,left+v.getMeasuredWidth(),top+v.getMeasuredHeight());
            v.setPivotX(0);v.setPivotY(0);v.setScaleX(z);v.setScaleY(z);
        }
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent e){return editing;}
    private String find(float x,float y){
        String hit=null;
        if(active!=null&&spots.get(active).shown){core(active,box);if(box.contains(x,y))return active;}
        for(String key:KEYS)if(boxes.containsKey(key)&&spots.get(key).shown){
            core(key,box);float near=a.dp(12);box.inset(-near,-near);if(box.contains(x,y))hit=key;
        }
        return hit;
    }
    /** The dot that changes the size stays on the screen even when the block does not. */
    private float corner(RectF r){return Math.min(r.right,getWidth()-a.dp(4));}
    private static float span(MotionEvent e){return (float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1));}
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!editing)return super.onTouchEvent(e);
        float x=e.getX(),y=e.getY();
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                mode=0;moved=false;
                if(active!=null&&spots.get(active).shown){
                    rect(active,box);
                    if(Math.hypot(x-corner(box),y-box.bottom)<a.dp(26)){
                        mode=2;grabX=x-box.right;grabY=y-box.bottom;
                    }
                }
                if(mode==0){
                    String hit=find(x,y);
                    if(hit==null){if(active!=null){active=null;notifyChange();}return false;}
                    active=hit;mode=1;rect(hit,box);grabX=x-box.centerX();grabY=y-box.top;notifyChange();
                }
                if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
                invalidate();return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                if(active!=null&&e.getPointerCount()==2){mode=3;span=Math.max(1,span(e));Spot p=spots.get(active);spanSize=p.size;spanWide=p.w;spanHigh=p.h;guideX=guideY=-1;}
                return true;
            case MotionEvent.ACTION_MOVE:
                if(active==null)return true;
                if(mode==1)drag(x-grabX,y-grabY);
                else if(mode==2)pull(x-grabX,y-grabY);
                else if(mode==3&&e.getPointerCount()>1)grow(span(e)/span);
                return true;
            case MotionEvent.ACTION_POINTER_UP:mode=4;return true;
            case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:
                mode=0;guideX=guideY=-1;requestLayout();invalidate();
                if(moved)notifyChange();
                return true;
        }
        return true;
    }
    private void notifyChange(){if(changed!=null)changed.run();}
    private void grow(float times){
        moved=true;Spot p=spots.get(active);
        if(p.tile())stretch(active,Math.round(spanWide*times),Math.round(spanHigh*times));else resize(active,Math.round(spanSize*times));
        notifyChange();
    }
    /** The lower right corner follows the finger. Edges and sizes of the neighbours attract it. */
    void pull(float right,float bottom){
        moved=true;int width=getMeasuredWidth();if(width<=0)return;
        rect(active,box);float left=box.left,top=box.top,gap=a.dp(GAP),nearX=a.dp(9),nearY=a.dp(7),oldX=guideX,oldY=guideY,toX=right,toY=bottom;guideX=guideY=-1;
        if(Math.abs(right-width)<nearX){nearX=Math.abs(right-width);toX=width;guideX=width;}
        for(String key:KEYS){
            if(key.equals(active)||!boxes.containsKey(key)||!spots.get(key).shown)continue;
            rect(key,other);
            for(float[] pair:new float[][]{{other.right,other.right},{other.left-gap,other.left-gap/2},{left+other.width(),left+other.width()}}){float far=Math.abs(right-pair[0]);if(far<nearX){nearX=far;toX=pair[0];guideX=pair[1];}}
            for(float[] pair:new float[][]{{other.bottom,other.bottom},{other.top-gap,other.top-gap/2},{top+other.height(),top+other.height()}}){float far=Math.abs(bottom-pair[0]);if(far<nearY){nearY=far;toY=pair[0];guideY=pair[1];}}
        }
        stretch(active,Math.round((toX-left)/width*1000),Math.round((toY-top)/a.dp(100)*100));
        if(guideX>=0&&oldX!=guideX||guideY>=0&&oldY!=guideY)performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        notifyChange();
    }
    /** Moves the active block. The centre, the edges and the neighbours attract it. */
    void drag(float cx,float top){
        moved=true;Spot p=spots.get(active);int width=getMeasuredWidth();if(width<=0)return;
        rect(active,box);float half=box.width()/2,high=box.height(),pull=a.dp(9),oldX=guideX,oldY=guideY;
        guideX=guideY=-1;
        // At least half of a block stays on the screen.
        cx=Math.max(0,Math.min(width,cx));top=Math.max(down(),top);
        if(Math.abs(cx-width/2f)<pull){cx=width/2f;guideX=cx;}
        else if(Math.abs(cx-half)<pull&&half<width/2f){cx=half;guideX=0;}
        else if(Math.abs(cx+half-width)<pull&&half<width/2f){cx=width-half;guideX=width;}
        float best=a.dp(7),snapped=top,gap=a.dp(GAP);
        // Side by side with a neighbour, with the same gap everywhere.
        if(guideX<0)for(String key:KEYS){
            if(key.equals(active)||!boxes.containsKey(key)||!spots.get(key).shown||!spots.get(key).tile()&&!spots.get(active).tile())continue;
            rect(key,other);if(other.bottom<top||other.top>top+high)continue;
            for(float[] pair:new float[][]{{other.right+gap+half,other.right+gap/2},{other.left-gap-half,other.left-gap/2},{other.left+half,other.left},{other.right-half,other.right}})
                if(guideX<0&&Math.abs(cx-pair[0])<pull&&pair[0]-half>=-1&&pair[0]+half<=width+1){cx=pair[0];guideX=pair[1];}
        }
        for(String key:KEYS){
            if(key.equals(active)||!boxes.containsKey(key)||!spots.get(key).shown)continue;
            rect(key,other);
            for(float[] pair:new float[][]{{other.top,other.top},{other.bottom+gap,other.bottom+gap/2},{other.top-gap-high,other.top-gap/2},{other.centerY()-high/2,other.centerY()},{other.bottom-high,other.bottom}}){
                float far=Math.abs(top-pair[0]);if(far<best){best=far;snapped=pair[0];guideY=pair[1];}
            }
        }
        p.x=limit(Math.round(cx/width*1000),0,1000);
        p.y=limit(Math.round((snapped-down())/a.dp(100)*100),0,DEEP);
        if(guideX>=0&&oldX!=guideX||guideY>=0&&oldY!=guideY)performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        requestLayout();invalidate();
    }
    /** Two blocks in one place are allowed, but the editor shows it. The landscape may lie under anything. */
    boolean covered(String key){
        if(key.equals("landscape"))return false;
        core(key,box);
        for(String k:KEYS){
            if(k.equals(key)||k.equals("landscape")||!boxes.containsKey(k)||!spots.get(k).shown)continue;
            core(k,other);if(RectF.intersects(box,other))return true;
        }
        return false;
    }
    boolean tight(){for(String key:KEYS)if(boxes.containsKey(key)&&spots.get(key).shown&&covered(key))return true;return false;}
    /** The selected block keeps its place, the others move down until nothing overlaps. */
    void spread(){
        List<String> order=new ArrayList<>(),done=new ArrayList<>();
        for(String key:KEYS)if(!key.equals("landscape")&&boxes.containsKey(key)&&spots.get(key).shown)order.add(key);
        order.sort((m,n)->m.equals(n)?0:m.equals(active)?-1:n.equals(active)?1:Integer.compare(spots.get(m).y,spots.get(n).y));
        for(String key:order){
            Spot p=spots.get(key);int from=p.y;
            for(int i=0;i<done.size();i++){
                core(key,box);core(done.get(i),other);
                if(!RectF.intersects(box,other))continue;
                int next=Math.min(DEEP,p.y+(int)Math.ceil((other.bottom+a.dp(12)-box.top)*100f/a.dp(100)));
                if(next<=p.y)continue;
                p.y=next;i=-1; // The new place may be taken as well.
            }
            done.add(key);
            if(p.y!=from){View v=boxes.get(key);v.setTranslationY(a.dp(from)-a.dp(p.y));v.animate().translationY(0).setDuration(a.ms(260)).start();}
        }
        requestLayout();invalidate();notifyChange();
    }
    /** Scrolling to the finger near an edge needs its position on the board. */
    float activeTop(){if(active==null)return -1;rect(active,box);return box.top;}
    float activeBottom(){if(active==null)return -1;rect(active,box);return box.bottom;}
    boolean dragging(){return mode==1;}
    @Override protected void dispatchDraw(Canvas c){
        super.dispatchDraw(c);
        if(!editing)return;
        pen.setStrokeCap(Paint.Cap.ROUND);
        for(String key:KEYS){
            if(!boxes.containsKey(key)||!spots.get(key).shown)continue;
            boolean on=key.equals(active),bad=covered(key);
            rect(key,box);float out=a.dp(3);box.inset(-out,-out);
            if(on){pen.setStyle(Paint.Style.FILL);pen.setColor(a.primary);pen.setAlpha(26);c.drawRoundRect(box,a.dp(22),a.dp(22),pen);pen.setAlpha(255);}
            pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(a.dp(on?2.5f:1.5f));pen.setColor(bad?a.bad:on?a.primary:a.muted);
            pen.setPathEffect(on?null:new DashPathEffect(new float[]{a.dp(6),a.dp(6)},0));
            pen.setAlpha(on||bad?255:150);c.drawRoundRect(box,a.dp(22),a.dp(22),pen);pen.setAlpha(255);
        }
        pen.setPathEffect(null);
        if(active!=null&&spots.get(active).shown){
            rect(active,box);
            box.right=corner(box);
            pen.setStyle(Paint.Style.FILL);pen.setColor(a.primary);c.drawCircle(box.right,box.bottom,a.dp(12),pen);
            pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(a.dp(2));pen.setColor(a.onPrimary);float q=a.dp(4);
            c.drawLine(box.right-q,box.bottom+q,box.right+q,box.bottom-q,pen);c.drawLine(box.right,box.bottom-q,box.right+q,box.bottom-q,pen);c.drawLine(box.right+q,box.bottom-q,box.right+q,box.bottom,pen);
        }
        pen.setStrokeWidth(a.dp(1.5f));pen.setColor(a.primary);pen.setStyle(Paint.Style.STROKE);
        if(guideX>=0)c.drawLine(guideX,0,guideX,getHeight(),pen);
        if(guideY>=0)c.drawLine(0,guideY,getWidth(),guideY,pen);
    }
}
