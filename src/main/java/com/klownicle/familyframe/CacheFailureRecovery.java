package com.klownicle.familyframe;

import org.json.JSONObject;
import java.io.IOException;
import java.util.function.BooleanSupplier;

/** Requests a server-selected replacement; never deletes successful cached photos. */
final class CacheFailureRecovery {
    private final PhotoFailurePolicy policy=new PhotoFailurePolicy();
    boolean replace(FrameClient client,PhotoStore store,JSONObject photo,Exception failure,String collection,String epoch,BooleanSupplier current,long now)throws Exception{
        if(!current.getAsBoolean()||!store.active()||!collection.equals(store.collectionId())||!epoch.equals(store.generation())||store.hasCurrent(photo))return false;
        PhotoStore.Progress progress=store.progress();
        if(!policy.reserve(failure,progress.eligible,progress.playable,!photo.optBoolean("_dayBuffer",false)&&!photo.has("_onlineScope"),now))return false;
        JSONObject response=client.json("/api/frame/cache/replace",new JSONObject().put("collectionId",collection).put("photoId",photo.getString("id")),true);
        if(!response.optBoolean("removed"))throw new IOException("The replacement request was not acknowledged.");
        return current.getAsBoolean()&&store.active()&&collection.equals(store.collectionId())&&epoch.equals(store.generation());
    }
}
