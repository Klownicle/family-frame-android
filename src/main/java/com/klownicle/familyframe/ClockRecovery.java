package com.klownicle.familyframe;

/** A saved successful sample is a lower bound, never a claim of current time. */
final class ClockRecovery {
    static long bootstrap(long current,long saved){
        return ClockPolicy.allowed(saved)&&current<saved-120000L?saved:0;
    }
    static boolean due(long elapsed,long attempted){return attempted==0||elapsed-attempted>=30000L;}
}
