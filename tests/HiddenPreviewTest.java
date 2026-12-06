package com.klownicle.familyframe;
import android.content.Context;
import android.graphics.Bitmap;
import org.json.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class HiddenPreviewTest {
    static int checks;static void check(boolean value,String name){checks++;if(!value)throw new AssertionError(name);}
    static JSONObject manifest(){return new JSONObject().put("frameId","frame").put("collectionId","source").put("photos",new JSONArray().put(new JSONObject().put("id","photo").put("imageUrl","/api/frame/photos/photo").put("cachePriority",0)));}
    static long thumbs(File dir){File[] files=dir.listFiles((d,n)->n.endsWith(".thumb"));return files==null?0:files.length;}
    public static void main(String[] args)throws Exception{
        File parent=new File(args[0]);parent.mkdirs();File dir=Files.createTempDirectory(parent.toPath(),"preview-").toFile();Context context=new Context(dir);PhotoStore store=new PhotoStore(context);store.accept(manifest(),true);
        File original=new File(store.directory,PhotoIdentity.filename("source","","photo"));Files.write(original.toPath(),new byte[]{1,15});JSONObject shown=store.available().get(0);PhotoStore.DecodeLease displayLease=store.acquire(shown);
        store.setHidden(Collections.singleton("photo"),Collections.singletonMap("photo",""));check(store.available().isEmpty()&&store.work(0).isEmpty()&&!store.contains("photo"),"Local hide excludes playback and downloads before server acknowledgement");
        check(original.isFile(),"Active displayed-file lease survives local hide cleanup");displayLease.close();check(!original.exists(),"Hidden full photo retires after decoder releases it");
        check(store.hiddenPreview(null,"photo","",null,new Bitmap()),"Owned small snapshot enters shared cache");check(thumbs(store.directory)==1&&store.snapshot(false).photos==2,"Thumbnail bytes are included in photo storage telemetry");
        String replacement=PhotoIdentity.hash("newer-render-not-selected");File newerFile=new File(store.directory,PhotoIdentity.filename("source","","photo",replacement));Files.write(newerFile.toPath(),new byte[]{1,99});
        check(new File(store.directory,PhotoIdentity.filename("source","","photo").replace(".photo",".thumb")).isFile()&&!new File(store.directory,PhotoIdentity.filename("source","","photo",replacement).replace(".photo",".thumb")).exists(),"Captured legacy rendered bytes remain unbound even if a newer revision file exists");
        PhotoStore.DecodeLease thumbLease=store.thumbnail("photo","");check(thumbLease!=null,"Hidden gallery can acquire bounded thumbnail lease");
        store.setHidden(Collections.emptySet(),Collections.emptyMap());check(thumbs(store.directory)==1,"Unhide/revocation cannot unlink a live preview decoder");thumbLease.close();check(thumbs(store.directory)==0,"Unhide removes unauthorized thumbnail after final lease");
        check(!store.hiddenPreview(null,"photo","",null,new Bitmap()),"Unhidden photo cannot silently acquire hidden preview cache");
        store.setHidden(Collections.singleton("photo"),Collections.singletonMap("photo",""));store.hiddenPreview(null,"photo","",null,new Bitmap());String before=store.generation();store.clearPhotos();check(!before.equals(store.generation())&&thumbs(store.directory)==0,"Clear cache rotates thumbnail namespace and removes preview bytes");
        HiddenStore hidden=new HiddenStore(context);hidden.bind("frame","source");hidden.choose("photo",true,new JSONObject().put("id","photo"));store.clearPhotos();check(new HiddenStore(context).hidden("photo"),"Clear photo cache preserves durable hidden preferences");
        FrameClient race=new FrameClient();race.duringDownload=()->{try{store.clearPhotos();}catch(Exception e){throw new RuntimeException(e);}};check(!store.hiddenPreview(race,"photo","","/api/frame/hidden/photo/preview?collectionId=source",null)&&thumbs(store.directory)==0,"Clear during preview download prevents stale promotion");
        String revision=PhotoIdentity.hash("new");FrameClient edited=new FrameClient();edited.duringDownload=()->store.setHidden(Collections.singleton("photo"),Collections.singletonMap("photo",revision));
        check(!store.hiddenPreview(edited,"photo","","/api/frame/hidden/photo/preview?collectionId=source",null)&&thumbs(store.directory)==0,"Changed hidden preview revision rejects old thumbnail promotion");
        Set<String> ids=new HashSet<>();Map<String,String> versions=new HashMap<>();for(int i=0;i<25;i++){ids.add("hidden"+i);versions.put("hidden"+i,"");}store.setHidden(ids,versions);
        for(int i=0;i<25;i++)store.hiddenPreview(null,"hidden"+i,"",null,new Bitmap());check(thumbs(store.directory)<=24,"Hidden thumbnail LRU count remains bounded");
        List<PhotoStore.DecodeLease> pins=new ArrayList<>();String missing="";for(String id:ids){PhotoStore.DecodeLease lease=store.thumbnail(id,"");if(lease!=null)pins.add(lease);else missing=id;}
        check(pins.size()==24&&!missing.isEmpty(),"Gallery lease regression has a full retained thumbnail cache");
        check(!store.hiddenPreview(null,missing,"",null,new Bitmap())&&thumbs(store.directory)==24,"All pinned thumbnails defer a25th promotion instead of exceeding count cap");
        for(PhotoStore.DecodeLease pin:pins)pin.close();check(store.hiddenPreview(null,missing,"",null,new Bitmap())&&thumbs(store.directory)==24,"A released thumbnail allows verified LRU replacement within cap");
        check(store.snapshot(false).photos<=24*PhotoStore.MAX_THUMB_BYTES&&store.snapshot(false).photos+store.snapshot(false).staging<=store.snapshot(false).budget,"Thumbnail cache stays within shared selected budget");
        List<CachePolicy.Entry> full=Collections.singletonList(new CachePolicy.Entry("slideshow",0,CachePolicy.retained(64*CachePolicy.MIB),false));
        check(CachePolicy.replacement(full,CachePolicy.retained(64*CachePolicy.MIB),64*CachePolicy.MIB,1000,256*1024)==null,"Preview cannot displace higher-priority offline slideshow photos");
        store.accept(new JSONObject().put("frameId","frame").put("collectionId","other").put("photos",new JSONArray()),true);store.setHidden(Collections.emptySet(),Collections.emptyMap());check(thumbs(store.directory)==0,"Source change cannot retain old recipient thumbnail bytes");
        System.out.println("Shared hidden preview assertions passed: "+checks+". Synthetic host decoder only.");
    }
}
