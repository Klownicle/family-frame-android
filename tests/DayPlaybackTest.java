package com.klownicle.familyframe;
import java.util.*;
public class DayPlaybackTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        check(DayPlayback.weight(50,1,499)==10);check(DayPlayback.weight(50,2,499)==20);check(DayPlayback.weight(50,5,499)==50);check(DayPlayback.weight(50,0,500)==0);check(DayPlayback.weight(50,4,0)==100);check(DayPlayback.weight(0,1,500)==0);
        boolean[] pool=new boolean[500];pool[0]=true;Random random=new Random(478);int current=-1,today=0;
        for(int i=0;i<20000;i++){int next=DayPlayback.next(random,pool,current,50);check(next!=current);if(next==0)today++;current=next;}
        // Excluding an immediately preceding lone match lowers its realized share slightly.
        check(today>1500&&today<2200);
        for(int i=0;i<100;i++)check(DayPlayback.next(random,pool,-1,0)!=0);
        check(DayPlayback.next(random,new boolean[]{true},0,50)==0);check(DayPlayback.next(random,new boolean[0],-1,50)==-1);
        System.out.println("Passed adaptive On This Day weights,20000 mixed draws and no-immediate-repeat checks.");
    }
}
