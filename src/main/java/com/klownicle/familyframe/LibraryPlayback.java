package com.klownicle.familyframe;
import org.json.*;import java.util.*;
/** Per-source presentation/order overrides; default always inherits current main settings. */
final class LibraryPlayback {
    static JSONObject settings(JSONObject main,String source){if(main==null)main=new JSONObject();try{JSONObject result=new JSONObject();Iterator<String> fields=main.keys();while(fields.hasNext()){String field=fields.next();result.put(field,main.get(field));}JSONObject all=main.optJSONObject("libraryOverrides"),override=all==null?null:all.optJSONObject(source);if(override!=null)for(String key:new String[]{"order","fit","alignment"}){String value=override.optString(key,"default");if(!"default".equals(value))result.put("alignment".equals(key)?"photoAlignment":key,value);}return result;}catch(Exception ignored){return main;}}
    static JSONObject settings(JSONObject main,JSONObject photo){return settings(main,photo==null?"":photo.optString("sourceId"));}
    static boolean hasOrders(JSONObject main){if(main==null)return false;JSONObject all=main.optJSONObject("libraryOverrides");if(all==null)return false;Iterator<String> keys=all.keys();while(keys.hasNext()){JSONObject override=all.optJSONObject(keys.next());if(override!=null&&!"default".equals(override.optString("order","default"))&&!main.optString("order","shuffle").equals(override.optString("order")))return true;}return false;}
    static String chooseSource(List<JSONObject> photos,Random random,String previous){if(photos.isEmpty())return "";List<JSONObject> choices=new ArrayList<>(photos);if(choices.size()>1)choices.removeIf(p->previous.equals(p.optString("id")));return choices.get(random.nextInt(choices.size())).optString("sourceId");}
    private static java.time.Instant capture(JSONObject photo){try{return java.time.OffsetDateTime.parse(photo.optString("takenAt")).toInstant();}catch(Exception ignored){return java.time.Instant.MIN;}}
    static int compare(JSONObject a,JSONObject b){int time=capture(a).compareTo(capture(b));return time!=0?time:a.optString("id").compareTo(b.optString("id"));}
}
