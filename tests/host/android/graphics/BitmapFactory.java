package android.graphics;
import java.nio.file.*;
/** A leading1 byte marks a valid synthetic preview; verifies orchestration, not JPEG decoding. */
public final class BitmapFactory {
    public static final class Options {public boolean inJustDecodeBounds;public int outWidth,outHeight,inSampleSize;public Bitmap.Config inPreferredConfig;}
    public static Bitmap decodeFile(String path,Options options){try{byte[] bytes=Files.readAllBytes(Paths.get(path));if(bytes.length==0||bytes[0]!=1)throw new Exception();options.outWidth=1280;options.outHeight=800;return options.inJustDecodeBounds?null:new Bitmap();}catch(Exception invalid){options.outWidth=options.outHeight=-1;return null;}}
}
