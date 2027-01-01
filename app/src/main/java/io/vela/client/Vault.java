package io.vela.client;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** One atomic encrypted file. The Keystore key is non-exportable and excluded from backup. */
final class Vault {
    private static final String ALIAS="io.vela.client.profiles.v1";
    final AtomicFile file;
    Vault(Context context) {file=new AtomicFile(new File(context.getNoBackupFilesDir(),"profiles.v1"));}
    private SecretKey key(boolean create) throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS)){
            java.security.Key existing=ks.getKey(ALIAS,null);
            if(!(existing instanceof SecretKey)||!"AES".equalsIgnoreCase(existing.getAlgorithm()))
                throw new IOException("Vault key unavailable");
            return (SecretKey)existing;
        }
        if(!create)throw new IOException();
        KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return kg.generateKey();
    }
    /** Without the key the encrypted file cannot be read, even if a copy of it exists. */
    synchronized void destroy(){
        try{KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);ks.deleteEntry(ALIAS);}
        catch(Exception ignored){}
        file.delete();
    }
    enum KeyStorage { EMPTY, HARDWARE, STRONGBOX, SOFTWARE, UNKNOWN }
    // A read-only query. Never create or rotate a key while displaying status.
    synchronized KeyStorage keyStorage(){
        try{
            if(!file.getBaseFile().exists()&&fingerprint==null&&!new File(file.getBaseFile()+".bak").exists())
                return KeyStorage.EMPTY;
            SecretKey k=key(false);
            SecretKeyFactory factory=SecretKeyFactory.getInstance(k.getAlgorithm(),"AndroidKeyStore");
            android.security.keystore.KeyInfo info=(android.security.keystore.KeyInfo)
                factory.getKeySpec(k,android.security.keystore.KeyInfo.class);
            if(android.os.Build.VERSION.SDK_INT>=31){
                switch(info.getSecurityLevel()){
                    case KeyProperties.SECURITY_LEVEL_STRONGBOX:return KeyStorage.STRONGBOX;
                    case KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT:return KeyStorage.HARDWARE;
                    case KeyProperties.SECURITY_LEVEL_SOFTWARE:return KeyStorage.SOFTWARE;
                    default:return KeyStorage.UNKNOWN;
                }
            }
            return info.isInsideSecureHardware()?KeyStorage.HARDWARE:KeyStorage.SOFTWARE;
        }catch(Exception|LinkageError unavailable){return KeyStorage.UNKNOWN;}
    }
    static final class Entry {
        final Profile p;
        final String alias,source,id;
        final boolean recovered;
        // A server can be present in several feeds. Their selection, aliases and
        // ping results must not follow each other if one feed is removed.
        static String key(Profile p,String source) throws Exception {
            return source.isEmpty()?p.id:"s:"+Profile.hash(source+"\n"+p.id);
        }
        static String named(Profile p,String source)throws Exception {
            return "n:"+Profile.hash(key(p,source)+"\n"+p.label);
        }
        Entry(Profile p,String alias,String source) throws Exception {
            this(p,alias,source,key(p,source),false);
        }
        private Entry(Profile p,String alias,String source,String id,boolean recovered){
            this.p=p;this.alias=alias;this.source=source;this.id=id;this.recovered=recovered;
        }
        Entry rename(String name){return new Entry(p,name,source,id,recovered);}
        String name(){return alias.isEmpty()?p.label:alias;}
    }
    static final class Group {
        final String source,title;
        final List<Entry> servers=new ArrayList<>();
        Group(String source,String title){this.source=source;this.title=title;}
        static String host(String source){
            try{
                String host=java.net.URI.create(source).getHost();
                if(host!=null)return host.toLowerCase(Locale.ROOT);
            }catch(IllegalArgumentException ignored){}
            return "Подписка";
        }
    }
    static final class Data {
        final LinkedHashMap<String,Entry> entries=new LinkedHashMap<>();
        // Keys stay in the encrypted vault. Only a local name or the host is displayed.
        final LinkedHashMap<String,String> feedNames=new LinkedHashMap<>();
        final Map<String,Profile.Report> reports=new HashMap<>();
        String selected="",routes="";
        final LinkedHashMap<String,String> ruleSets=new LinkedHashMap<>();
        boolean access;
        String resolver="";
        // Entry server of a two-server chain. A missing one must stop the VPN, so never clear it silently.
        String hop="";
        final Set<String> favorites=new LinkedHashSet<>();
        final Map<String,String> usage=new LinkedHashMap<>();
        final Map<String,String> apps=new LinkedHashMap<>();
        void replace(Data d){
            entries.clear();reports.clear();feedNames.clear();favorites.clear();usage.clear();apps.clear();
            copy(d);
        }
        private void copy(Data d){
            ruleSets.clear();ruleSets.putAll(d.ruleSets);
            entries.putAll(d.entries);feedNames.putAll(d.feedNames);
            reports.putAll(d.reports);selected=d.selected;routes=d.routes;access=d.access;
            hop=d.hop;resolver=d.resolver;favorites.addAll(d.favorites);usage.putAll(d.usage);apps.putAll(d.apps);
        }
        Data(){}
        Data(Data d){copy(d);}
        private String title(String source,String requested){
            String base=requested.isEmpty()?Group.host(source):requested;
            Set<String> used=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            used.add("Без подписки");
            for(Map.Entry<String,String> name:feedNames.entrySet())
                if(!source.equals(name.getKey()))used.add(name.getValue());
            String result=base;
            for(int n=2;used.contains(result);n++)result=base+" · "+n;
            return result;
        }
        void renameFeed(String source,String name) throws Profile.Problem {
            Profile.need(feedNames.containsKey(source),"Подписка уже удалена");
            feedNames.put(source,title(source,Profile.clean(name)));
        }
        List<Group> groups(){
            LinkedHashMap<String,Group> groups=new LinkedHashMap<>();
            for(Map.Entry<String,String> feed:feedNames.entrySet())
                groups.put(feed.getKey(),new Group(feed.getKey(),feed.getValue()));
            for(Entry e:entries.values()){
                Group g=groups.get(e.source);
                if(g==null){
                    g=new Group(e.source,e.source.isEmpty()?"Без подписки":Group.host(e.source));
                    groups.put(e.source,g);
                }
                g.servers.add(e);
            }
            groups.values().removeIf(g->g.servers.isEmpty());
            return new ArrayList<>(groups.values());
        }
        Entry current(){
            Entry e=entries.get(selected);
            return e!=null&&!e.p.blocked?e:null;
        }
        boolean needsChoice(){return !entries.isEmpty()&&current()==null;}
        boolean hasUsable(){for(Entry e:entries.values())if(!e.p.blocked)return true;return false;}
        void settle(){
            // The empty selection is persistent. Reordering, updating and reloading
            // must never authorize a different server on the user's behalf.
            if(current()==null)selected="";
            Set<String> present=new LinkedHashSet<>();
            for(Entry e:entries.values())if(!e.source.isEmpty())present.add(e.source);
            feedNames.keySet().retainAll(present);
            reports.keySet().retainAll(present);
            apps.values().removeIf(id->!entries.containsKey(id)||entries.get(id).p.plain||entries.get(id).p.blocked);
            favorites.retainAll(entries.keySet());usage.keySet().retainAll(present);
            for(String source:present)
                if(!feedNames.containsKey(source))feedNames.put(source,title(source,""));
        }
        void choose(String id) throws Profile.Problem {
            Entry target=entries.get(id);
            Profile.need(target!=null&&!target.p.blocked,"Выбери доступный защищённый сервер");
            selected=id;
        }
        void chooseMode(String key,Profile.Mode mode)throws Exception{
            Entry old=entries.get(key);
            Profile.need(old!=null,"Сервер уже удалён");
            entries.put(key,new Entry(old.p.withMode(mode),old.alias,old.source,key,old.recovered));
        }
        // A successful test is bound to the exact report, profile and feed.
        void recover(String source,Profile.Report report,Map<Profile.Missing,Profile> verified)throws Exception{
            Profile.need(!source.isEmpty()&&report!=null&&reports.get(source)==report,"Подписка изменилась. Обнови отчёт");
            Map<String,Integer> reasons=new LinkedHashMap<>(report.reasons);
            List<Profile.Missing> left=new ArrayList<>(report.missing);
            int count=0,http=0,compatible=0;
            for(Map.Entry<Profile.Missing,Profile> result:verified.entrySet()){
                Profile.Missing row=result.getKey();Profile p=result.getValue();
                Profile.need(row.candidate!=null&&row.candidate.link.equals(p.link)&&!p.blocked&&left.contains(row),
                        "Профиль изменился. Обнови отчёт");
                String key=Entry.key(p,source);
                if(entries.containsKey(key))continue;
                Profile.need(entries.size()<Profile.CAP,"Лимит в 256 серверов. Удали лишние профили");
                entries.put(key,new Entry(p,"",source,key,true));
                left.remove(row);reasons.compute(row.reason,(k,n)->n==1?null:n-1);
                if(p.mode!=Profile.Mode.ORIGINAL)compatible++;
                else if(p.transport.contains(Profile.HTTP_TCP))http++;
                count++;
            }
            reports.put(source,new Profile.Report(report.time,report.saved+count,reasons,
                report.acceptedHttp+http,report.compatible+compatible,report.shared,report.recovered+count,left));
        }
        // Silent refresh must not change user intent. A manual import can still
        // replace expired servers after review.
        boolean refresh(Profile.Batch batch)throws Exception{
            if(batch.source.isEmpty()||!feedNames.containsKey(batch.source)
                    ||batch.items.isEmpty()||batch.plainCount()!=0||batch.skipped!=0)return false;
            Data candidate=new Data(this);
            candidate.merge(batch);
            if(!selected.equals(candidate.selected)||!apps.equals(candidate.apps)||
                    !favorites.equals(candidate.favorites))return false;
            for(Entry old:entries.values())
                if(old.source.equals(batch.source)&&!old.alias.isEmpty()&&!candidate.entries.containsKey(old.id))return false;
            replace(candidate);return true;
        }
        void merge(Profile.Batch batch) throws Exception {
            boolean firstImport=entries.isEmpty()&&selected.isEmpty();
            LinkedHashMap<String,Entry> next=new LinkedHashMap<>(entries);
            if(!batch.source.isEmpty()){
                next.values().removeIf(e->e.source.equals(batch.source));
                for(Profile.Missing row:new ArrayList<>(batch.missing)){
                    Profile p=row.candidate;
                    if(p==null||batch.items.containsKey(p.id))continue;
                    Entry old=entries.get(Entry.key(p,batch.source));
                    if(old!=null&&old.recovered&&!old.p.blocked)batch.restore(row,p);
                }
            }
            // Keep the original label's identity stable if feed order changes.
            Set<String> labels=new HashSet<>();
            for(Profile p:batch.items.values())labels.add(p.id+"#"+p.label);
            int used=0;
            for(Profile p:batch.items.values()) {
                String key=Entry.key(p,batch.source);
                String named=Entry.named(p,batch.source);
                Entry primary=entries.get(key);
                if(entries.containsKey(named)||
                    (primary!=null&&!primary.p.label.equals(p.label)&&labels.contains(p.id+"#"+primary.p.label))||
                    (next.containsKey(key)&&!next.get(key).p.label.equals(p.label)))key=named;
                Entry prev=entries.get(key);
                if(next.containsKey(key)){batch.skip("Сервер уже добавлен");continue;}
                if(prev!=null&&prev.p.mode==Profile.Mode.HTTP&&p.mode==Profile.Mode.VISION)
                    p=p.withMode(Profile.Mode.HTTP);
                next.put(key,new Entry(p,prev==null?"":prev.alias,batch.source,key,batch.recovered.contains(p.id)));used++;
            }
            Profile.need(used>0,"Эти серверы уже добавлены");
            Profile.need(next.size()<=Profile.CAP,"Лимит в 256 серверов. Удали лишние профили");
            entries.clear();entries.putAll(next);
            if(!batch.source.isEmpty()){
                // Provider titles are hints only. Never change a user's existing name.
                if(!feedNames.containsKey(batch.source))feedNames.put(batch.source,title(batch.source,batch.feedTitle));
                usage.put(batch.source,batch.usage);
            }
            if(!batch.source.isEmpty())reports.put(batch.source,batch.report(used));
            if(firstImport)for(Entry e:entries.values())if(!e.p.plain&&!e.p.blocked){choose(e.id);break;}
            settle();
        }
    }
    // A missing file is normal only on first use. Never turn an unreadable
    // file into an empty vault or replace a missing Keystore key on update.
    private static final int MAX_FILE=32*1024*1024;
    private boolean opened;
    private byte[] fingerprint;
    private static byte[] digest(byte[] raw)throws Exception{
        return java.security.MessageDigest.getInstance("SHA-256").digest(raw);
    }
    private byte[] record()throws IOException{
        File base=file.getBaseFile();
        try(FileInputStream in=file.openRead()){
            long size=in.getChannel().size();
            if(size<28||size>MAX_FILE)throw new IOException();
            byte[] raw=new byte[(int)size];
            new DataInputStream(in).readFully(raw);
            if(in.read()!=-1)throw new IOException();
            return raw;
        }catch(FileNotFoundException ex){
            if(base.exists()||new File(base+".bak").exists()||new File(base+".new").exists()||!base.getParentFile().canRead())throw ex;
            return null;
        }
    }
    private static byte[] decrypt(byte[] raw,SecretKey k)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,k,new GCMParameterSpec(128,raw,0,12));
        return c.doFinal(raw,12,raw.length-12);
    }
    /** Set while Vela was opened with the other code. Then the real file is neither read nor written. */
    volatile boolean decoy;
    /** Grows with every change between the real Vela and the empty one. Work that began before a change is thrown away. */
    volatile int epoch;
    /** Waits for a write that is under way, so nothing of one side can land on the other. */
    synchronized void side(boolean empty){decoy=empty;epoch++;}
    synchronized void save(Data d,int began)throws Exception{
        if(began!=epoch)throw new java.util.concurrent.CancellationException();
        save(d);
    }
    synchronized Data load()throws Exception{
        if(decoy)return new Data();
        byte[] raw=record();
        if(raw==null){
            if(fingerprint!=null)throw new IOException();
            opened=true;return new Data();
        }
        byte[] plain=decrypt(raw,key(false));
        try{
            Data result=decode(plain);
            fingerprint=digest(raw);opened=true;
            return result;
        }finally{Arrays.fill(plain,(byte)0);}
    }
    static Data decode(byte[] bytes)throws Exception{
        Data d=new Data();
        JSONObject root=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
        d.resolver=root.optString("resolver","");d.hop=root.optString("hop","");
        if(!d.resolver.isEmpty())Options.dns(d.resolver);
        JSONObject apps=root.optJSONObject("apps");
        if(apps!=null)for(Iterator<String> it=apps.keys();it.hasNext();){
            String pkg=it.next();d.apps.put(pkg,apps.getString(pkg));
        }
        JSONArray list=root.getJSONArray("profiles");
        boolean legacy=!root.optBoolean("scoped",false);
        d.routes=root.optString("routes","");d.access=root.optBoolean("access",false);
        new Routes(d.routes);
        JSONObject sets=root.optJSONObject("ruleSets");
        if(sets!=null){
            Profile.need(sets.length()<=12,"До 12 наборов");
            for(Iterator<String> it=sets.keys();it.hasNext();){
                String key=it.next(),value=sets.getString(key);
                Profile.need(!key.isEmpty()&&key.length()<=40,"Проверь имя набора");
                new Routes(value);d.ruleSets.put(key,value);
            }
        }
        Profile.need(list.length()<=Profile.CAP,"Слишком много профилей");
        String selection=root.optString("selected");
        // Share repeated feed URLs within this vault only. Never intern tokens.
        Map<String,String> sources=new HashMap<>();
        for(int i=0;i<list.length();i++){
            JSONObject item=list.getJSONObject(i);
            Profile p=item.optBoolean("plainConsent",false)?Profile.withConsent(item.getString("link")):Profile.fromVault(item.getString("link"),item.optBoolean("preferHttp",false));
            String source=sources.computeIfAbsent(item.getString("source"),key->key);
            Entry e=new Entry(p,item.getString("alias"),source,
                    item.optBoolean("named",false)?Entry.named(p,source):Entry.key(p,source),
                    item.optBoolean("recovered",false)&&!p.blocked);
            d.entries.put(e.id,e);
            if(item.optBoolean("favorite",false))d.favorites.add(e.id);
            if(item.has("quota"))d.usage.put(source,item.optString("quota",""));
            // Before 1.3.1 the profile hash was globally unique. Only migrate
            // that exact selection, never an equivalent server in another feed.
            if(selection.equals(legacy?p.id:e.id))d.selected=e.id;
            if(!e.source.isEmpty()&&item.has("feedName"))
                d.feedNames.put(e.source,item.getString("feedName"));
            if(!e.source.isEmpty()&&item.has("importReport")){
                try{d.reports.put(e.source,Profile.Report.restore(item.getJSONObject("importReport")));}
                catch(JSONException ignored){} // Optional history must not block profile load.
            }
        }
        d.settle();return d;
    }
    static byte[] encode(Data d) throws Exception {
        JSONArray list=new JSONArray();
        for(Group group:d.groups()){
            for(Entry e:group.servers){
                JSONObject item=Profile.obj("link",e.p.link,"alias",e.alias,"source",e.source);
                if(e.id.startsWith("n:"))item.put("named",true);
                if(d.favorites.contains(e.id))item.put("favorite",true);
                if(e.p.plain)item.put("plainConsent",true);
                if(e.recovered)item.put("recovered",true);
                if(e.p.mode==Profile.Mode.HTTP)item.put("preferHttp",true);
                if(e==group.servers.get(0)&&!e.source.isEmpty()){
                    item.put("feedName",group.title);item.put("quota",d.usage.getOrDefault(group.source,""));
                    Profile.Report report=d.reports.get(e.source);
                    if(report!=null)item.put("importReport",report.json());
                }
                list.put(item);
            }
        }
        return Profile.obj("scoped",true,"ruleSets",new JSONObject(d.ruleSets),"resolver",d.resolver,"hop",d.hop,"apps",new JSONObject(d.apps),"access",d.access,"routes",d.routes,"selected",d.selected,"profiles",list).toString().getBytes(StandardCharsets.UTF_8);
    }
    // Distinct authenticated domain: neither file can be substituted for the other.
    byte[] traffic(byte[] bytes,boolean write)throws Exception{
        return auxiliary(bytes,write,"io.vela.traffic.v1");
    }
    byte[] city(byte[] bytes,boolean write)throws Exception{
        return auxiliary(bytes,write,"io.vela.weather.city.v1");
    }
    private synchronized byte[] auxiliary(byte[] bytes,boolean write,String domain)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        SecretKey k=key(false);
        if(write)c.init(Cipher.ENCRYPT_MODE,k);
        else{
            if(bytes.length<28)throw new IOException();
            c.init(Cipher.DECRYPT_MODE,k,new GCMParameterSpec(128,bytes,0,12));
        }
        c.updateAAD(domain.getBytes(StandardCharsets.US_ASCII));
        if(!write)return c.doFinal(bytes,12,bytes.length-12);
        byte[] iv=c.getIV();if(iv.length!=12)throw new IOException();
        byte[] data=c.doFinal(bytes),result=Arrays.copyOf(iv,12+data.length);
        System.arraycopy(data,0,result,12,data.length);return result;
    }
    synchronized void save(Data d)throws Exception{
        if(decoy)return;
        byte[] previous=record();
        if(opened&&!Arrays.equals(fingerprint,previous==null?null:digest(previous)))
            throw new IOException("Vault changed; reload before writing");
        SecretKey k=key(previous==null);
        if(previous!=null){
            // Validate that the key still opens the existing vault before overwriting it.
            byte[] check=decrypt(previous,k);
            Arrays.fill(check,(byte)0);
        }
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,k);
        byte[] raw=encode(d), encrypted;
        try{
            if(raw.length>MAX_FILE-28||c.getIV().length!=12)throw new IOException();
            encrypted=c.doFinal(raw);
        }finally{Arrays.fill(raw,(byte)0);}
        FileOutputStream out=file.startWrite();
        try{
            out.write(c.getIV());out.write(encrypted);
            out.getFD().sync();
        }catch(Exception ex){file.failWrite(out);throw ex;}
        file.finishWrite(out);
        // Some Android versions log a failed rename instead of throwing.
        java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
        md.update(c.getIV());byte[] expected=md.digest(encrypted);
        byte[] committed=record();
        if(committed==null||!Arrays.equals(expected,digest(committed)))throw new IOException();
        fingerprint=expected;opened=true;
    }
}
