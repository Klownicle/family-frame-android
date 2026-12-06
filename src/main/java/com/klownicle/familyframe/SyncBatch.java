package com.klownicle.familyframe;

/** Fair, bounded traversal: a slow or failing early photo cannot monopolize every pass. */
final class SyncBatch {
    private final int size;
    private final long deadline;
    private int cursor, remaining;
    SyncBatch(int size,int startCursor,long now,long budgetMillis) {
        this.size=Math.max(0,size);remaining=this.size;
        cursor=this.size==0?0:Math.floorMod(startCursor,this.size);deadline=now+budgetMillis;
    }
    int next(long now) {
        if(remaining==0||now>=deadline)return -1;
        int result=cursor;cursor=(cursor+1)%size;remaining--;return result;
    }
    int cursor(){return cursor;}
}
