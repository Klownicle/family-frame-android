package com.klownicle.familyframe;
import java.util.Random;

/** Independent random choices among currently playable photos; exclude only an immediate repeat. */
final class PlaybackChoice {
    static int next(Random random,int count,int current,boolean shuffle,int direction){
        if(count<=0)return -1;
        if(shuffle&&direction>0&&count>1){int index=random.nextInt(current<0?count:count-1);return current>=0&&index>=current?index+1:index;}
        return current<0?0:(current+direction+count)%count;
    }
}
