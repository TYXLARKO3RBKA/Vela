package io.vela.client;

import java.util.*;

/** A portable copy is a fresh projection. Never change the live vault or its selections. */
final class Transfer {
    private Transfer(){}
    static Vault.Data portable(Vault.Data original,boolean links)throws Exception{
        Vault.Data result=new Vault.Data(original);
        result.apps.clear();
        // Keep only profiles that can be used without the old phone's consent.
        result.entries.values().removeIf(e->e.p.plain||e.p.blocked);
        result.settle();
        Profile.need(!result.entries.isEmpty(),"Нет защищённых профилей");
        if(links){
            for(String url:result.feedNames.keySet())Profile.subscription(url);
            return result;
        }
        // Feed URLs are also keys in the history and quota maps. Rebuild manual entries
        // and remap selection and favorites, including identical servers in different feeds.
        result.entries.clear();result.selected="";result.hop="";result.favorites.clear();
        result.reports.clear();result.feedNames.clear();result.usage.clear();
        for(Vault.Entry e:original.entries.values()){
            if(e.p.plain||e.p.blocked)continue;
            Vault.Entry detached=new Vault.Entry(e.p,e.alias,"");
            if(!result.entries.containsKey(detached.id)||original.selected.equals(e.id))
                result.entries.put(detached.id,detached);
            if(original.selected.equals(e.id))result.selected=detached.id;
            if(original.hop.equals(e.id))result.hop=detached.id;
            if(original.favorites.contains(e.id))result.favorites.add(detached.id);
        }
        result.settle();return result;
    }
    static Vault.Data restore(byte[] plain,boolean routes)throws Exception{
        Vault.Data result=portable(Vault.decode(plain),true);
        if(!routes){
            result.routes="";result.ruleSets.clear();result.resolver="";result.access=false;
        }
        result.settle();
        return result;
    }
}
