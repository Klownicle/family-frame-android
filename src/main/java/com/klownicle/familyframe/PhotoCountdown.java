package com.klownicle.familyframe;

/** Read-only presentation of the existing playback clock; never schedules a photo change. */
final class PhotoCountdown {
    private boolean photo,paused;private long deadline,duration;private float frozen;
    void rendered(long now,long playbackDeadline,boolean pause){photo=true;deadline=Math.max(now,playbackDeadline);duration=Math.max(1,deadline-now);paused=pause;frozen=pause||deadline>now?1f:0f;}
    void pause(long now){if(photo&&!paused){frozen=fraction(now);paused=true;}}
    void resetDeadline(long now,long playbackDeadline,boolean pause){if(photo&&!pause)rendered(now,playbackDeadline,false);}
    float fraction(long now){if(!photo)return 0;if(paused)return frozen;return Math.max(0f,Math.min(1f,(float)(deadline-now)/duration));}
    boolean animating(long now){return photo&&!paused&&fraction(now)>0;}
    boolean hasPhoto(){return photo;}
    void clear(){photo=false;paused=false;frozen=0;}
}
