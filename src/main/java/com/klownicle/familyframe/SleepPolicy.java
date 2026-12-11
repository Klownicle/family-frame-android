package com.klownicle.familyframe;

import java.time.*;

/** Calendar sleep, monotonic temporary wake, and bounded root-helper lease. */
final class SleepPolicy {
    static final int[] WAKE_MINUTES={1,2,5,10,15,30};
    static final long LEASE_MILLIS=8000;
    static int wakeMinutes(int value){for(int allowed:WAKE_MINUTES)if(value==allowed)return value;return 1;}
    static long wakeUntil(long elapsed,int minutes){return elapsed+wakeMinutes(minutes)*60000L;}
    static long touchWakeUntil(boolean scheduled,long elapsed,int minutes,long previous){return scheduled?wakeUntil(elapsed,minutes):previous;}
    static boolean scheduled(String start,String end,String zone,long wallTime){
        try{LocalTime a=LocalTime.parse(start),b=LocalTime.parse(end),now=Instant.ofEpochMilli(wallTime).atZone(ZoneId.of(zone)).toLocalTime();if(a.equals(b))return false;return a.isBefore(b)?!now.isBefore(a)&&now.isBefore(b):!now.isBefore(a)||now.isBefore(b);}catch(Exception invalid){return false;}
    }
    static boolean asleep(boolean scheduled,boolean interactive,long elapsed,long wakeUntil){return scheduled&&interactive&&elapsed>=wakeUntil;}
    static final class Lease {
        private long deadline;private boolean off;
        boolean command(String value,long now){if(!"sleep".equals(value)&&!"wake".equals(value))throw new IllegalArgumentException();off="sleep".equals(value);deadline=now+LEASE_MILLIS;return off;}
        boolean expired(long now){return now>=deadline;}
    }
    private SleepPolicy(){}
}
