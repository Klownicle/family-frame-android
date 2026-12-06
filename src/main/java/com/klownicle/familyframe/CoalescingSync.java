package com.klownicle.familyframe;

/** One active sync, one retained follow-up, and a bounded rate for noisy connection callbacks. */
final class CoalescingSync {
    interface Cancellation { void cancel(); }
    interface Scheduler { long now(); Cancellation schedule(Runnable task,long delayMillis); }
    private final Scheduler scheduler;
    private final Runnable action;
    private final long minimumGap;
    private boolean running,pending,closed;
    private long pendingAt=Long.MAX_VALUE,lastFinished=Long.MIN_VALUE,scheduledAt=Long.MAX_VALUE,version;
    private Cancellation scheduled;

    CoalescingSync(Scheduler scheduler,Runnable action,long minimumGap){this.scheduler=scheduler;this.action=action;this.minimumGap=minimumGap;}
    synchronized void request(long delayMillis){
        if(closed)return;
        pending=true;pendingAt=Math.min(pendingAt,scheduler.now()+Math.max(0,delayMillis));
        if(!running)schedulePending();
    }
    private void schedulePending(){
        long now=scheduler.now(),due=Math.max(pendingAt,lastFinished==Long.MIN_VALUE?now:lastFinished+minimumGap);
        if(scheduled!=null&&scheduledAt<=due)return;
        if(scheduled!=null)scheduled.cancel();
        long ticket=++version;scheduledAt=due;
        scheduled=scheduler.schedule(()->dispatch(ticket),Math.max(0,due-now));
    }
    private void dispatch(long ticket){
        synchronized(this){
            if(closed||ticket!=version)return;
            scheduled=null;scheduledAt=Long.MAX_VALUE;running=true;pending=false;pendingAt=Long.MAX_VALUE;
        }
        try{action.run();}
        finally{synchronized(this){running=false;lastFinished=scheduler.now();if(pending&&!closed)schedulePending();}}
    }
    synchronized void close(){closed=true;pending=false;version++;if(scheduled!=null)scheduled.cancel();scheduled=null;}
}
