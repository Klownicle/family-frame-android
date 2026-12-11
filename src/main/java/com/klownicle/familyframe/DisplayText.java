package com.klownicle.familyframe;

import java.util.Locale;

/** Presentation-only formatting, independent of cache and network policy. */
final class DisplayText {
    static int[] durationChoices(int current){
        java.util.TreeSet<Integer> choices=new java.util.TreeSet<>(java.util.Arrays.asList(5,10,15,30,60,300));
        if(current>=5&&current<=3600)choices.add(current);
        int[] values=new int[choices.size()];int at=0;for(int value:choices)values[at++]=value;return values;
    }
    static String duration(int seconds){return seconds%60==0?(seconds/60)+((seconds==60)?" minute":" minutes"):seconds+" seconds";}
    static String exactBudget(long value){return value%1048576==0?String.format(Locale.US,"%,d MB",value/1048576):String.format(Locale.US,"%,d bytes (custom)",value);}
    static boolean coherentStorage(long total,long free,long photo,long staging){return total>0&&free>=0&&photo>=0&&staging>=0&&free<=total&&photo<=total-free&&staging<=total-free-photo;}
    static boolean coherentStorage(long total,long free,long photo,long staging,long secondary){return coherentStorage(total,free,photo,staging)&&secondary>=0&&secondary<=total-free-photo-staging;}
    static String album(String value){return value==null||value.trim().isEmpty()||"null".equalsIgnoreCase(value.trim())?"Camera":value.trim();}
    static String bytes(long value){long safe=Math.max(0,value);return safe>=1024L*1024*1024?String.format(Locale.US,"%.1f GB",safe/1073741824d):String.format(Locale.US,"%.0f MB",safe/1048576d);}
    static int percent(long used,long total){if(total<=0)return 0;return (int)Math.max(0,Math.min(100,100d*Math.max(0,used)/total));}
    static String ipv4(int littleEndian){return (littleEndian&255)+"."+((littleEndian>>>8)&255)+"."+((littleEndian>>>16)&255)+"."+((littleEndian>>>24)&255);}
}
