package com.klownicle.familyframe;

/** Anonymous normalized face union; never inferred from a name or a different photo revision. */
final class FocusRegion {
    final double left,top,right,bottom,aspect;
    private FocusRegion(double left,double top,double right,double bottom,double aspect){this.left=left;this.top=top;this.right=right;this.bottom=bottom;this.aspect=aspect;}
    static FocusRegion create(double left,double top,double right,double bottom,double aspect){
        if(!Double.isFinite(left)||!Double.isFinite(top)||!Double.isFinite(right)||!Double.isFinite(bottom)||!Double.isFinite(aspect)
            ||left<0||top<0||right>1||bottom>1||right<=left||bottom<=top||aspect<=0||aspect>100)return null;
        return new FocusRegion(left,top,right,bottom,aspect);
    }
    boolean matches(int width,int height){return width>0&&height>0&&Math.abs(((double)width/height)/aspect-1)<=.02;}
    double[] padded(){double x=Math.max(.015,(right-left)*.12),y=Math.max(.015,(bottom-top)*.12);return new double[]{Math.max(0,left-x),Math.max(0,top-y),Math.min(1,right+x),Math.min(1,bottom+y)};}
}
