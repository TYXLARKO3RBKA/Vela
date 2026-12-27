package io.vela.client;

import java.util.*;
import java.util.function.*;

/** User-initiated test. Neither starts the VPN nor uploads profiles. */
final class Trial {
    enum Goal { FASTEST, MODES, PROTECTED, ACCESS }
    interface Measure { long test(Profile profile,String site)throws Exception; }
    static final class Result {
        final Profile profile;
        final long ms;
        final String hint;
        long[] samples;
        Result(Profile p,long ms,String hint){profile=p;this.ms=ms;this.hint=hint;}
    }
    static Result measure(Profile p,String site,Measure probe,BooleanSupplier cancelled){
        if(p.blocked||cancelled.getAsBoolean())return null;
        String hint=null;
        Profile current=p;
        for(int i=0;i<2;i++){
            if(cancelled.getAsBoolean())return null;
            try{
                long ms=probe.test(current,site);
                if(ms>=0)return new Result(current,ms,null);
            }catch(LinkageError ex){return new Result(p,-1,App.probeHint(ex));}
            catch(Exception ex){hint=App.probeHint(ex);}
            if(i!=0||p.mode==Profile.Mode.ORIGINAL||cancelled.getAsBoolean())break;
            try{current=p.withMode(p.mode==Profile.Mode.VISION?Profile.Mode.HTTP:Profile.Mode.VISION);}
            catch(Exception e){break;}
        }
        return new Result(p,-1,p.mode==Profile.Mode.ORIGINAL?hint:"Оба режима не ответили. Текущий режим сохранён.");
    }
    static Result stable(Profile p,String site,Measure probe,BooleanSupplier cancelled){
        Result first=measure(p,site,probe,cancelled);
        if(first==null||first.ms<0)return first;
        long[] times={first.ms,-1,-1};
        for(int i=1;i<times.length;i++){
            if(cancelled.getAsBoolean())return null;
            try{times[i]=probe.test(first.profile,site);}catch(Exception|LinkageError ignored){}
        }
        // Never select a candidate whose last check failed.
        Result r=new Result(first.profile,times[2],times[2]<0?"Последняя проверка не прошла":null);
        r.samples=times;return r;
    }
    long rank(String id,Result r){
        if(r.ms<0)return Long.MAX_VALUE;
        if(goal!=Goal.FASTEST||r.samples==null)return r.ms;
        Options.Quality q=new Options.Quality();
        ArrayDeque<Long> history=app.quality.samples.get(id);
        if(history!=null&&targets.get(id).mode==r.profile.mode)
            for(long t:history)q.add(id,t);
        for(long t:r.samples)q.add(id,t);
        return q.score(id,r.ms);
    }
    final App app;
    final Vault.Data snapshot;
    final Goal goal;
    final String source,site;
    final Profile.Report report;
    final Map<String,Profile> targets=new LinkedHashMap<>();
    final Map<String,Profile.Missing> candidates=new LinkedHashMap<>();
    final Map<String,Result> results=new HashMap<>();
    private volatile boolean closed;
    private final ArrayDeque<List<String>> waiting=new ArrayDeque<>();
    private IntConsumer progress;
    private final Runnable observe=this::checkState;
    Trial(App app,String source,Goal goal,String filter){
        this.app=app;this.source=source;this.goal=goal;
        snapshot=app.data;report=snapshot.reports.get(source);
        site=app.probe();
        if(goal==Goal.PROTECTED){
            if(report==null)return;
            Set<String> known=new HashSet<>();
            for(Vault.Entry e:snapshot.entries.values())if(e.source.equals(source))known.add(e.p.id);
            for(Profile.Missing row:report.missing){
                Profile p=row.candidate;
                if(p==null||!known.add(p.id))continue;
                try{
                    String id=Vault.Entry.key(p,source);
                    targets.put(id,p);candidates.put(id,row);
                }catch(Exception ignored){}
            }
        }else{
            String needle=filter.trim().toLowerCase(Locale.ROOT);
            for(Vault.Entry e:snapshot.entries.values()){
                // With a chain, the entry itself and unsuitable servers must not become the exit.
                if(e.p.blocked||e.p.plain||Shield.refuse(app,e.p)!=null)continue;
                if(goal==Goal.ACCESS){if(!e.p.suitableForAccess())continue;}
                else if(!e.source.equals(source))continue;
                if(goal==Goal.MODES&&e.p.mode==Profile.Mode.ORIGINAL)continue;
                if(!e.name().toLowerCase(Locale.ROOT).contains(needle))continue;
                targets.put(e.id,e.p);
            }
        }
    }
    boolean current(){
        return snapshot==app.data&&!app.locked&&!app.busy&&app.state==App.OFF&&site.equals(app.probe());
    }
    private void checkState(){
        if(!current())interrupt();
    }
    void interrupt(){
        if(closed||app.trial!=this)return;
        IntConsumer callback=progress;cancel();callback.accept(-1);
        app.message("Проверка остановлена. Настройки не изменены");
    }
    boolean start(IntConsumer progress,Measure probe){
        if(closed||!app.editable())return false;
        if(!current()){app.message("Список изменился. Открой подписку заново");return false;}
        if(!app.tasks.isEmpty()){app.message("Дождись завершения проверки пинга");return false;}
        if(targets.isEmpty()){app.message("Нет подходящих профилей");return false;}
        this.progress=progress;app.trial=this;app.listeners.add(observe);app.watchBatch();
        Map<String,List<String>> jobs=new LinkedHashMap<>();
        for(Map.Entry<String,Profile> item:targets.entrySet()){
            Profile p=item.getValue();
            jobs.computeIfAbsent(p.id+"#"+p.mode,k->new ArrayList<>()).add(item.getKey());
        }
        waiting.addAll(jobs.values());
        for(int i=0;i<App.PROBE_LIMIT;i++)dispatch(probe);
        return true;
    }
    private void dispatch(Measure probe){
        if(closed||waiting.isEmpty())return;
        List<String> ids=waiting.removeFirst();
        Profile p=targets.get(ids.get(0));
        app.probes.execute(()->{
            if(closed)return;
            Result result=goal==Goal.FASTEST?stable(p,site,probe,()->closed):measure(p,site,probe,()->closed);
            app.ui.post(()->{complete(ids,result);dispatch(probe);});
        });
    }
    void cancel(){
        closed=true;progress=null;waiting.clear();
        app.listeners.remove(observe);
        if(app.trial==this)app.trial=null;
        app.endWatchIfIdle();
    }
    private void complete(List<String> ids,Result result){
        if(closed||app.trial!=this)return;
        if(result==null||!current()){interrupt();return;}
        for(String id:ids)results.put(id,result);
        if(results.size()<targets.size()){progress.accept(results.size());return;}
        IntConsumer callback=progress;cancel();callback.accept(results.size());
        if(!current())return;
        int hits=0,switched=0;
        String best=null;long bestScore=Long.MAX_VALUE;
        for(String id:targets.keySet()){
            Result r=results.get(id);
            if(r.ms<0)continue;
            hits++;
            if(r.profile.mode!=targets.get(id).mode)switched++;
            long score=rank(id,r);
            if(best==null||score<bestScore||score==bestScore&&id.equals(snapshot.selected)){best=id;bestScore=score;}
        }
        if(best==null){
            publishPings();
            app.message(goal==Goal.PROTECTED?"Защищённое подключение не подтверждено. Список не изменён":
                    "Нет ответов. Сервер и режимы не изменены");return;
        }
        String winner=best;
        String summary=goal==Goal.PROTECTED?"Добавлено защищённых профилей · "+hits:
            goal==Goal.MODES?"Ответили "+hits+" из "+targets.size()+" · Сменили режим "+switched:
            "Выбран "+snapshot.entries.get(winner).name()+" · "+Math.max(1,results.get(winner).ms)+" мс";
        app.update(copy->{apply(copy,winner);return summary;},this::publishPings);
    }
    private void apply(Vault.Data copy,String winner)throws Exception{
        Map<Profile.Missing,Profile> verified=new LinkedHashMap<>();
        for(String id:targets.keySet()){
            Result r=results.get(id);
            if(r==null||r.ms<0)continue;
            Profile original=targets.get(id);
            Profile.need(!r.profile.blocked&&r.profile.id.equals(original.id),"Профиль изменился");
            if(goal==Goal.PROTECTED)verified.put(candidates.get(id),r.profile);
            else if(r.profile.mode!=original.mode)copy.chooseMode(id,r.profile.mode);
        }
        if(goal==Goal.PROTECTED)copy.recover(source,report,verified);
        if(goal==Goal.FASTEST||goal==Goal.ACCESS)copy.choose(winner);
    }
    private void publishPings(){
        if(!site.equals(app.probe())||app.state!=App.OFF)return;
        for(String id:targets.keySet()){
            Result r=results.get(id);Vault.Entry e=app.data.entries.get(id);
            if(e!=null&&e.p.mode==r.profile.mode&&!app.tasks.containsKey(id)){
                if(r.samples!=null){app.quality.add(id,r.samples[0]);app.quality.add(id,r.samples[1]);}
                app.recordPing(id,r.ms,r.hint);
            }
        }
        app.changed();
    }
}
