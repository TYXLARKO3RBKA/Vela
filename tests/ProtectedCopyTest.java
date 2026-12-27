package io.vela.client;

import org.json.*;
import java.util.*;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.charset.StandardCharsets;

public final class ProtectedCopyTest {
    interface Checked {void run()throws Exception;}
    static void rejects(Checked job)throws Exception{
        try{job.run();throw new AssertionError("invalid input accepted");}catch(Exception expected){}
    }
    static void check(boolean yes){if(!yes)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("vela-copy-test"),file=dir.resolve("f.vela");
        String url="https://feed.example.org/private-token",other=url+"/other",pass="only for local tests 123";
        try{
            Profile p=Profile.parse("trojan://demo-password@demo.example.org:443#First");
            Profile plain=Profile.withConsent("vless://demo@demo.example.org:443?security=none");
            List<Profile> items=List.of(p,plain);
            List<Desktop.Feed> feeds=List.of(new Desktop.Feed(url,items,""),new Desktop.Feed(other,items,""));
            JSONObject data=ProtectedCopy.snapshot(items,Set.of(p.id),"block example.org",Options.DOH,true,p.id,url,feeds);
            char[] password=pass.toCharArray();
            ProtectedCopy.save(file,data,password);
            check(Arrays.equals(password,new char[pass.length()]));
            if(file.getFileSystem().supportedFileAttributeViews().contains("posix"))
                check(Files.getPosixFilePermissions(file).equals(PosixFilePermissions.fromString("rw-------")));
            byte[] written=Files.readAllBytes(file);
            String disk=new String(written,StandardCharsets.ISO_8859_1);
            check(!disk.contains("private-token")&&!disk.contains("demo-password")&&!disk.contains(pass));
            rejects(()->ProtectedCopy.save(file,data,pass.toCharArray()));
            check(Arrays.equals(written,Files.readAllBytes(file)));
            ProtectedCopy loaded=ProtectedCopy.load(file,pass.toCharArray());
            check(loaded.address.equals(url)&&loaded.feeds.size()==2&&loaded.feeds.containsKey(other));
            check(loaded.active.items.size()==1&&loaded.active.items.containsKey(p.id)&&loaded.stars.contains(p.id));
            check(loaded.selected.equals(p.id)&&loaded.rules.equals("block example.org")&&loaded.access);
            rejects(()->ProtectedCopy.load(file,"a different passphrase".toCharArray()));
            char[] bad=pass.toCharArray();
            rejects(()->Options.Backup.open(new byte[5],bad));
            check(Arrays.equals(bad,new char[bad.length]));
            char[] shortPwd="short".toCharArray();
            rejects(()->Options.Backup.seal(new byte[10],shortPwd));
            check(Arrays.equals(shortPwd,new char[shortPwd.length]));
            JSONObject noFeed=ProtectedCopy.snapshot(items,Set.of(),"",Options.DOH,false,p.id,"",List.of());
            check(!noFeed.toString().contains("private-token"));
            noFeed.remove("desktopActive");noFeed.remove("desktopFeeds");noFeed.remove("desktopSelected");
            check(ProtectedCopy.parse(noFeed).active.items.size()==1);
            data.getJSONArray("desktopFeeds").getJSONObject(0).put("url","http://example.org");
            rejects(()->ProtectedCopy.parse(data));
            Files.write(file,Arrays.copyOf(written,41));
            rejects(()->ProtectedCopy.load(file,pass.toCharArray()));
            System.out.println("PASS encrypted copy, consent, permissions, legacy import, invalid files, password buffers");
        }finally{Files.deleteIfExists(file);Files.deleteIfExists(dir);}
    }
}
