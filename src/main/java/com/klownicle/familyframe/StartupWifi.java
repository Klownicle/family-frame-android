package com.klownicle.familyframe;

/** One cold-process Wi-Fi decision. Association is deliberately independent of Internet validation. */
final class StartupWifi {
    enum Association { UNKNOWN, DISCONNECTED, ASSOCIATED }
    enum Action { NONE, SHOW, DISMISS }
    private final long started;
    private boolean decided,visible,offline;
    private long deadline;
    StartupWifi(long now){started=now;}
    Action poll(Association association,long now,boolean busy){
        if(association==Association.ASSOCIATED){offline=false;if(visible){visible=false;decided=true;return Action.DISMISS;}if(!decided)decided=true;return Action.NONE;}
        if(decided||now-started<8000||busy)return Action.NONE;
        decided=true;
        if(association!=Association.DISCONNECTED)return Action.NONE;
        visible=true;deadline=now+15000;return Action.SHOW;
    }
    boolean finished(){return decided&&!visible;}
    boolean offlineChosen(){return offline;}
    int secondsLeft(long now){return visible?(int)Math.max(0,(deadline-now+999)/1000):0;}
    boolean expire(long now){if(!visible||now<deadline)return false;visible=false;offline=true;return true;}
    boolean connect(long now){if(!visible||now>=deadline){expire(now);return false;}visible=false;offline=false;return true;}
    void dismiss(){if(visible){visible=false;offline=true;}}
    void engage(){decided=true;visible=false;offline=false;}
}
