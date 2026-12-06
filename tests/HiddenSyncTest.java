package com.klownicle.familyframe;
import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicBoolean;
public final class HiddenSyncTest {
    static int checks;static File root;static void check(boolean value,String name){checks++;if(!value)throw new AssertionError(name);}
    static HiddenStore store()throws Exception{HiddenStore result=new HiddenStore(new Context(Files.createTempDirectory(root.toPath(),"outbox-").toFile()));result.bind("frame","source");return result;}
    public static void main(String[] args)throws Exception{
        root=new File(args[0]);root.mkdirs();HiddenStore pending=store();pending.choose("a",true,new JSONObject().put("id","a"));FrameClient unauthorized=new FrameClient();unauthorized.status=401;HiddenSync.flush(pending,unauthorized,"frame","source",()->true);check(pending.commands().size()==1&&unauthorized.posts==1,"Authorization failure keeps durable intent and stops pass");
        FrameClient stale=new FrameClient();stale.status=409;HiddenSync.flush(pending,stale,"frame","source",()->true);check(pending.commands().size()==1,"Collection conflict is not permanent and permits caller manifest refresh");
        FrameClient missing=new FrameClient();missing.status=404;HiddenSync.flush(pending,missing,"frame","source",()->true);HiddenSync.flush(pending,missing,"frame","source",()->true);check(pending.hidden("a")&&pending.commands().isEmpty()&&missing.posts==1,"Unavailable new hide is local terminal choice without retry storm");
        HiddenStore limited=store();limited.choose("a",true,null);FrameClient cap=new FrameClient();cap.status=422;HiddenSync.flush(limited,cap,"frame","source",()->true);check(limited.commands().isEmpty()&&limited.status().contains("limit"),"Server capacity error is surfaced and stops repeated writes");
        HiddenStore race=store();race.choose("a",true,null);FrameClient changing=new FrameClient();changing.duringJson=()->{try{race.choose("a",false,null);}catch(Exception failure){throw new RuntimeException(failure);}};HiddenSync.flush(race,changing,"frame","source",()->true);check(!race.hidden("a")&&race.commands().size()==1&&!race.commands().get(0).hidden,"In-flight hide acknowledgement preserves later unhide intent through actual flush");
        HiddenStore ended=store();ended.choose("a",true,null);AtomicBoolean active=new AtomicBoolean(true);FrameClient close=new FrameClient();close.duringJson=()->active.set(false);HiddenSync.flush(ended,close,"frame","source",active::get);check(ended.commands().size()==1,"Activity/session retirement prevents late acknowledgement mutation");
        HiddenStore switched=store();switched.choose("a",true,null);FrameClient other=new FrameClient();other.duringJson=()->{try{switched.bind("frame","other");}catch(Exception failure){throw new RuntimeException(failure);}};HiddenSync.flush(switched,other,"frame","source",()->true);check(switched.ids().isEmpty()&&switched.commands().isEmpty(),"Old-source result cannot resurrect hidden state after collection change");
        HiddenStore batch=store();for(int i=0;i<6;i++)batch.choose("a"+i,true,null);FrameClient success=new FrameClient();HiddenSync.flush(batch,success,"frame","source",()->true);check(success.posts==5&&batch.commands().size()==1,"Outbox pass is bounded to five writes");
        HiddenSync.flush(batch,success,"frame","source",()->true);check(batch.commands().isEmpty()&&batch.ids().size()==6,"Next pass completes remaining idempotent intent");
        System.out.println("Hidden serial-sync assertions passed: "+checks+". Local fake transport; no sockets.");
    }
}
