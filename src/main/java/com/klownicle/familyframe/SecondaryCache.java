package com.klownicle.familyframe;

import java.io.*;
import java.util.*;
import org.json.*;

/** Opportunistic verified preview copies. Never an offline selection or an authorization source. */
final class SecondaryCache {
    private final File directory,scopeFile;private final java.util.function.LongSupplier free;
    private final LinkedHashMap<String,Long> files=new LinkedHashMap<>();
    private String scope="";private long bytes,blocked,lastCheck;private int cursor;
    SecondaryCache(File root){this(root,null);}
    SecondaryCache(File root,java.util.function.LongSupplier free){directory=new File(root,"photos-secondary");directory.mkdirs();this.free=free==null?()->directory.getUsableSpace():free;scopeFile=new File(directory,"scope");try{scope=FrameConfig.read(new FileInputStream(scopeFile),256).trim();}catch(Exception ignored){}
        File[] disk=directory.listFiles();if(disk!=null)for(File f:disk){if(valid(f.getName())&&f.isFile()){files.put(f.getName(),f.length());bytes+=f.length();}else if(f.getName().endsWith(".part"))f.delete();}}
    static long workingRoom(long primaryBudget,long primaryUsed){return Math.max(CachePolicy.STAGING,Math.min(2*CachePolicy.STAGING,Math.max(0,primaryBudget-primaryUsed)));}
    static long room(long free,long primaryBudget,long primaryUsed){long headroom=workingRoom(primaryBudget,primaryUsed);return Math.max(0,free-CachePolicy.FREE_FLOOR-headroom);}
    private static boolean valid(String key){return key.matches("[A-Za-z0-9_-]{1,80}\\.(?:[a-f0-9]{64}|legacy)\\.photo");}
    static String key(JSONObject photo){String id=photo.optString("id"),revision=photo.optString("mediaRevision");String key=id+"."+(PhotoIdentity.validRevision(revision)?revision:"legacy")+".photo";return valid(key)?key:"";}
    synchronized void bind(String collection,String generation)throws IOException{String next=PhotoIdentity.hash(collection+"\0"+generation);if(next.equals(scope))return;clear();FrameConfig.writeAtomic(scopeFile,next);scope=next;}
    synchronized void clear()throws IOException{File[] disk=directory.listFiles();if(disk!=null)for(File f:disk)if(f.isFile()&&!f.delete())throw new IOException("Secondary cache could not be cleared.");files.clear();bytes=blocked=lastCheck=0;cursor=0;scope="";}
    synchronized boolean has(JSONObject photo){String key=key(photo);return !key.isEmpty()&&files.containsKey(key)&&new File(directory,key).isFile();}
    private void forget(String key){Long size=files.remove(key);if(size!=null)bytes=Math.max(0,bytes-size);}
    private boolean remove(String key){File f=new File(directory,key);if(!f.exists()||f.delete()){forget(key);return true;}return false;}
    synchronized void hide(Set<String> ids){if(ids.isEmpty())return;for(String key:new ArrayList<>(files.keySet()))if(ids.contains(key.substring(0,key.indexOf('.'))))remove(key);}
    synchronized void trim(long primaryBudget,long primaryUsed){long needed=CachePolicy.FREE_FLOOR+workingRoom(primaryBudget,primaryUsed);if(free.getAsLong()>=needed)return;
        // Emergency reserve reclamation only; a normally full cache does not rotate old copies.
        for(String key:new ArrayList<>(files.keySet())){remove(key);if(free.getAsLong()>=needed)break;}}
    synchronized void retain(JSONObject photo,File verified,long primaryBudget,long primaryUsed){String key=key(photo);if(key.isEmpty()||has(photo)||!verified.isFile())return;
        long length=verified.length();if(length<=0||length>PhotoStore.MAX_PHOTO_BYTES)return;
        synchronized(StorageGate.WRITER){trim(primaryBudget,primaryUsed);if(length>room(free.getAsLong(),primaryBudget,primaryUsed)){blocked=length;return;}
            File target=new File(directory,key),part=new File(directory,key+".part");try{copy(verified,part,workingRoom(primaryBudget,primaryUsed));if(!part.renameTo(target))throw new IOException();files.put(key,length);bytes+=length;blocked=0;}catch(IOException ignored){}finally{if(part.exists())part.delete();}}
    }
    synchronized void discard(JSONObject photo){remove(key(photo));}
    synchronized boolean restore(JSONObject photo,File target)throws IOException{String key=key(photo);if(!has(photo))return false;File source=new File(directory,key);synchronized(StorageGate.WRITER){try{copy(source,target,0);return true;}catch(IOException failure){if(target.exists())target.delete();remove(key);throw failure;}}}
    private static void copy(File source,File target,long headroom)throws IOException{StorageGate.require(target.getParentFile(),source.length()+headroom);try(InputStream in=new FileInputStream(source);FileOutputStream out=new FileOutputStream(target)){byte[] buffer=new byte[32768];int n;while((n=in.read(buffer))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();StorageGate.require(target.getParentFile(),n+headroom);out.write(buffer,0,n);}out.getFD().sync();}}
    synchronized String ids(){long now=System.nanoTime();if(lastCheck!=0&&now-lastCheck<60000000000L)return "";lastCheck=now;Set<String> unique=new LinkedHashSet<>();for(String key:files.keySet())unique.add(key.substring(0,key.indexOf('.')));List<String> ids=new ArrayList<>(unique);if(ids.isEmpty())return "";StringBuilder result=new StringBuilder();int count=Math.min(48,ids.size());for(int i=0;i<count;i++){if(i>0)result.append(',');result.append(ids.get((cursor+i)%ids.size()));}cursor=(cursor+count)%ids.size();return result.toString();}
    synchronized void checked(JSONObject playback){if(playback==null||!playback.has("secondaryCheckedIds"))return;JSONArray checked=playback.optJSONArray("secondaryCheckedIds"),retained=playback.optJSONArray("secondaryRetained");if(checked==null)return;Set<String> wanted=new HashSet<>(),ids=new HashSet<>();for(int i=0;i<checked.length();i++)ids.add(checked.optString(i));if(retained!=null)for(int i=0;i<retained.length();i++){JSONObject photo=retained.optJSONObject(i);if(photo!=null)wanted.add(key(photo));}
        for(String key:new ArrayList<>(files.keySet()))if(ids.contains(key.substring(0,key.indexOf('.')))&&!wanted.contains(key))remove(key);}
    synchronized long bytes(){return bytes;}synchronized int count(){return files.size();}
    synchronized long available(long budget,long used){return room(free.getAsLong(),budget,used);}
    synchronized String state(long budget,long used){return available(budget,used)<Math.max(1,blocked)?"full":"growing";}
}
