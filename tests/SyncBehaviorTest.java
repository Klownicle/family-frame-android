package com.klownicle.familyframe;

import java.util.*;

/** Deterministic virtual-clock tests. No sleeps, Android calls, or network access. */
public final class SyncBehaviorTest {
    private static int passed;
    private static void expect(boolean value,String message){if(!value)throw new AssertionError(message);passed++;}
    public static void main(String[] args){
        FakeScheduler clock=new FakeScheduler();int[] runs={0};CoalescingSync sync=new CoalescingSync(clock,()->runs[0]++,2000);
        for(int i=0;i<100;i++)sync.request(750);
        clock.until(749);expect(runs[0]==0,"Debounce did not wait for a usable connection");
        clock.until(750);expect(runs[0]==1,"Connection burst created duplicate syncs");
        sync.request(0);sync.request(0);clock.until(2749);expect(runs[0]==1,"Minimum gap was bypassed");
        clock.until(2750);expect(runs[0]==2,"Pending sync was lost");
        sync.close();sync.request(0);clock.until(10000);expect(runs[0]==2,"Closed activity still scheduled syncs");

        FakeScheduler slowClock=new FakeScheduler();int[] slowRuns={0};CoalescingSync[] owner=new CoalescingSync[1];
        owner[0]=new CoalescingSync(slowClock,()->{
            slowRuns[0]++;
            if(slowRuns[0]==1){for(int i=0;i<100;i++)owner[0].request(0);slowClock.now+=500;}
        },2000);
        owner[0].request(0);slowClock.until(0);expect(slowRuns[0]==1,"Concurrent requests overlapped active work");
        slowClock.until(2499);expect(slowRuns[0]==1,"In-flight follow-up ignored minimum gap");
        slowClock.until(2500);expect(slowRuns[0]==2,"Events during active request did not retain exactly one follow-up");
        slowClock.until(20000);expect(slowRuns[0]==2,"Coalesced events caused a retry storm");

        FakeScheduler raceClock=new FakeScheduler();int[] raceRuns={0};CoalescingSync race=new CoalescingSync(raceClock,()->raceRuns[0]++,2000);
        race.request(1000);FakeScheduler.Job stale=raceClock.jobs.peek();race.request(0);raceClock.until(0);stale.task.run();
        expect(raceRuns[0]==1,"A canceled timer raced the replacement timer");

        NewPhotoQueue photos=new NewPhotoQueue(12);photos.seed("a",Arrays.asList("old"),true);
        photos.manifest("a",Arrays.asList("old","new"));
        expect(photos.take("a",new HashSet<>(Arrays.asList("old")),"old")==null,"An undownloaded photo displaced playback");
        photos.manifest("a",Arrays.asList("old","new"));photos.downloaded("a","new");
        expect("new".equals(photos.take("a",new HashSet<>(Arrays.asList("old","new")),"old")),"New download was left to random selection");
        photos.downloaded("a","new");expect(photos.size()==0,"Repeat sync requeued an already delivered addition");
        photos.manifest("a",Arrays.asList("old","new","revoked"));photos.downloaded("a","revoked");photos.manifest("a",Arrays.asList("old","new"));
        expect(photos.size()==0,"Revoked photo remained in the priority queue");
        photos.manifest("a",Arrays.asList("old","new","pending"));photos.downloaded("a","pending");photos.manifest("b",Arrays.asList("old","pending"));photos.downloaded("a","pending");
        expect(photos.size()==0,"An old collection queued a photo under the new source");
        List<String> many=new ArrayList<>();many.add("old");many.add("pending");for(int i=0;i<1000;i++)many.add("fresh-"+i);
        photos.manifest("b",many);for(int i=0;i<1000;i++)photos.downloaded("b","fresh-"+i);
        expect(photos.size()==12,"Priority queue grew without a bound");
        expect("fresh-988".equals(photos.take("b",new HashSet<>(many),"old")),"Newest bounded arrivals were not retained in order");
        NewPhotoQueue initial=new NewPhotoQueue(12);initial.seed("legacy",Collections.emptyList(),false);initial.manifest("a",Arrays.asList("seed"));initial.downloaded("a","seed");
        expect(initial.size()==0,"Initial bulk cache was mistaken for a later addition");
        initial.manifest("a",Arrays.asList("seed","later"));initial.downloaded("a","later");
        expect(initial.take("a",new HashSet<>(Arrays.asList("seed","later")),"later")==null,"Already displayed current photo was repeated");
        System.out.println("Passed "+passed+" reconnection and new-photo priority assertions using a virtual clock.");
    }
    private static final class FakeScheduler implements CoalescingSync.Scheduler {
        long now,sequence;
        final PriorityQueue<Job> jobs=new PriorityQueue<>((a,b)->a.due==b.due?Long.compare(a.sequence,b.sequence):Long.compare(a.due,b.due));
        public long now(){return now;}
        public CoalescingSync.Cancellation schedule(Runnable task,long delay){Job job=new Job(now+delay,sequence++,task);jobs.add(job);return ()->job.cancelled=true;}
        void until(long target){while(!jobs.isEmpty()&&jobs.peek().due<=target){Job job=jobs.remove();now=Math.max(now,job.due);if(!job.cancelled)job.task.run();}now=Math.max(now,target);}
        static final class Job {final long due,sequence;final Runnable task;boolean cancelled;Job(long due,long sequence,Runnable task){this.due=due;this.sequence=sequence;this.task=task;}}
    }
}
