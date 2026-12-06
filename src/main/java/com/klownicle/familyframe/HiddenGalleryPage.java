package com.klownicle.familyframe;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** UI-thread-only, fixed six-card page. The owner handles requests and source/page generations. */
final class HiddenGalleryPage extends LinearLayout {
    static final int PAGE_SIZE=6;
    interface Actions {
        void page(int index);
        void unhide(String id);
    }
    static final class Item {
        final String id,title,subtitle,status;
        final boolean available;
        Item(String id,String title,String subtitle,String status,boolean available){
            this.id=id;this.title=title;this.subtitle=subtitle;this.status=status;this.available=available;
        }
    }
    private static final class Preview {
        final ImageView image;
        final TextView placeholder;
        final boolean available;
        Bitmap bitmap;
        Preview(ImageView image,TextView placeholder,boolean available){this.image=image;this.placeholder=placeholder;this.available=available;}
    }
    private final Actions actions;
    private final TextView message,pageLabel;
    private final LinearLayout grid;
    private final Button previous,next,refresh;
    private final Map<String,Preview> previews=new LinkedHashMap<>();
    private int pageIndex,lastPageIndex;
    private boolean closed;

    HiddenGalleryPage(Context context,Actions actions){
        super(context);this.actions=actions;setOrientation(VERTICAL);
        message=FrameUi.text(context,"",16,FrameUi.MUTED);
        message.setMaxLines(2);message.setEllipsize(TextUtils.TruncateAt.END);
        message.setGravity(Gravity.CENTER_VERTICAL);message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(message,new LayoutParams(-1,d(48)));
        grid=FrameUi.column(context);
        LayoutParams gridParams=new LayoutParams(-1,0,1);gridParams.topMargin=d(10);gridParams.bottomMargin=d(12);addView(grid,gridParams);
        LinearLayout footer=new LinearLayout(context);footer.setGravity(Gravity.CENTER_VERTICAL);
        previous=FrameUi.button(context,"Previous",()->{if(!closed&&pageIndex>0)this.actions.page(pageIndex-1);});
        footer.addView(previous,new LayoutParams(d(126),d(52)));
        pageLabel=FrameUi.text(context,"",16,FrameUi.MUTED);pageLabel.setGravity(Gravity.CENTER);pageLabel.setMaxLines(1);
        footer.addView(pageLabel,new LayoutParams(0,d(52),1));
        next=FrameUi.button(context,"Next",()->{if(!closed&&pageIndex<lastPageIndex)this.actions.page(pageIndex+1);});
        footer.addView(next,new LayoutParams(d(108),d(52)));
        refresh=FrameUi.button(context,"Refresh",()->{if(!closed)this.actions.page(pageIndex);});
        LayoutParams refreshParams=new LayoutParams(d(124),d(52));refreshParams.leftMargin=d(12);footer.addView(refresh,refreshParams);
        addView(footer,new LayoutParams(-1,d(52)));
        render(new ArrayList<Item>(),0,0,"Loading hidden images…");
    }

    /** Items are already paged by the owner; pageIndex is zero-based and total is an item count. */
    void render(List<Item> items,int page,int total,String detail){
        if(closed)return;
        clearPreviews();grid.removeAllViews();
        int count=Math.max(0,total);int lastPage=count==0?0:(count-1)/PAGE_SIZE;lastPageIndex=lastPage;
        pageIndex=Math.max(0,Math.min(page,lastPage));
        message.setText(hasText(detail)?detail:"Hidden photos stay in your library. Unhide them to show them on this frame again.");
        previous.setEnabled(pageIndex>0);next.setEnabled(pageIndex<lastPage);
        previous.setAlpha(previous.isEnabled()?1f:.45f);next.setAlpha(next.isEnabled()?1f:.45f);
        pageLabel.setText(count==0?"No hidden images":"Page "+(pageIndex+1)+" of "+(lastPage+1)+" · "+count+" hidden");
        List<Item> visible=new ArrayList<>();
        if(items!=null)for(Item item:items){
            if(item==null||!hasText(item.id))continue;
            boolean duplicate=false;for(Item existing:visible)if(existing.id.equals(item.id)){duplicate=true;break;}
            if(!duplicate)visible.add(item);if(visible.size()==PAGE_SIZE)break;
        }
        if(visible.isEmpty()){
            TextView empty=FrameUi.text(getContext(),count==0?"No hidden images\nPhotos you hide will appear here.":"No previews on this page\nRefresh to try again.",22,FrameUi.MUTED);
            empty.setGravity(Gravity.CENTER);empty.setMaxLines(3);empty.setPadding(d(24),d(20),d(24),d(20));
            empty.setBackground(FrameUi.rounded(getContext(),FrameUi.CARD,16));grid.addView(empty,new LayoutParams(-1,-1));return;
        }
        for(int rowIndex=0;rowIndex<2;rowIndex++){
            LinearLayout row=new LinearLayout(getContext());
            LayoutParams rowParams=new LayoutParams(-1,0,1);if(rowIndex==0)rowParams.bottomMargin=d(12);grid.addView(row,rowParams);
            for(int column=0;column<3;column++){
                int itemIndex=rowIndex*3+column;
                View card=itemIndex<visible.size()?card(visible.get(itemIndex)):new View(getContext());
                LayoutParams cardParams=new LayoutParams(0,-1,1);if(column<2)cardParams.rightMargin=d(12);row.addView(card,cardParams);
            }
        }
    }

