package com.klownicle.familyframe;

public final class PhotoZoomTest {
    private static int checks;
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);checks++;}
    private static boolean near(float a,float b){return Math.abs(a-b)<.01f;}
    public static void main(String[] args){
        PhotoZoom portrait=new PhotoZoom(600,1200,1280,800,1280f/600,0,800-1200*(1280f/600));
        portrait.zoom(.01f,640,400);
        check(near(portrait.scale,800f/1200),"Pinch inward reaches whole-photo Fit rather than cropped Fill");
        check(near(portrait.x,440)&&near(portrait.y,0),"Whole portrait centered with all four edges visible");
        check(!portrait.canPan(),"Full-photo view cannot drift into blank space");
        portrait.pan(1000,-1000);check(near(portrait.x,440)&&near(portrait.y,0),"Whole-photo centering survives pan");
        portrait.zoom(2,640,400);check(near(portrait.scale,4f/3),"Pinch outward zooms uniformly");
        check(portrait.canPan(),"Zoomed photo supports inspection by dragging");
        portrait.pan(-99999,-99999);check(portrait.x>=Math.min(0,1280-600*portrait.scale)&&near(portrait.y,800-1200*portrait.scale),"Pan clamps bottom/right image boundaries");
        portrait.pan(99999,99999);check(portrait.x<=440&&near(portrait.y,0),"Pan clamps top/left image boundaries");
        portrait.zoom(Float.NaN,10,10);float old=portrait.scale;portrait.zoom(0,10,10);check(near(old,portrait.scale),"Invalid factors ignored");
        portrait.zoom(1e20f,640,400);check(portrait.scale<10,"Maximum magnification bounded");
        PhotoZoom landscape=new PhotoZoom(1600,900,1280,800,.8888889f,-71.1111f,0);
        landscape.zoom(.001f,640,400);check(near(landscape.scale,.8f)&&near(landscape.y,40),"Landscape pinch shows full image without stretching");
        PhotoZoom nextPhoto=new PhotoZoom(600,1200,1280,800,1280f/600,0,800-1200*(1280f/600));check(nextPhoto.scale>portrait.scale||near(nextPhoto.scale,1280f/600),"Next photo gets its original Fit/Fill viewport");
        System.out.println("Passed "+checks+" pinch viewport assertions.");
    }
}
