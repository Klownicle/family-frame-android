package com.klownicle.familyframe;

import java.util.*;

public final class CachePolicyTest {
    private static int checks;
    private static final long M=CachePolicy.MIB,FLOOR=CachePolicy.FREE_FLOOR;
    private static void check(boolean condition,String name){checks++;if(!condition)throw new AssertionError(name);}
    private static CachePolicy.Entry entry(String id,int priority,long mib,boolean pinned){return new CachePolicy.Entry(id,priority,mib*M,pinned);}
    public static void main(String[] args){
        check(CachePolicy.budget(0)==64*M,"Minimum budget bounded");check(CachePolicy.budget(Long.MAX_VALUE)==16384*M,"Maximum budget bounded");
        check(CachePolicy.retained(512*M)==500*M,"Default total budget reserves one12MiB staging slot");check(CachePolicy.retained(64*M)==52*M,"Minimum retains52MiB with full staging reserve");
        check(!CachePolicy.canWrite(FLOOR-1,0),"No writes when already below1GiB");check(CachePolicy.canWrite(FLOOR,0),"No-growth operation at floor allowed");
        check(!CachePolicy.canWrite(FLOOR,1),"Single byte cannot cross floor");check(CachePolicy.canWrite(FLOOR+32768,32768),"Chunk ending exactly on floor allowed");check(!CachePolicy.canWrite(FLOOR+32767,32768),"Chunk exceeding floor refused");check(!CachePolicy.canWrite(Long.MAX_VALUE,-1),"Negative reservation rejected");
        List<CachePolicy.Entry> cache=Arrays.asList(entry("newer",1,20,false),entry("middle",2,20,false),entry("oldest",3,10,false));
        List<String> victims=CachePolicy.replacement(cache,50*M,64*M,0,8*M);
        check(victims.equals(Arrays.asList("oldest")),"Verified newest replacement evicts worst first");
        check(50*M+8*M<=64*M,"Old verified photos plus incoming staging stay within selected total before promotion");
        check(50*M+8*M-10*M<=CachePolicy.retained(64*M),"Victim removal restores full staging headroom");
        check(CachePolicy.replacement(cache,50*M,64*M,4,8*M)==null,"Older candidate cannot churn newer retained photos");
        check(CachePolicy.replacement(cache,50*M,64*M,4,M).isEmpty(),"Older candidate can fill genuinely unused retained capacity");
        check(CachePolicy.replacement(cache,50*M,64*M,5,3*M)==null,"Observed3MiB candidate cannot displace higher ranked50MiB cache");
        check(CachePolicy.replacement(cache,50*M,64*M,6,M).isEmpty(),"Later1MiB candidate still fits when earlier3MiB candidate does not");
        check(CachePolicy.outcome(false,false,false,false,true).complete,"Bounded healthy convergence advances last-sync even with policy-excluded candidates");
        check(!CachePolicy.outcome(false,false,false,true,false).complete,"Deadline-pending work cannot claim completed sync");
        check(!CachePolicy.outcome(true,false,false,false,false).complete&&"error".equals(CachePolicy.outcome(true,false,false,false,false).state),"Retry cooldown retains error/incomplete status");
        check(!CachePolicy.outcome(false,true,false,false,false).complete,"Space blockage cannot claim completed sync");
        check(CachePolicy.replacement(cache,50*M,64*M,0,13*M)==null,"Oversized staging photo never enters plan");check(CachePolicy.replacement(cache,50*M,64*M,0,0)==null,"Empty candidate rejected");
        List<CachePolicy.Entry> pinned=Arrays.asList(entry("newer",1,20,false),entry("middle",2,20,true),entry("oldest",3,10,true));
        check(CachePolicy.replacement(pinned,50*M,64*M,1,8*M)==null,"Decoder pins and higher/equal rank cannot be sacrificed");
        List<String> shrink=CachePolicy.trim(cache,50*M,64*M,FLOOR-9*M);check(shrink.equals(Arrays.asList("oldest")),"Space pressure prunes lowest rank to restore floor");
        check(CachePolicy.trim(cache,50*M,64*M,FLOOR).isEmpty(),"Healthy fitting cache is retained");
        check(CachePolicy.trim(pinned,50*M,64*M,FLOOR-9*M).equals(Arrays.asList("newer")),"Emergency floor still respects active decoder pins");
        List<CachePolicy.Entry> large=Arrays.asList(entry("best",0,30,false),entry("next",1,20,false),entry("worst",2,20,false));
        check(CachePolicy.trim(large,70*M,64*M,FLOOR+100*M).equals(Arrays.asList("worst")),"Budget reduction respects retained plus staging limit");
        check(CachePolicy.replacement(cache,60*M,64*M,0,12*M).equals(Arrays.asList("oldest","middle")),"Physical bytes outside candidate set still count toward replacement need");
        String old="11111111-1111-1111-1111-111111111111",next="22222222-2222-2222-2222-222222222222";
        CacheLeases leases=new CacheLeases(old);check(leases.acquire(old,"old-file"),"Current decode obtains lease");check(leases.acquire(old,"old-file"),"Multiple readers tracked");
        leases.rotate(next);check(!leases.current(old)&&leases.current(next),"Cache clear invalidates in-flight old generation");
        check(!leases.acquire(old,"old-file"),"Stale decode cannot reopen after clear");check(leases.pinned("old-file"),"Existing old read remains pinned through clear");
        leases.release("old-file");check(leases.pinned("old-file"),"One reader cannot release another's pin");leases.release("old-file");check(!leases.pinned("old-file"),"Final reader permits deferred physical deletion");
        check(leases.acquire(next,"new-file"),"New generation reads proceed independently");
        leases.retire();check(!leases.active()&&!leases.current(next)&&!leases.acquire(next,"later-file"),"Destroyed Activity owner cannot acquire or promote after a new store exists");
        leases.release("new-file");check(!leases.pinned("new-file")&&!leases.active(),"Late old decoder release cannot reactivate cleanup rights");
        CacheLeases replacementOwner=new CacheLeases(next);check(replacementOwner.acquire(next,"new-file")&&!leases.current(next),"Replacement owner independent from retired same-generation worker");
        check(CacheLeases.valid(old)&&!CacheLeases.valid("../../other")&&!CacheLeases.valid(null),"Only valid epoch marker syntax accepted");
        check(!PhotoIdentity.filename("collection",old,"asset").equals(PhotoIdentity.filename("collection",next,"asset")),"Clearing cannot reuse old-generation bytes with same photo ID");
        check(!PhotoIdentity.filename("collection#"+old,"asset").equals(PhotoIdentity.filename("collection",old,"asset")),"Epoch tuple cannot alias a legacy collection string");
        check(PhotoIdentity.filename("collection","","asset").equals(PhotoIdentity.filename("collection","asset")),"Upgrade preserves same-generation legacy cache");
        java.io.File directory=new java.io.File(System.getProperty("java.io.tmpdir"),"family-frame-registry-test"),oldPartial=new java.io.File(directory,"old-uuid.part"),newPartial=new java.io.File(directory,"new-uuid.part"),oldPhoto=new java.io.File(directory,"old.photo");
        CacheLiveFiles.pin(oldPhoto);check(CacheLiveFiles.pinned(oldPhoto),"New store cleanup sees old owner's live decoder pin");
        check(CacheLiveFiles.stage(directory,oldPartial)&&CacheLiveFiles.pinned(oldPartial),"Old owner photo-stage reservation is process-visible");
        check(!CacheLiveFiles.stage(directory,newPartial),"Replacement Activity cannot reserve a second simultaneous photo stage");
        CacheLiveFiles.releaseStage(directory,newPartial);check(CacheLiveFiles.pinned(oldPartial),"Late unrelated cleanup cannot release another owner's stage");
        CacheLiveFiles.releaseStage(directory,oldPartial);check(!CacheLiveFiles.pinned(oldPartial)&&CacheLiveFiles.stage(directory,newPartial),"New owner can stage once old IO has actually finished");
        CacheLiveFiles.release(oldPhoto);check(!CacheLiveFiles.pinned(oldPhoto),"Final old decoder release makes obsolete file sweepable");CacheLiveFiles.releaseStage(directory,newPartial);
        System.out.println("Cache budget/priority/floor/lease assertions passed: "+checks);
    }
}
