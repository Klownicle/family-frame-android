package com.klownicle.familyframe;
import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Runs production PhotoStore with small host adapters; no Android/network/image accuracy claims. */
public final class PhotoStoreRevisionTest {
    static int checks;static File root;static final String A=PhotoIdentity.hash("a"),B=PhotoIdentity.hash("b"),C=PhotoIdentity.hash("c");
    static void check(boolean value,String name){checks++;if(!value)throw new AssertionError(name);}
    static JSONObject photo(String revision){JSONObject p=new JSONObject().put("id","asset").put("cachePriority",0).put("imageUrl","/api/frame/photos/asset?collectionId=collection"+(revision.isEmpty()?"":"&mediaRevision="+revision));if(!revision.isEmpty())p.put("mediaRevision",revision).put("focusRegion",new JSONObject().put("left",.2).put("top",.1).put("right",.5).put("bottom",.3).put("imageAspectRatio",1.6));return p;}
    static JSONObject manifest(String collection,JSONObject photo){return new JSONObject().put("collectionId",collection).put("frameId","frame").put("photos",new JSONArray().put(photo));}
    static File directory()throws Exception{return Files.createTempDirectory(root.toPath(),"case-").toFile();}
    static File file(File dir,String epoch,String revision){return new File(new File(dir,"photos"),PhotoIdentity.filename("collection",epoch,"asset",revision));}
    static void bytes(File path,int marker)throws Exception{path.getParentFile().mkdirs();Files.write(path.toPath(),new byte[]{1,(byte)marker});}
    static JSONObject available(PhotoStore store){return store.available().get(0);}
    public static void main(String[] args)throws Exception{
        root=new File(args[0]);root.mkdirs();
        File dir=directory();PhotoStore store=new PhotoStore(new Context(dir));store.accept(manifest("collection",photo("")),true);bytes(file(dir,"",""),14);
        store.accept(manifest("collection",photo(A)),true);
        check(store.available().size()==1&&!available(store).has("mediaRevision")&&!available(store).has("focusRegion"),"Live upgrade retains unbound legacy preview without new geometry");
        check(file(dir,"","").isFile()&&!file(dir,"",A).exists(),"Accepting new revision cannot relabel old bytes");
        PhotoStore.Progress oldCounts=store.progress();check(oldCounts.eligible==1&&oldCounts.playable==1&&oldCounts.current==0&&oldCounts.fallback==1,"Progress distinguishes playable old preview from current revision");
        check(oldCounts.frame.equals("frame")&&oldCounts.collection.equals("collection")&&oldCounts.generation.isEmpty(),"Progress identity atomically names frame/source/cache generation");
        PhotoStore cold=new PhotoStore(new Context(dir));check(cold.available().size()==1&&!available(cold).has("focusRegion"),"Persisted fallback survives cold store recreation");
        FrameClient failed=new FrameClient();failed.fail=true;try{cold.fetch(failed,cold.all().get(0));throw new AssertionError();}catch(IOException expected){}
        check(file(dir,"","").isFile()&&cold.available().size()==1,"Failed replacement preserves verified offline preview");
        FrameClient corrupt=new FrameClient();corrupt.bytes=new byte[]{0,15};try{cold.fetch(corrupt,cold.all().get(0));throw new AssertionError();}catch(IOException expected){}
        check(file(dir,"","").isFile()&&!file(dir,"",A).exists(),"Invalid replacement cannot delete or promote over fallback");
        cold.failed(cold.all().get(0),0);check(cold.progress().waitingRetry==1&&cold.progress().playable==1,"Failed replacement reports retry without losing playable fallback count");
        JSONObject old=available(cold);check(cold.fetch(new FrameClient(),cold.all().get(0)),"Replacement succeeds");
        check(!file(dir,"","").exists()&&file(dir,"",A).isFile(),"Old bytes retired only after successful promotion");
        check(!cold.canDisplay(old)&&cold.canDisplay(available(cold)),"Late old decode rejected after current revision becomes available");
        check(A.equals(available(cold).getString("mediaRevision"))&&available(cold).has("focusRegion"),"Only bound preview receives matching geometry");
        check(cold.progress().current==1&&cold.progress().fallback==0&&cold.progress().waitingRetry==0,"Verified promotion updates current counts and removes pending retry");
        cold.accept(manifest("collection",photo(B)),true);JSONObject revisionA=available(cold);
        check(A.equals(revisionA.getString("mediaRevision")),"Edited asset uses old revision's own metadata until replacement");
        PhotoStore.DecodeLease lease=cold.acquire(revisionA);check(lease!=null,"Old fallback decoder can acquire lease");
        cold.fetch(new FrameClient(),cold.all().get(0));check(file(dir,"",A).exists(),"Pinned old revision not deleted during promotion");lease.close();check(!file(dir,"",A).exists(),"Old revision deleted after final lease release");
        check(!cold.canDisplay(revisionA),"Old decoded fallback finishing after promotion is rejected");
        check(cold.acquire(revisionA)==null,"Promotion before queued acquisition also rejects old bytes and enters same-asset reconciliation");
        check("asset".equals(cold.availablePhoto("asset").getString("id"))&&B.equals(cold.availablePhoto("asset").getString("mediaRevision")),"Canceled paused selection can retry same asset's cached current revision without slideshow advancement");
        cold.accept(manifest("other",photo(C)),true);check(cold.available().isEmpty()&&!file(dir,"",B).exists(),"Source collection switch cannot reuse prior recipient fallback");
        check(cold.progress().eligible==1&&cold.progress().playable==0&&cold.progress().collection.equals("other"),"Source change cannot retain the old cache progress");

        // Backend deployment preceding native update: code14 saved new metadata but only old filenames.
        File upgrade=directory();new File(upgrade,"photos").mkdirs();String epoch="11111111-1111-1111-1111-111111111111";
        FrameConfig.writeAtomic(new File(upgrade,"cache-generation"),epoch);FrameConfig.writeAtomic(new File(upgrade,"manifest.json"),manifest("collection",photo(A)).toString());bytes(file(upgrade,epoch,""),14);
        PhotoStore upgraded=new PhotoStore(new Context(upgrade));check(upgraded.available().size()==1&&!available(upgraded).has("mediaRevision")&&!available(upgraded).has("focusRegion"),"Code14 manifest with new revision plus old filename safely migrates as unbound fallback");
        check(file(upgrade,epoch,"").exists(),"Offline upgrade does not purge all old photos");
        upgraded.accept(manifest("collection",photo(A)),true);PhotoStore again=new PhotoStore(new Context(upgrade));check(again.available().size()==1,"Migrated fallback persists through next accepted manifest and cold start");
        JSONObject pending=again.all().get(0);FrameClient clearing=new FrameClient();clearing.duringDownload=()->{try{again.clearPhotos();}catch(Exception e){throw new RuntimeException(e);}};again.fetch(clearing,pending);
        check(again.available().isEmpty()&&!file(upgrade,epoch,A).exists()&&!file(upgrade,epoch,"").exists(),"Clear during download prevents stale revision promotion and legacy resurrection");
        check(again.progress().eligible==1&&again.progress().playable==0&&!again.progress().generation.equals(epoch),"Cache clear keeps selected denominator but updates progress generation and saved count");
        PhotoStore afterClear=new PhotoStore(new Context(upgrade));check(afterClear.available().isEmpty(),"Cold start after clear cannot resurrect persisted old fallback");

        File retired=directory();PhotoStore first=new PhotoStore(new Context(retired));first.accept(manifest("collection",photo(A)),true);final PhotoStore[] second={null};FrameClient racing=new FrameClient();racing.duringDownload=()->second[0]=new PhotoStore(new Context(retired));first.fetch(racing,first.all().get(0));
        check(!first.active()&&second[0].active()&&!file(retired,"",A).exists(),"Retired download cannot promote into replacement store");
        second[0].fetch(new FrameClient(),second[0].all().get(0));check(second[0].available().size()==1,"New owner continues after retired writer cleanup");
        PhotoStore active=second[0];active.accept(manifest("collection",photo(B)),true);JSONObject staleRequest=active.all().get(0);
        FrameClient newer=new FrameClient();newer.duringDownload=()->{try{active.accept(manifest("collection",photo(C)),true);}catch(Exception e){throw new RuntimeException(e);}};active.fetch(newer,staleRequest);
        check(!file(retired,"",B).exists()&&file(retired,"",A).isFile(),"New manifest revision during download rejects old promotion and keeps prior verified fallback");
        check(A.equals(available(active).getString("mediaRevision"))&&!active.canDisplay(staleRequest),"Only retained actual revision remains playable after stale request completion");
        JSONObject unbound=photo(C).put("imageUrl","/api/frame/photos/asset?mediaRevision="+B);
        try{active.accept(manifest("collection",unbound),true);throw new AssertionError();}catch(IOException expected){}
        check(C.equals(active.all().get(0).getString("mediaRevision"))&&active.available().size()==1,"Mismatched geometry/URL binding rejects manifest without deleting offline cache");
        JSONObject malicious=photo(B).put("_cacheFallback",available(second[0]));second[0].accept(manifest("different",malicious),true);check(second[0].available().isEmpty(),"Network private fallback field cannot cross collections");
        second[0].setHidden(Collections.singleton("asset"),Collections.emptyMap());PhotoStore.Progress hiddenCounts=second[0].progress();check(hiddenCounts.eligible==0&&hiddenCounts.playable==0&&hiddenCounts.current==0,"Local pending hidden choice is excluded from progress denominator");
        check(second[0].manifest().getJSONArray("photos").length()==1&&second[0].progress().eligible==0,"Reading progress never rewrites the manifest or hidden preferences");
        System.out.println("Production PhotoStore revision lifecycle assertions passed: "+checks+". Host adapters; no device/network or actual JPEG decoding.");
    }
}
