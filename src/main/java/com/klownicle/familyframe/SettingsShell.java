package com.klownicle.familyframe;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.function.Consumer;

/** Fixed 1280x800-friendly navigation. Only a Wi-Fi inner list may scroll. */
final class SettingsShell extends LinearLayout {
    final LinearLayout body;
    private static final String[] KEYS={"display","libraries","geographic","sleep","time","wifi","storage","cached","hidden","sync","connection","updates","remote","about"};
    private static final String[] LABELS={"Display & sound","Slideshow configuration","Geographic","Sleep schedule","Date & time","Wi-Fi","Storage","Cached Library","Hidden Images","Sync & activity","Connection","App updates","Remote support","About & controls"};
    SettingsShell(Context c,String current,String frameName,Runnable photos,Consumer<String> navigate){
        super(c);setOrientation(HORIZONTAL);setBackgroundColor(FrameUi.BG);setClickable(true);setTag(current);
        LinearLayout rail=FrameUi.column(c);rail.setBackgroundColor(FrameUi.RAIL);rail.setPadding(d(20),d(20),d(20),d(18));addView(rail,new LayoutParams(d(274),-1));
        TextView brand=FrameUi.text(c,"FAMILY FRAME",13,FrameUi.ACCENT);brand.setLetterSpacing(.16f);rail.addView(brand);
        TextView name=FrameUi.text(c,frameName,24,FrameUi.TEXT);name.setTypeface(null,Typeface.BOLD);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);LayoutParams nameParams=new LayoutParams(-1,d(76));nameParams.topMargin=d(12);rail.addView(name,nameParams);
        for(int i=0;i<KEYS.length;i++){
            final String key=KEYS[i];boolean selected=key.equals(current)||"libraries".equals(key)&&("memories".equals(current)||"librarySources".equals(current))||"display".equals(key)&&"dimming".equals(current);
            TextView item=FrameUi.text(c,LABELS[i],16,selected?FrameUi.BG:FrameUi.TEXT);item.setGravity(Gravity.CENTER_VERTICAL);item.setPadding(d(12),0,d(8),0);item.setMaxLines(1);item.setEllipsize(TextUtils.TruncateAt.END);item.setContentDescription(LABELS[i]);
            item.setSelected(selected);item.setFocusable(true);item.setBackground(FrameUi.touchBackground(c,selected?FrameUi.ACCENT:FrameUi.RAIL,12,selected));item.setOnClickListener(v->navigate.accept(key));LayoutParams itemParams=new LayoutParams(-1,d(34));itemParams.bottomMargin=d(4);rail.addView(item,itemParams);
        }
        rail.addView(new View(c),new LayoutParams(1,0,1));
        rail.addView(FrameUi.button(c,"Back to photos",photos),new LayoutParams(-1,d(56)));
        LinearLayout right=FrameUi.column(c);right.setPadding(d(32),d(28),d(32),d(28));addView(right,new LayoutParams(0,-1,1));
        String title="librarySources".equals(current)?"Libraries":"dimming".equals(current)?"Simulated dimming":"memories".equals(current)?"On This Day (Settings)":"Frame settings";for(int i=0;i<KEYS.length;i++)if(KEYS[i].equals(current))title=LABELS[i];
        TextView heading=FrameUi.text(c,title,32,FrameUi.TEXT);heading.setTypeface(null,Typeface.BOLD);right.addView(heading,new LayoutParams(-1,d(58)));
        body=FrameUi.column(c);right.addView(body,new LayoutParams(-1,0,1));
    }
    private int d(int n){return FrameUi.dp(getContext(),n);}
}
