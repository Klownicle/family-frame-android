package com.klownicle.familyframe;
import org.json.JSONObject;
import java.util.function.BooleanSupplier;

/** A bounded serial outbox pass. Failed writes never prevent fetching a fresh collection manifest. */
final class HiddenSync {
    private static final Object SERIAL=new Object();
    static void flush(HiddenStore store,FrameClient client,String frame,String collection,BooleanSupplier active){
        if(store==null)return;
        synchronized(SERIAL){long started=System.nanoTime();int count=0;
            for(HiddenStore.Command command:store.commands()){
                if(!active.getAsBoolean()||!store.matches(frame,collection)||!command.frame.equals(frame)||!command.collection.equals(collection)||count++>=5||System.nanoTime()-started>5000000000L)return;
                try{
                    JSONObject body=new JSONObject().put("collectionId",collection).put("photoId",command.id).put("hidden",command.hidden);
                    JSONObject reply=client.json("/api/frame/hidden",body,true);if(!active.getAsBoolean())return;store.acknowledge(command,reply);
                }catch(FrameClient.HttpFailure failure){
                    if(!active.getAsBoolean())return;
                    if(failure.status==400||(command.hidden&&(failure.status==404||failure.status==422))){try{store.terminal(command,failure.status);}catch(Exception ignored){return;}}
                    else return;
                }catch(Exception failure){return;}
            }
        }
    }
}