    private View card(Item item){
        Context context=getContext();LinearLayout card=FrameUi.column(context);card.setPadding(d(12),d(12),d(12),d(12));
        card.setBackground(FrameUi.rounded(context,FrameUi.CARD,16));
        FrameLayout preview=new FrameLayout(context);preview.setBackground(FrameUi.rounded(context,FrameUi.RAIL,10));
        ImageView image=new ImageView(context);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription("Preview: "+(hasText(item.title)?item.title:"Hidden photo"));
        preview.addView(image,new FrameLayout.LayoutParams(-1,-1));
        TextView placeholder=FrameUi.text(context,item.available?"Preview unavailable":"No longer shared",14,FrameUi.MUTED);
        placeholder.setGravity(Gravity.CENTER);placeholder.setMaxLines(2);placeholder.setPadding(d(12),d(8),d(12),d(8));
        preview.addView(placeholder,new FrameLayout.LayoutParams(-1,-1));
        card.addView(preview,new LayoutParams(-1,0,1));previews.put(item.id,new Preview(image,placeholder,item.available));
        TextView title=line(hasText(item.title)?item.title:"Hidden photo",17,FrameUi.TEXT);title.setTypeface(null,Typeface.BOLD);
        LayoutParams titleParams=new LayoutParams(-1,d(25));titleParams.topMargin=d(6);card.addView(title,titleParams);
        card.addView(line(hasText(item.subtitle)?item.subtitle:"",14,FrameUi.MUTED),new LayoutParams(-1,d(22)));
        TextView status=FrameUi.text(context,hasText(item.status)?item.status:(item.available?"Hidden on this frame":"Preview no longer available"),13,FrameUi.MUTED);
        status.setMaxLines(2);status.setEllipsize(TextUtils.TruncateAt.END);status.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(status,new LayoutParams(-1,d(36)));
        Button unhide=FrameUi.button(context,"Unhide",()->{if(!closed&&previews.containsKey(item.id))actions.unhide(item.id);});
        unhide.setContentDescription("Unhide "+(hasText(item.title)?item.title:"photo"));unhide.setMinHeight(d(48));
        card.addView(unhide,new LayoutParams(-1,d(48)));return card;
    }

    /** Takes ownership. Late images for absent IDs or a closed page are recycled immediately. */
    void image(String id,Bitmap bitmap){
        if(bitmap==null||bitmap.isRecycled())return;
        Preview target=closed?null:previews.get(id);
        if(target!=null&&!target.available)target=null;
        if(target!=null&&target.bitmap==bitmap)return;
        // A repeated delivery of an already owned bitmap must not recycle another visible card.
        for(Preview existing:previews.values())if(existing.bitmap==bitmap)return;
        if(target==null){bitmap.recycle();return;}
        target.image.setImageDrawable(null);
        Bitmap old=target.bitmap;target.bitmap=bitmap;
        target.image.setImageBitmap(bitmap);target.placeholder.setVisibility(GONE);
        if(old!=null&&!old.isRecycled())old.recycle();
    }

    /** Terminal: the owner creates a new page after navigating away. */
    void close(){
        if(closed)return;closed=true;clearPreviews();previous.setEnabled(false);next.setEnabled(false);refresh.setEnabled(false);
    }
    @Override protected void onDetachedFromWindow(){close();super.onDetachedFromWindow();}
    private void clearPreviews(){
        IdentityHashMap<Bitmap,Boolean> old=new IdentityHashMap<>();
        for(Preview preview:previews.values()){
            preview.image.setImageDrawable(null);preview.placeholder.setVisibility(VISIBLE);
            if(preview.bitmap!=null)old.put(preview.bitmap,Boolean.TRUE);preview.bitmap=null;
        }
        previews.clear();for(Bitmap bitmap:old.keySet())if(!bitmap.isRecycled())bitmap.recycle();
    }
    private TextView line(String value,int size,int color){TextView view=FrameUi.text(getContext(),value,size,color);view.setMaxLines(1);view.setEllipsize(TextUtils.TruncateAt.END);view.setGravity(Gravity.CENTER_VERTICAL);return view;}
    private static boolean hasText(String value){return value!=null&&!value.trim().isEmpty();}
    private int d(int value){return FrameUi.dp(getContext(),value);}
}
