package com.klownicle.familyframe;

public final class PhotoTransformTest {
    private static int checks;
    private static void check(boolean condition,String name){checks++;if(!condition)throw new AssertionError(name);}
    private static boolean near(float a,float b){return Math.abs(a-b)<.02f;}
    private static void fill(int iw,int ih,int vw,int vh){
        PhotoTransform p=PhotoTransform.calculate(iw,ih,vw,vh,true);
        check(p.valid&&p.scale>0,"Valid positive uniform scale");
        check(iw*p.scale+.02f>=vw&&ih*p.scale+.02f>=vh,"Fill covers both viewport axes");
        check(p.x<=.02f&&p.y<=.02f,"Crop does not introduce a top/left letterbox");
        check(near(p.x+iw*p.scale/2f,vw/2f),"Horizontal image center remains centered");
        check(near(p.y+ih*p.scale,vh),"Image bottom aligns with viewport bottom");
        check(near((iw*p.scale)/(ih*p.scale),(float)iw/ih),"Same scale retains original aspect ratio");
    }
    public static void main(String[] args){
        fill(1200,1800,1280,800);fill(1800,1200,1280,800);fill(2400,1000,1280,800);fill(1280,800,1280,800);fill(100,200,1280,800);
        PhotoTransform portrait=PhotoTransform.calculate(1200,1800,1280,800,true);
        check(near(portrait.y,-1120)&&near(portrait.x,0),"Portrait excess cropped from top, keeping bottom");
        PhotoTransform wide=PhotoTransform.calculate(2400,1000,1280,800,true);
        check(near(wide.y,0)&&near(wide.x,-320),"Wide image crops sides evenly without changing its bottom");
        PhotoTransform fit=PhotoTransform.calculate(1200,1800,1280,800,false);
        check(fit.valid&&fit.x>=0&&fit.y>=0,"Fit introduces letterbox instead of cropping");
        check(1200*fit.scale<=1280.02f&&1800*fit.scale<=800.02f,"Fit preserves the whole photo");
        check(near(fit.x+1200*fit.scale/2,640)&&near(fit.y+1800*fit.scale/2,400),"Fit remains centered on both axes");
        PhotoTransform resized=PhotoTransform.calculate(1200,1800,800,1280,true);
        check(!near(resized.scale,portrait.scale)&&near(resized.y+1800*resized.scale,1280),"Resize recalculates scale and bottom anchor");
        fill(1200,1800,800,1280);
        for(int[] invalid:new int[][]{{0,1800,1280,800},{1200,0,1280,800},{1200,1800,0,800},{1200,1800,1280,0},{-1,100,100,100}}){
            PhotoTransform empty=PhotoTransform.calculate(invalid[0],invalid[1],invalid[2],invalid[3],true);
            check(!empty.valid&&empty.scale==1&&empty.x==0&&empty.y==0,"Unmeasured/invalid dimensions yield finite inert transform");
        }
        System.out.println("Bottom-fill / fit transform assertions passed: "+checks);
    }
}
