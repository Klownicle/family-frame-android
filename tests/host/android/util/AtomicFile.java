package android.util;
import java.io.*;
/** Host filesystem adapter, not a power-loss simulation of Android AtomicFile. */
public final class AtomicFile {private final File file;public AtomicFile(File file){this.file=file;}public InputStream openRead()throws IOException{return new FileInputStream(file);}public void delete(){file.delete();new File(file.getPath()+".bak").delete();}}
