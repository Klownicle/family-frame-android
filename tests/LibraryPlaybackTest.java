package com.klownicle.familyframe;
import android.content.Context;import org.json.*;import java.io.*;import java.nio.file.*;import java.util.*;
public class LibraryPlaybackTest {
 static int count;static void check(boolean ok,String why){count++;if(!ok)throw new AssertionError(why);}
 public static void main(String[] args)throws Exception{
  JSONObject main=new JSONObject().put("order","today").put("fit","cover").put("photoAlignment","bottom").put("timezone","UTC");
  JSONObject override=new JSONObject().put("order","chronological").put("fit","contain").put("alignment","top").put("extra","obsolete");main.put("libraryOverrides",new JSONObject().put("one",override));
  JSONObject one=LibraryPlayback.settings(main,"one"),two=LibraryPlayback.settings(main,"two");check(one.optString("order").equals("today")&&one.optString("fit").equals("contain")&&one.optString("photoAlignment").equals("top"),"Legacy order is ignored while presentation overrides apply");check(two.optString("order").equals("today")&&two.optString("fit").equals("cover"),"Unconfigured library inherits main settings");
  for(String mode:new String[]{"shuffle","chronological","today","on-this-day"}){main.put("order",mode);check(LibraryPlayback.settings(main,"one").optString("order").equals(mode),"Main "+mode+" order applies to every library");}
  JSONObject clean=LibraryPlayback.presentationOverrides(main.getJSONObject("libraryOverrides")).getJSONObject("one");check(clean.length()==2&&!clean.has("order")&&clean.optString("fit").equals("contain")&&clean.optString("alignment").equals("top"),"Saved/outgoing override normalization keeps only presentation");
  override.put("fit","default").put("alignment","default");main.put("fit","contain").put("photoAlignment","top");check(LibraryPlayback.settings(main,"one").optString("fit").equals("contain")&&LibraryPlayback.settings(main,"one").optString("photoAlignment").equals("top"),"Default follows later main presentation edits");
  check(LibraryPlayback.compare(new JSONObject().put("takenAt","2020-01-01T10:00:00+02:00"),new JSONObject().put("takenAt","2020-01-01T09:00:00Z"))<0,"Offline chronology compares capture instants across offsets");
  File root=Files.createTempDirectory("library-presentation-").toFile();try{
   Context context=new Context(root);PhotoStore store=new PhotoStore(context);JSONObject manifest=OnlinePlaybackTest.manifest(),settings=manifest.getJSONObject("settings");settings.put("order","today").put("timezone","UTC").put("libraryOverrides",new JSONObject().put("one",new JSONObject().put("order","chronological")));
   String date=TodayPlayback.date(settings,System.currentTimeMillis());
   manifest.getJSONObject("playback").put("total",2).put("dateKey",date).put("libraries",new JSONArray().put(new JSONObject().put("sourceId","one").put("cursorKey","old-source-lane").put("total",2)));
   store.accept(manifest,true);store.setHidden(Collections.emptySet(),Collections.emptyMap());FrameClient client=new FrameClient();OnlinePlayback playback=new OnlinePlayback(context,store);
   client.reply=(path,body)->{check(!body.has("sourceId")&&body.optString("lane").equals("all")&&body.optString("after").isEmpty(),"Old manager library metadata cannot create per-source cursors");return OnlinePlaybackTest.response(OnlinePlaybackTest.photo("first").put("sourceId","one").put("takenAt",date+"T12:00:00Z"));};
   playback.prepare(client,"",Collections.emptySet(),1000);check(playback.hasReady()&&playback.take(1001).optString("id").equals("first"),"Global Today prepares and consumes a current-day photo");
   playback=new OnlinePlayback(context,store);client.reply=(path,body)->{check(!body.has("sourceId")&&body.optString("after").equals("first"),"Restart resumes the global cursor across libraries");return OnlinePlaybackTest.response(OnlinePlaybackTest.photo("second").put("sourceId","two").put("takenAt",date+"T13:00:00Z"));};playback.prepare(client,"first",Collections.emptySet(),2000);check(playback.take(2001).optString("id").equals("second"),"A second library follows the same global sequence");
   client.reply=(path,body)->OnlinePlaybackTest.response(OnlinePlaybackTest.photo("old").put("sourceId","one").put("takenAt","2020-01-01T00:00:00Z"));boolean rejected=false;try{playback.prepare(client,"second",Collections.emptySet(),3000);}catch(IOException expected){rejected=true;}check(rejected&&!playback.hasReady(),"Legacy library order cannot admit old photos under global Today");
  }finally{try(java.util.stream.Stream<Path> paths=Files.walk(root.toPath())){for(Path p:paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new))Files.deleteIfExists(p);}}
  System.out.println("Passed "+count+" native presentation/global-order/legacy/restart assertions.");
 }
}
