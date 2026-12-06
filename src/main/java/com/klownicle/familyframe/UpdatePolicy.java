package com.klownicle.familyframe;

/** A stale or malformed assignment must not advertise an update after installation. */
final class UpdatePolicy {
    static boolean newer(int installed,Object offered){
        if(installed<=0||!(offered instanceof Integer||offered instanceof Long))return false;
        long candidate=((Number)offered).longValue();
        return candidate>installed&&candidate<=Integer.MAX_VALUE;
    }
    private UpdatePolicy(){}
}
