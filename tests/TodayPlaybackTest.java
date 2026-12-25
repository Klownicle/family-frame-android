package com.klownicle.familyframe;
import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;

public class TodayPlaybackTest {
    static int checks;
    static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    static JSONObject settings(String zone){return new JSONObject().put("order","today").put("timezone",zone).put("maxCachePhotos",3);}
    static JSONObject photo(String id,String date){return new JSONObject().put("id",id).put("takenAt",date).put("imageUrl","/api/frame/photos/"+id+"?collectionId=collection&playbackScope=scope");}
    static JSONObject response(JSONObject photo,int total){return new JSONObject().put("scope","scope").put("collectionId","collection").put("photo",photo).put("total",total).put("exhausted",photo==null);}
    public static void main(String[] args)throws Exception{
        JSONObject ny=settings("America/New_York");long now=Instant.parse("2026-12-07T17:00:00Z").toEpochMilli();
        check(!TodayPlayback.allows(photo("old","2026-12-07T04:59:59Z"),ny,now),"Previous local date excluded even on same UTC date");
        check(TodayPlayback.allows(photo("first","2026-12-07T05:00:00Z"),ny,now),"Local midnight included");
        check(TodayPlayback.allows(photo("last","2026-12-08T04:59:59Z"),ny,now)&&!TodayPlayback.allows(photo("next","2026-12-08T05:00:00Z"),ny,now),"Following midnight excluded");
        check(!TodayPlayback.allows(photo("year","2025-12-07T17:00:00Z"),ny,now)&&!TodayPlayback.allows(photo("bad","invalid"),ny,now),"Prior year and malformed date excluded");
        check(TodayPlayback.compare(photo("a","2026-12-07T10:00:00+01:00"),photo("b","2026-12-07T09:30:00Z"))<0,"Chronology compares instants rather than offset strings");
        JSONObject saved=new JSONObject().put("settings",ny).put("playback",new JSONObject().put("dateKey","2026-12-07"));check(TodayPlayback.currentWindow(saved,now)&&!TodayPlayback.currentWindow(saved,Instant.parse("2026-12-08T05:00:00Z").toEpochMilli()),"Prior-day online metadata expires at local midnight");
        JSONObject config=new JSONObject().put("order","latest").put("latestAlbum","a");
        JSONObject active=new JSONObject().put("latestAlbum","a").put("latestId","x").put("latestPreviousId","y");
        JSONObject staticFrame=new JSONObject().put("settings",config).put("playback",active);
        check(LatestPlayback.target(staticFrame).equals("x") && LatestPlayback.allows(staticFrame,"x"),"Latest target");
        check(LatestPlayback.allows(staticFrame,"y") && !LatestPlayback.allows(staticFrame,"z"),"Only approved prior photo can bridge downloads");
        config.put("latestAlbum","b");
        check(!LatestPlayback.allows(staticFrame,"x") && !LatestPlayback.allows(staticFrame,"y"),"Stale selection rejected");
        active.put("latestAlbum","b").put("latestId",JSONObject.NULL);
        check(LatestPlayback.target(staticFrame).isEmpty() && !LatestPlayback.allows(staticFrame,"y"),"Disabled or empty album waits");
        config.put("order","shuffle");
        check(LatestPlayback.allows(staticFrame,"z"),"Other orders unaffected");
        File dir=Files.createTempDirectory("family-today-").toFile();try{
            Context context=new Context(dir);PhotoStore store=new PhotoStore(context);String date=LocalDate.now(ZoneOffset.UTC).toString();String yesterday=LocalDate.now(ZoneOffset.UTC).minusDays(1).toString();
            JSONObject a=photo("a",date+"T01:00:00Z"),b=photo("b",date+"T02:00:00Z"),old=photo("old",yesterday+"T01:00:00Z");
            JSONObject manifest=new JSONObject().put("frameId","frame").put("collectionId","collection").put("settings",settings("UTC")).put("photos",new JSONArray().put(old)).put("playback",new JSONObject().put("scope","scope").put("dateKey",date).put("sequenceRevision","first").put("total",1).put("checkedIds",new JSONArray()).put("retained",new JSONArray()));
            store.accept(manifest,true);store.setHidden(Collections.emptySet(),Collections.emptyMap());FrameClient client=new FrameClient();store.fetch(client,store.all().get(0));
            check(store.available().size()==1&&store.playbackAvailable().isEmpty(),"Empty Today excludes older cached photos without deleting them");
            OnlinePlayback online=new OnlinePlayback(context,store);client.reply=(path,body)->response(a,1);online.prepare(client,"",Collections.emptySet(),1000);check(online.take(1001).optString("id").equals("a"),"First Today photo selected online");
            online.prepare(client,"a",Collections.emptySet(),2000);check(online.hasReady(),"A single-photo Today cycle remains playable");
            manifest.getJSONObject("playback").put("total",2);store.accept(manifest,true);check(!online.hasReady(),"New uploads invalidate a prefetched old loop");
            client.reply=(path,body)->{check(body.optString("after").equals("a"),"Invalidating prefetch preserves the displayed cursor");return response(b,2);};online.prepare(client,"a",Collections.emptySet(),3000);check(online.take(3001).optString("id").equals("b"),"Next upload follows the current photo without resetting to the first");
            client.reply=(path,body)->response(a,2);online.prepare(client,"b",Collections.emptySet(),4000);check(online.hasReady(),"Prefetched loop is ready before a same-count replacement");
            manifest.getJSONObject("playback").put("sequenceRevision","second");store.accept(manifest,true);check(!online.hasReady(),"Same-count replacement also invalidates a prefetched loop");
            check(store.available().size()==1&&store.playbackAvailable().size()==2,"Today offline fallback can reuse current/next online files and preserves original cache");
            long nextDay=LocalDate.now(ZoneOffset.UTC).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();check(store.playbackAvailable(nextDay).isEmpty(),"Midnight hides all previous-date cached/online files");
            JSONObject older=new JSONObject(manifest.toString());older.getJSONObject("playback").put("dateKey",yesterday);store.accept(older,true);check(!online.enabled(),"No request uses a stale prior-day manifest");
            JSONObject other=new JSONObject(manifest.toString());other.getJSONObject("settings").put("order","shuffle");store.accept(other,true);check(store.playbackAvailable().size()==1,"Leaving Today restores unchanged main cache");
        }finally{try(java.util.stream.Stream<Path> paths=Files.walk(dir.toPath())){for(Path p:paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new))Files.deleteIfExists(p);}}
        System.out.println("Passed "+checks+" Today native calendar/cache/prefetch assertions.");
    }
}
