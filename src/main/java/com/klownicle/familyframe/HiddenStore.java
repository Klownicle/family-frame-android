package com.klownicle.familyframe;

import android.content.Context;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.util.*;

/** Durable per-frame/source choices. Pending local intent wins over all server snapshots. */
final class HiddenStore {
    static final int LIMIT=1000;
    private static HiddenStore shared;
    static synchronized HiddenStore open(Context context)throws Exception{File wanted=new File(context.getFilesDir(),"hidden-images.json");if(shared==null||!shared.file.equals(wanted))shared=new HiddenStore(context);return shared;}
    static final class Command {
        final String frame,collection,id;final long sequence;final boolean hidden;final int terminal;
        Command(String frame,String collection,String id,long sequence,boolean hidden,int terminal){this.frame=frame;this.collection=collection;this.id=id;this.sequence=sequence;this.hidden=hidden;this.terminal=terminal;}
    }
    static final class Row {
        final String id;final boolean available,pending;final int serverIndex;final JSONObject metadata;
        Row(String id,boolean available,boolean pending,int serverIndex,JSONObject metadata){this.id=id;this.available=available;this.pending=pending;this.serverIndex=serverIndex;this.metadata=available?metadata:null;}
    }
    private static final class Model {
        String frame="",collection="";long version=-1,sequence;
        LinkedHashMap<String,Boolean> confirmed=new LinkedHashMap<>();
        LinkedHashMap<String,Command> pending=new LinkedHashMap<>();
        LinkedHashMap<String,JSONObject> metadata=new LinkedHashMap<>();
        Model(){}
        Model(Model old){frame=old.frame;collection=old.collection;version=old.version;sequence=old.sequence;confirmed.putAll(old.confirmed);pending.putAll(old.pending);metadata.putAll(old.metadata);}
        boolean hidden(String id){Command command=pending.get(id);return command!=null?command.hidden:confirmed.containsKey(id);}
        JSONObject json()throws JSONException{
            JSONArray known=new JSONArray(),outbox=new JSONArray(),details=new JSONArray();
            for(Map.Entry<String,Boolean> item:confirmed.entrySet())known.put(new JSONObject().put("id",item.getKey()).put("available",item.getValue()));
            for(Command c:pending.values())outbox.put(new JSONObject().put("id",c.id).put("sequence",c.sequence).put("hidden",c.hidden).put("terminal",c.terminal));
            for(JSONObject detail:metadata.values())details.put(detail);
            return new JSONObject().put("frameId",frame).put("collectionId",collection).put("version",version).put("sequence",sequence).put("confirmed",known).put("pending",outbox).put("metadata",details);
        }
    }
    private final File file;private Model model=new Model();private long barrier;
    HiddenStore(Context context)throws Exception{
        file=new File(context.getFilesDir(),"hidden-images.json");JSONObject saved;
        try{saved=new JSONObject(FrameConfig.read(new AtomicFile(file).openRead(),2*1024*1024));}catch(FileNotFoundException absent){return;}
        Model loaded=new Model();loaded.frame=saved.getString("frameId");loaded.collection=saved.getString("collectionId");loaded.version=saved.getLong("version");loaded.sequence=saved.getLong("sequence");
        if(loaded.sequence<0||loaded.version< -1)throw new IOException("Hidden preferences could not be read.");
        JSONArray known=saved.getJSONArray("confirmed"),pending=saved.getJSONArray("pending"),details=saved.getJSONArray("metadata");
        if(known.length()>LIMIT||pending.length()>LIMIT||details.length()>LIMIT)throw new IOException("Hidden preferences exceed the frame limit.");
        for(int i=0;i<known.length();i++){JSONObject r=known.getJSONObject(i);String id=id(r);loaded.confirmed.put(id,r.getBoolean("available"));}
        for(int i=0;i<pending.length();i++){JSONObject p=pending.getJSONObject(i);String id=id(p);long seq=p.getLong("sequence");if(seq<1||seq>loaded.sequence)throw new IOException("Hidden preferences could not be read.");loaded.pending.put(id,new Command(loaded.frame,loaded.collection,id,seq,p.getBoolean("hidden"),p.optInt("terminal",0)));}
        for(int i=0;i<details.length();i++){JSONObject detail=sanitize(details.getJSONObject(i));loaded.metadata.put(detail.getString("id"),detail);}model=loaded;
    }
    private static String id(JSONObject value)throws Exception{return validId(value.getString("id"));}
    private static String validId(String id)throws IOException{if(id==null||id.isEmpty()||id.length()>256||id.indexOf('\0')>=0)throw new IOException("The photo identity is invalid.");return id;}
    private void save(Model next)throws Exception{FrameConfig.writeAtomic(file,next.json().toString());model=next;barrier++;}
    synchronized void bind(String frame,String collection)throws Exception{
        if(frame.equals(model.frame)&&collection.equals(model.collection))return;
        Model next=new Model();next.frame=frame;next.collection=collection;save(next);
    }
    synchronized long barrier(){return barrier;}
    synchronized void bindFrame(String frame)throws Exception{if(!frame.equals(model.frame))bind(frame,"");}
    synchronized boolean matches(String frame,String collection){return frame.equals(model.frame)&&collection.equals(model.collection);}
    synchronized boolean hidden(String id){return model.hidden(id);}
    synchronized Set<String> ids(){Set<String> ids=new HashSet<>(model.confirmed.keySet());for(Command c:model.pending.values()){if(c.hidden)ids.add(c.id);else ids.remove(c.id);}return ids;}
    synchronized Command choose(String frame,String collection,String id,boolean hidden,JSONObject metadata)throws Exception{if(!matches(frame,collection))throw new IOException("The frame collection changed. Try again.");return choose(id,hidden,metadata);}
    synchronized Command choose(String id,boolean hidden,JSONObject metadata)throws Exception{
        validId(id);if(model.frame.isEmpty()||model.collection.isEmpty())throw new IOException("Connect this frame before changing hidden images.");
        if(hidden&&!model.hidden(id)&&ids().size()>=LIMIT)throw new IOException("Restore a hidden image before hiding another.");
        if(!model.pending.containsKey(id)&&model.pending.size()>=LIMIT)throw new IOException("Sync saved changes before changing more hidden images.");
        if(model.sequence==Long.MAX_VALUE)throw new IOException("Hidden preferences need owner attention.");
        Model next=new Model(model);Command command=new Command(next.frame,next.collection,id,++next.sequence,hidden,0);next.pending.put(id,command);
        if(hidden&&metadata!=null){JSONObject detail=sanitize(metadata);if(!id.equals(detail.getString("id")))throw new IOException("The photo identity changed.");next.metadata.put(id,detail);}
        if(!hidden)next.metadata.remove(id);save(next);return command;
    }
    synchronized List<Command> commands(){List<Command> result=new ArrayList<>();for(Command c:model.pending.values())if(c.terminal==0)result.add(c);return result;}
    synchronized void acknowledge(Command command,JSONObject response)throws Exception{
        if(!matches(command.frame,command.collection))return;
        if(!command.collection.equals(response.getString("collectionId"))||!command.id.equals(response.getString("photoId"))||command.hidden!=response.getBoolean("hidden"))throw new IOException("The hidden-image acknowledgement did not match.");
        long version=response.getLong("hiddenVersion");if(version<0)throw new IOException("The hidden-image version is invalid.");Model next=new Model(model);
        if(version>=next.version){next.version=version;if(command.hidden){LinkedHashMap<String,Boolean> order=new LinkedHashMap<>();order.put(command.id,next.confirmed.getOrDefault(command.id,true));order.putAll(next.confirmed);next.confirmed=order;}else next.confirmed.remove(command.id);}
        Command pending=next.pending.get(command.id);if(pending!=null&&pending.sequence==command.sequence)next.pending.remove(command.id);
        if(!next.hidden(command.id))next.metadata.remove(command.id);save(next);
    }
    synchronized void terminal(Command command,int code)throws Exception{
        if(!matches(command.frame,command.collection))return;Command actual=model.pending.get(command.id);if(actual==null||actual.sequence!=command.sequence)return;
        Model next=new Model(model);next.pending.put(command.id,new Command(command.frame,command.collection,command.id,command.sequence,command.hidden,code));if(code==404)next.metadata.remove(command.id);save(next);
    }
    synchronized void snapshot(JSONObject hiddenState)throws Exception{
        if(hiddenState==null)return;long version=hiddenState.getLong("version");if(version<0)throw new IOException("The hidden-image version is invalid.");if(version<model.version)return;
        JSONArray entries=hiddenState.getJSONArray("entries");if(entries.length()>LIMIT)throw new IOException("Too many hidden images.");Model next=new Model(model);next.version=version;next.confirmed.clear();
        for(int i=0;i<entries.length();i++){JSONObject entry=entries.getJSONObject(i);String id=id(entry);if(next.confirmed.containsKey(id))throw new IOException("Duplicate hidden-image identity.");next.confirmed.put(id,entry.getBoolean("available"));}
        for(String id:new ArrayList<>(next.metadata.keySet()))if(!next.hidden(id)||Boolean.FALSE.equals(next.confirmed.get(id)))next.metadata.remove(id);
        if(!next.json().toString().equals(model.json().toString()))save(next);else barrier++;
    }
    synchronized void page(JSONObject response,long started)throws Exception{
        if(started!=barrier)return;
        if(!model.collection.equals(response.getString("collectionId"))||response.getLong("hiddenVersion")<model.version)return;
        JSONArray items=response.getJSONArray("items");if(items.length()>12)throw new IOException("The hidden page is too large.");Model next=new Model(model);
        for(int i=0;i<items.length();i++){JSONObject detail=sanitize(items.getJSONObject(i));String id=detail.getString("id");if(!next.hidden(id))continue;
            if(detail.getBoolean("available")){next.metadata.put(id,detail);if(next.confirmed.containsKey(id))next.confirmed.put(id,true);}else{next.metadata.remove(id);if(next.confirmed.containsKey(id))next.confirmed.put(id,false);}}
        save(next);
    }
    synchronized List<Row> rows(){
        List<Row> result=new ArrayList<>();Set<String> added=new HashSet<>();List<Command> pending=new ArrayList<>(model.pending.values());Collections.reverse(pending);
        for(Command c:pending)if(c.hidden&&!model.confirmed.containsKey(c.id)){result.add(new Row(c.id,c.terminal!=404,true,-1,copy(model.metadata.get(c.id))));added.add(c.id);}
        int index=0;for(Map.Entry<String,Boolean> entry:model.confirmed.entrySet()){String id=entry.getKey();if(model.hidden(id)&&added.add(id)){Command p=model.pending.get(id);result.add(new Row(id,entry.getValue()&&(p==null||p.terminal!=404),p!=null,index,copy(model.metadata.get(id))));}index++;}return result;
    }
    synchronized Map<String,String> previews(){Map<String,String> result=new HashMap<>();for(Row row:rows())if(row.available&&row.metadata!=null)result.put(row.id,row.metadata.optString("mediaRevision",""));return result;}
    synchronized String status(){for(Command c:model.pending.values())if(c.terminal==422)return "Hidden-image limit reached. Restore a photo before trying again.";else if(c.terminal!=0)return "A hidden image is unavailable. You can still restore the preference.";return model.pending.isEmpty()?"Hidden only on this frame. Your Immich library is unchanged.":"Changes saved on this frame. Waiting to sync.";}
    private static JSONObject copy(JSONObject value){try{return value==null?null:new JSONObject(value.toString());}catch(Exception impossible){return null;}}
    private static JSONObject sanitize(JSONObject raw)throws Exception{
        String id=id(raw);boolean available=raw.optBoolean("available",true);JSONObject result=new JSONObject().put("id",id).put("available",available);if(!available)return result;
        for(String key:new String[]{"albumName","takenAt"})if(!raw.isNull(key)&&raw.has(key)){String text=raw.optString(key);result.put(key,text.substring(0,Math.min(key.equals("albumName")?200:80,text.length())));}
        String revision=raw.optString("mediaRevision","");if(PhotoIdentity.validRevision(revision))result.put("mediaRevision",revision);else revision="";
        String url=raw.optString("previewUrl","");if(!url.isEmpty()){
            if(!url.startsWith("/api/frame/hidden/")||url.contains("..")||url.contains("\\")||url.contains("#")||(!revision.isEmpty()&&!PhotoIdentity.boundRevision(revision,url)))throw new IOException("The hidden preview address is invalid.");result.put("previewUrl",url);
        }return result;
    }
}
