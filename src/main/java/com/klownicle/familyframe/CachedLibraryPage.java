package com.klownicle.familyframe;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

/** Twelve small previews per page. Only the inner grid scrolls; previews never expand. */
final class CachedLibraryPage extends LinearLayout {
    private static final int PAGE_SIZE=12;
    interface Actions { void refresh(); void remove(JSONObject photo); }
    private final Actions actions;
    private final PhotoStore store;
    private final TextView count,pageLabel;
    private final LinearLayout rows;
    private final ScrollView scroll;
    private final Button previous,next;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor decoder=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new LinkedBlockingQueue<Runnable>());
    private final List<Bitmap> bitmaps=new ArrayList<>();
    private final List<ImageView> images=new ArrayList<>();
    private List<JSONObject> photos=Collections.emptyList();
    private int page;
    private volatile int version;
    private volatile boolean closed;
    private String signature="";
    CachedLibraryPage(Context c,PhotoStore store,Actions actions){
        super(c);this.store=store;this.actions=actions;setOrientation(VERTICAL);
        count=FrameUi.text(c,"",18,FrameUi.TEXT);addView(count,new LayoutParams(-1,d(32)));
        TextView note=FrameUi.text(c,"Tap × to replace a saved photo. Preview size is fixed. Replacements require a connection.",16,FrameUi.MUTED);note.setMaxLines(2);addView(note,new LayoutParams(-1,d(48)));
        scroll=new ScrollView(c);scroll.setFillViewport(true);rows=FrameUi.column(c);scroll.addView(rows,new ScrollView.LayoutParams(-1,-2));
        LayoutParams gridParams=new LayoutParams(-1,0,1);gridParams.bottomMargin=d(12);addView(scroll,gridParams);
        LinearLayout footer=new LinearLayout(c);footer.setOrientation(HORIZONTAL);
        previous=FrameUi.button(c,"Previous",()->{page--;render(true);});next=FrameUi.button(c,"Next",()->{page++;render(true);});
        pageLabel=FrameUi.text(c,"",17,FrameUi.TEXT);pageLabel.setGravity(Gravity.CENTER);
        footer.addView(previous,new LayoutParams(d(130),d(52)));footer.addView(pageLabel,new LayoutParams(0,d(52),1));footer.addView(next,new LayoutParams(d(110),d(52)));
        LayoutParams refreshParams=new LayoutParams(d(120),d(52));refreshParams.leftMargin=d(12);footer.addView(FrameUi.button(c,"Refresh",actions::refresh),refreshParams);addView(footer);
    }
    void show(List<JSONObject> value){if(closed)return;photos=new ArrayList<>(value);render(false);}
    private void render(boolean resetScroll){
        if(closed)return;int pages=Math.max(1,(photos.size()+PAGE_SIZE-1)/PAGE_SIZE);page=Math.max(0,Math.min(pages-1,page));
        count.setText(photos.size()+" primary cached photos on this device");pageLabel.setText("Page "+(page+1)+" of "+pages);previous.setEnabled(page>0);next.setEnabled(page+1<pages);
        List<JSONObject> visible=new ArrayList<>(photos.subList(Math.min(page*PAGE_SIZE,photos.size()),Math.min(photos.size(),(page+1)*PAGE_SIZE)));
        StringBuilder key=new StringBuilder().append(page);for(JSONObject photo:visible)key.append('|').append(photo.toString());
        String nextKey=key.toString();if(!resetScroll&&nextKey.equals(signature))return;signature=nextKey;
        final int token=++version;decoder.getQueue().clear();clearImages();rows.removeAllViews();
        if(visible.isEmpty()){TextView empty=FrameUi.text(getContext(),"No saved photos yet. Downloads will appear here.",20,FrameUi.MUTED);empty.setPadding(d(24),d(40),d(24),d(40));rows.addView(empty);return;}
        final Map<JSONObject,ImageView> targets=new LinkedHashMap<>();
        for(int at=0;at<visible.size();at+=3){
            LinearLayout row=new LinearLayout(getContext());LayoutParams rowParams=new LayoutParams(-1,d(228));rowParams.bottomMargin=d(12);rows.addView(row,rowParams);
            for(int col=0;col<3;col++){
                int index=at+col;View card=index<visible.size()?card(visible.get(index),page*PAGE_SIZE+index+1,targets):new View(getContext());
                LayoutParams cardParams=new LayoutParams(0,-1,1);if(col<2)cardParams.rightMargin=d(12);row.addView(card,cardParams);
            }
        }
        if(resetScroll)scroll.scrollTo(0,0);
        decoder.execute(()->{for(Map.Entry<JSONObject,ImageView> entry:targets.entrySet()){
            if(closed||token!=version)return;Bitmap decoded=null;
            try(PhotoStore.DecodeLease lease=store.acquire(entry.getKey())){
                if(lease!=null){BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeFile(lease.file.getPath(),options);
                    if(options.outWidth>0&&options.outHeight>0){int sample=1;while(options.outWidth/sample>320||options.outHeight/sample>200)sample*=2;options.inJustDecodeBounds=false;options.inSampleSize=sample;options.inPreferredConfig=Bitmap.Config.RGB_565;decoded=BitmapFactory.decodeFile(lease.file.getPath(),options);}}
            }catch(Exception|OutOfMemoryError ignored){}
            final Bitmap ready=decoded;main.post(()->{if(ready==null)return;if(closed||token!=version||!store.active()||!store.canDisplay(entry.getKey())){ready.recycle();return;}entry.getValue().setImageBitmap(ready);bitmaps.add(ready);});
        }});
    }
    private View card(JSONObject photo,int number,Map<JSONObject,ImageView> targets){
        Context c=getContext();LinearLayout card=FrameUi.column(c);card.setPadding(d(10),d(10),d(10),d(8));card.setBackground(FrameUi.rounded(c,FrameUi.CARD,14));
        FrameLayout preview=new FrameLayout(c);preview.setBackgroundColor(FrameUi.RAIL);card.addView(preview,new LayoutParams(-1,d(158)));
        ImageView image=new ImageView(c);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setContentDescription("Cached photo "+number+" preview");preview.addView(image,new FrameLayout.LayoutParams(-1,-1));images.add(image);targets.put(photo,image);
        TextView remove=FrameUi.text(c,"×",30,0xFFFFD8D8);remove.setGravity(Gravity.CENTER);remove.setContentDescription("Remove cached photo "+number);remove.setFocusable(true);remove.setClickable(true);remove.setBackground(FrameUi.touchBackground(c,0xDD812C36,10,false));remove.setOnClickListener(v->actions.remove(photo));
        FrameLayout.LayoutParams xParams=new FrameLayout.LayoutParams(d(48),d(48),Gravity.TOP|Gravity.RIGHT);xParams.topMargin=d(4);xParams.rightMargin=d(4);preview.addView(remove,xParams);
        String album=photo.optString("albumName","");if(album.isEmpty()||"null".equals(album))album="Camera";String date=photo.optString("takenAt","");if("null".equals(date))date="";if(date.length()>10)date=date.substring(0,10);
        TextView label=FrameUi.text(c,album+"\n"+date,15,FrameUi.TEXT);label.setMaxLines(2);label.setEllipsize(TextUtils.TruncateAt.END);LayoutParams textParams=new LayoutParams(-1,d(48));textParams.topMargin=d(4);card.addView(label,textParams);return card;
    }
    private void clearImages(){for(ImageView image:images)image.setImageDrawable(null);images.clear();for(Bitmap bitmap:bitmaps)bitmap.recycle();bitmaps.clear();}
    void close(){closed=true;version++;decoder.getQueue().clear();decoder.shutdownNow();clearImages();}
    private int d(int value){return FrameUi.dp(getContext(),value);}
}
