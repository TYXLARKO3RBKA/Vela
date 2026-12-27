package io.vela.client;

import java.io.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.*;
import org.json.*;

/** Authenticated, manually opened snapshots. No master password is saved. */
final class ProtectedCopy {
    final Profile.Batch active=new Profile.Batch();
    final Set<String> stars=new HashSet<>();
    final LinkedHashMap<String,Desktop.Feed> feeds=new LinkedHashMap<>();
    String address="",rules="",resolver=Options.DOH,selected="";
    boolean access;

    static JSONObject snapshot(List<Profile> items,Set<String> stars,String rules,String dns,
            boolean access,String selected,String address,Iterable<Desktop.Feed> feeds)throws Exception{
        new Routes(rules);Options.dns(dns);
        if(!address.isEmpty())Profile.subscription(address);
        JSONArray rows=new JSONArray();
        for(Profile p:items)if(!p.blocked&&!p.plain){
            rows.put(Profile.obj("link",p.link,"alias","","source",address,"favorite",stars.contains(p.id),
                "preferHttp",p.mode==Profile.Mode.HTTP));
        }
        if(rows.length()==0||rows.length()>Profile.CAP)throw new IOException();
        JSONArray library=new JSONArray();
        for(Desktop.Feed f:feeds){
            if(address.equals(f.url))continue;
            Profile.subscription(f.url);
            JSONArray group=new JSONArray();
            for(Profile p:f.batch.items.values())if(!p.plain&&!p.blocked)
                group.put(Profile.obj("link",p.link,"preferHttp",p.mode==Profile.Mode.HTTP));
            if(group.length()>0)library.put(Profile.obj("url",f.url,"entries",group));
        }
        return Profile.obj("scoped",true,"profiles",rows,"routes",rules,"resolver",dns,"access",access,
            "desktopFeeds",library,"desktopActive",address,"desktopSelected",selected);
    }
    private static Profile profile(JSONObject row)throws Exception{
        if(row.optBoolean("plainConsent"))return null;
        Profile p=Profile.fromVault(row.getString("link"),row.optBoolean("preferHttp"));
        return p.blocked||p.plain?null:p;
    }
    static ProtectedCopy parse(JSONObject data)throws Exception{
        ProtectedCopy v=new ProtectedCopy();
        v.rules=data.getString("routes");new Routes(v.rules);
        String dns=data.optString("resolver","");
        if(!dns.isEmpty()){Options.dns(dns);v.resolver=dns;}
        v.access=data.optBoolean("access");
        v.address=data.optString("desktopActive","");
        if(!v.address.isEmpty())Profile.subscription(v.address);
        JSONArray entries=data.getJSONArray("profiles");
        if(entries.length()>Profile.CAP)throw new IOException();
        for(int i=0;i<entries.length();i++){
            JSONObject row=entries.getJSONObject(i);
            Profile p=profile(row);if(p==null)continue;
            if(!v.address.isEmpty()&&!v.address.equals(row.optString("source")))throw new IOException();
            v.active.items.putIfAbsent(p.id,p);
            if(row.optBoolean("favorite"))v.stars.add(p.id);
        }
        if(v.active.items.isEmpty())throw new IOException();
        String id=data.optString("desktopSelected","");
        if(v.active.items.containsKey(id))v.selected=id;
        JSONArray groups=data.optJSONArray("desktopFeeds");
        if(groups!=null){
            if(groups.length()>16)throw new IOException();
            for(int i=0;i<groups.length();i++){
                JSONObject group=groups.getJSONObject(i);
                String url=group.getString("url");Profile.subscription(url);
                if(v.feeds.containsKey(url)||url.equals(v.address))throw new IOException();
                JSONArray list=group.getJSONArray("entries");
                if(list.length()>Profile.CAP)throw new IOException();
                List<Profile> valid=new ArrayList<>();
                for(int j=0;j<list.length();j++){
                    Profile p=profile(list.getJSONObject(j));if(p!=null)valid.add(p);
                }
                if(!valid.isEmpty())v.feeds.put(url,new Desktop.Feed(url,valid,""));
            }
        }
        if(!v.address.isEmpty()&&v.feeds.size()<16)
            v.feeds.put(v.address,new Desktop.Feed(v.address,new ArrayList<>(v.active.items.values()),""));
        return v;
    }
    static void save(Path path,JSONObject data,char[] secret)throws Exception{
        byte[] raw=null;
        try{
            raw=data.toString().getBytes(StandardCharsets.UTF_8);
            byte[] encrypted=Options.Backup.seal(raw,secret);
            // Create new, never truncate a previous backup. Restrict POSIX access at creation.
            FileAttribute<?>[] attrs=path.getFileSystem().supportedFileAttributeViews().contains("posix")
                ?new FileAttribute<?>[]{PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))}
                :new FileAttribute<?>[0];
            try(FileChannel out=FileChannel.open(path,Set.of(StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE),attrs)){
                ByteBuffer b=ByteBuffer.wrap(encrypted);
                while(b.hasRemaining())out.write(b);
                out.force(true);
            }
        }finally{
            if(raw!=null)Arrays.fill(raw,(byte)0);
            Arrays.fill(secret,'\0');
        }
    }
    static ProtectedCopy load(Path path,char[] secret)throws Exception{
        byte[] raw=null;
        try{
            byte[] sealed=Profile.read(Files.newInputStream(path),Options.Backup.MAX);
            raw=Options.Backup.open(sealed,secret);
            return parse(new JSONObject(new String(raw,StandardCharsets.UTF_8)));
        }finally{
            if(raw!=null)Arrays.fill(raw,(byte)0);
            Arrays.fill(secret,'\0');
        }
    }
}
