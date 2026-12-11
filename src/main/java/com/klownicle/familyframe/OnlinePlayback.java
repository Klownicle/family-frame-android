package com.klownicle.familyframe;

import android.content.Context;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.util.*;

/** Full assigned-library cursor, independent of the bounded offline photo selection.
 * Network work is serialized by the activity; this object never holds its monitor over IO. */
final class OnlinePlayback {
    private final PhotoStore store;
    private final File cursorFile;
    private final Random random=new Random();
    private JSONObject cursors=new JSONObject();
    private final LinkedHashMap<String,JSONObject> history=new LinkedHashMap<>();
    private JSONObject ready,readyCursor;
    private int readyTotal;
    private String readyLane="",scope="",readyRevision="";
    private long readyAt;
    OnlinePlayback(Context context,PhotoStore store){
        this.store=store;cursorFile=new File(context.getFilesDir(),"online-playback.json");
        try{cursors=new JSONObject(FrameConfig.read(new AtomicFile(cursorFile).openRead(),262144));}catch(Exception ignored){}
    }
    private synchronized void bind()throws Exception{
        String next=store.onlineScope();if(!next.equals(scope)){scope=next;ready=null;history.clear();}
        if(!scope.equals(cursors.optString("scope")))cursors=new JSONObject().put("scope",scope);
        else {Iterator<String> keys=cursors.keys();while(keys.hasNext())if(!Arrays.asList("scope","all","day","other").contains(keys.next()))keys.remove();}
    }
    private String sequenceRevision(){JSONObject p=store.manifest().optJSONObject("playback");return p==null?"":p.optString("sequenceRevision");}
    synchronized boolean enabled(){return !store.onlineScope().isEmpty()&&TodayPlayback.currentWindow(store.manifest(),System.currentTimeMillis())&&LibraryRotation.currentWindow(store.manifest(),System.currentTimeMillis());}
    synchronized int total(){JSONObject p=store.manifest().optJSONObject("playback");return p==null?0:p.optInt("total",0);}
    synchronized boolean hasReady(){return ready!=null&&scope.equals(store.onlineScope())&&store.hasCurrent(ready)&&LibraryRotation.allows(ready,store.manifest(),store.manifest().optJSONObject("settings"),Collections.emptySet(),System.currentTimeMillis())&&TodayPlayback.allows(ready,LibraryPlayback.settings(store.manifest().optJSONObject("settings"),ready),System.currentTimeMillis())&&TodayPlayback.currentWindow(store.manifest(),System.currentTimeMillis())&&LibraryRotation.currentWindow(store.manifest(),System.currentTimeMillis())&&!(TodayPlayback.selected(store.manifest().optJSONObject("settings"))&&(readyTotal!=total()||!readyRevision.equals(sequenceRevision())));}
    synchronized JSONObject remembered(String id){return scope.equals(store.onlineScope())?history.get(id):null;}
    synchronized JSONObject take(long now)throws Exception{
        bind();if(!hasReady()||now-readyAt>120000){ready=null;return null;}
        JSONObject result=ready,lane=new JSONObject(readyCursor.toString());lane.put("after",result.getString("id"));cursors.put(readyLane,lane);
        FrameConfig.writeAtomic(cursorFile,cursors.toString());ready=null;return result;
    }
    private JSONObject lane(String name)throws Exception{
        JSONObject value=cursors.optJSONObject(name);if(value==null){value=new JSONObject().put("seed",UUID.randomUUID().toString().replace("-","")).put("after","").put("previous","");cursors.put(name,value);}return value;
    }
    /** Called on a worker. At most current + next files survive outside the offline library. */
    void prepare(FrameClient client,String current,Set<String> disabledSources,long now)throws Exception{
        String selectedScope,collection,epoch,laneName,laneKey,selectedRevision;JSONObject cursor;int count;
        synchronized(this){bind();if(hasReady())return;ready=null;if(scope.isEmpty())return;count=total();if(count<=0)return;
            JSONObject playback=store.manifest().getJSONObject("playback"),settings=store.manifest().optJSONObject("settings");
            selectedRevision=playback.optString("sequenceRevision");int sourceCount=count,todayCount=playback.optInt("today",0);laneName="all";if(settings!=null&&"on-this-day".equals(settings.optString("order"))){int today=todayCount,weight=DayPlayback.weight(settings.optInt("onThisDayWeightPercent",50),today,sourceCount-today);laneName=random.nextInt(100)<weight?"day":"other";}
            laneKey=laneName;cursor=new JSONObject(lane(laneKey).toString());selectedScope=scope;collection=store.collectionId();epoch=store.generation();
        }
        JSONObject photo=null,owned=null;long deadline=System.nanoTime()+15000000000L;
        for(int attempt=0;attempt<4;attempt++){
            if(attempt>0&&System.nanoTime()>deadline)break;
            JSONObject request=new JSONObject().put("collectionId",collection).put("scope",selectedScope).put("seed",cursor.getString("seed")).put("after",cursor.optString("after")).put("previous",cursor.optString("previous")).put("lane",laneName);
            JSONObject response;
            try{response=client.json("/api/frame/playback",request,true);}catch(FrameClient.HttpFailure failure){if(failure.status!=409)throw failure;synchronized(this){if(selectedScope.equals(scope))cursors.remove(laneKey);}throw new IOException("Playback collection needs synchronization.");}
            if(!selectedScope.equals(response.optString("scope"))||!collection.equals(response.optString("collectionId")))throw new IOException("Playback collection changed.");
            photo=response.optJSONObject("photo");
            if(photo==null){if(!response.optBoolean("exhausted"))throw new IOException("Invalid playback response.");cursor=new JSONObject().put("seed",UUID.randomUUID().toString().replace("-","")).put("after","").put("previous",current);continue;}
            if(disabledSources.contains(photo.optString("sourceId"))||!store.visible(photo.optString("id"))||!TodayPlayback.allows(photo,LibraryPlayback.settings(store.manifest().optJSONObject("settings"),photo),System.currentTimeMillis())||!LibraryRotation.allows(photo,store.manifest(),store.manifest().optJSONObject("settings"),disabledSources,System.currentTimeMillis())){cursor.put("after",photo.optString("id"));photo=null;continue;}
            owned=store.onlinePhoto(photo,selectedScope,current);awaitTransfer(owned);
            try{if(!store.fetch(client,owned)||!store.hasCurrent(owned))throw new IOException("Online photo could not be prepared.");}
            catch(Exception failure){
                if(!PhotoFailurePolicy.assetFailure(failure))throw failure;
                cursor.put("after",photo.getString("id"));
                synchronized(this){if(!selectedScope.equals(store.onlineScope())||!epoch.equals(store.generation()))return;cursors.put(laneKey,new JSONObject(cursor.toString()));FrameConfig.writeAtomic(cursorFile,cursors.toString());}
                owned=null;photo=null;continue;
            }
            break;
        }
        if(owned==null)throw new IOException("No playable online photo is available yet.");
        synchronized(this){if(!selectedScope.equals(store.onlineScope())||!epoch.equals(store.generation())||!store.canDisplay(owned))return;
            readyCursor=cursor;readyTotal=count;readyRevision=selectedRevision;history.put(owned.getString("id"),owned);while(history.size()>200)history.remove(history.keySet().iterator().next());ready=owned;readyLane=laneKey;readyAt=now;
        }
    }
    JSONObject loadHistory(FrameClient client,JSONObject photo,String current)throws Exception{
        String selectedScope=photo.optString("_onlineScope");if(!selectedScope.equals(store.onlineScope()))throw new IOException("Playback history changed.");
        JSONObject owned=store.onlinePhoto(photo,selectedScope,current);awaitTransfer(owned);if(!store.fetch(client,owned)||!store.hasCurrent(owned))throw new IOException("Previous online photo is unavailable.");return owned;
    }
    private void awaitTransfer(JSONObject photo)throws Exception{
        // Let an existing offline transfer finish; the activity yields subsequent
        // offline writes while this request waits. Existing cached copies need no wait.
        long until=System.nanoTime()+16000000000L;
        while(!store.hasCurrent(photo)&&store.transferBusy()&&store.canDisplay(photo)&&System.nanoTime()<until)Thread.sleep(100);
    }
}
