package io.vela.client;

import android.os.SystemClock;
import android.util.AtomicFile;
import java.io.*;
import java.time.*;
import java.util.*;

/** Calendar buckets contain only aggregate byte counts. Disk work uses App.io. */
final class TrafficHistory {
    private final App app;
    final AtomicFile file;
    private final TreeMap<Long,long[]> days=new TreeMap<>();
    private boolean dirty,enabled;
    private long lastSave,clearGeneration;
    volatile boolean storageError;
    TrafficHistory(App a){
        app=a;file=new AtomicFile(new File(a.getNoBackupFilesDir(),"traffic.v1"));
        enabled=a.prefs.getBoolean("trafficHistory",true);
    }
    synchronized boolean enabled(){return enabled;}
    synchronized void enable(boolean on){
        enabled=on;
        app.prefs.edit().putBoolean("trafficHistory",on).apply();
        if(!on)clear();
    }
    synchronized void clear(){
        clearGeneration++;days.clear();dirty=false;
        app.io.execute(()->{file.delete();storageError=file.getBaseFile().exists();});
    }
    synchronized void add(LocalDateTime time,long down,long up){
        if(!enabled||down<0||up<0||(down==0&&up==0))return;
        long day=time.toLocalDate().toEpochDay();
        long[] row=days.get(day);
        if(row==null){
            row=new long[48];days.put(day,row);
            prune(days.lastKey());
            if(!days.containsKey(day))return;
        }
        row[2*time.getHour()]+=down;row[2*time.getHour()+1]+=up;
        dirty=true;
    }
    private void prune(long day){
        days.headMap(day-61,false).clear();
        while(days.size()>62)days.pollFirstEntry();
    }
    synchronized void sample(long down,long up){
        if(!enabled)return;
        if(down>0||up>0)add(LocalDateTime.now(),down,up);
        if(dirty&&SystemClock.elapsedRealtime()-lastSave>=60000)flush();
    }
    synchronized long[][] series(LocalDate day,boolean monthly){
        long[][] values=new long[2][monthly?day.lengthOfMonth():24];
        for(int i=0;i<values[0].length;i++){
            long[] row=days.get((monthly?day.withDayOfMonth(i+1):day).toEpochDay());
            if(row==null)continue;
            for(int j=monthly?0:i;j<(monthly?24:i+1);j++){
                values[0][i]+=row[2*j];values[1][i]+=row[2*j+1];
            }
        }
        return values;
    }
    // Called at process startup on the serial executor before the vault is loaded.
    void load(){
        final long generation;
        synchronized(this){generation=clearGeneration;if(generation!=0)return;}
        if(!enabled()){file.delete();return;}
        try{
            byte[] raw;
            try(FileInputStream in=file.openRead()){raw=Profile.read(in,32768);}
            byte[] decoded=app.vault.traffic(raw,false);
            TreeMap<Long,long[]> loaded=new TreeMap<>();
            try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(decoded))){
                int count=in.readInt();
                if(count<0||count>62)throw new IOException();
                for(int i=0;i<count;i++){
                    long key=in.readLong();long[] row=new long[48];
                    for(int j=0;j<row.length;j++){
                        row[j]=in.readLong();if(row[j]<0)throw new IOException();
                    }
                    loaded.put(key,row);
                }
                if(in.read()!=-1)throw new IOException();
            }finally{Arrays.fill(decoded,(byte)0);}
            synchronized(this){
                if(enabled&&generation==clearGeneration){days.putAll(loaded);prune(LocalDate.now().toEpochDay());}
            }
        }catch(FileNotFoundException empty){}
        catch(Exception unavailable){storageError=true;}
    }
    synchronized void flush(){
        if(!dirty||!enabled)return;
        lastSave=SystemClock.elapsedRealtime();dirty=false;
        app.io.execute(()->{
            byte[] plain=null;
            try{
                synchronized(this){
                    if(!enabled||days.isEmpty())return;
                    ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                    DataOutputStream out=new DataOutputStream(bytes);
                    out.writeInt(days.size());
                    for(Map.Entry<Long,long[]> item:days.entrySet()){
                        out.writeLong(item.getKey());
                        for(long value:item.getValue())out.writeLong(value);
                    }
                    plain=bytes.toByteArray();
                }
                byte[] encrypted=app.vault.traffic(plain,true);
                FileOutputStream stream=file.startWrite();
                try{stream.write(encrypted);file.finishWrite(stream);}
                catch(Exception error){file.failWrite(stream);throw error;}
                storageError=false;
            }catch(Exception error){
                storageError=true;
                synchronized(this){if(enabled&&!days.isEmpty())dirty=true;}
            }finally{if(plain!=null)Arrays.fill(plain,(byte)0);}
        });
    }
}
