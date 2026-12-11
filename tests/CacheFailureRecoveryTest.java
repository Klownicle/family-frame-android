package com.klownicle.familyframe;
import android.content.Context;import org.json.*;import java.io.*;import java.nio.file.*;import java.util.*;

public final class CacheFailureRecoveryTest {
 static int count;static void check(boolean ok,String why){count++;if(!ok)throw new AssertionError(why);}
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("cache-recovery-").toFile();try{
   PhotoStore store=new PhotoStore(new Context(root));JSONObject manifest=OnlinePlaybackTest.manifest();manifest.getJSONObject("settings").put("maxCachePhotos",3);manifest.put("photos",new JSONArray().put(OnlinePlaybackTest.photo("one")).put(OnlinePlaybackTest.photo("two")).put(OnlinePlaybackTest.photo("broken")));
   store.accept(manifest,true);store.setHidden(Collections.emptySet(),Collections.emptyMap());FrameClient client=new FrameClient();for(JSONObject p:store.all())if(!p.optString("id").equals("broken"))store.fetch(client,p);
   JSONObject broken=store.all().get(2);client.imageFailures.put("broken",502);Exception bad=null;try{store.fetch(client,broken);}catch(FrameClient.HttpFailure expected){bad=expected;store.failed(broken,0);}check(bad!=null&&store.available().size()==2&&!store.finishCycle(),"A single failed preview reproduces an incomplete primary cache");
   String collection=store.collectionId(),epoch=store.generation();CacheFailureRecovery recovery=new CacheFailureRecovery();client.reply=(path,body)->{check(path.equals("/api/frame/cache/replace")&&body.getString("photoId").equals("broken")&&body.getString("collectionId").equals(collection),"Only the failed primary candidate is sent to the scoped existing replacement API");return new JSONObject().put("removed",true);};
   check(recovery.replace(client,store,broken,bad,collection,epoch,()->true,0),"An isolated failed candidate requests a replacement");check(store.available().size()==2&&store.progress().eligible==3,"Requesting a replacement preserves the two verified files while awaiting a manifest");
   manifest.put("photos",new JSONArray().put(OnlinePlaybackTest.photo("one")).put(OnlinePlaybackTest.photo("two")).put(OnlinePlaybackTest.photo("replacement")));store.accept(manifest,true);store.beginCycle();int downloads=client.downloads;for(JSONObject p:store.work(1000))store.fetch(client,p);
   check(store.finishCycle()&&store.progress().state.equals("ready")&&store.available().size()==3,"The next manifest and replacement download complete the primary selection and clear its error");check(client.downloads==downloads+1,"Successful existing cached files are reused without re-downloading");
   int posts=client.posts;check(!recovery.replace(client,store,broken,bad,collection,epoch,()->false,2000)&&client.posts==posts,"A changed session cannot send an old replacement");
   check(!recovery.replace(client,store,broken,bad,"different",epoch,()->true,2000)&&client.posts==posts,"Collection fences prevent cross-collection replacement");
   System.out.println("Passed "+count+" production-store failed-preview/replacement/reuse/fence assertions.");
  }finally{try(java.util.stream.Stream<Path> paths=Files.walk(root.toPath())){for(Path p:paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new))Files.deleteIfExists(p);}}
 }
}
