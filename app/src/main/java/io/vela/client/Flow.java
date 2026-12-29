package io.vela.client;

import java.util.Arrays;

/** The last readings of the traffic counters. The service writes them with the screen of Vela closed too,
 * so the graph shows what went on while another app was open. */
final class Flow {
    private static final int KEEP=80;
    private final long[] at=new long[KEEP],rx=new long[KEEP],tx=new long[KEEP];
    private int count;
    synchronized void clear(){count=0;}
    synchronized void add(long now,long down,long up){
        if(count>0&&(down<rx[count-1]||up<tx[count-1]||now<at[count-1]))count=0;
        if(count>0&&now==at[count-1]){rx[count-1]=down;tx[count-1]=up;return;}
        if(count==KEEP){for(long[] a:new long[][]{at,rx,tx})System.arraycopy(a,1,a,0,KEEP-1);count--;}
        at[count]=now;rx[count]=down;tx[count++]=up;
    }
    /** What came and went during the last {@code window} ms, or null while the readings cover less than half of it. */
    synchronized long[] lately(long now,long window){
        int k=count-1;if(k<1||now-at[k]>4000)return null;
        int first=k;while(first>0&&at[first-1]>=now-window)first--;
        return at[k]-at[first]<window/2?null:new long[]{rx[k]-rx[first],tx[k]-tx[first]};
    }
    /** One value for every second up to now. A reading covers all the time since the one before it. */
    synchronized void fill(long[][] out,long now){
        for(long[] line:out)Arrays.fill(line,0);
        if(count<2)return;
        int k=count-1,length=out[0].length;
        // Until the next reading the last speed holds, but not when the readings have stopped.
        long hold=at[k]+Math.max(2500,at[k]-at[k-1]+1500);
        for(int i=length-1;i>=0;i--){
            long time=now-(length-1-i)*1000L;
            if(time>hold)continue;
            while(k>1&&time<=at[k-1])k--;
            if(time<=at[k-1])break;
            long span=at[k]-at[k-1];
            out[0][i]=Rate.perSecond(rx[k]-rx[k-1],span);out[1][i]=Rate.perSecond(tx[k]-tx[k-1],span);
        }
    }
}
