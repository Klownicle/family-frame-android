package com.klownicle.familyframe;
import java.util.*;
public final class PlaybackChoiceTest {
    public static void main(String[] args){
        Random random=new Random(773);
        if(PlaybackChoice.next(random,0,-1,true,1)!=-1||PlaybackChoice.next(random,1,0,true,1)!=0)throw new AssertionError("Empty/single playable photo");
        Set<Integer> initial=new HashSet<>(),seen=new HashSet<>();int current=0;boolean nonSequential=false;
        for(int i=0;i<2000;i++){
            initial.add(PlaybackChoice.next(random,50,-1,true,1));
            int next=PlaybackChoice.next(random,50,current,true,1);
            if(next<0||next>=50||next==current)throw new AssertionError("Immediate repeat or invalid choice");
            if(next!=(current+1)%50)nonSequential=true;seen.add(next);current=next;
        }
        if(initial.size()!=50||seen.size()!=50||!nonSequential)throw new AssertionError("Initial or subsequent choices follow a fixed order");
        if(PlaybackChoice.next(random,5,2,false,1)!=3||PlaybackChoice.next(random,5,2,false,-1)!=1)throw new AssertionError("Optional chronological navigation changed");
        System.out.println("Passed 5 random playback policy groups including 2000 draws and no immediate repeats.");
    }
}
