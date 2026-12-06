package android.graphics;
/** Host-only verification token, not a real pixel decoder. */
public final class Bitmap {public enum Config{RGB_565}public enum CompressFormat{JPEG}public void recycle(){}public int getWidth(){return 256;}public int getHeight(){return 160;}public static Bitmap createScaledBitmap(Bitmap source,int width,int height,boolean filter){return new Bitmap();}public boolean compress(CompressFormat format,int quality,java.io.OutputStream out){try{out.write(new byte[]{1,16});return true;}catch(Exception e){return false;}}}
