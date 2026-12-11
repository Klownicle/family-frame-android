package com.klownicle.familyframe;

import java.util.ArrayDeque;

/** Avoid one broken preview pinning an otherwise filled primary selection forever.
 * Outages/auth/storage failures never drive replacement. Bound churn if many server
 * previews fail at once; successful old cached bytes are not deleted to make room. */
final class PhotoFailurePolicy {
    private final ArrayDeque<Long> replacements=new ArrayDeque<>();
    static boolean assetFailure(Exception failure){
        if(failure instanceof PhotoRejected)return true;
        if(!(failure instanceof FrameClient.HttpFailure))return false;
        int status=((FrameClient.HttpFailure)failure).status;
        return status==404||status==410||status==413||status==415||status==422||status==502;
    }
    synchronized boolean reserve(Exception failure,int eligible,int ready,boolean primary,long now){
        if(!primary||!assetFailure(failure)||ready<1||ready>=eligible||eligible-ready>3)return false;
        while(!replacements.isEmpty()&&(now<replacements.peekFirst()||now-replacements.peekFirst()>=15*60*1000L))replacements.removeFirst();
        if(replacements.size()>=3)return false;
        replacements.addLast(now);return true;
    }
}
