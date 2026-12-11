package com.klownicle.familyframe;

import java.io.IOException;
import java.net.SocketTimeoutException;

public final class PhotoFailurePolicyTest {
    static int checks;
    static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    static Exception http(int status){return new FrameClient.HttpFailure(status,"Synthetic HTTP failure");}
    public static void main(String[] args){
        for(int status:new int[]{404,410,413,415,422,502})check(new PhotoFailurePolicy().reserve(http(status),500,499,true,0),"An isolated unusable HTTP preview can be replaced: "+status);
        check(new PhotoFailurePolicy().reserve(new PhotoRejected("invalid image"),500,499,true,0),"Decode/format/size rejection can replace an isolated candidate");
        for(Exception failure:new Exception[]{http(401),http(403),http(409),http(429),http(500),http(503),http(504),new SocketTimeoutException(),new IOException("disk write failure"),new StorageGate.Full()})check(!new PhotoFailurePolicy().reserve(failure,500,499,true,0),"Connection/authentication/storage failures do not churn the selection");
        PhotoFailurePolicy policy=new PhotoFailurePolicy();
        check(!policy.reserve(http(502),500,0,true,0)&&!policy.reserve(http(502),500,496,true,0),"Widespread upstream failure keeps the existing selection");
        check(!policy.reserve(http(502),500,500,true,0),"A usable old revision is retained while a newer revision is unavailable");
        check(!policy.reserve(http(502),500,499,false,0),"Temporary date-buffer files cannot request primary replacement");
        for(int n=0;n<3;n++)check(policy.reserve(http(502),500,499,true,n),"Three isolated replacement requests fit the bounded window");
        check(!policy.reserve(http(502),500,499,true,1000),"Repeated broken replacements stop rather than churn the whole cache");
        check(policy.reserve(http(502),500,499,true,15*60*1000L),"The bounded recovery budget can resume after its cooldown");
        System.out.println("Passed "+checks+" isolated-photo replacement/outage/auth/storage/rate assertions.");
    }
}
