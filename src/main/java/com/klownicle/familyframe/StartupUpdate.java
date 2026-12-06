package com.klownicle.familyframe;

/** UI-thread policy: one fresh-manifest decision per cold launch. Timeouts never select Install. */
final class StartupUpdate {
    private boolean decided,offered,finished;
    private long deadline;
    static boolean enabled(Boolean saved){return saved==null||saved;}
    boolean offer(boolean enabled,boolean busy,int installed,Object candidate,long now){
        if(decided)return false;
        if(!enabled){decided=true;return false;}
        if(busy)return false;
        decided=true;
        if(!UpdatePolicy.newer(installed,candidate))return false;
        offered=true;deadline=now+15000;return true;
    }
    int secondsLeft(long now){return offered&&!finished?(int)Math.max(0,(deadline-now+999)/1000):0;}
    boolean expire(long now){if(!offered||finished||now<deadline)return false;finished=true;return true;}
    boolean install(long now){if(!offered||finished||now>=deadline){if(offered)finished=true;return false;}finished=true;return true;}
    void dismiss(){finished=true;}
}
