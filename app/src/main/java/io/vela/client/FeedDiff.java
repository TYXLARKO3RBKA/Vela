package io.vela.client;

import java.util.*;

/** Compares one subscription before and after an update. Shows names, hosts and ports only. */
final class FeedDiff {
    static final class Change {
        final String name,from,to;
        final boolean address;
        Change(Vault.Entry a,Vault.Entry b){
            name=a.name();from=place(a.p);to=place(b.p);address=!from.equals(to);
        }
    }
    final List<String> added=new ArrayList<>(),removed=new ArrayList<>();
    final List<Change> changed=new ArrayList<>();
    private static String place(Profile p){return (p.host.contains(":")?"["+p.host+"]":p.host)+":"+p.port;}
    static FeedDiff of(Vault.Data old,Vault.Data next,String source){
        FeedDiff d=new FeedDiff();
        if(source.isEmpty()||!old.feedNames.containsKey(source))return d;
        Map<String,Integer> same=new HashMap<>();
        for(Vault.Entry e:next.entries.values())if(e.source.equals(source))same.merge(e.p.id,1,Integer::sum);
        Map<String,ArrayDeque<Vault.Entry>> gone=new LinkedHashMap<>();
        for(Vault.Entry e:old.entries.values())if(e.source.equals(source)){
            if(same.getOrDefault(e.p.id,0)>0)same.merge(e.p.id,-1,Integer::sum);
            else gone.computeIfAbsent(e.p.label,k->new ArrayDeque<>()).add(e);
        }
        for(Vault.Entry e:next.entries.values()){
            if(!e.source.equals(source)||same.getOrDefault(e.p.id,0)<=0)continue;
            same.merge(e.p.id,-1,Integer::sum);
            ArrayDeque<Vault.Entry> match=gone.get(e.p.label);
            if(match==null||match.isEmpty())d.added.add(e.name());
            else d.changed.add(new Change(match.removeFirst(),e));
        }
        for(ArrayDeque<Vault.Entry> rest:gone.values())for(Vault.Entry e:rest)d.removed.add(e.name());
        return d;
    }
    /** New servers alone cannot replace anything the user already relies on. */
    boolean risky(){return !changed.isEmpty()||!removed.isEmpty();}
    boolean empty(){return added.isEmpty()&&!risky();}
    void add(FeedDiff d){added.addAll(d.added);removed.addAll(d.removed);changed.addAll(d.changed);}
    String summary(){return "Подписки обновлены · Новых "+added.size()+" · Изменено "+changed.size()+" · Удалено "+removed.size();}
}
