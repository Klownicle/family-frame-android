package com.klownicle.familyframe;

import android.content.Context;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Fixed settings layout; the owner runs network/clock operations off the UI thread. */
final class DateTimePage extends LinearLayout {
    interface Actions {void automatic(boolean on);void sync();void manual();void zone();}
    private final TextView clock,zone,note;
    private final Button sync,manual,timezone;
    DateTimePage(Context c,boolean automatic,Actions actions){
        super(c);setOrientation(VERTICAL);
        TextView title=FrameUi.text(c,"Your frame's clock",21,FrameUi.TEXT);addView(title,new LayoutParams(-1,d(42)));
        clock=FrameUi.text(c,"",32,FrameUi.TEXT);addView(clock,new LayoutParams(-1,d(64)));
        zone=FrameUi.text(c,"",18,FrameUi.MUTED);addView(zone,new LayoutParams(-1,d(42)));
        Switch toggle=new Switch(c);toggle.setText("Sync time when Family Frame starts");FrameUi.switchStyle(toggle);toggle.setChecked(automatic);toggle.setOnCheckedChangeListener((v,on)->actions.automatic(on));addView(toggle,new LayoutParams(-1,d(64)));
        note=FrameUi.text(c,"",17,FrameUi.MUTED);note.setMaxLines(4);addView(note,new LayoutParams(-1,d(96)));
        sync=FrameUi.button(c,"Sync time now",actions::sync);addView(sync,new LayoutParams(-1,d(56)));
        manual=FrameUi.button(c,"Set date & time",actions::manual);LayoutParams manualParams=new LayoutParams(-1,d(56));manualParams.topMargin=d(12);addView(manual,manualParams);
        timezone=FrameUi.button(c,"Time zone",actions::zone);LayoutParams zoneParams=new LayoutParams(-1,d(56));zoneParams.topMargin=d(12);addView(timezone,zoneParams);
        TextView help=FrameUi.text(c,"Public time: NIST, then Cloudflare NTP. HTTPS Date from time.gov is a fallback when UDP is blocked. Photos continue offline if time sync is unavailable.",15,FrameUi.MUTED);help.setMaxLines(3);LayoutParams helpParams=new LayoutParams(-1,d(64));helpParams.topMargin=d(14);addView(help,helpParams);
    }
    void render(String timezone,String status,boolean busy){SimpleDateFormat format=new SimpleDateFormat("EEE, MMM d, yyyy  HH:mm:ss",Locale.US);format.setTimeZone(TimeZone.getTimeZone(timezone));clock.setText(format.format(new Date()));zone.setText(timezone);note.setText(status);sync.setEnabled(!busy);manual.setEnabled(!busy);this.timezone.setEnabled(!busy);}
    private int d(int value){return FrameUi.dp(getContext(),value);}
}
