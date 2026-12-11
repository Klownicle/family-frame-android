package com.klownicle.familyframe;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.util.*;

/** Durable candidate manifest and bounded retained cache. Network IO never holds this object's lock. */
final class PhotoStore {
    static final long MAX_BYTES=CachePolicy.DEFAULT_BUDGET,MAX_PHOTO_BYTES=CachePolicy.STAGING,FREE_RESERVE=CachePolicy.FREE_FLOOR;
    private static final Object OWNERS=new Object();
    private static PhotoStore activeOwner;
    final File directory;
    private final SecondaryCache secondary;
    private final File manifestFile,epochFile;
    private final CacheLeases leases;
    private final Set<String> staging=new HashSet<>();
    private final Map<String,Long> retryAfter=new HashMap<>();
    private final Map<String,Long> observedSizes=new HashMap<>();
    // Cache paths, never file existence/size. Disk checks remain fresh while repeated
    // housekeeping avoids hashing every collection/generation/revision on the UI lock.
    private final LinkedHashMap<String,File> filePaths=new LinkedHashMap<>(128,.75f,true);
    private volatile JSONObject manifest=new JSONObject();
    private volatile List<JSONObject> photos=Collections.emptyList();
    private final LinkedHashMap<String,JSONObject> onlinePhotos=new LinkedHashMap<>();
    private long budget=CachePolicy.DEFAULT_BUDGET,requestedBudget=budget;
    private String state="unknown";
    private int cycleFailures;
    private Set<String> hiddenIds=Collections.emptySet();
    private Map<String,String> thumbnailVersions=Collections.emptyMap();
    private boolean hiddenReady;
    static final long MAX_THUMB_BYTES=256*1024;
    static final int MAX_THUMBS=24;

