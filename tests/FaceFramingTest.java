package com.klownicle.familyframe;

import java.util.*;

public final class FaceFramingTest {
    private static int checks;
    private static void check(boolean value,String name){checks++;if(!value)throw new AssertionError(name);}
    private static boolean near(double a,double b){return Math.abs(a-b)<.03;}
    private static void contained(PhotoTransform p,FocusRegion f,int iw,int ih,int vw,int vh){
        double[] r=f.padded();check(r[0]*iw*p.scale+p.x>=-.03&&r[2]*iw*p.scale+p.x<=vw+.03,"Padded faces stay horizontally visible");
        check(r[1]*ih*p.scale+p.y>=-.03&&r[3]*ih*p.scale+p.y<=vh+.03,"Padded faces stay vertically visible");
    }
    public static void main(String[] args){
        FocusRegion top=FocusRegion.create(.25,.06,.7,.22,2d/3);
        PhotoTransform base=PhotoTransform.calculate(1200,1800,1280,800,true);
        PhotoTransform moved=PhotoTransform.calculate(1200,1800,1280,800,true,top);
        check(moved.valid&&near(moved.scale,base.scale)&&moved.y>base.y,"Top faces minimally shift uniform Fill upward in the source");contained(moved,top,1200,1800,1280,800);
        check(near(moved.y,-top.padded()[1]*1800*moved.scale),"Closest legal offset to bottom anchor selected");
        FocusRegion bottom=FocusRegion.create(.3,.8,.6,.95,2d/3);
        PhotoTransform retained=PhotoTransform.calculate(1200,1800,1280,800,true,bottom);
        check(near(retained.x,base.x)&&near(retained.y,base.y),"Already visible faces retain original bottom framing");contained(retained,bottom,1200,1800,1280,800);
        FocusRegion spread=FocusRegion.create(.1,.05,.9,.95,2d/3);
        PhotoTransform group=PhotoTransform.calculate(1200,1800,1280,800,true,spread);
        check(near(group.scale,800f/1800)&&group.x>0,"Uncontainable group uses whole-photo Fit");contained(group,spread,1200,1800,1280,800);
        FocusRegion left=FocusRegion.create(.01,.3,.15,.6,2.4);
        PhotoTransform horizontal=PhotoTransform.calculate(2400,1000,1280,800,true,left);
        check(horizontal.x>-320&&near(horizontal.y,0),"Wide-photo faces shift horizontal crop while keeping bottom");contained(horizontal,left,2400,1000,1280,800);
        PhotoTransform fit=PhotoTransform.calculate(1200,1800,1280,800,false,top);
        check(near(fit.scale,800f/1800)&&fit.y==0,"Explicit Fit remains whole-photo regardless of faces");
        PhotoTransform mismatch=PhotoTransform.calculate(1200,1800,1280,800,true,left);
        check(near(mismatch.y,base.y)&&near(mismatch.scale,base.scale),"Aspect mismatch ignores geometry");
        check(FocusRegion.create(0,0,1,1,1)!=null,"Edge-touching union is valid and padding clamps to image");
        for(double[] r:new double[][]{{-.1,0,.8,.8,1},{0,0,1.1,1,1},{.5,.1,.4,.8,1},{0,0,.5,0,1},{0,0,1,1,0},{0,0,1,1,Double.NaN},{Double.POSITIVE_INFINITY,0,1,1,1}})
            check(FocusRegion.create(r[0],r[1],r[2],r[3],r[4])==null,"Malformed/empty/nonfinite region is ignored");
        check(!PhotoTransform.calculate(0,1800,1280,800,true,top).valid,"Unmeasured image remains inert with faces");
        PhotoTransform resized=PhotoTransform.calculate(1200,1800,800,1280,true,top);contained(resized,top,1200,1800,800,1280);
        String a=PhotoIdentity.hash("revision-a"),b=PhotoIdentity.hash("revision-b"),epoch="11111111-1111-1111-1111-111111111111";
        String path=PhotoIdentity.filename("collection",epoch,"asset",a);
        check(!path.equals(PhotoIdentity.filename("collection",epoch,"asset",b)),"New revision cannot reuse old bytes");
        check(!path.equals(PhotoIdentity.filename("collection",epoch,"asset")),"Legacy bytes do not silently acquire revision binding");
        check(!path.equals(PhotoIdentity.filename("other",epoch,"asset",a)),"Revision cannot cross source collection");
        check((path+"."+epoch+".part").length()<255,"Versioned stage filename remains safe for filesystem component limit");
        check(PhotoIdentity.filename("collection",epoch,"asset","").equals(PhotoIdentity.filename("collection",epoch,"asset")),"Legacy cache path remains compatible");
        check(PhotoIdentity.validRevision(a)&&!PhotoIdentity.validRevision(a.toUpperCase(Locale.ROOT))&&!PhotoIdentity.validRevision("../bad"),"Only opaque lowercase64hex revisions accepted");
        String url="/api/frame/photos/asset?collectionId=source&mediaRevision="+a;
        check(PhotoIdentity.boundRevision(a,url),"Exact request revision binds geometry to media");
        check(!PhotoIdentity.boundRevision(a,"/api/frame/photos/asset"),"Legacy unbound URL cannot carry new focus");
        check(!PhotoIdentity.boundRevision(b,url),"Mismatched URL revision refused");
        check(!PhotoIdentity.boundRevision(a,url+"&MediaRevision="+a),"Duplicate case-variant revision refused");
        check(!PhotoIdentity.boundRevision(a,"https://elsewhere.test"+url)&&!PhotoIdentity.boundRevision(a,url+"#fragment"),"Absolute/fragment binding rejected");
        long m=CachePolicy.MIB;
        List<CachePolicy.Entry> cached=Arrays.asList(new CachePolicy.Entry("old",0,10*m,false),new CachePolicy.Entry("other",1,40*m,false));
        check(CachePolicy.replacement(cached,50*m,64*m,0,8*m,"old").equals(Arrays.asList("old")),"Verified same-asset replacement retires old version before unrelated images");
        check(CachePolicy.replacement(cached,50*m,64*m,0,8*m)==null||!CachePolicy.replacement(cached,50*m,64*m,0,8*m).contains("old"),"Unrelated new photo cannot evict equal rank");
        List<CachePolicy.Entry> pinned=Arrays.asList(new CachePolicy.Entry("old",0,50*m,true));
        check(CachePolicy.replacement(pinned,50*m,64*m,0,8*m,"old")==null,"Old revision decoder pin still prevents unsafe removal");
        check(CachePolicy.replacement(cached,50*m,64*m,0,13*m,"old")==null,"Revision replacement cannot exceed staging reserve");
        System.out.println("Face framing / revision assertions passed: "+checks);
    }
}
