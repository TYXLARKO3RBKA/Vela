package io.vela.client;
import java.nio.file.*;
public class VerifyRelease{
    public static void main(String[] args)throws Exception{
        for(boolean windows:new boolean[]{false,true}){
            Path p=Path.of("build/desktop/Vela-"+(windows?"windows":"linux"));
            if(CoreUpdate.verify(p,windows)!=3)throw new AssertionError();
            try{CoreUpdate.verify(p,!windows);throw new AssertionError();}catch(java.io.IOException expected){}
            Path copy=Files.createTempDirectory("vela-check");
            try{
                Files.copy(p.resolve("cores.sha256"),copy.resolve("cores.sha256"));
                Files.copy(p.resolve("cores.sig"),copy.resolve("cores.sig"));
                Files.writeString(copy.resolve(CoreUpdate.files(windows)[0]),"invalid replacement");
                try{CoreUpdate.verify(copy,windows);throw new AssertionError();}catch(java.security.SignatureException expected){}
                Files.writeString(copy.resolve("cores.sha256"),"bad signature");
                try{CoreUpdate.verify(copy,windows);throw new AssertionError();}catch(java.security.SignatureException expected){}
                System.out.println("PASS checked binary, signature, platform: "+p);
            }finally{
                for(String f:new String[]{"cores.sha256","cores.sig",CoreUpdate.files(windows)[0]})Files.deleteIfExists(copy.resolve(f));
                Files.delete(copy);
            }
        }
    }
}
