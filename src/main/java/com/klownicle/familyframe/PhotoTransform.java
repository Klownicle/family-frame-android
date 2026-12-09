package com.klownicle.familyframe;

/** Uniform scaling. Faces minimally shift bottom-centered Fill; an uncontainable group uses Fit. */
final class PhotoTransform {
    final boolean valid;
    final float scale,x,y;
    private PhotoTransform(boolean valid,float scale,float x,float y){this.valid=valid;this.scale=scale;this.x=x;this.y=y;}
    static PhotoTransform calculate(int imageWidth,int imageHeight,int viewWidth,int viewHeight,boolean fill){
        return calculate(imageWidth,imageHeight,viewWidth,viewHeight,fill,null);
    }
    static PhotoTransform calculate(int imageWidth,int imageHeight,int viewWidth,int viewHeight,boolean fill,FocusRegion focus){
        return calculate(imageWidth,imageHeight,viewWidth,viewHeight,fill,focus,false);
    }
    static PhotoTransform calculate(int imageWidth,int imageHeight,int viewWidth,int viewHeight,boolean fill,FocusRegion focus,boolean top){
        if(imageWidth<=0||imageHeight<=0||viewWidth<=0||viewHeight<=0)return new PhotoTransform(false,1,0,0);
        float widthScale=(float)viewWidth/imageWidth,heightScale=(float)viewHeight/imageHeight;
        float scale=fill?Math.max(widthScale,heightScale):Math.min(widthScale,heightScale);
        float x=(viewWidth-imageWidth*scale)/2f;
        float y=fill?(top?0:viewHeight-imageHeight*scale):(viewHeight-imageHeight*scale)/2f;
        if(fill&&focus!=null&&focus.matches(imageWidth,imageHeight)){
            double[] box=focus.padded();double width=imageWidth*(double)scale,height=imageHeight*(double)scale;
            double minX=Math.max(viewWidth-width,-box[0]*width),maxX=Math.min(0,viewWidth-box[2]*width);
            double minY=Math.max(viewHeight-height,-box[1]*height),maxY=Math.min(0,viewHeight-box[3]*height);
            if(minX>maxX+.01||minY>maxY+.01)return calculate(imageWidth,imageHeight,viewWidth,viewHeight,false,null);
            x=(float)Math.max(minX,Math.min(maxX,x));y=(float)Math.max(minY,Math.min(maxY,y));
        }
        return new PhotoTransform(true,scale,x,y);
    }
}
