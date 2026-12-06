package com.klownicle.familyframe;

import java.util.*;

/** Accessed under PhotoStore's lock; stale generation owners never acquire new-file rights. */
final class CacheLeases {
    private String generation;
    private boolean active=true;
    private final Map<String,Integer> readers=new HashMap<>();
    CacheLeases(String generation){this.generation=generation;}
    String generation(){return generation;}
    boolean current(String expected){return active&&generation.equals(expected);}
    boolean active(){return active;}
    void retire(){active=false;}
    void rotate(String next){generation=next;}
    boolean acquire(String expected,String key){if(!current(expected))return false;readers.put(key,readers.getOrDefault(key,0)+1);return true;}
    void release(String key){int count=readers.getOrDefault(key,0);if(count<=1)readers.remove(key);else readers.put(key,count-1);}
    boolean pinned(String key){return readers.getOrDefault(key,0)>0;}
    static boolean valid(String generation){return generation!=null&&(generation.isEmpty()||generation.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"));}
}
