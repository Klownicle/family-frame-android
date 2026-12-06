package android.content;
import java.io.File;
/** Host-only adapter; never compiled into the APK. */
public final class Context {private final File directory;public Context(File directory){this.directory=directory;}public File getFilesDir(){return directory;}}
