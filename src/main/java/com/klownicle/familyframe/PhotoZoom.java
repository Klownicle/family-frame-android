package com.klownicle.familyframe;

/** Temporary uniform viewport over the already decoded photo; never allocates a new bitmap. */
final class PhotoZoom {
    float scale,x,y;
    private final float iw,ih,vw,vh,minimum,maximum;
    PhotoZoom(int iw,int ih,int vw,int vh,float scale,float x,float y){
        if(iw<=0||ih<=0||vw<=0||vh<=0)throw new IllegalArgumentException();
        this.iw=iw;this.ih=ih;this.vw=vw;this.vh=vh;
        minimum=Math.min((float)vw/iw,(float)vh/ih);maximum=Math.max(minimum*8,Math.max((float)vw/iw,(float)vh/ih)*4);
        this.scale=scale;this.x=x;this.y=y;clamp();
    }
    void zoom(float factor,float focusX,float focusY){
        if(!finite(factor)||factor<=0||!finite(focusX)||!finite(focusY))return;
        float next=Math.max(minimum,Math.min(maximum,scale*factor)),ratio=next/scale;
        x=focusX-(focusX-x)*ratio;y=focusY-(focusY-y)*ratio;scale=next;clamp();
    }
    void pan(float dx,float dy){if(!finite(dx)||!finite(dy))return;x+=dx;y+=dy;clamp();}
    boolean canPan(){return iw*scale>vw+.5f||ih*scale>vh+.5f;}
    boolean canPanVertical(){return ih*scale>vh+.5f;}
    static boolean verticalDrag(float dx,float dy,float slop){return Math.abs(dy)>slop&&Math.abs(dy)>Math.abs(dx)*1.25f;}
    private void clamp(){x=iw*scale<=vw?(vw-iw*scale)/2:Math.max(vw-iw*scale,Math.min(0,x));y=ih*scale<=vh?(vh-ih*scale)/2:Math.max(vh-ih*scale,Math.min(0,y));}
    private static boolean finite(float value){return !Float.isNaN(value)&&!Float.isInfinite(value);}
}
