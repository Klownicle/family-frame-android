package com.klownicle.familyframe;

import java.util.*;
import java.util.function.LongSupplier;

/** Observation only: bounded memory, fixed vocabulary and no photo/account identifiers in snapshots. */
final class SyncProgress {
    enum Action { IDLE, PREFERENCES, MANIFEST, PLANNING, DOWNLOADING, VERIFYING }
    enum Failure { TIMEOUT, AUTHORIZATION, HTTP, CONNECTION, STORAGE, OTHER }
    static final class Scope {
        final String frame,collection,generation;
        Scope(String frame,String collection,String generation){this.frame=frame;this.collection=collection;this.generation=generation;}
        boolean same(Scope other){return other!=null&&frame.equals(other.frame)&&collection.equals(other.collection)&&generation.equals(other.generation);}
    }
    static final class Counts {
        final int eligible,playable,current,fallback,waitingRetry;final String state;
        Counts(int eligible,int playable,int current,int fallback,int waitingRetry,String state){
            this.eligible=Math.max(0,eligible);this.playable=Math.max(0,Math.min(this.eligible,playable));this.current=Math.max(0,Math.min(this.playable,current));
            this.fallback=Math.max(0,Math.min(this.playable-this.current,fallback));this.waitingRetry=Math.max(0,Math.min(this.eligible-this.current,waitingRetry));
            this.state=Arrays.asList("ready","syncing","budget-limited","storage-limited","error").contains(state)?state:"unknown";
        }
    }
    static final class Entry {final long wallTime;final String text;Entry(long time,String text){wallTime=time;this.text=text;}}
    static final class Snapshot {
        final boolean running,planned,transferActive;final String action,cacheState;
        final int eligible,playable,current,fallback,waitingRetry,downloaded,notRetained,failures;
        final long receivedBytes,activeMillis;final List<Entry> entries;
        Snapshot(SyncProgress p,long now){
            running=p.running;planned=p.planned;transferActive=p.transferActive;action=p.actionText();cacheState=p.counts.state;
            eligible=p.counts.eligible;playable=p.counts.playable;current=p.counts.current;fallback=p.counts.fallback;waitingRetry=p.counts.waitingRetry;
            downloaded=p.downloaded;notRetained=p.notRetained;failures=p.failures;receivedBytes=p.receivedBytes;activeMillis=p.activeMillis+(p.transferActive?Math.max(0,now-p.transferStart):0);
            List<Entry> copy=new ArrayList<>(p.entries);Collections.reverse(copy);entries=Collections.unmodifiableList(copy);
        }
    }
    private final LongSupplier monotonic,wall;private final int maximumEntries,maximumBytes;
    private final ArrayDeque<Entry> entries=new ArrayDeque<>();private int logBytes;
    private long serial,receivedBytes,activeMillis,transferStart;private Scope scope;
    private int downloaded,notRetained,failures;private boolean running,planned,transferActive,closed,passError;
    private Action action=Action.IDLE;private Counts counts=new Counts(0,0,0,0,0,"unknown");
    SyncProgress(){this(()->System.nanoTime()/1000000L,System::currentTimeMillis,100,32*1024);}
    SyncProgress(LongSupplier monotonic,LongSupplier wall,int maxEntries,int maxBytes){this.monotonic=monotonic;this.wall=wall;maximumEntries=Math.max(1,Math.min(100,maxEntries));maximumBytes=Math.max(64,Math.min(32*1024,maxBytes));}
    synchronized long begin(Scope next,Counts initial){
        if(closed)return -1;
        if(scope!=null&&!scope.same(next))clearLog();scope=next;counts=initial;serial++;running=true;planned=false;transferActive=false;passError=false;
        downloaded=notRetained=failures=0;receivedBytes=activeMillis=0;action=Action.PREFERENCES;log("Checking local photo preferences");return serial;
    }
    private boolean valid(long pass){return !closed&&running&&pass==serial;}
    private boolean valid(long pass,Scope expected){return valid(pass)&&scope!=null&&scope.same(expected);}
    synchronized void phase(long pass,Action next){if(!valid(pass))return;action=next;if(next==Action.MANIFEST)log("Checking shared photo list");}
    synchronized void plan(long pass,Scope next,Counts sample){if(!valid(pass))return;if(scope!=null&&!scope.same(next))clearLog();scope=next;counts=sample;planned=true;action=Action.PLANNING;log("Saved "+sample.playable+" of "+sample.eligible+" selected photos");}
    synchronized void cache(long pass,Scope expected,Counts sample){if(valid(pass,expected))counts=sample;}
    synchronized void transferStart(long pass,Scope expected){if(!valid(pass,expected)||transferActive)return;transferActive=true;transferStart=monotonic.getAsLong();action=Action.DOWNLOADING;}
    synchronized void received(long pass,Scope expected,int bytes){if(valid(pass,expected)&&transferActive&&bytes>0)receivedBytes+=bytes;}
    synchronized void transferEnd(long pass,Scope expected){if(!valid(pass,expected)||!transferActive)return;activeMillis+=Math.max(0,monotonic.getAsLong()-transferStart);transferActive=false;action=Action.VERIFYING;}
    synchronized void saved(long pass,Scope expected){if(!valid(pass,expected))return;downloaded++;log("Verified photo saved; "+downloaded+" this pass");action=Action.PLANNING;}
    synchronized void deferred(long pass,Scope expected){if(!valid(pass,expected))return;notRetained++;log("Photo deferred by cache policy");action=Action.PLANNING;}
    synchronized void replaced(long pass,Scope expected){if(!valid(pass,expected))return;log("Failed photo skipped; replacement requested");action=Action.PLANNING;}
    synchronized void failure(long pass,Scope expected,Failure kind,int http,boolean photo){
        if(!valid(pass,expected))return;passError=true;if(photo)failures++;
        String detail=kind==Failure.TIMEOUT?"request timed out":kind==Failure.AUTHORIZATION?"authorization needs attention":kind==Failure.HTTP?"server response":kind==Failure.CONNECTION?"connection unavailable":kind==Failure.STORAGE?"storage unavailable":"request could not complete";
        log((photo?"Photo retry: ":"Sync retry: ")+detail+(http>=100&&http<=599?" (HTTP "+http+")":""));
    }
    synchronized void finish(long pass,Scope expected,Counts sample){if(!valid(pass,expected))return;transferEnd(pass,expected);counts=sample;running=false;action=Action.IDLE;log(actionText()+"; "+sample.playable+" of "+sample.eligible+" saved");}
    synchronized void cancel(long pass){if(!valid(pass))return;running=false;transferActive=false;action=Action.IDLE;log("Sync pass interrupted; retry remains scheduled");}
    synchronized void invalidate(){serial++;running=false;planned=false;transferActive=false;scope=null;counts=new Counts(0,0,0,0,0,"unknown");receivedBytes=activeMillis=0;downloaded=notRetained=failures=0;passError=false;clearLog();}
    synchronized void close(){invalidate();closed=true;}
    synchronized void clearLog(){entries.clear();logBytes=0;}
    synchronized Snapshot snapshot(){return new Snapshot(this,monotonic.getAsLong());}
    synchronized int logBytes(){return logBytes;}
    private void log(String text){
        // All callers construct ASCII fixed phrases plus bounded numeric counters, never transport strings.
        int bytes=text.length()*2+80;if(bytes>maximumBytes)return;
        while(!entries.isEmpty()&&(entries.size()>=maximumEntries||logBytes+bytes>maximumBytes)){Entry old=entries.removeFirst();logBytes-=old.text.length()*2+80;}
        entries.addLast(new Entry(wall.getAsLong(),text));logBytes+=bytes;
    }
    private String actionText(){
        if(running){switch(action){case PREFERENCES:return "Checking local photo preferences";case MANIFEST:return "Checking shared photos";case PLANNING:return "Preparing photos for offline playback";case DOWNLOADING:return "Downloading a photo";case VERIFYING:return "Verifying downloaded photo";default:return "Syncing photos";}}
        if(passError||"error".equals(counts.state))return "Retrying after a sync problem";
        if("budget-limited".equals(counts.state))return "Ready within the photo cache limit";
        if("storage-limited".equals(counts.state))return "Waiting for available storage";
        if("syncing".equals(counts.state))return "More photos queued for the next pass";
        return "ready".equals(counts.state)?"Selected photos are up to date":"Waiting for the next sync";
    }
}
