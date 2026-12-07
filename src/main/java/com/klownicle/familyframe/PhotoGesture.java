package com.klownicle.familyframe;

/** One-finger distance gesture; velocity and duration deliberately do not affect navigation. */
final class PhotoGesture {
    enum Action { NONE, TAP, NEXT, PREVIOUS }
    private boolean active,tap;
    private float startX,startY,slop,distance;
    void begin(float x,float y,float touchSlop,float minimumDistance){
        cancel();if(!finite(x)||!finite(y)||touchSlop<0||minimumDistance<=touchSlop)return;
        active=true;tap=true;startX=x;startY=y;slop=touchSlop;distance=minimumDistance;
    }
    void move(float x,float y,int pointers){
        if(!active)return;
        if(pointers!=1||!finite(x)||!finite(y)){cancel();return;}
        float dx=Math.abs(x-startX),dy=Math.abs(y-startY);
        if(dx*dx+dy*dy>slop*slop)tap=false;
        if(dy>slop&&dy>dx*1.2f)cancel();
    }
    float offset(float x,float y,int pointers){
        move(x,y,pointers);float dx=x-startX,dy=Math.abs(y-startY);
        return active&&!tap&&Math.abs(dx)>=dy*1.2f?dx:0;
    }
    Action end(float x,float y,int pointers){
        move(x,y,pointers);if(!active)return Action.NONE;
        float dx=x-startX,dy=Math.abs(y-startY);Action result=Action.NONE;
        if(Math.abs(dx)>=distance&&Math.abs(dx)>=dy*1.5f)result=dx<0?Action.NEXT:Action.PREVIOUS;
        else if(tap)result=Action.TAP;
        cancel();return result;
    }
    void cancel(){active=false;tap=false;}
    private static boolean finite(float value){return !Float.isNaN(value)&&!Float.isInfinite(value);}
}
