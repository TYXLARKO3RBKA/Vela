package android.animation;

import java.util.*;

public class StateListAnimator {
    private final List<int[]> states=new ArrayList<>();
    private final List<Animator> list=new ArrayList<>();
    private Animator now;
    public void addState(int[] state,Animator a){states.add(state);list.add(a);}
    public void setState(boolean pressed){
        for(int i=0;i<states.size();i++)if(states.get(i).length==0||pressed){
            Animator next=list.get(i);if(next==now)return;
            if(now==null&&!pressed){now=next;return;}
            if(now!=null)now.cancel();
            now=next;next.start();return;
        }
    }
}
