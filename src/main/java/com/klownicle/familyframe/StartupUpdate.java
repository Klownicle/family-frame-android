package com.klownicle.familyframe;

/** Persistent notice: one decision per version per process. Newer versions re-prompt. */
final class StartupUpdate {
    private int seenVersion;
    private boolean pending;
    static boolean enabled(Boolean saved){return saved==null||saved;}
    boolean offer(boolean enabled,boolean busy,int installed,Object candidate,long now){
        if(!enabled||busy)return false;
        if(!UpdatePolicy.newer(installed,candidate))return false;
        int version=(Integer)candidate;if(version<=seenVersion)return false;seenVersion=version;pending=true;return true;
    }
    boolean pending(Object version){return pending&&version instanceof Integer&&(Integer)version==seenVersion;}
    boolean install(long now){if(!pending)return false;pending=false;return true;}
    void dismiss(){pending=false;}
}
