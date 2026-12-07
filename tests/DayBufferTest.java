package com.klownicle.familyframe;
import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public class DayBufferTest {
    static int checks;
    static void check(boolean ok,String name){checks++;if(!ok)throw new AssertionError(name);}
    static JSONObject photo(String id,String date){return new JSONObject().put("id",id).put("takenAt",date).put("imageUrl","/api/frame/photos/"+id+"?collectionId=collection");}
    static void bytes(File dir,String id)throws Exception{File p=new File(new File(dir,"photos"),PhotoIdentity.filename("collection","",id));Files.write(p.toPath(),new byte[]{1,2,3,4});}
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("family-day-buffer-").toFile();
        try{
            Calendar today=Calendar.getInstance(TimeZone.getTimeZone("UTC"));String match=String.format(Locale.US,"2024-%02d-%02dT00:00:00Z",today.get(Calendar.MONTH)+1,today.get(Calendar.DAY_OF_MONTH));String other=today.get(Calendar.MONTH)==0&&today.get(Calendar.DAY_OF_MONTH)==1?"2024-01-02T00:00:00Z":"2024-01-01T00:00:00Z";
            JSONObject manifest=new JSONObject().put("frameId","frame").put("collectionId","collection").put("settings",new JSONObject().put("maxCachePhotos",2).put("order","shuffle").put("timezone","UTC")).put("photos",new JSONArray().put(photo("main-a",other)).put(photo("main-b",match)));
            PhotoStore store=new PhotoStore(new Context(dir));store.accept(manifest,true);bytes(dir,"main-a");bytes(dir,"main-b");check(store.available().size()==2,"Two main files cached");
            manifest.getJSONObject("settings").put("order","on-this-day");manifest.put("onThisDay",new JSONObject().put("photos",new JSONArray().put(photo("extra",match))));store.accept(manifest,true);bytes(dir,"extra");
            check(store.available().size()==2,"Day buffer does not replace main cache count");check(store.cachedAll().size()==3,"Bounded extra is separately retained");check(store.playbackAvailable().size()==3,"Mixed playback combines the unchanged main cache and matching supplemental photos");
            check(store.available().stream().anyMatch(p->p.optString("id").equals("main-a")),"Nonmatching main photo remains cached");
            PhotoStore cold=new PhotoStore(new Context(dir));check(cold.available().size()==2&&cold.cachedAll().size()==3,"Restart preserves both main and day metadata separately");
            manifest.getJSONObject("settings").put("order","shuffle");manifest.remove("onThisDay");cold.accept(manifest,true);
            check(cold.cachedAll().size()==2&&cold.available().size()==2,"Leaving day mode prunes only supplemental file");check(cold.playbackAvailable().size()==2,"Shuffle restores the original cached pool");
            check(CachePolicy.replacement(Arrays.asList(new CachePolicy.Entry("main",0,CachePolicy.retained(CachePolicy.MIN_BUDGET),false)),CachePolicy.retained(CachePolicy.MIN_BUDGET),CachePolicy.MIN_BUDGET,1500,1024)==null,"Supplemental download cannot evict main cache");
            System.out.println("Passed "+checks+" production-backed On This Day cache preservation assertions.");
        }finally{try(java.util.stream.Stream<Path> stream=Files.walk(dir.toPath())){for(Path p:stream.sorted(Comparator.reverseOrder()).toArray(Path[]::new))Files.deleteIfExists(p);}}
    }
}
