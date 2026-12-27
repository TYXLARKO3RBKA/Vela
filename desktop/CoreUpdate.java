package io.vela.client;

import java.util.*;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.*;

/** Verify the local bundle before invoking either core. Updates are staged separately. */
public final class CoreUpdate {
    private static final String PUBLIC_KEY="MCowBQYDK2VwAyEArZawb/kFLXN5xpkfklUy7xI7kV0qkM0Cw8KijeOhUio=";
    static byte[] read(Path p,int limit)throws IOException{
        if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>limit)throw new IOException();
        return Files.readAllBytes(p);
    }
    static String[] files(boolean windows){
        return windows?new String[]{"xray.exe","sing-box.exe","wintun.dll"}:new String[]{"xray","sing-box"};
    }
    static int verify(Path dir,boolean windows)throws Exception{
        byte[] manifest=read(dir.resolve("cores.sha256"),1024);
        PublicKey key=KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(PUBLIC_KEY)));
        Signature sig=Signature.getInstance("Ed25519");sig.initVerify(key);sig.update(manifest);
        if(!sig.verify(read(dir.resolve("cores.sig"),64)))throw new SignatureException();
        String[] parts=new String(manifest,StandardCharsets.US_ASCII).split("\n"),names=files(windows);
        if(parts.length!=names.length+1||!parts[0].matches("[0-9]+ "+(windows?"windows":"linux")))throw new IOException();
        int version=Integer.parseInt(parts[0].split(" ")[0]);
        if(version<3)throw new IOException();
        byte[] buffer=new byte[65536];
        for(int i=0;i<names.length;i++){
            Path p=dir.resolve(names[i]);
            if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))throw new IOException();
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            try(InputStream in=Files.newInputStream(p)){
                int n;while((n=in.read(buffer))!=-1)digest.update(buffer,0,n);
            }
            String hex=String.format(Locale.ROOT,"%064x",new java.math.BigInteger(1,digest.digest()));
            if(!parts[i+1].equals(hex+"  "+names[i]))throw new SignatureException();
        }
        return version;
    }
    static void update(Path source,Path destination,boolean windows)throws Exception{
        int current=verify(destination,windows);
        if(verify(source,windows)<=current)throw new IOException("Older or identical core bundle");
        Path stage=Files.createTempDirectory(destination,".stage-");
        Path old=Files.createTempDirectory(destination,".previous-");
        List<String> all=new ArrayList<>(Arrays.asList(files(windows)));
        Collections.addAll(all,"cores.sha256","cores.sig");
        ArrayList<String> replaced=new ArrayList<>();
        try{
            for(String file:all){
                Files.copy(source.resolve(file),stage.resolve(file));Files.copy(destination.resolve(file),old.resolve(file),StandardCopyOption.COPY_ATTRIBUTES);
                if(!windows&&!file.startsWith("cores."))Files.setPosixFilePermissions(stage.resolve(file),java.nio.file.attribute.PosixFilePermissions.fromString("rwxr-xr-x"));
            }
            if(verify(stage,windows)<=current)throw new IOException();
            for(String file:all){
                Files.move(stage.resolve(file),destination.resolve(file),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);replaced.add(file);
            }
            verify(destination,windows);
        }catch(Exception e){
            for(String file:replaced)Files.move(old.resolve(file),destination.resolve(file),StandardCopyOption.REPLACE_EXISTING);
            throw e;
        }finally{
            for(String file:all)Files.deleteIfExists(stage.resolve(file));Files.deleteIfExists(stage);
        }
    }
    public static void main(String[] args)throws Exception{
        if(args.length==1)update(Path.of(args[0]),Path.of("."),Session.WINDOWS);
        System.out.println("Vela core bundle verified: "+verify(Path.of("."),Session.WINDOWS));
    }
}
