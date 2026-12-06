package com.klownicle.familyframe;

public final class SyncProgressTest {
    private static int checks;private static void check(boolean value,String name){checks++;if(!value)throw new AssertionError(name);}
    private static long time;
    private static SyncProgress.Counts counts(int total,int latest,int fallback,String state){return new SyncProgress.Counts(total,latest+fallback,latest,fallback,0,state);}
    public static void main(String[] args){
        SyncProgress log=new SyncProgress(()->time,()->1700000000000L+time,100,32768);
        SyncProgress.Scope a=new SyncProgress.Scope("private-frame","private-source","private-generation"),b=new SyncProgress.Scope("private-frame","new-private-source","new-private-generation");
        check(!log.snapshot().running&&!log.snapshot().planned&&log.snapshot().entries.isEmpty(),"New temporary log has no invented sync");
        long pass=log.begin(a,counts(500,20,3,"ready"));
        check(log.snapshot().running&&!log.snapshot().planned&&log.snapshot().playable==23,"Cached count survives planning but new target is not yet claimed");
        check(log.snapshot().downloaded==0&&log.snapshot().receivedBytes==0&&!log.snapshot().transferActive,"Already cached photos are not new downloads or zero-speed failures");
        log.phase(pass,SyncProgress.Action.MANIFEST);check(log.snapshot().action.equals("Checking shared photos"),"Metadata action is separate from photo download");
        log.plan(pass,a,counts(499,20,3,"syncing"));
        check(log.snapshot().eligible==499&&log.snapshot().current==20&&log.snapshot().fallback==3,"Local hidden exclusion and previous-revision fallback remain explicit");
        time=1000;log.transferStart(pass,a);time=1100;log.received(pass,a,32768);
        check(log.snapshot().transferActive&&log.snapshot().receivedBytes==32768&&log.snapshot().activeMillis==100,"Live chunk count is visible without a completed save");
        check(log.snapshot().downloaded==0,"HTTP bytes cannot claim verified cache promotion");
        time=6100;check(log.snapshot().activeMillis==5100,"Network waiting time is included in active average");
        log.transferEnd(pass,a);time=20000;
        check(!log.snapshot().transferActive&&log.snapshot().activeMillis==5100,"Verification and idle time do not inflate transfer duration");
        log.failure(pass,a,SyncProgress.Failure.OTHER,0,true);
        check(log.snapshot().failures==1&&log.snapshot().downloaded==0&&log.snapshot().receivedBytes==32768,"Corrupt or failed received payload counts bytes and error but never a save");
        time=30000;log.transferStart(pass,a);time=30100;log.received(pass,a,1000);log.transferEnd(pass,a);log.saved(pass,a);
        log.cache(pass,a,counts(499,21,3,"syncing"));
        check(log.snapshot().downloaded==1&&log.snapshot().playable==24,"Only explicit post-promotion observation increments verified saves");
        check(log.snapshot().receivedBytes==33768&&log.snapshot().activeMillis==5200,"Retry bytes/time accumulate while idle backoff is excluded");
        log.deferred(pass,a);check(log.snapshot().notRetained==1&&log.snapshot().downloaded==1,"Cache exclusion or temporary blockage is not a completed download");
        log.finish(pass,a,counts(499,21,3,"budget-limited"));
        check(!log.snapshot().running&&log.snapshot().eligible==499&&log.snapshot().playable==24,"A bounded pass never pretends the entire candidate set was saved");
        check(log.snapshot().action.contains("Retrying"),"A pass with an observed failure cannot claim all-ready");
        long next=log.begin(a,counts(499,21,3,"budget-limited"));log.plan(next,a,counts(499,21,3,"budget-limited"));log.finish(next,a,counts(499,21,3,"budget-limited"));
        check(log.snapshot().action.equals("Ready within the photo cache limit"),"Healthy budget convergence is distinguished from network failure");
        next=log.begin(a,counts(499,21,3,"storage-limited"));log.plan(next,a,counts(499,21,3,"storage-limited"));log.finish(next,a,counts(499,21,3,"storage-limited"));
        check(log.snapshot().action.equals("Waiting for available storage"),"Free-space safeguard gets a distinct status");
        next=log.begin(a,counts(499,21,3,"syncing"));log.plan(next,b,counts(2,0,0,"syncing"));log.received(next,a,999);log.saved(next,a);log.cache(next,a,counts(499,400,3,"ready"));
        check(log.snapshot().eligible==2&&log.snapshot().downloaded==0&&log.snapshot().receivedBytes==0,"Old source/cache generation cannot overwrite new plan");
        StringBuilder text=new StringBuilder();for(SyncProgress.Entry e:log.snapshot().entries)text.append(e.text);
        check(!text.toString().contains("private")&&!text.toString().contains("http"),"Scope identifiers never enter public log entries");
        log.invalidate();log.saved(next,b);log.transferStart(next,b);log.received(next,b,100);
        check(!log.snapshot().planned&&!log.snapshot().running&&log.snapshot().receivedBytes==0&&log.snapshot().entries.isEmpty(),"Clear or reenrollment invalidates late callbacks");
        next=log.begin(b,counts(2,1,0,"ready"));log.plan(next,b,counts(2,1,0,"ready"));log.failure(next,b,SyncProgress.Failure.AUTHORIZATION,403,false);
        check(log.snapshot().failures==0&&log.snapshot().entries.get(0).text.contains("HTTP 403"),"Manifest error category is safe and not counted as a photo error");
        check(log.snapshot().entries.get(0).wallTime==1700000000000L+time,"Entries have bounded nonpersonal timestamps");
        log.clearLog();check(log.snapshot().entries.isEmpty()&&log.snapshot().running&&log.snapshot().playable==1,"Clear log changes no counters or active sync");
        for(int i=0;i<300;i++)log.failure(next,b,SyncProgress.Failure.TIMEOUT,0,true);
        check(log.snapshot().entries.size()==100&&log.logBytes()<=32768,"Repeated failures cannot exceed count or byte cap");
        boolean immutable=false;try{log.snapshot().entries.clear();}catch(UnsupportedOperationException expected){immutable=true;}check(immutable,"UI cannot mutate the ring log");
        SyncProgress small=new SyncProgress(()->time,()->time,100,400);long smallPass=small.begin(a,counts(1,0,0,"syncing"));for(int i=0;i<30;i++)small.failure(smallPass,a,SyncProgress.Failure.AUTHORIZATION,403,true);
        check(small.snapshot().entries.size()<100&&small.logBytes()<=400,"Byte cap independently evicts before count cap");
        SyncProgress.Snapshot frozen=log.snapshot();log.close();log.received(next,b,1000);log.saved(next,b);check(!log.snapshot().running&&log.snapshot().receivedBytes==0&&frozen.failures==300,"Destroyed observer rejects late work and prior snapshot stays immutable");
        check(log.begin(a,counts(1,0,0,"ready"))==-1,"Closed activity cannot restart observation");
        System.out.println("Sync progress / bounded activity assertions passed: "+checks);
    }
}
