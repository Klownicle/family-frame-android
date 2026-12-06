package com.klownicle.familyframe;
import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.file.*;

public final class HiddenStoreTest {
    static int checks;static void check(boolean condition,String name){checks++;if(!condition)throw new AssertionError(name);}
    static JSONObject state(long version,String... ids){JSONArray entries=new JSONArray();for(String id:ids)entries.put(new JSONObject().put("id",id).put("available",true));return new JSONObject().put("version",version).put("entries",entries);}
    static JSONObject ack(HiddenStore.Command command,long version){return new JSONObject().put("collectionId",command.collection).put("photoId",command.id).put("hidden",command.hidden).put("hiddenVersion",version);}
    public static void main(String[] args)throws Exception{
        File root=new File(args[0]);root.mkdirs();File dir=Files.createTempDirectory(root.toPath(),"hidden-").toFile();Context context=new Context(dir);HiddenStore store=new HiddenStore(context);store.bind("frame","source");
        JSONObject detail=new JSONObject().put("id","a").put("albumName","Family").put("takenAt","2026-01-01").put("available",true);
        HiddenStore.Command hide=store.choose("a",true,detail);check(store.hidden("a")&&store.commands().size()==1,"Hide is durable intent before slideshow filtering");
        store=new HiddenStore(context);check(store.hidden("a")&&store.rows().get(0).metadata.getString("albumName").equals("Family"),"Offline hide and metadata survive process restart");
        HiddenStore.Command unhide=store.choose("a",false,null);store.acknowledge(hide,ack(hide,1));check(!store.hidden("a")&&store.commands().get(0).sequence==unhide.sequence,"Late hide ack cannot remove newer offline unhide");
        store.snapshot(state(1,"a"));check(!store.hidden("a"),"Server snapshot cannot override pending local unhide");
        store.acknowledge(unhide,ack(unhide,2));check(!store.hidden("a")&&store.commands().isEmpty(),"Matching unhide ack removes only its sequence");
        store.snapshot(state(1,"a"));check(!store.hidden("a"),"Older snapshot cannot resurrect acknowledged hide");
        HiddenStore.Command h2=store.choose("a",true,detail);store.acknowledge(h2,ack(h2,3));store.snapshot(state(3,"a"));
        JSONObject unavailable=state(3,"a");unavailable.getJSONArray("entries").getJSONObject(0).put("available",false);store.snapshot(unavailable);
        check(store.hidden("a")&&!store.rows().get(0).available&&store.rows().get(0).metadata==null&&store.previews().isEmpty(),"Equal-version assignment revocation purges preview metadata but retains unhide preference");
        HiddenStore.Command gone=store.choose("gone",true,new JSONObject().put("id","gone"));store.terminal(gone,404);check(store.hidden("gone")&&store.commands().isEmpty(),"Unavailable permanent hide remains local but stops network retries");
        check(!store.rows().get(0).available,"Terminal unavailable entry has no authorized preview");
        HiddenStore.Command restore=store.choose("gone",false,null);check(!store.hidden("gone")&&store.commands().size()==1,"Unavailable hidden preference can be restored offline");
        store.bind("frame","other");check(store.ids().isEmpty()&&store.commands().isEmpty()&&store.previews().isEmpty(),"Source switch clears old outbox and previews");store.acknowledge(restore,ack(restore,4));check(store.ids().isEmpty(),"Old-source ack cannot affect new collection");
        store.choose("b",true,new JSONObject().put("id","b").put("mediaRevision",JSONObject.NULL));check(store.rows().get(0).metadata.optString("mediaRevision","").isEmpty(),"Nullable revision stays unbound");
        store.bind("different-frame","other");check(store.ids().isEmpty(),"New recipient cannot inherit hidden preferences");
        store.snapshot(state(9,"one","two"));check(store.rows().get(0).id.equals("one")&&store.rows().get(1).serverIndex==1,"Manifest preserves server gallery page ordering");
        HiddenStore.Command pending=store.choose("new",true,new JSONObject().put("id","new"));check(store.rows().get(0).id.equals("new")&&store.rows().get(0).serverIndex==-1,"New offline hides appear before confirmed entries");
        store.terminal(pending,422);check(store.commands().isEmpty()&&store.status().contains("limit"),"Capacity rejection surfaces without retry storm");
        store.snapshot(state(10,"one","two"));check(store.hidden("new"),"Terminal local choice remains until explicit restore");
        JSONObject page=new JSONObject().put("collectionId","other").put("hiddenVersion",10).put("items",new JSONArray().put(new JSONObject().put("id","one").put("available",true).put("albumName","Allowed")));
        store.page(page,store.barrier());check(store.rows().get(1).metadata.getString("albumName").equals("Allowed"),"Page metadata merges by authorized effective hidden ID");
        page.put("hiddenVersion",8).getJSONArray("items").getJSONObject(0).put("albumName","Stale");store.page(page,store.barrier());check(store.rows().get(1).metadata.getString("albumName").equals("Allowed"),"Older page cannot replace current metadata");
        long delayed=store.barrier();JSONObject revoked=state(10,"one","two");revoked.getJSONArray("entries").getJSONObject(0).put("available",false);store.snapshot(revoked);
        page.put("hiddenVersion",10).getJSONArray("items").getJSONObject(0).put("available",true).put("albumName","Old response");store.page(page,delayed);
        check(!store.rows().get(1).available&&store.rows().get(1).metadata==null,"Delayed equal-version page cannot restore metadata after a newer unavailable snapshot");
        store.page(page,store.barrier());check(store.rows().get(1).available&&store.rows().get(1).metadata!=null,"A fresh guarded page can restore access metadata in both directions");
        long unchanged=store.barrier();store.snapshot(state(10,"one","two"));check(store.barrier()>unchanged,"Every accepted full snapshot establishes a freshness barrier even at equal version");
        store.bindFrame("different-frame");check(store.hidden("new")&&store.commands().isEmpty(),"Same-frame token renewal retains terminal/offline choices before collection is known");
        HiddenStore.Command offline=store.choose("offline",true,new JSONObject().put("id","offline"));store.bindFrame("different-frame");store.bind("different-frame","other");check(store.commands().stream().anyMatch(c->c.sequence==offline.sequence),"Fresh same collection preserves unsynced intent after same-frame reenrollment");
        HiddenStore cold=new HiddenStore(context);check(cold.hidden("new")&&cold.commands().stream().noneMatch(c->c.id.equals("new")),"Terminal marker persists across restart");
        check(new File(dir,"hidden-images.json").isFile(),"Hidden preferences have separate durable storage from clearable photo cache");
        System.out.println("Hidden state/outbox assertions passed: "+checks+". No requests or Immich writes.");
    }
}
