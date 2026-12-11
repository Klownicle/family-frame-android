package com.klownicle.familyframe;
import java.io.*;
import java.nio.file.*;
/** Deterministic local bytes and a race hook; no sockets or real requests. */
final class FrameClient {
    byte[] bytes={1,15};boolean fail;Runnable duringDownload;
    java.util.Map<String,Integer> imageFailures=new java.util.HashMap<>();
    int status,posts,downloads;Runnable duringJson;
    interface Reply {org.json.JSONObject get(String path,org.json.JSONObject body)throws Exception;}
    Reply reply;
    static final class HttpFailure extends IOException {final int status;HttpFailure(int status){this.status=status;}}
    org.json.JSONObject json(String path,org.json.JSONObject body,boolean auth)throws Exception{posts++;if(duringJson!=null)duringJson.run();if(status!=0)throw new HttpFailure(status);if(reply!=null)return reply.get(path,body);return new org.json.JSONObject().put("collectionId",body.getString("collectionId")).put("photoId",body.getString("photoId")).put("hidden",body.getBoolean("hidden")).put("hiddenVersion",posts);}
    void download(String path,File destination,long limit,boolean image)throws Exception{downloads++;if(duringDownload!=null)duringDownload.run();for(java.util.Map.Entry<String,Integer> e:imageFailures.entrySet())if(path.contains("/"+e.getKey()+"?"))throw new HttpFailure(e.getValue());if(fail)throw new IOException("Synthetic failure");Files.write(destination.toPath(),bytes);}
}
