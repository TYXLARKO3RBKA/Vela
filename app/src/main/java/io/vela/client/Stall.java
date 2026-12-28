package io.vela.client;

import java.util.ArrayDeque;

/**
 * Notices a tunnel that takes traffic and gives nothing back. It only compares counters and sends
 * no request of its own, so private mode stays private. Not thread safe: the tunnel worker owns it.
 */
final class Stall {
    /** A tunnel that works answers within this time. */
    static final long QUIET=12000;
    private static final long MEMORY=60000,OLD=8000,CALM=60000;
    /** Pauses after a restart. A server that is really down must not cause endless restarts. */
    private static final long[] PAUSE={45000,120000,300000,900000};
    private final ArrayDeque<long[]> sent=new ArrayDeque<>();
    private long last=-1,next,restarted=-1;
    private int step;
    /** Forgets what was sent, but not the pause. For a new reader, a new network and after sleep. */
    void clear(){sent.clear();last=-1;}
    /**
     * @param out  a growing counter of what the apps sent
     * @param least how much unanswered traffic is needed: packets or bytes, like {@code out}
     * @param alive something came back since the last call
     * @return true when the reader has to be replaced
     */
    boolean tick(long now,long out,long least,boolean alive){
        long more=last<0||out<last?0:out-last;last=out;
        if(alive){
            sent.clear();
            if(restarted<0||now-restarted>=CALM)step=0;
            return false;
        }
        if(more>0)sent.add(new long[]{now,more});
        while(!sent.isEmpty()&&now-sent.peek()[0]>MEMORY)sent.poll();
        if(sent.isEmpty()||now-sent.peek()[0]<QUIET||now<next)return false;
        long waiting=0;
        for(long[] part:sent)if(now-part[0]>=OLD)waiting+=part[1];
        if(waiting<least)return false;
        sent.clear();restarted=now;next=now+PAUSE[Math.min(step++,PAUSE.length-1)];
        return true;
    }
    /** Any outbound that received something, in the text of the core: "tag,downlink,bytes;…". */
    static boolean received(String snapshot){
        if(snapshot!=null)for(String row:snapshot.split(";")){
            String[] part=row.split(",");
            if(part.length==3&&part[1].equals("downlink")&&part[2].matches("0*[1-9][0-9]*"))return true;
        }
        return false;
    }
}
