package android.util;

import java.io.*;
import java.nio.file.*;

/** The new version takes the place of the old one only when it is complete. */
public class AtomicFile {
    private final File base,fresh;
    public AtomicFile(File f){base=f;fresh=new File(f.getPath()+".new");}
    public File getBaseFile(){return base;}
    public void delete(){base.delete();fresh.delete();}
    public FileInputStream openRead()throws FileNotFoundException{return new FileInputStream(base);}
    public byte[] readFully()throws IOException{return Files.readAllBytes(base.toPath());}
    public FileOutputStream startWrite()throws IOException{
        File dir=base.getParentFile();if(dir!=null)dir.mkdirs();
        Files.deleteIfExists(fresh.toPath());
        if(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"))
            Files.createFile(fresh.toPath(),java.nio.file.attribute.PosixFilePermissions.asFileAttribute(java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")));
        return new FileOutputStream(fresh);
    }
    public void finishWrite(FileOutputStream out){
        try{
            out.getFD().sync();out.close();
            try{Files.move(fresh.toPath(),base.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException e){Files.move(fresh.toPath(),base.toPath(),StandardCopyOption.REPLACE_EXISTING);}
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    public void failWrite(FileOutputStream out){try{if(out!=null)out.close();}catch(IOException ignored){}fresh.delete();}
}
