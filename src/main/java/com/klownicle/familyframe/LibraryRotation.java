package com.klownicle.familyframe;

import org.json.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Offline calendar policy mirrors the controller. Inactive libraries remain in the cache. */
final class LibraryRotation {
    static String mode(JSONObject settings){return settings==null||LatestPlayback.selected(settings)?"off":settings.optString("alternateLibraries","off");}
    static boolean enabled(JSONObject settings){return !"off".equals(mode(settings));}
    private static ZoneId zone(JSONObject settings){try{return ZoneId.of(settings.optString("timezone","America/New_York"));}catch(Exception ignored){return ZoneId.of("America/New_York");}}
    private static LocalDate start(JSONObject settings,long now){LocalDate date=Instant.ofEpochMilli(now).atZone(zone(settings)).toLocalDate();return "weekly".equals(mode(settings))?date.minusDays(date.getDayOfWeek().getValue()-1):"monthly".equals(mode(settings))?date.withDayOfMonth(1):date;}
    static SortedSet<String> sources(JSONObject manifest,Set<String> disabled){
        SortedSet<String> ids=new TreeSet<>();JSONArray libraries=manifest.optJSONArray("libraries");if(libraries!=null)for(int i=0;i<libraries.length();i++){JSONObject p=libraries.optJSONObject(i);if(p!=null&&p.optBoolean("enabled",true)&&p.optBoolean("participates",true)&&!disabled.contains(p.optString("sourceId"))&&!p.optString("sourceId").isEmpty())ids.add(p.optString("sourceId"));}return ids;
    }
    static String active(JSONObject manifest,JSONObject settings,Set<String> disabled,long now){
        if(!enabled(settings))return null;List<String> ids=new ArrayList<>(sources(manifest,disabled));if(ids.isEmpty())return "";
        LocalDate start=start(settings,now);long period="weekly".equals(mode(settings))?ChronoUnit.DAYS.between(LocalDate.of(1970,1,5),start)/7:"monthly".equals(mode(settings))?(start.getYear()-1970L)*12+start.getMonthValue()-1:ChronoUnit.DAYS.between(LocalDate.of(1970,1,1),start);
        return ids.get((int)Math.floorMod(period,(long)ids.size()));
    }
    static String key(JSONObject manifest,JSONObject settings,Set<String> disabled,long now){return !enabled(settings)?"off":mode(settings)+"|"+settings.optString("timezone","America/New_York")+"|"+start(settings,now)+"|"+String.join(",",sources(manifest,disabled));}
    static boolean currentWindow(JSONObject manifest,long now){JSONObject settings=manifest.optJSONObject("settings"),rotation=manifest.optJSONObject("rotation");return !enabled(settings)||rotation!=null&&key(manifest,settings,Collections.emptySet(),now).equals(rotation.optString("key"));}
    static boolean allows(JSONObject photo,JSONObject manifest,JSONObject settings,Set<String> disabled,long now){String id=active(manifest,settings,disabled,now);return id==null||photo!=null&&id.equals(photo.optString("sourceId"));}
    static List<JSONObject> filter(List<JSONObject> photos,JSONObject manifest,JSONObject settings,Set<String> disabled,long now){List<JSONObject> result=new ArrayList<>();for(JSONObject p:photos)if(allows(p,manifest,settings,disabled,now))result.add(p);return result;}
    static String name(JSONObject manifest,String id){JSONArray libraries=manifest.optJSONArray("libraries");if(libraries!=null)for(int i=0;i<libraries.length();i++){JSONObject p=libraries.optJSONObject(i);if(p!=null&&Objects.equals(id,p.optString("sourceId")))return p.optString("name","Photo library");}return "No enabled library with shared photos";}
    static String label(JSONObject manifest,JSONObject settings,Set<String> disabled,long now){String id=active(manifest,settings,disabled,now);return id==null?"Mix photos from all enabled libraries.":"Active library: "+name(manifest,id);}
    private LibraryRotation(){}
}
