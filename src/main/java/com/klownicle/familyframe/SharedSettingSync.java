package com.klownicle.familyframe;

import android.content.SharedPreferences;
import org.json.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.*;

/** Field-scoped durable outbox. Newer server edits win conflicts with offline changes. */
final class SharedSettingSync {
    static final String[] KEYS;static {List<String> keys=new ArrayList<>(Arrays.asList("brightness","volume","intervalSeconds","sleepStart","sleepEnd","fit","cacheBudgetBytes","alternateLibraries","sleepWakeMinutes","libraryOverrides"));keys.addAll(OverlayPolicy.DEFAULTS.keySet());keys.addAll(DisplaySettings.DEFAULTS.keySet());KEYS=keys.toArray(new String[0]);}
    private final SharedPreferences preferences;private final PhotoStore store;private final Object lock;
    private final Supplier<FrameConfig> configuration;private final IntSupplier generation;private final Runnable changed;
    private final AtomicBoolean busy=new AtomicBoolean();private volatile long editedAt;
    SharedSettingSync(SharedPreferences preferences,PhotoStore store,Object lock,Supplier<FrameConfig> configuration,IntSupplier generation,Runnable changed){this.preferences=preferences;this.store=store;this.lock=lock;this.configuration=configuration;this.generation=generation;this.changed=changed;migrate();}
    private JSONObject settings(){JSONObject settings=store.manifest().optJSONObject("settings");return settings==null?new JSONObject():settings;}
    private void migrate(){synchronized(lock){if(preferences.getBoolean("sharedSettingsMigrated",false))return;SharedPreferences.Editor edit=preferences.edit();for(String key:KEYS)if(preferences.contains("local_"+key)&&!preferences.getBoolean("pendingSetting_"+key,false)){edit.putBoolean("pendingSetting_"+key,true).putString("pendingBase_"+key,preferences.getString("remote_"+key,settings().optString(key,defaultText(key))));}edit.putBoolean("sharedSettingsMigrated",true).commit();}}
    void save(String key,String value){save(Collections.singletonMap(key,value));}
    void save(Map<String,String> values){synchronized(lock){SharedPreferences.Editor edit=preferences.edit();for(Map.Entry<String,String> item:values.entrySet()){String key=item.getKey();if(!Arrays.asList(KEYS).contains(key))throw new IllegalArgumentException();if(!preferences.getBoolean("pendingSetting_"+key,false))edit.putString("pendingBase_"+key,preferences.getString("remote_"+key,settings().optString(key,defaultText(key))));edit.putString("local_"+key,item.getValue()).putBoolean("pendingSetting_"+key,true);}edit.apply();editedAt=android.os.SystemClock.elapsedRealtime();}}
    private static String defaultText(String key){if("libraryOverrides".equals(key))return "{}";return DisplaySettings.DEFAULTS.containsKey(key)?DisplaySettings.DEFAULTS.get(key):"sleepWakeMinutes".equals(key)?"1":OverlayPolicy.DEFAULTS.getOrDefault(key,"");}
    private static Object value(String key,String text){if("libraryOverrides".equals(key)){try{return LibraryPlayback.presentationOverrides(new JSONObject(text));}catch(Exception invalid){throw new IllegalArgumentException();}}if(DisplaySettings.DEFAULTS.containsKey(key))return DisplaySettings.value(key,text);if(OverlayPolicy.DEFAULTS.containsKey(key))return OverlayPolicy.value(key,text);if("cacheBudgetBytes".equals(key))return Long.parseLong(text);if("brightness".equals(key)||"volume".equals(key)||"intervalSeconds".equals(key)||"sleepWakeMinutes".equals(key))return Integer.parseInt(text);return text;}
    JSONObject snapshot(){try{JSONObject state=new JSONObject(settings().toString());if(!state.has("libraryOverrides"))state.put("libraryOverrides",new JSONObject());if(!state.has("sleepWakeMinutes"))state.put("sleepWakeMinutes",1);if(!state.has("alternateLibraries"))state.put("alternateLibraries","off");for(Map.Entry<String,String> item:DisplaySettings.DEFAULTS.entrySet())if(!state.has(item.getKey()))state.put(item.getKey(),DisplaySettings.value(item.getKey(),item.getValue()));for(Map.Entry<String,String> item:OverlayPolicy.DEFAULTS.entrySet())if(!state.has(item.getKey()))state.put(item.getKey(),OverlayPolicy.value(item.getKey(),item.getValue()));for(String key:KEYS)if(preferences.contains("local_"+key))state.put(key,value(key,preferences.getString("local_"+key,"")));if(preferences.contains("pendingDayWeight"))state.put("onThisDayWeightPercent",preferences.getInt("pendingDayWeight",50));if(preferences.contains("pendingDayBufferSize"))state.put("onThisDayBufferPhotos",preferences.getInt("pendingDayBufferSize",24));state.put("libraryOverrides",LibraryPlayback.presentationOverrides(state.optJSONObject("libraryOverrides")));return state;}catch(Exception ignored){return new JSONObject();}}
    private String effective(){return snapshot().toString();}
    void sync(){
        if(android.os.SystemClock.elapsedRealtime()-editedAt<600||!busy.compareAndSet(false,true))return;
        try{
            FrameConfig active=configuration.get();int session=generation.getAsInt();if(active==null||active.deviceToken.isEmpty()||active.frameId.isEmpty()||!store.active())return;
            JSONObject changes=new JSONObject(),expected=new JSONObject();Map<String,String> sent=new HashMap<>(),bases=new HashMap<>();
            synchronized(lock){for(String key:KEYS)if(preferences.getBoolean("pendingSetting_"+key,false)){String local=preferences.getString("local_"+key,""),base=preferences.getString("pendingBase_"+key,settings().optString(key,defaultText(key)));changes.put(key,value(key,local));expected.put(key,value(key,base));sent.put(key,local);bases.put(key,base);}}
            JSONObject request=changes.length()==0?null:new JSONObject().put("changes",changes).put("expected",expected);
            JSONObject result=new FrameClient(active).json("/api/frame/settings",request,true);if(!active.frameId.equals(result.optString("frameId")))return;JSONObject settings=result.getJSONObject("settings");
            Set<String> decided=new HashSet<>();for(String list:new String[]{"accepted","conflicted"}){JSONArray array=result.optJSONArray(list);if(array!=null)for(int i=0;i<array.length();i++)decided.add(array.getString(i));}if(!decided.containsAll(sent.keySet()))return;
            boolean notify;
            synchronized(lock){
                if(session!=generation.getAsInt()||!store.active())return;String before=effective();
                if(!store.replaceSettings(settings,result.getLong("configVersion")))return;
                SharedPreferences.Editor edit=preferences.edit();
                for(String key:KEYS){String remote=settings.optString(key);edit.putString("remote_"+key,remote);if(sent.containsKey(key)&&preferences.getBoolean("pendingSetting_"+key,false)&&sent.get(key).equals(preferences.getString("local_"+key,""))&&bases.get(key).equals(preferences.getString("pendingBase_"+key,""))){edit.remove("local_"+key).remove("pendingSetting_"+key).remove("pendingBase_"+key);}else if(!preferences.getBoolean("pendingSetting_"+key,false))edit.remove("local_"+key);}
                edit.apply();notify=!before.equals(effective());
            }
            if(notify)changed.run();
        }catch(Exception ignored){/* Preserve the outbox; retry on the next connected poll. */}finally{busy.set(false);}
    }
}
