package com.klownicle.familyframe;
import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public class OnlinePlaybackTest {
    static int checks;
    static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    static JSONObject photo(String id){return new JSONObject().put("id",id).put("sourceId","source").put("albumName","Test album").put("imageUrl","/api/frame/photos/"+id+"?collectionId=collection&playbackScope=scope");}
    static JSONObject manifest(){return new JSONObject().put("frameId","frame").put("collectionId","collection").put("settings",new JSONObject().put("maxCachePhotos",1)).put("photos",new JSONArray().put(photo("cached"))).put("playback",new JSONObject().put("scope","scope").put("total",10000).put("today",0).put("checkedIds",new JSONArray()).put("retained",new JSONArray()));}
    static JSONObject response(JSONObject photo){return new JSONObject().put("scope","scope").put("collectionId","collection").put("photo",photo).put("exhausted",photo==null);}
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("family-online-").toFile();try{
            Context context=new Context(dir);PhotoStore store=new PhotoStore(context);JSONObject manifest=manifest();store.accept(manifest,true);store.setHidden(Collections.emptySet(),Collections.emptyMap());
            FrameClient client=new FrameClient();store.fetch(client,store.all().get(0));check(client.downloads==1&&store.available().size()==1,"Offline photo downloaded once");
            OnlinePlayback online=new OnlinePlayback(context,store);client.reply=(path,body)->response(photo("cached"));online.prepare(client,"",Collections.emptySet(),1000);
            check(client.downloads==1,"Selected online photo reuses exact existing cached bytes without another GET");
            check(online.total()==10000&&online.hasReady(),"Online pool is independent of one-photo offline target");JSONObject first=online.take(1001);check(first.optString("id").equals("cached"),"Online selection can be consumed");
            OnlinePlayback restarted=new OnlinePlayback(context,store);client.reply=(path,body)->{check(body.optString("after").equals("cached"),"Restart resumes saved full-library cursor");return response(photo("outside"));};restarted.prepare(client,"cached",Collections.emptySet(),2000);
            check(client.downloads==2&&store.available().size()==1,"Outside-cache online photo loads without changing offline selection");check(restarted.take(2001).optString("id").equals("outside"),"Online selection includes photos outside offline cache");
            client.reply=(path,body)->response(photo("third"));restarted.prepare(client,"outside",Collections.emptySet(),3000);check(store.inventoryPhotos().size()==3,"Inventory contains offline library plus bounded current/next window");
            store.accept(manifest,true);check(restarted.hasReady(),"Manifest started before prefetch cannot delete an unchecked new online file");
            JSONObject changed=new JSONObject(manifest.toString());changed.getJSONObject("playback").put("checkedIds",new JSONArray().put("third"));store.accept(changed,true);check(!restarted.hasReady()&&store.available().size()==1,"Server revocation prunes checked online file but preserves offline library");
            client.reply=(path,body)->response(photo("failed"));client.fail=true;boolean failed=false;try{restarted.prepare(client,"outside",Collections.emptySet(),4000);}catch(IOException expected){failed=true;}check(failed&&!restarted.hasReady()&&store.available().size()==1,"Network download failure leaves usable offline fallback intact");client.fail=false;
            int downloads=client.downloads;client.reply=(path,body)->response(photo("blocked"));store.setHidden(new HashSet<>(Arrays.asList("blocked")),Collections.emptyMap());try{restarted.prepare(client,"outside",Collections.emptySet(),5000);}catch(IOException expected){}check(client.downloads==downloads,"Locally hidden online candidate is never downloaded");
            store.setHidden(Collections.emptySet(),Collections.emptyMap());client.reply=(path,body)->response(photo("disabled"));try{restarted.prepare(client,"outside",new HashSet<>(Arrays.asList("source")),5000);}catch(IOException expected){}check(client.downloads==downloads,"Disabled library candidate is never downloaded");
            boolean rejected=false;try{store.onlinePhoto(photo("bad").put("imageUrl","https://elsewhere.invalid/image"),"scope","");}catch(IOException expected){rejected=true;}check(rejected,"Online photo cannot redirect authenticated downloads to another host");
            client.imageFailures.put("broken",502);client.reply=(path,body)->{check(!body.has("sourceId"),"Skip remains inside the main playback cursor");return response(photo(body.optString("after").equals("broken")?"healthy":"broken"));};restarted.prepare(client,"outside",Collections.emptySet(),5500);
            check(restarted.hasReady()&&restarted.take(5501).optString("id").equals("healthy"),"A bad preview is skipped and the next valid photo is prepared in the same bounded pass");
            OnlinePlayback resumed=new OnlinePlayback(context,store);client.reply=(path,body)->{check(body.optString("after").equals("healthy"),"Restart persists skipped and successfully displayed cursor progress");return response(photo("auth"));};client.imageFailures.put("auth",403);boolean unauthorized=false;try{resumed.prepare(client,"healthy",Collections.emptySet(),5600);}catch(FrameClient.HttpFailure expected){unauthorized=expected.status==403;}check(unauthorized&&!resumed.hasReady(),"Authentication failures do not skip to other photos");
            client.imageFailures.clear();
            for(int n=0;n<4;n++)client.imageFailures.put("broken"+n,502);final int[] choices={0};client.reply=(path,body)->response(photo("broken"+(choices[0]++)));downloads=client.downloads;boolean exhausted=false;try{resumed.prepare(client,"healthy",Collections.emptySet(),5700);}catch(IOException expected){exhausted=true;}
            check(exhausted&&!resumed.hasReady()&&client.downloads-downloads==4,"A widespread preview failure is bounded to four candidates per prefetch pass");
            OnlinePlayback afterFailures=new OnlinePlayback(context,store);client.imageFailures.clear();client.reply=(path,body)->{check(body.optString("after").equals("broken3"),"Restart resumes past the final failed candidate instead of retrying the same broken preview");return response(photo("recovered"));};afterFailures.prepare(client,"healthy",Collections.emptySet(),5800);check(afterFailures.take(5801).optString("id").equals("recovered"),"Playback recovers after a fully failed bounded batch");
            client.reply=(path,body)->response(photo("late"));client.duringDownload=()->{try{JSONObject other=new JSONObject(manifest.toString());other.getJSONObject("playback").put("scope","new-scope");store.accept(other,true);}catch(Exception e){throw new RuntimeException(e);}};try{restarted.prepare(client,"outside",Collections.emptySet(),6000);}catch(IOException expected){}check(!restarted.hasReady()&&store.available().size()==1,"Assignment scope changing during transfer fences stale online promotion");
            check(store.inventoryPhotos().size()==1,"Scope change cleans temporary online files only");
            System.out.println("Passed "+checks+" online-first/cache-reuse lifecycle assertions.");
        }finally{try(java.util.stream.Stream<Path> paths=Files.walk(dir.toPath())){for(Path p:paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new))Files.deleteIfExists(p);}}
    }
}
