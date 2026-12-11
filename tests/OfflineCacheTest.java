package com.klownicle.familyframe;
import android.content.Context;import org.json.*;import java.io.*;import java.nio.file.*;import java.time.*;import java.util.*;

/** Production store/metadata/policy checks with synthetic host images and no sockets. */
public class OfflineCacheTest {
 static int count;static void check(boolean ok,String why){count++;if(!ok)throw new AssertionError(why);}
 static Set<String> ids(List<JSONObject> photos){Set<String> ids=new HashSet<>();for(JSONObject p:photos)ids.add(p.optString("id"));return ids;}
 static JSONObject photo(String id,String source,String date){return OnlinePlaybackTest.photo(id).put("sourceId",source).put("takenAt",date).put("sourceName","Library "+source);}
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("offline-secondary-").toFile();try{
   JSONObject manifest=OnlinePlaybackTest.manifest();manifest.getJSONArray("photos").getJSONObject(0).put("sourceId","one").put("takenAt","2020-01-01T00:00:00Z");
   manifest.put("libraries",new JSONArray().put(new JSONObject().put("sourceId","one").put("enabled",true).put("participates",true)).put(new JSONObject().put("sourceId","two").put("enabled",true).put("participates",true)));
   JSONObject settings=manifest.getJSONObject("settings");settings.put("order","chronological").put("fit","cover").put("photoAlignment","bottom").put("timezone","UTC");
   // This response predates the following independently authorized playback downloads.
   manifest.getJSONObject("playback").put("secondaryCheckedIds",new JSONArray().put("first")).put("secondaryRetained",new JSONArray());
   PhotoStore store=new PhotoStore(new Context(root));store.accept(manifest,true);store.setHidden(Collections.emptySet(),Collections.emptyMap());FrameClient client=new FrameClient();store.fetch(client,store.all().get(0));
   String revision=String.join("",Collections.nCopies(64,"a"));JSONObject first=photo("first","one","2021-02-03T00:00:00Z").put("mediaRevision",revision).put("focusRegion",new JSONObject().put("left",0.1).put("right",0.5)).put("privateToken","NEVER-PERSIST-THIS").put("imageUrl","/api/frame/photos/first?collectionId=collection&playbackScope=scope&mediaRevision="+revision);
   JSONObject today=photo("today","two","2026-12-11T14:00:00Z"),yesterday=photo("yesterday","two","2026-12-10T14:00:00Z");
   for(JSONObject p:Arrays.asList(first,today,yesterday))store.fetch(client,store.onlinePhoto(p,"scope",""));
   check(store.offlinePhotos().size()==4&&store.available().size()==1,"Both tiers form the offline pool without expanding the configured primary sample");
   check(store.primaryInventoryPhotos().size()==1,"Cached Library/admin inventory exclude secondary and temporary playback files");
   String disk=FrameConfig.read(new FileInputStream(new File(root,"photos-secondary/first."+revision+".photo.json")),8192);
   check(!disk.contains("privateToken")&&!disk.contains("NEVER-PERSIST")&&!disk.contains("imageUrl")&&!disk.contains("_onlineScope"),"Sidecars persist only bounded photo/source/date/presentation metadata, never request credentials or addresses");
   int downloads=client.downloads;client.fail=true;store=new PhotoStore(new Context(root));store.setHidden(Collections.emptySet(),Collections.emptyMap());
   check(ids(store.offlinePhotos()).equals(new HashSet<>(Arrays.asList("cached","first","today","yesterday"))),"Secondary offline metadata survives restart; a stale saved response is not replayed as fresh revocation");
   JSONObject saved=store.availablePhoto("first");check(saved.optString("sourceId").equals("one")&&saved.optString("albumName").equals("Test album")&&saved.optString("takenAt").startsWith("2021")&&saved.has("focusRegion"),"Offline photos retain library, caption, capture date and revision-bound face geometry");
   check(store.contains("first")&&store.canDisplay(saved),"Retained secondary metadata is an owned offline selection in the current collection/generation");
   try(PhotoStore.DecodeLease lease=store.acquire(saved)){check(lease!=null&&lease.file.getParentFile().getName().equals("photos-secondary"),"Offline decode reads the secondary file directly without a copy or network operation");}
   check(client.downloads==downloads,"Offline catalog and decode issue no image requests");
   long now=Instant.parse("2026-12-11T17:00:00Z").toEpochMilli();JSONObject local=new JSONObject(settings.toString()).put("order","today").put("libraryOverrides",new JSONObject().put("one",new JSONObject().put("order","chronological").put("alignment","top").put("fit","contain")));
   List<JSONObject> eligible=LibraryPlayback.offlineAvailable(store.offlinePhotos(),manifest,local,Collections.emptySet(),now);
   check(ids(eligible).equals(new HashSet<>(Arrays.asList("today"))),"Offline global Today ignores obsolete order overrides and excludes other-day photos");
   JSONObject resolved=LibraryPlayback.settings(local,saved);check(resolved.optString("fit").equals("contain")&&resolved.optString("photoAlignment").equals("top"),"Offline secondary photos resolve the same per-library Fit and alignment overrides");
   local.put("fit","contain").put("photoAlignment","top");check(LibraryPlayback.settings(local,store.availablePhoto("today")).optString("fit").equals("contain"),"Offline Default presentation follows local main-setting edits");
   local=new JSONObject(settings.toString()).put("order","chronological");eligible=LibraryPlayback.offlineAvailable(store.offlinePhotos(),manifest,local,Collections.singleton("two"),now);check(ids(eligible).equals(new HashSet<>(Arrays.asList("cached","first"))),"Disabling a library offline excludes that source from both tiers");
   for(String mode:new String[]{"daily","weekly","monthly"}){local.put("alternateLibraries",mode);eligible=LibraryPlayback.offlineAvailable(store.offlinePhotos(),manifest,local,Collections.emptySet(),now);String active=LibraryRotation.active(manifest,local,Collections.emptySet(),now);check(!eligible.isEmpty()&&eligible.stream().allMatch(p->active.equals(p.optString("sourceId"))),"Offline "+mode+" rotation selects only the active library across both caches");}
   manifest.getJSONArray("libraries").getJSONObject(1).put("enabled",false);check(LibraryRotation.sources(LibraryPlayback.localManifest(manifest,Collections.emptySet()),Collections.emptySet()).size()==2,"A local re-enable overrides an older saved disabled flag before reconnect");
   local.put("alternateLibraries","off").put("order","on-this-day");check(LibraryPlayback.offlineAvailable(store.offlinePhotos(),manifest,local,Collections.emptySet(),now).size()==4&&DayPlayback.weight(50,1,3)==10,"Offline On This Day retains other saved dates for its adaptive mix");
   local.put("order","chronological");eligible=LibraryPlayback.offlineAvailable(store.offlinePhotos(),manifest,local,Collections.emptySet(),now);Collections.sort(eligible,LibraryPlayback::compare);check(eligible.get(0).optString("id").equals("cached")&&eligible.get(3).optString("id").equals("today"),"Chronological order sorts capture times across primary and secondary photos");
   JSONObject live=new JSONObject(manifest.toString());live.getJSONObject("playback").put("secondaryCheckedIds",new JSONArray().put("first").put("today").put("yesterday")).put("secondaryRetained",new JSONArray().put(first).put(yesterday));store.accept(live,true);
   check(!store.contains("today")&&store.availablePhoto("today")==null,"Fresh server revocation removes the secondary photo from the offline catalog");
   store.setHidden(Collections.singleton("yesterday"),Collections.emptyMap());check(!ids(store.offlinePhotos()).contains("yesterday"),"Hidden photos are excluded and removed from the secondary offline pool");store.setHidden(Collections.emptySet(),Collections.emptyMap());
   saved=store.availablePhoto("first");try(PhotoStore.DecodeLease lease=store.acquire(saved)){live.getJSONObject("playback").put("secondaryCheckedIds",new JSONArray().put("first")).put("secondaryRetained",new JSONArray());store.accept(live,true);check(lease.file.isFile()&&!store.canDisplay(saved)&&!ids(store.offlinePhotos()).contains("first"),"Revocation invalidates selection immediately but protects an active decode lease");}check(!new File(root,"photos-secondary/first."+revision+".photo").exists(),"Deferred revoked file is reclaimed when its decode lease closes");
   File legacyRoot=new File(root,"legacy");PhotoStore legacy=new PhotoStore(new Context(legacyRoot));legacy.accept(manifest,true);legacy.setHidden(Collections.emptySet(),Collections.emptyMap());client.fail=false;JSONObject old=photo("legacy","one","2020-01-02T00:00:00Z");legacy.fetch(client,legacy.onlinePhoto(old,"scope",""));new File(legacyRoot,"photos-secondary/legacy.legacy.photo.json").delete();legacy=new PhotoStore(new Context(legacyRoot));
   check(!ids(legacy.offlinePhotos()).contains("legacy"),"Pre-metadata or damaged sidecars are not guessed into an offline library");downloads=client.downloads;JSONObject hydrated=new JSONObject(manifest.toString());hydrated.getJSONObject("playback").put("secondaryCheckedIds",new JSONArray().put("legacy")).put("secondaryRetained",new JSONArray().put(old));legacy.accept(hydrated,true);check(ids(legacy.offlinePhotos()).contains("legacy")&&client.downloads==downloads,"Bounded live revalidation upgrades legacy secondary copies with metadata without another photo download");
   legacy.clearPhotos();check(legacy.offlinePhotos().isEmpty()&&legacy.snapshot(false).secondaryPhotos==0,"Clear cache clears both offline tiers and their metadata");
   System.out.println("Passed "+count+" offline two-tier metadata/restart/policy/lease/migration assertions.");
  }finally{try(java.util.stream.Stream<Path> paths=Files.walk(root.toPath())){for(Path p:paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new))Files.deleteIfExists(p);}}
 }
}
