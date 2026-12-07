package com.klownicle.familyframe;
import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;

public class LibraryRotationTest {
 static int checks;static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
 static String id(int n){return String.format("00000000-0000-0000-0000-%012d",n);}
 static JSONObject settings(String mode){return new JSONObject().put("alternateLibraries",mode).put("timezone","America/New_York").put("maxCachePhotos",3);}
 static JSONObject manifest(String mode){JSONArray libs=new JSONArray();for(int n=3;n>0;n--)libs.put(new JSONObject().put("sourceId",id(n)).put("name","Library "+n).put("enabled",true).put("participates",true));return new JSONObject().put("frameId","frame").put("collectionId","collection").put("settings",settings(mode)).put("libraries",libs);}
 static long at(String value){return Instant.parse(value).toEpochMilli();}
 public static void main(String[] args)throws Exception{
  long now=at("2026-12-07T17:00:00Z");JSONObject daily=manifest("daily"),s=daily.getJSONObject("settings");Set<String> none=Collections.emptySet();
  check(LibraryRotation.active(daily,s,none,now).equals(id(2)),"Golden December7 daily vector matches server");
  check(LibraryRotation.active(daily,s,none,now+86400000).equals(id(3))&&LibraryRotation.active(daily,s,none,now+2*86400000).equals(id(1)),"Daily advances one library at a time");
  check(LibraryRotation.key(daily,s,none,now).equals("daily|America/New_York|2026-12-07|"+id(1)+","+id(2)+","+id(3)),"Calendar/source key exactly matches controller format");
  for(String mode:new String[]{"weekly","monthly"}){JSONObject m=manifest(mode);JSONObject st=m.getJSONObject("settings");String expected="weekly".equals(mode)?id(1):id(3);check(LibraryRotation.active(m,st,none,now).equals(expected),"Weekly/monthly golden vector matches server");check(LibraryRotation.active(m,st,none,now+86400000).equals(expected),"Same calendar period retains source");}
  JSONObject monthly=manifest("monthly");check(LibraryRotation.active(monthly,monthly.getJSONObject("settings"),none,at("2027-01-01T05:00:00Z")).equals(id(1)),"Monthly year rollover matches server");
  check(LibraryRotation.active(daily,s,new HashSet<>(Arrays.asList(id(2))),now).equals(id(1)),"Local disabled library is excluded immediately, matching the server's two-source calendar cycle");
  JSONObject empty=manifest("daily").put("libraries",new JSONArray());check(LibraryRotation.active(empty,s,none,now).equals(""),"Empty eligible list fails closed");
  daily.put("rotation",new JSONObject().put("key",LibraryRotation.key(daily,s,none,now)));check(LibraryRotation.currentWindow(daily,now)&&!LibraryRotation.currentWindow(daily,at("2026-12-08T05:00:00Z")),"Offline period transition rejects stale online metadata");
  check(LibraryRotation.active(manifest("off"),settings("off"),none,now)==null,"Off preserves mixed playback");
  File dir=Files.createTempDirectory("family-rotation-").toFile();try{
   PhotoStore store=new PhotoStore(new Context(dir));JSONArray photos=new JSONArray();for(int n=1;n<=3;n++)photos.put(new JSONObject().put("id","p"+n).put("sourceId",id(n)).put("imageUrl","/api/frame/photos/p"+n+"?collectionId=collection"));daily.put("photos",photos);store.accept(daily,true);store.setHidden(none,Collections.emptyMap());FrameClient client=new FrameClient();for(JSONObject p:store.all())store.fetch(client,p);
   List<JSONObject> today=LibraryRotation.filter(store.playbackAvailable(),daily,s,none,now);check(today.size()==1&&today.get(0).optString("sourceId").equals(id(2)),"Cached fallback displays only active library");
   List<JSONObject> next=LibraryRotation.filter(store.playbackAvailable(),daily,s,none,at("2026-12-08T05:00:00Z"));check(next.size()==1&&next.get(0).optString("sourceId").equals(id(3)),"Offline local midnight changes cached source without contacting server");
   check(store.available().size()==3&&LibraryRotation.filter(store.playbackAvailable(),daily,settings("off"),none,now).size()==3,"Rotation preserves cached files and Off restores mixed choices");
   check(!LibraryRotation.allows(today.get(0),daily,s,none,at("2026-12-08T05:00:00Z")),"Old history/render/prefetch candidate fails after boundary");
  }finally{try(java.util.stream.Stream<Path> paths=Files.walk(dir.toPath())){for(Path p:paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new))Files.deleteIfExists(p);}}
  System.out.println("Passed "+checks+" native library-rotation/calendar/cache assertions.");
 }
}
