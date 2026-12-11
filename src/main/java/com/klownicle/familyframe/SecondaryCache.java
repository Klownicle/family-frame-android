package com.klownicle.familyframe;

import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Verified previews and their last authorized metadata, scoped to one collection/generation. */
final class SecondaryCache {
    private static final int MAX_METADATA=8192;
    private final File directory,scopeFile;private final java.util.function.LongSupplier free;
    private final LinkedHashMap<String,Long> files=new LinkedHashMap<>();
    private final LinkedHashMap<String,JSONObject> metadata=new LinkedHashMap<>();
    private final Map<String,String> photoKeys=new HashMap<>();
    private final Set<String> pendingRemoval=new HashSet<>();
    private String scope="";private long bytes,blocked,lastCheck;private int cursor;
    SecondaryCache(File root){this(root,null);}
    SecondaryCache(File root,java.util.function.LongSupplier free){
        directory=new File(root,"photos-secondary");directory.mkdirs();this.free=free==null?()->directory.getUsableSpace():free;scopeFile=new File(directory,"scope");
        try{scope=FrameConfig.read(new FileInputStream(scopeFile),256).trim();}catch(Exception ignored){}
        File[] disk=directory.listFiles();if(disk!=null)for(File f:disk)if(valid(f.getName())&&f.isFile()){
            String key=f.getName();try{JSONObject photo=project(new JSONObject(FrameConfig.read(new AtomicFile(metadataFile(key)).openRead(),MAX_METADATA)));if(photo!=null&&key.equals(key(photo))){metadata.put(key,photo);String prior=photoKeys.get(photo.optString("id"));if(prior==null||f.lastModified()>=new File(directory,prior).lastModified())photoKeys.put(photo.optString("id"),key);}}catch(Exception ignored){}refresh(key);
        }
        if(disk!=null)for(File f:disk)if(f.getName().endsWith(".part")||f.getName().endsWith(".json.new")||f.getName().endsWith(".photo.json")&&!files.containsKey(f.getName().substring(0,f.getName().length()-5)))f.delete();
    }
    static long workingRoom(long primaryBudget,long primaryUsed){return Math.max(CachePolicy.STAGING,Math.min(2*CachePolicy.STAGING,Math.max(0,primaryBudget-primaryUsed)));}
    static long room(long free,long primaryBudget,long primaryUsed){return Math.max(0,free-CachePolicy.FREE_FLOOR-workingRoom(primaryBudget,primaryUsed));}
    private static boolean valid(String key){return key.matches("[A-Za-z0-9_-]{1,80}\\.(?:[a-f0-9]{64}|legacy)\\.photo");}
    static String key(JSONObject photo){String id=photo.optString("id"),revision=photo.optString("mediaRevision");String key=id+"."+(PhotoIdentity.validRevision(revision)?revision:"legacy")+".photo";return valid(key)?key:"";}
    private File metadataFile(String key){return new File(directory,key+".json");}
    private static JSONObject project(JSONObject raw){try{
        if(key(raw).isEmpty()||!raw.optString("sourceId").matches("[A-Za-z0-9_-]{1,80}"))return null;
        JSONObject result=new JSONObject();for(String field:new String[]{"id","sourceId","sourceName","albumName","takenAt","mediaRevision","focusRegion"})if(raw.has(field))result.put(field,raw.get(field));
        if(!PhotoIdentity.validRevision(result.optString("mediaRevision"))){result.remove("mediaRevision");result.remove("focusRegion");}
        return result.toString().getBytes(StandardCharsets.UTF_8).length<=MAX_METADATA?result:null;
    }catch(Exception ignored){return null;}}
    private void refresh(String key){Long old=files.remove(key);if(old!=null)bytes=Math.max(0,bytes-old);File photo=new File(directory,key);if(photo.isFile()){long size=photo.length()+metadataFile(key).length();files.put(key,size);bytes+=size;}}
    private void saveMetadata(String key,JSONObject raw,long budget,long used){JSONObject photo=project(raw);if(photo==null)return;JSONObject previous=metadata.get(key);try{
        if(previous!=null&&!photo.has("focusRegion")&&previous.has("focusRegion"))photo.put("focusRegion",previous.get("focusRegion"));
        String json=photo.toString();if(previous!=null&&project(previous).toString().equals(json))return;
        synchronized(StorageGate.WRITER){long size=json.getBytes(StandardCharsets.UTF_8).length;if(size>room(free.getAsLong(),budget,used))return;StorageGate.require(directory,size+workingRoom(budget,used));FrameConfig.writeAtomic(metadataFile(key),json);metadata.put(key,photo);photoKeys.put(photo.optString("id"),key);pendingRemoval.remove(key);refresh(key);}
    }catch(Exception ignored){}}
    synchronized void bind(String collection,String generation)throws IOException{String next=PhotoIdentity.hash(collection+"\0"+generation);if(next.equals(scope))return;clear();FrameConfig.writeAtomic(scopeFile,next);scope=next;}
    synchronized void clear()throws IOException{File[] disk=directory.listFiles();if(disk!=null)for(File f:disk)if(f.isFile()&&!f.delete())throw new IOException("Secondary cache could not be cleared.");files.clear();metadata.clear();photoKeys.clear();pendingRemoval.clear();bytes=blocked=lastCheck=0;cursor=0;scope="";}
    synchronized boolean has(JSONObject photo){String key=key(photo);return !key.isEmpty()&&files.containsKey(key)&&new File(directory,key).isFile();}
    synchronized File file(JSONObject photo){String key=key(photo);return key.isEmpty()?null:new File(directory,key);}
    synchronized List<JSONObject> photos(){List<JSONObject> result=new ArrayList<>();for(String key:photoKeys.values()){JSONObject photo=metadata.get(key);if(photo!=null)result.add(photo);}return result;}
    synchronized JSONObject photo(String id){JSONObject photo=metadata.get(photoKeys.get(id));return photo!=null&&has(photo)?photo:null;}
    private boolean remove(String key){
        if(!valid(key))return false;metadata.remove(key);photoKeys.remove(key.substring(0,key.indexOf('.')),key);new AtomicFile(metadataFile(key)).delete();File f=new File(directory,key);
        if(CacheLiveFiles.pinned(f)){pendingRemoval.add(key);refresh(key);return false;}
        if(!f.exists()||f.delete()){Long size=files.remove(key);if(size!=null)bytes=Math.max(0,bytes-size);pendingRemoval.remove(key);return true;}refresh(key);return false;
    }
    synchronized void hide(Set<String> ids){if(ids.isEmpty())return;for(String key:new ArrayList<>(files.keySet()))if(ids.contains(key.substring(0,key.indexOf('.'))))remove(key);}
    synchronized void trim(long primaryBudget,long primaryUsed){
        for(String key:new ArrayList<>(pendingRemoval))remove(key);
        long needed=CachePolicy.FREE_FLOOR+workingRoom(primaryBudget,primaryUsed);if(free.getAsLong()>=needed)return;
        for(String key:new ArrayList<>(files.keySet())){remove(key);if(free.getAsLong()>=needed)break;}
    }
    synchronized void retain(JSONObject photo,File verified,long primaryBudget,long primaryUsed){
        String key=key(photo);if(key.isEmpty()||!verified.isFile())return;
        if(has(photo)){saveMetadata(key,photo,primaryBudget,primaryUsed);return;}
        long length=verified.length();if(length<=0||length>PhotoStore.MAX_PHOTO_BYTES)return;JSONObject projected=project(photo);long metadataSize=projected==null?0:projected.toString().getBytes(StandardCharsets.UTF_8).length,required=length+metadataSize;
        synchronized(StorageGate.WRITER){trim(primaryBudget,primaryUsed);if(required>room(free.getAsLong(),primaryBudget,primaryUsed)){blocked=required;return;}
            File target=new File(directory,key),part=new File(directory,key+".part");try{copy(verified,part,workingRoom(primaryBudget,primaryUsed)+metadataSize);if(!part.renameTo(target))throw new IOException();refresh(key);saveMetadata(key,photo,primaryBudget,primaryUsed);if(projected!=null&&!metadata.containsKey(key)){remove(key);return;}blocked=0;
                for(String old:new ArrayList<>(files.keySet()))if(!old.equals(key)&&old.startsWith(photo.optString("id")+"."))remove(old);
            }catch(IOException ignored){}finally{if(part.exists())part.delete();}}
    }
    synchronized void discard(JSONObject photo){remove(key(photo));}
    synchronized boolean restore(JSONObject photo,File target)throws IOException{String key=key(photo);if(!has(photo))return false;File source=new File(directory,key);synchronized(StorageGate.WRITER){try{copy(source,target,0);return true;}catch(IOException failure){if(target.exists())target.delete();remove(key);throw failure;}}}
    private static void copy(File source,File target,long headroom)throws IOException{StorageGate.require(target.getParentFile(),source.length()+headroom);try(InputStream in=new FileInputStream(source);FileOutputStream out=new FileOutputStream(target)){byte[] buffer=new byte[32768];int n;while((n=in.read(buffer))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();StorageGate.require(target.getParentFile(),n+headroom);out.write(buffer,0,n);}out.getFD().sync();}}
    synchronized String ids(){long now=System.nanoTime();if(lastCheck!=0&&now-lastCheck<60000000000L)return "";lastCheck=now;Set<String> unique=new LinkedHashSet<>();for(String key:files.keySet())unique.add(key.substring(0,key.indexOf('.')));List<String> ids=new ArrayList<>(unique);if(ids.isEmpty())return "";StringBuilder result=new StringBuilder();int count=Math.min(48,ids.size());for(int i=0;i<count;i++){if(i>0)result.append(',');result.append(ids.get((cursor+i)%ids.size()));}cursor=(cursor+count)%ids.size();return result.toString();}
    synchronized void checked(JSONObject playback,long budget,long used){
        if(playback==null||!playback.has("secondaryCheckedIds"))return;JSONArray checked=playback.optJSONArray("secondaryCheckedIds"),retained=playback.optJSONArray("secondaryRetained");if(checked==null)return;
        Set<String> wanted=new HashSet<>(),ids=new HashSet<>();for(int i=0;i<checked.length();i++)ids.add(checked.optString(i));
        if(retained!=null)for(int i=0;i<retained.length();i++){JSONObject photo=retained.optJSONObject(i);if(photo!=null){String key=key(photo);wanted.add(key);if(has(photo))saveMetadata(key,photo,budget,used);}}
        for(String key:new ArrayList<>(files.keySet()))if(ids.contains(key.substring(0,key.indexOf('.')))&&!wanted.contains(key))remove(key);
    }
    synchronized long bytes(){return bytes;}synchronized int count(){return files.size();}
    synchronized long available(long budget,long used){return room(free.getAsLong(),budget,used);}
    synchronized String state(long budget,long used){return available(budget,used)<Math.max(1,blocked)?"full":"growing";}
}
