package com.klownicle.familyframe;
import java.util.*;

/** Mix matching dates with the retained library; small matching sets get less repetition. */
final class DayPlayback {
    static int weight(int desired,int matching,int other){
        if(matching<=0)return 0;if(other<=0)return 100;
        return Math.min(Math.max(0,Math.min(100,desired)),Math.min(100,matching*10));
    }
    static int next(Random random,boolean[] matching,int current,int desired){
        if(matching.length==0)return -1;
        int count=0;for(boolean value:matching)if(value)count++;
        boolean chooseDay=random.nextInt(100)<weight(desired,count,matching.length-count);
        List<Integer> selected=new ArrayList<>(),fallback=new ArrayList<>();
        for(int i=0;i<matching.length;i++)if(i!=current){if(matching[i]==chooseDay)selected.add(i);else fallback.add(i);}
        if(selected.isEmpty())selected=fallback;
        return selected.isEmpty()?0:selected.get(random.nextInt(selected.size()));
    }
}
