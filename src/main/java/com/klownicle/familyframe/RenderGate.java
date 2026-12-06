package com.klownicle.familyframe;
import java.util.*;

/** UI-thread fence: a confirmation freezes the displayed photo, including pending selection history. */
final class RenderGate {
    private long sequence;private String origin;private List<String> previous,forward;
    long next(){return ++sequence;}
    boolean current(long request){return request==sequence;}
    void begin(String rendered,Deque<String> previous,Deque<String> forward){if(origin==null){origin=rendered;this.previous=new ArrayList<>(previous);this.forward=new ArrayList<>(forward);}}
    void commit(){origin=null;previous=null;forward=null;}
    void freeze(String rendered,Deque<String> prior,Deque<String> next){
        sequence++;if(origin!=null&&origin.equals(rendered)){prior.clear();prior.addAll(previous);next.clear();next.addAll(forward);}commit();
    }
}
