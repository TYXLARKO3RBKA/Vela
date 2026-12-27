package io.vela.client;

/** Service lifetime only. All events run on the main thread with elapsedRealtime.
 * A local reader being up makes no assertion about remote connectivity. */
final class SessionStats {
    long since=-1,readerSince=-1;
    int recoveries,losses;
    private long lossAt=-1,offlineMs;
    private boolean interrupted;

    void attached(long now){
        if(since<0)since=now;
        if(interrupted)recoveries++;
        interrupted=false;
        readerSince=now;
    }
    void held(){
        readerSince=-1;
        if(since>=0)interrupted=true;
    }
    void network(boolean up,long now){
        if(!up&&lossAt<0){
            lossAt=now;losses++;
        }else if(up&&lossAt>=0){
            offlineMs+=Math.max(0,now-lossAt);lossAt=-1;
        }
    }
    long offlineTime(long now){
        return offlineMs+(lossAt<0?0:Math.max(0,now-lossAt));
    }
    boolean stable(long now){return readerSince>=0&&now-readerSince>=60000L;}
}
