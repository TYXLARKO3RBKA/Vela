package android.security.keystore;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.security.*;
import java.security.cert.Certificate;
import java.security.spec.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import javax.crypto.*;
import javax.crypto.spec.SecretKeySpec;

/**
 * Stands in for the Android Keystore under the same name. Linux: a file that only its owner may read.
 * Windows: the same file, sealed by DPAPI for this account.
 */
public final class KeyBox extends Provider {
    static File dir;
    private static final boolean WINDOWS=File.separatorChar=='\\';
    private static final Map<String,byte[]> OPEN=new HashMap<>();
    private KeyBox(){
        super("AndroidKeyStore","1","Keys of Vela on a computer");
        put("KeyStore.AndroidKeyStore",Store.class.getName());put("KeyGenerator.AES",Generator.class.getName());put("SecretKeyFactory.AES",Factory.class.getName());
    }
    public static void install(File folder){dir=folder;OPEN.clear();if(Security.getProvider("AndroidKeyStore")==null)Security.addProvider(new KeyBox());}
    private static File file(String alias){return new File(dir,alias+".key");}
    private static byte[] dpapi(byte[] in,boolean protect)throws IOException{
        String shell=System.getenv("SystemRoot")+"\\System32\\WindowsPowerShell\\v1.0\\powershell.exe";
        // The key goes through the pipe, never through the command line.
        String job="$ErrorActionPreference='Stop';Add-Type -AssemblyName System.Security;$d=[Convert]::FromBase64String([Console]::In.ReadLine());"
            +"[Console]::Out.WriteLine([Convert]::ToBase64String([Security.Cryptography.ProtectedData]::"+(protect?"Protect":"Unprotect")+"($d,$null,'CurrentUser')))";
        Process p=new ProcessBuilder(shell,"-NoLogo","-NoProfile","-NonInteractive","-Command",job).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        try{
            try(OutputStream o=p.getOutputStream()){o.write((Base64.getEncoder().encodeToString(in)+"\r\n").getBytes(StandardCharsets.US_ASCII));}
            String line=new String(p.getInputStream().readAllBytes(),StandardCharsets.US_ASCII).trim();
            if(!p.waitFor(20,TimeUnit.SECONDS)||p.exitValue()!=0||line.isEmpty())throw new IOException("DPAPI");
            return Base64.getDecoder().decode(line);
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException();}
        finally{p.destroyForcibly();}
    }
    static synchronized byte[] load(String alias)throws IOException{
        byte[] known=OPEN.get(alias);if(known!=null)return known;
        byte[] raw=Files.readAllBytes(file(alias).toPath());if(WINDOWS)raw=dpapi(raw,false);
        if(raw.length!=32)throw new IOException("Broken key");
        OPEN.put(alias,raw);return raw;
    }
    static synchronized byte[] create(String alias)throws IOException{
        byte[] raw=new byte[32];new SecureRandom().nextBytes(raw);
        dir.mkdirs();Path path=file(alias).toPath();
        FileAttribute<?>[] own=path.getFileSystem().supportedFileAttributeViews().contains("posix")?new FileAttribute<?>[]{PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))}:new FileAttribute<?>[0];
        // An existing key is never replaced: the vault it opens would be lost.
        try(java.nio.channels.FileChannel out=java.nio.channels.FileChannel.open(path,Set.of(StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE),own)){
            java.nio.ByteBuffer b=java.nio.ByteBuffer.wrap(WINDOWS?dpapi(raw,true):raw);while(b.hasRemaining())out.write(b);out.force(true);
        }catch(IOException e){if(!(e instanceof FileAlreadyExistsException))Files.deleteIfExists(path);throw e;}
        OPEN.put(alias,raw);return raw;
    }
    static synchronized void delete(String alias){OPEN.remove(alias);file(alias).delete();}
    public static final class Generator extends KeyGeneratorSpi {
        private String alias;
        @Override protected void engineInit(SecureRandom r){}
        @Override protected void engineInit(int size,SecureRandom r){}
        @Override protected void engineInit(AlgorithmParameterSpec s,SecureRandom r){alias=((KeyGenParameterSpec)s).alias;}
        @Override protected SecretKey engineGenerateKey(){try{return new SecretKeySpec(create(alias),"AES");}catch(IOException e){throw new ProviderException(e);}}
    }
    public static final class Factory extends SecretKeyFactorySpi {
        @Override protected SecretKey engineGenerateSecret(KeySpec s)throws InvalidKeySpecException{throw new InvalidKeySpecException();}
        @Override protected KeySpec engineGetKeySpec(SecretKey k,Class<?> c){return new KeyInfo();}
        @Override protected SecretKey engineTranslateKey(SecretKey k){return k;}
    }
    public static final class Store extends KeyStoreSpi {
        @Override public Key engineGetKey(String a,char[] p)throws UnrecoverableKeyException{try{return new SecretKeySpec(load(a),"AES");}catch(IOException e){throw (UnrecoverableKeyException)new UnrecoverableKeyException().initCause(e);}}
        @Override public boolean engineContainsAlias(String a){return file(a).exists();}
        @Override public void engineDeleteEntry(String a){delete(a);}
        @Override public void engineLoad(InputStream in,char[] p){}
        @Override public void engineStore(OutputStream o,char[] p){}
        @Override public Certificate[] engineGetCertificateChain(String a){return null;}
        @Override public Certificate engineGetCertificate(String a){return null;}
        @Override public Date engineGetCreationDate(String a){return null;}
        @Override public void engineSetKeyEntry(String a,Key k,char[] p,Certificate[] c)throws KeyStoreException{throw new KeyStoreException();}
        @Override public void engineSetKeyEntry(String a,byte[] k,Certificate[] c)throws KeyStoreException{throw new KeyStoreException();}
        @Override public void engineSetCertificateEntry(String a,Certificate c)throws KeyStoreException{throw new KeyStoreException();}
        @Override public Enumeration<String> engineAliases(){return Collections.emptyEnumeration();}
        @Override public int engineSize(){return 0;}
        @Override public boolean engineIsKeyEntry(String a){return true;}
        @Override public boolean engineIsCertificateEntry(String a){return false;}
        @Override public String engineGetCertificateAlias(Certificate c){return null;}
    }
}
