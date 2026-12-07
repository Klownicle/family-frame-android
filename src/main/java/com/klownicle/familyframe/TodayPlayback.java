package com.klownicle.familyframe;

import org.json.JSONObject;
import java.time.*;

/** Today's full calendar date in the frame's zone, independent of upload date and cache count. */
final class TodayPlayback {
    static boolean selected(JSONObject settings){return settings!=null&&"today".equals(settings.optString("order"));}
    static String date(JSONObject settings,long now){return Instant.ofEpochMilli(now).atZone(zone(settings)).toLocalDate().toString();}
    private static ZoneId zone(JSONObject settings){try{return ZoneId.of(settings.optString("timezone","America/New_York"));}catch(Exception ignored){return ZoneId.of("America/New_York");}}
    static boolean allows(JSONObject photo,JSONObject settings,long now){
        if(!selected(settings))return true;if(photo==null)return false;
        try{return OffsetDateTime.parse(photo.getString("takenAt")).toInstant().atZone(zone(settings)).toLocalDate().toString().equals(date(settings,now));}catch(Exception ignored){return false;}
    }
    static boolean currentWindow(JSONObject manifest,long now){JSONObject settings=manifest.optJSONObject("settings"),playback=manifest.optJSONObject("playback");return !selected(settings)||playback!=null&&date(settings,now).equals(playback.optString("dateKey"));}
    static int compare(JSONObject a,JSONObject b){int time=OffsetDateTime.parse(a.optString("takenAt")).toInstant().compareTo(OffsetDateTime.parse(b.optString("takenAt")).toInstant());return time!=0?time:a.optString("id").compareTo(b.optString("id"));}
    private TodayPlayback(){}
}
