package com.klownicle.familyframe;

import java.util.*;

/** Byte/rank decisions only; playback order never enters retention planning. */
final class CachePolicy {
    static final long MIB=1024L*1024,MIN_BUDGET=64*MIB,MAX_BUDGET=16384*MIB,DEFAULT_BUDGET=512*MIB,STAGING=12*MIB,FREE_FLOOR=1024*MIB;
    static long budget(long value){return Math.max(MIN_BUDGET,Math.min(MAX_BUDGET,value));}
    static long retained(long selected){return budget(selected)-STAGING;}
    static boolean canWrite(long available,long bytes){return bytes>=0&&available>=FREE_FLOOR&&bytes<=available-FREE_FLOOR;}
    static final class Outcome {final String state;final boolean complete;Outcome(String state,boolean complete){this.state=state;this.complete=complete;}}
    static Outcome outcome(boolean errors,boolean storageBlocked,boolean pendingBudget,boolean pendingWork,boolean excluded){
        if(errors)return new Outcome("error",false);if(storageBlocked)return new Outcome("storage-limited",false);
        if(pendingBudget)return new Outcome("budget-limited",false);if(pendingWork)return new Outcome("syncing",false);
        return new Outcome(excluded?"budget-limited":"ready",true);
    }
    static final class Entry {
        final String key;final int priority;final long bytes;final boolean pinned;
        Entry(String key,int priority,long bytes,boolean pinned){this.key=key;this.priority=priority;this.bytes=Math.max(0,bytes);this.pinned=pinned;}
    }
    private static List<Entry> worstFirst(List<Entry> entries){List<Entry> sorted=new ArrayList<>(entries);Collections.sort(sorted,(a,b)->{int rank=Integer.compare(b.priority,a.priority);return rank!=0?rank:b.key.compareTo(a.key);});return sorted;}
    /** null means a lower-ranked candidate must not displace higher-ranked/pinned offline photos. */
    static List<String> replacement(List<Entry> entries,long physicalBytes,long selected,int priority,long incomingBytes){
        return replacement(entries,physicalBytes,selected,priority,incomingBytes,"");
    }
    static List<String> replacement(List<Entry> entries,long physicalBytes,long selected,int priority,long incomingBytes,String replacing){
        long cap=retained(selected);if(incomingBytes<=0||incomingBytes>STAGING||incomingBytes>cap)return null;
        long need=Math.max(0,physicalBytes+incomingBytes-cap);List<String> remove=new ArrayList<>();
        // A verified edit replaces its own prior revision before unrelated lower-priority photos.
        for(Entry entry:entries)if(!entry.pinned&&entry.key.equals(replacing)){remove.add(entry.key);need-=entry.bytes;break;}
        if(need<=0)return remove;
        long reclaimable=0;for(Entry entry:entries)if(!entry.pinned&&entry.priority>priority&&!remove.contains(entry.key))reclaimable+=entry.bytes;
        if(reclaimable<need)return null;
        for(Entry entry:worstFirst(entries)){if(need<=0)break;if(!entry.pinned&&entry.priority>priority&&!remove.contains(entry.key)){remove.add(entry.key);need-=entry.bytes;}}
        return need<=0?remove:null;
    }
    static List<String> trim(List<Entry> entries,long physicalBytes,long selected,long available){
        long need=Math.max(Math.max(0,physicalBytes-retained(selected)),Math.max(0,FREE_FLOOR-available));List<String> remove=new ArrayList<>();
        for(Entry entry:worstFirst(entries)){if(need<=0)break;if(!entry.pinned){remove.add(entry.key);need-=entry.bytes;}}
        return remove;
    }
}