    PhotoStore(Context context){synchronized(OWNERS){
        if(activeOwner!=null)activeOwner.retire();
        directory=new File(context.getFilesDir(),"photos");directory.mkdirs();manifestFile=new File(context.getFilesDir(),"manifest.json");epochFile=new File(context.getFilesDir(),"cache-generation");
        secondary=new SecondaryCache(context.getFilesDir());
        String epoch="";
        try{epoch=FrameConfig.read(new AtomicFile(epochFile).openRead(),256).trim();if(epoch.isEmpty()||!CacheLeases.valid(epoch))throw new IOException();}
        catch(FileNotFoundException absent){}
        catch(Exception damaged){epoch=UUID.randomUUID().toString();try{FrameConfig.writeAtomic(epochFile,epoch);}catch(Exception ignored){}}
        leases=new CacheLeases(epoch);
        try{accept(new JSONObject(FrameConfig.read(new AtomicFile(manifestFile).openRead(),4*1024*1024)),false);}catch(Exception ignored){}
        File[] files=directory.listFiles();if(files!=null)for(File file:files)if(file.getName().endsWith(".part")&&!CacheLiveFiles.pinned(file))file.delete();
        activeOwner=this;
    }}
    synchronized void accept(JSONObject incoming,boolean persist)throws Exception{
        if(!leases.active())throw new IOException("The photo cache owner has stopped.");
        String collection=incoming.optString("collectionId","legacy");if(collection.isEmpty()||collection.length()>200)throw new IOException("The photo collection identity is invalid.");
        JSONArray main=incoming.optJSONArray("photos");JSONObject settings=incoming.optJSONObject("settings");int mainCap=Math.max(1,Math.min(1000,settings==null?500:settings.optInt("maxCachePhotos",500))),cap=mainCap+100;
        JSONArray array=new JSONArray();if(main!=null)for(int i=0;i<main.length()&&i<mainCap;i++){JSONObject item=new JSONObject(main.getJSONObject(i).toString());item.remove("_dayBuffer");array.put(item);}
        JSONObject day=incoming.optJSONObject("onThisDay");JSONArray extra=day==null?null:day.optJSONArray("photos");int dayCap=Math.max(0,Math.min(100,settings==null?24:settings.optInt("onThisDayBufferPhotos",24)));if(extra!=null)for(int i=0;i<extra.length()&&i<dayCap;i++){JSONObject item=new JSONObject(extra.getJSONObject(i).toString());item.put("_dayBuffer",true);array.put(item);}
        List<JSONObject> validated=new ArrayList<>();Set<String> ids=new HashSet<>();
        if(array!=null)for(int i=0;i<array.length()&&validated.size()<cap;i++){
            JSONObject photo=array.getJSONObject(i);String id=photo.getString("id");if(id.length()<1||id.length()>256||!ids.add(id))continue;
            String imageUrl=photo.optString("imageUrl");if(!imageUrl.startsWith("/api/frame/photos/")||imageUrl.contains("..")||imageUrl.contains("\\"))continue;
            JSONObject owned=new JSONObject(photo.toString());owned.remove("_secondary");owned.remove("_cacheFallback");owned.put("_cacheCollection",collection);owned.put("_cacheGeneration",leases.generation());
            String revision=revision(photo);if(revision.isEmpty()){owned.remove("mediaRevision");owned.remove("focusRegion");}
            else if(!PhotoIdentity.boundRevision(revision,imageUrl))throw new IOException("Photo geometry is not bound to its preview revision.");
            int priority=photo.optInt("cachePriority",i);owned.put("cachePriority",photo.optBoolean("_dayBuffer",false)?1000+i:priority>=0&&priority<1000?priority:i);
            File target=fileFor(owned);
            JSONObject previous=persist?displayPhoto(current(id)):photo.optJSONObject("_cacheFallback");
            // Code14 may have saved a newer server manifest without revision-aware filenames.
            // Those exact legacy bytes remain playable, but must never inherit fresh face geometry.
            if(!persist&&previous==null&&!revision.isEmpty()&&!target.isFile()){
                File legacy=new File(directory,PhotoIdentity.filename(collection,leases.generation(),id));
                if(legacy.isFile()){previous=new JSONObject(owned.toString());previous.remove("mediaRevision");previous.remove("focusRegion");previous.remove("_cacheFallback");}
            }
            if(!target.isFile()&&previous!=null&&id.equals(previous.optString("id"))&&collection.equals(previous.optString("_cacheCollection","legacy"))
                &&leases.generation().equals(previous.optString("_cacheGeneration",""))&&fileFor(previous).isFile()&&!fileFor(previous).equals(target)){
                JSONObject fallback=new JSONObject(previous.toString());fallback.remove("_cacheFallback");fallback.put("cachePriority",owned.optInt("cachePriority"));
                if(revision(fallback).isEmpty())fallback.remove("focusRegion");owned.put("_cacheFallback",fallback);
            }
            if(!persist&&revision.isEmpty()&&leases.generation().isEmpty()&&"legacy".equals(collection)&&!target.exists()){File legacy=new File(directory,PhotoIdentity.hash(id)+".photo");if(legacy.isFile())legacy.renameTo(target);}
            validated.add(owned);
        }
        JSONObject sanitized=new JSONObject(incoming.toString());JSONArray mainSaved=new JSONArray(),daySaved=new JSONArray();for(JSONObject photo:validated){if(photo.optBoolean("_dayBuffer",false))daySaved.put(photo);else mainSaved.put(photo);}sanitized.put("photos",mainSaved);sanitized.put("onThisDay",new JSONObject().put("photos",daySaved));if(persist)FrameConfig.writeAtomic(manifestFile,sanitized.toString());
        String previousScope=onlineScope();manifest=sanitized;photos=Collections.unmodifiableList(validated);
        secondary.bind(collection,leases.generation());if(persist)secondary.checked(incoming.optJSONObject("playback"),requestedBudget,promotedBytes()+stagingBytes());
        if(!previousScope.equals(onlineScope()))onlinePhotos.clear();
        else if(incoming.optJSONObject("playback")!=null){JSONObject playback=incoming.getJSONObject("playback");JSONArray retained=playback.optJSONArray("retained"),checked=playback.optJSONArray("checkedIds");Set<String> permitted=new HashSet<>();if(retained!=null)for(int i=0;i<retained.length();i++){JSONObject p=retained.optJSONObject(i);if(p!=null){JSONObject old=onlinePhotos.get(p.optString("id"));if(old!=null&&revision(old).equals(revision(p)))permitted.add(p.optString("id"));}}if(checked!=null)for(int i=0;i<checked.length();i++){String id=checked.optString(i);if(!permitted.contains(id))onlinePhotos.remove(id);}}
        cleanupObsolete();
    }
    JSONObject manifest(){return manifest;}
    synchronized boolean replaceSettings(JSONObject settings,long version)throws Exception{if(!leases.active()||version<manifest.optLong("configVersion",0))return false;JSONObject next=new JSONObject(manifest.toString());next.put("settings",new JSONObject(settings.toString()));next.put("configVersion",version);FrameConfig.writeAtomic(manifestFile,next.toString());manifest=next;return true;}
    synchronized List<JSONObject> all(){List<JSONObject> result=new ArrayList<>();for(JSONObject photo:photos)if(!hiddenIds.contains(photo.optString("id")))result.add(photo);return result;}
    synchronized List<JSONObject> cachedAll(){List<JSONObject> result=new ArrayList<>();for(JSONObject photo:photos){if(hiddenIds.contains(photo.optString("id")))continue;JSONObject shown=displayPhoto(photo);if(shown!=null)result.add(shown);}return result;}
    synchronized List<JSONObject> available(){List<JSONObject> result=cachedAll();result.removeIf(photo->photo.optBoolean("_dayBuffer",false));return result;}
    synchronized List<JSONObject> playbackAvailable(){return playbackAvailable(System.currentTimeMillis());}
    synchronized List<JSONObject> playbackAvailable(long now){
        JSONObject activeSettings=manifest.optJSONObject("settings");if(TodayPlayback.selected(activeSettings)){List<JSONObject> today=inventoryPhotos();today.removeIf(photo->!TodayPlayback.allows(photo,activeSettings,now));Collections.sort(today,TodayPlayback::compare);return today;}
        JSONObject settings=manifest.optJSONObject("settings");List<JSONObject> main=available();if(settings==null||!"on-this-day".equals(settings.optString("order")))return main;
        Calendar today=Calendar.getInstance(TimeZone.getTimeZone(settings.optString("timezone","America/New_York")));String date=String.format(Locale.US,"%02d-%02d",today.get(Calendar.MONTH)+1,today.get(Calendar.DAY_OF_MONTH));
        List<JSONObject> result=new ArrayList<>(main);for(JSONObject photo:cachedAll()){String taken=photo.optString("takenAt");if(photo.optBoolean("_dayBuffer",false)&&taken.length()>=10&&date.equals(taken.substring(5,10)))result.add(photo);}return result;
    }
    synchronized JSONObject availablePhoto(String id){if(hiddenIds.contains(id))return null;JSONObject online=onlinePhotos.get(id);if(online!=null&&canDisplay(online)&&fileFor(online).isFile())return online;JSONObject primary=displayPhoto(current(id));return primary!=null?primary:secondaryPhoto(id);}
    synchronized List<JSONObject> primaryInventoryPhotos(){return available();}
    private JSONObject secondaryOwned(JSONObject raw){if(raw==null||hiddenIds.contains(raw.optString("id")))return null;try{return raw.put("_secondary",true).put("_cacheCollection",collectionId()).put("_cacheGeneration",leases.generation());}catch(Exception ignored){return null;}}
    private JSONObject secondaryPhoto(String id){return secondaryOwned(secondary.photo(id));}
    synchronized List<JSONObject> offlinePhotos(){LinkedHashMap<String,JSONObject> result=new LinkedHashMap<>();for(JSONObject photo:inventoryPhotos())result.put(photo.optString("id"),photo);for(JSONObject raw:secondary.photos()){String id=raw.optString("id");if(!result.containsKey(id)){JSONObject photo=secondaryOwned(raw);if(photo!=null)result.put(id,photo);}}return new ArrayList<>(result.values());}
    synchronized List<JSONObject> inventoryPhotos(){List<JSONObject> result=cachedAll();Set<String> ids=new HashSet<>();for(JSONObject p:result)ids.add(p.optString("id"));for(JSONObject p:onlinePhotos.values())if(!ids.contains(p.optString("id"))&&canDisplay(p)&&fileFor(p).isFile())result.add(p);return result;}
    synchronized List<JSONObject> knownPhotos(){List<JSONObject> result=new ArrayList<>(photos);result.addAll(onlinePhotos.values());return result;}
    synchronized String onlineScope(){JSONObject p=manifest.optJSONObject("playback");return p==null?"":p.optString("scope","");}
    synchronized String onlineIds(){return androidJoin(onlinePhotos.keySet());}
    synchronized String secondaryIds(){return secondary.ids();}
    synchronized boolean hasSecondary(JSONObject photo){return owns(photo)&&secondary.has(photo);}
    private static String androidJoin(Collection<String> ids){StringBuilder value=new StringBuilder();for(String id:ids){if(value.length()>0)value.append(',');value.append(id);}return value.toString();}
    /** Only metadata from the authenticated full-library playback endpoint may enter this
     * two-file window. Exact collection/revision paths allow reuse of a normal cached copy. */
    synchronized JSONObject onlinePhoto(JSONObject raw,String scope,String keep)throws Exception{
        if(!leases.active()||scope.isEmpty()||!scope.equals(onlineScope()))throw new IOException("Playback collection changed.");
        String id=raw.getString("id"),url=raw.getString("imageUrl");if(!id.matches("[A-Za-z0-9_-]{1,80}"))throw new IOException("Invalid playback photo.");
        java.net.URI uri=new java.net.URI(url);if(uri.isAbsolute()||uri.getRawAuthority()!=null||uri.getFragment()!=null||!("/api/frame/photos/"+id).equals(uri.getPath())||uri.getRawQuery()==null)throw new IOException("Invalid playback photo address.");
        Map<String,String> query=new HashMap<>();for(String part:uri.getRawQuery().split("&")){String[] pair=part.split("=",2);String key=java.net.URLDecoder.decode(pair[0],"UTF-8"),value=pair.length==2?java.net.URLDecoder.decode(pair[1],"UTF-8"):"";if(query.put(key,value)!=null)throw new IOException("Ambiguous playback photo address.");}
        if(!collectionId().equals(query.get("collectionId"))||!scope.equals(query.get("playbackScope")))throw new IOException("Playback photo has a different collection.");
        String revision=revision(raw);if(!revision.isEmpty()&&!PhotoIdentity.boundRevision(revision,url))throw new IOException("Unbound playback revision.");
        JSONObject owned=new JSONObject(raw.toString());owned.remove("_secondary");owned.put("_cacheCollection",collectionId()).put("_cacheGeneration",leases.generation()).put("_onlineScope",scope).put("cachePriority",-1);owned.remove("_cacheFallback");if(revision.isEmpty()){owned.remove("mediaRevision");owned.remove("focusRegion");}
        Set<String> retain=new HashSet<>(Arrays.asList(id,keep));onlinePhotos.keySet().retainAll(retain);onlinePhotos.put(id,owned);cleanupObsolete();return owned;
    }
    private JSONObject current(String id){for(JSONObject photo:photos)if(id.equals(photo.optString("id")))return photo;return null;}
    private static String revision(JSONObject photo){String value=photo.optString("mediaRevision","");return PhotoIdentity.validRevision(value)?value:"";}
    private JSONObject displayPhoto(JSONObject photo){if(photo==null)return null;if(fileFor(photo).isFile())return photo;JSONObject old=photo.optJSONObject("_cacheFallback");return old!=null&&fileFor(old).isFile()?old:null;}
    private List<String> replacement(JSONObject photo,List<CachePolicy.Entry> cached,long physical,long incoming){
        JSONObject old=photo.optJSONObject("_cacheFallback");String replacing=old==null?"":fileFor(old).getName();
        return CachePolicy.replacement(cached,physical,budget,photo.optInt("cachePriority"),incoming,replacing);
    }
    synchronized List<JSONObject> work(long now){
        List<CachePolicy.Entry> cached=entries();long physical=promotedBytes();List<JSONObject> result=new ArrayList<>();
        for(JSONObject photo:photos){if(hiddenIds.contains(photo.optString("id")))continue;File file=fileFor(photo);if(!file.isFile()&&retryAfter.getOrDefault(file.getName(),0L)<=now
            &&replacement(photo,cached,physical,observedSizes.getOrDefault(file.getName(),1L))!=null)result.add(photo);}
        Collections.sort(result,(a,b)->Integer.compare(a.optInt("cachePriority"),b.optInt("cachePriority")));return result;
    }
    synchronized void failed(JSONObject photo,long now){retryAfter.put(fileFor(photo).getName(),now+30000);state="error";}
    String collectionId(){return manifest.optString("collectionId","legacy");}
    synchronized String generation(){return leases.generation();}
    private synchronized File fileFor(JSONObject photo){if(photo.optBoolean("_secondary",false)){File cached=secondary.file(photo);if(cached!=null)return cached;}String collection=photo.optString("_cacheCollection","legacy"),epoch=photo.optString("_cacheGeneration",""),id=photo.optString("id"),revision=revision(photo);String key=collection.length()+":"+collection+epoch.length()+":"+epoch+id.length()+":"+id+revision;File file=filePaths.get(key);if(file==null){file=new File(directory,PhotoIdentity.filename(collection,epoch,id,revision));if(filePaths.size()>=4096)filePaths.remove(filePaths.keySet().iterator().next());filePaths.put(key,file);}return file;}
    synchronized boolean contains(String id){return !hiddenIds.contains(id)&&(current(id)!=null||onlinePhotos.containsKey(id)||secondary.photo(id)!=null);}
    synchronized boolean visible(String id){return !hiddenIds.contains(id);}
    private JSONObject wanted(JSONObject photo){if(photo.optBoolean("_secondary",false))return secondary.photo(photo.optString("id"));JSONObject online=onlinePhotos.get(photo.optString("id"));return online!=null&&onlineScope().equals(photo.optString("_onlineScope"))&&revision(online).equals(revision(photo))?online:current(photo.optString("id"));}
    private boolean sameOwner(JSONObject photo){return leases.current(photo.optString("_cacheGeneration",""))&&collectionId().equals(photo.optString("_cacheCollection","legacy"));}
    private boolean owns(JSONObject photo){JSONObject wanted=wanted(photo);return sameOwner(photo)&&wanted!=null&&!hiddenIds.contains(photo.optString("id"))&&revision(wanted).equals(revision(photo));}
    synchronized boolean canDisplay(JSONObject photo){
        if(photo==null||!sameOwner(photo)||hiddenIds.contains(photo.optString("id")))return false;JSONObject wanted=wanted(photo);if(wanted==null)return false;
        if(revision(wanted).equals(revision(photo)))return true;
        JSONObject old=wanted.optJSONObject("_cacheFallback");return !fileFor(wanted).isFile()&&old!=null&&fileFor(old).equals(fileFor(photo));
    }
    synchronized boolean hasCurrent(JSONObject photo){return owns(photo)&&fileFor(photo).isFile();}
    synchronized boolean transferBusy(){return !staging.isEmpty();}
    static final class Progress {
        final String frame,collection,generation,state;final int eligible,playable,current,fallback,waitingRetry;
        Progress(String frame,String collection,String generation,String state,int eligible,int playable,int current,int fallback,int waitingRetry){this.frame=frame;this.collection=collection;this.generation=generation;this.state=state;this.eligible=eligible;this.playable=playable;this.current=current;this.fallback=fallback;this.waitingRetry=waitingRetry;}
    }
    /** Read only; called by the sync worker, never for every UI tick or received chunk. */
    synchronized Progress progress(){
        int eligible=0,current=0,fallback=0,retrying=0;
        for(JSONObject photo:photos){if(hiddenIds.contains(photo.optString("id")))continue;eligible++;File target=fileFor(photo);
            if(target.isFile())current++;else{if(displayPhoto(photo)!=null)fallback++;if(retryAfter.containsKey(target.getName()))retrying++;}}
        return new Progress(manifest.optString("frameId",""),collectionId(),leases.generation(),state,eligible,current+fallback,current,fallback,retrying);
    }
    synchronized long bytes(){return promotedBytes()+stagingBytes();}
    private long promotedBytes(){long total=0;File[] files=directory.listFiles();if(files!=null)for(File file:files)if(file.getName().endsWith(".photo")||file.getName().endsWith(".thumb"))total+=file.length();return total;}
    private long stagingBytes(){long total=0;File[] files=directory.listFiles();if(files!=null)for(File file:files)if(file.getName().endsWith(".part"))total+=file.length();return total;}
    private List<CachePolicy.Entry> entries(){List<CachePolicy.Entry> result=new ArrayList<>();for(JSONObject photo:photos){if(hiddenIds.contains(photo.optString("id")))continue;JSONObject shown=displayPhoto(photo);if(shown!=null){File file=fileFor(shown);result.add(new CachePolicy.Entry(file.getName(),photo.optInt("cachePriority"),file.length(),leases.pinned(file.getName())||CacheLiveFiles.pinned(file)));}}
        for(JSONObject photo:onlinePhotos.values()){File file=fileFor(photo);if(hiddenIds.contains(photo.optString("id"))||!file.isFile())continue;result.removeIf(entry->entry.key.equals(file.getName()));result.add(new CachePolicy.Entry(file.getName(),-1,file.length(),leases.pinned(file.getName())||CacheLiveFiles.pinned(file)));}
        List<File> thumbs=thumbnailFiles();for(int i=0;i<thumbs.size();i++){File file=thumbs.get(i);result.add(new CachePolicy.Entry(file.getName(),1000+i,file.length(),leases.pinned(file.getName())||CacheLiveFiles.pinned(file)));}return result;}
    private List<File> thumbnailFiles(){List<File> result=new ArrayList<>();for(Map.Entry<String,String> entry:thumbnailVersions.entrySet()){File file=thumbnailFile(entry.getKey(),entry.getValue(),leases.generation());if(file.isFile())result.add(file);}Collections.sort(result,(a,b)->Long.compare(b.lastModified(),a.lastModified()));return result;}
    private File thumbnailFile(String id,String revision,String epoch){return new File(directory,PhotoIdentity.filename(collectionId(),epoch,id,revision).replace(".photo",".thumb"));}
    private List<String> thumbnailVictims(long bytes){
        List<String> victims=CachePolicy.replacement(entries(),promotedBytes(),budget,1000,bytes);if(victims==null)return null;
        File[] files=directory.listFiles((parent,name)->name.endsWith(".thumb"));if(files==null||files.length<MAX_THUMBS)return victims;
        Arrays.sort(files,(a,b)->Long.compare(a.lastModified(),b.lastModified()));for(File file:files)if(!leases.pinned(file.getName())&&!CacheLiveFiles.pinned(file)){if(!victims.contains(file.getName()))victims.add(file.getName());return victims;}
        return null;
    }
    synchronized void setHidden(Set<String> hidden,Map<String,String> previews){if(!leases.active())return;hiddenIds=new HashSet<>(hidden);secondary.hide(hiddenIds);thumbnailVersions=new HashMap<>(previews);hiddenReady=true;maintain();}
    private void cleanupObsolete(){
        if(!leases.active())return;
        Set<String> allowed=new HashSet<>();for(JSONObject photo:photos){if(hiddenIds.contains(photo.optString("id")))continue;File target=fileFor(photo);allowed.add(target.getName());JSONObject old=photo.optJSONObject("_cacheFallback");if(!target.isFile()&&old!=null)allowed.add(fileFor(old).getName());}
        for(Map.Entry<String,String> entry:thumbnailVersions.entrySet())allowed.add(thumbnailFile(entry.getKey(),entry.getValue(),leases.generation()).getName());
        for(JSONObject photo:onlinePhotos.values())if(!hiddenIds.contains(photo.optString("id")))allowed.add(fileFor(photo).getName());
        File[] files=directory.listFiles();if(files!=null)for(File file:files)if((hiddenReady||!file.getName().endsWith(".thumb"))&&!allowed.contains(file.getName())&&!staging.contains(file.getName())&&!leases.pinned(file.getName())&&!CacheLiveFiles.pinned(file))file.delete();
        retryAfter.keySet().retainAll(allowed);observedSizes.keySet().retainAll(allowed);
    }
    synchronized void setBudget(long requested){if(!leases.active())return;requestedBudget=CachePolicy.budget(requested);maintain();}
    synchronized void retire(){leases.retire();}
    synchronized boolean active(){return leases.active();}
    private static final class Usage{final long retained,staging;Usage(long retained,long staging){this.retained=retained;this.staging=staging;}}
    private Usage maintain(){
        if(!leases.active())return new Usage(0,0);
        cleanupObsolete();
        List<File> thumbnails=thumbnailFiles();for(int i=MAX_THUMBS;i<thumbnails.size();i++){File file=thumbnails.get(i);if(!leases.pinned(file.getName())&&!CacheLiveFiles.pinned(file))file.delete();}
        long retained=promotedBytes(),parts=stagingBytes();
        secondary.trim(requestedBudget,retained+parts);
        for(String key:CachePolicy.trim(entries(),retained,requestedBudget,directory.getUsableSpace())){File file=new File(directory,key);long bytes=file.length();if(file.delete())retained=Math.max(0,retained-bytes);}
        // A reduction waits for any short-lived decode leases before becoming the applied budget.
        if(retained<=CachePolicy.retained(requestedBudget)&&retained+parts<=requestedBudget)budget=requestedBudget;
        if(directory.getUsableSpace()<FREE_RESERVE)state="storage-limited";
        else if(budget!=requestedBudget||retained>CachePolicy.retained(requestedBudget))state="budget-limited";
        return new Usage(retained,parts);
    }
    synchronized void beginCycle(){if(!leases.active())return;state=retryAfter.isEmpty()?"ready":"error";maintain();}
    synchronized int failureCount(){return cycleFailures;}
    synchronized boolean finishCycle(){
        if(!leases.active())return false;
        List<CachePolicy.Entry> cached=entries();long physical=promotedBytes();boolean pending=false,excluded=false;
        cycleFailures=0;
        for(JSONObject photo:photos){if(hiddenIds.contains(photo.optString("id")))continue;File file=fileFor(photo);if(file.isFile())continue;
            if(replacement(photo,cached,physical,observedSizes.getOrDefault(file.getName(),1L))==null){excluded=true;continue;}
            pending=true;if(retryAfter.containsKey(file.getName()))cycleFailures++;
        }
        CachePolicy.Outcome outcome=CachePolicy.outcome(cycleFailures>0,directory.getUsableSpace()<FREE_RESERVE||"storage-limited".equals(state),budget!=requestedBudget,pending,excluded);
        state=outcome.state;return outcome.complete;
    }
    final class DecodeLease implements AutoCloseable {
        final File file;private boolean closed;
        DecodeLease(File file){this.file=file;}
        @Override public void close(){synchronized(PhotoStore.this){if(closed)return;closed=true;leases.release(file.getName());CacheLiveFiles.release(file);maintain();}}
    }
    synchronized DecodeLease acquire(JSONObject photo){File file=fileFor(photo);if(!canDisplay(photo)||!file.isFile()||!leases.acquire(photo.optString("_cacheGeneration",""),file.getName()))return null;CacheLiveFiles.pin(file);return new DecodeLease(file);}
    synchronized void discard(JSONObject photo){if(photo.optBoolean("_secondary",false)){secondary.discard(photo);return;}File file=fileFor(photo);if(canDisplay(photo)&&!leases.pinned(file.getName())&&!CacheLiveFiles.pinned(file))file.delete();}
    private boolean thumbnailOwned(String id,String revision,String epoch,String collection){return leases.current(epoch)&&collectionId().equals(collection)&&hiddenIds.contains(id)&&thumbnailVersions.containsKey(id)&&revision.equals(thumbnailVersions.get(id));}
    synchronized DecodeLease thumbnail(String id,String revision){File file=thumbnailFile(id,revision,leases.generation());if(!thumbnailOwned(id,revision,leases.generation(),collectionId())||!file.isFile()||!leases.acquire(leases.generation(),file.getName()))return null;CacheLiveFiles.pin(file);file.setLastModified(System.currentTimeMillis());return new DecodeLease(file);}
    /** All hidden previews share photo accounting, one staging reservation and the same write floor. */
    boolean hiddenPreview(FrameClient client,String id,String revision,String url,Bitmap supplied)throws Exception{
        final String epoch,collection;final File target,partial;
        synchronized(this){
            epoch=leases.generation();collection=collectionId();if(!thumbnailOwned(id,revision,epoch,collection))return false;target=thumbnailFile(id,revision,epoch);if(target.isFile())return true;maintain();
            if(budget!=requestedBudget||promotedBytes()>CachePolicy.retained(budget)||promotedBytes()+stagingBytes()+MAX_PHOTO_BYTES>budget)return false;
            if(thumbnailVictims(MAX_THUMB_BYTES)==null)return false;
            partial=new File(directory,target.getName()+"."+UUID.randomUUID()+".part");if(!CacheLiveFiles.stage(directory,partial))return false;staging.add(partial.getName());
        }
        Bitmap decoded=null,small=null;
        try{
            if(supplied==null){
                if(client==null||url==null||!url.startsWith("/api/frame/hidden/")||(!revision.isEmpty()&&!PhotoIdentity.boundRevision(revision,url)))return false;
                client.download(url,partial,MAX_PHOTO_BYTES,true);
                BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeFile(partial.getPath(),options);
                if(options.outWidth<=0||options.outHeight<=0||(long)options.outWidth*options.outHeight>100000000L)throw new IOException("The hidden preview could not be decoded.");
                int sample=1;while(options.outWidth/sample>512||options.outHeight/sample>512)sample*=2;options.inJustDecodeBounds=false;options.inSampleSize=sample;options.inPreferredConfig=Bitmap.Config.RGB_565;
                decoded=BitmapFactory.decodeFile(partial.getPath(),options);if(decoded==null)throw new IOException("The hidden preview could not be decoded.");
            }
            Bitmap source=supplied==null?decoded:supplied;float scale=Math.min(1f,256f/Math.max(source.getWidth(),source.getHeight()));
            small=Bitmap.createScaledBitmap(source,Math.max(1,Math.round(source.getWidth()*scale)),Math.max(1,Math.round(source.getHeight()*scale)),true);
            ByteArrayOutputStream encoded=new ByteArrayOutputStream();if(!small.compress(Bitmap.CompressFormat.JPEG,82,encoded)||encoded.size()>MAX_THUMB_BYTES)throw new IOException("The hidden preview exceeds its size limit.");byte[] bytes=encoded.toByteArray();
            // Drop the full downloaded input before writing its small replacement into the same staging slot.
            if(partial.exists()&&!partial.delete())throw new IOException("The hidden preview could not be prepared.");
            synchronized(StorageGate.WRITER){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();StorageGate.require(directory,bytes.length);try(FileOutputStream out=new FileOutputStream(partial)){out.write(bytes);out.getFD().sync();}}
            synchronized(this){
                if(!thumbnailOwned(id,revision,epoch,collection))return false;List<String> victims=thumbnailVictims(partial.length());
                if(victims==null||budget!=requestedBudget||promotedBytes()+stagingBytes()>budget)return false;StorageGate.require(directory,0);
                if(!partial.renameTo(target))throw new IOException("The hidden preview could not be saved.");target.setLastModified(System.currentTimeMillis());for(String key:victims)new File(directory,key).delete();maintain();return true;
            }
        }finally{
            if(small!=null&&small!=supplied&&small!=decoded)small.recycle();if(decoded!=null)decoded.recycle();
            synchronized(this){staging.remove(partial.getName());CacheLiveFiles.releaseStage(directory,partial);if(partial.exists())partial.delete();maintain();}
        }
    }
    boolean fetch(FrameClient client,JSONObject photo)throws Exception{
        final File target,partial;
        synchronized(this){
            if(!owns(photo))return true;target=fileFor(photo);if(target.isFile())return true;Usage usage=maintain();
            if(!staging.isEmpty()){state="syncing";return false;}
            if(budget!=requestedBudget||usage.retained>CachePolicy.retained(budget)||usage.retained+usage.staging+MAX_PHOTO_BYTES>budget){state="budget-limited";return false;}
            if(!CachePolicy.canWrite(directory.getUsableSpace(),1)){state="storage-limited";return false;}
            if(replacement(photo,entries(),usage.retained,observedSizes.getOrDefault(target.getName(),1L))==null){state="budget-limited";return true;}
            partial=new File(directory,target.getName()+"."+UUID.randomUUID()+".part");if(!CacheLiveFiles.stage(directory,partial)){state="syncing";return false;}staging.add(partial.getName());
        }
        boolean secondaryHit=false;
        try{
            secondaryHit=secondary.restore(photo,partial);
            if(!secondaryHit)client.download(photo.getString("imageUrl"),partial,MAX_PHOTO_BYTES,true);
            BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeFile(partial.getPath(),options);
            if(options.outWidth<=0||options.outHeight<=0||(long)options.outWidth*options.outHeight>100000000L)throw new PhotoRejected("A photo could not be decoded safely.");
            int sample=1;while(options.outWidth/sample>2560||options.outHeight/sample>1600)sample*=2;options.inJustDecodeBounds=false;options.inSampleSize=sample;options.inPreferredConfig=Bitmap.Config.RGB_565;
            Bitmap verified=BitmapFactory.decodeFile(partial.getPath(),options);if(verified==null)throw new PhotoRejected("A photo could not be decoded safely.");verified.recycle();
            synchronized(this){
                if(!owns(photo))return true;observedSizes.put(target.getName(),partial.length());Usage usage=maintain();JSONObject wanted=wanted(photo);List<String> victims=replacement(wanted,entries(),usage.retained,partial.length());
                if(budget!=requestedBudget||usage.retained+usage.staging>budget){state="budget-limited";return false;}
                if(victims==null){state="budget-limited";return true;}
                StorageGate.require(directory,0);
                // Promotion must succeed before any replacement victim is removed. A crash here retains both verified photos within the total budget.
                if(!partial.renameTo(target))throw new IOException("The photo could not be saved.");
                for(String key:victims)new File(directory,key).delete();retryAfter.remove(target.getName());
                if(photo.has("_onlineScope")&&current(photo.optString("id"))==null)secondary.retain(photo,target,requestedBudget,promotedBytes()+stagingBytes());return true;
            }
        }catch(StorageGate.Full full){synchronized(this){state="storage-limited";}return false;}
        catch(Exception failure){if(secondaryHit)secondary.discard(photo);throw failure;}
        finally{synchronized(this){staging.remove(partial.getName());CacheLiveFiles.releaseStage(directory,partial);if(partial.exists())partial.delete();maintain();}}
    }
    synchronized void clearPhotos()throws IOException{
        if(!leases.active())throw new IOException("The photo cache owner has stopped.");
        secondary.clear();
        String next=UUID.randomUUID().toString();FrameConfig.writeAtomic(epochFile,next);leases.rotate(next);onlinePhotos.clear();retryAfter.clear();observedSizes.clear();
        List<JSONObject> rebound=new ArrayList<>();try{for(JSONObject photo:photos){JSONObject copy=new JSONObject(photo.toString());copy.put("_cacheGeneration",next);copy.remove("_cacheFallback");rebound.add(copy);}}catch(JSONException failure){throw new IOException("The photo cache could not be reset.");}
        photos=Collections.unmodifiableList(rebound);secondary.bind(collectionId(),next);cleanupObsolete();state="syncing";
    }
    synchronized void clear()throws IOException{
        clearPhotos();photos=Collections.emptyList();thumbnailVersions=Collections.emptyMap();hiddenIds=Collections.emptySet();manifest=new JSONObject();new AtomicFile(manifestFile).delete();
        if(manifestFile.exists()||new File(manifestFile.getPath()+".bak").exists())throw new IOException("The previous frame's photo manifest could not be cleared.");cleanupObsolete();
    }
    static final class Snapshot {
        final long total,available,photos,staging,budget,requested,secondaryBytes,secondaryAvailable;final int secondaryPhotos;final String state,secondaryState;
        Snapshot(long total,long available,long photos,long staging,long budget,long requested,String state,long secondaryBytes,long secondaryAvailable,int secondaryPhotos,String secondaryState){this.total=total;this.available=available;this.photos=photos;this.staging=staging;this.budget=budget;this.requested=requested;this.state=state;this.secondaryBytes=secondaryBytes;this.secondaryAvailable=secondaryAvailable;this.secondaryPhotos=secondaryPhotos;this.secondaryState=secondaryState;}
    }
    synchronized Snapshot snapshot(boolean syncing){long photo=promotedBytes(),part=stagingBytes(),free=directory.getUsableSpace(),total=directory.getTotalSpace();String report=state;
        if("ready".equals(report)&&syncing)report="syncing";return new Snapshot(total,free,photo,part,budget,requestedBudget,report,secondary.bytes(),secondary.available(requestedBudget,photo+part),secondary.count(),secondary.state(requestedBudget,photo+part));}
}
