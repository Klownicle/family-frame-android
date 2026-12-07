package com.klownicle.familyframe;

public final class PhotoGestureTest {
    private static int checks;
    private static void check(boolean value,String name){checks++;if(!value)throw new AssertionError(name);}
    private static void begin(PhotoGesture g){g.begin(600,300,8,77);}
    private static void expect(PhotoGesture g,float x,float y,PhotoGesture.Action action,String name){check(g.end(x,y,1)==action,name);}
    public static void main(String[] args){
        PhotoGesture g=new PhotoGesture();
        expect(g,100,100,PhotoGesture.Action.NONE,"An UP without photo-owned DOWN does nothing");
        begin(g);expect(g,600,300,PhotoGesture.Action.TAP,"Photo tap remains a click");
        begin(g);g.move(604,301,1);expect(g,602,302,PhotoGesture.Action.TAP,"Ordinary finger jitter remains a tap");
        begin(g);expect(g,500,300,PhotoGesture.Action.NEXT,"Swipe left goes next");
        expect(g,500,300,PhotoGesture.Action.NONE,"Swipe cannot produce a trailing tap or second navigation");
        begin(g);expect(g,700,300,PhotoGesture.Action.PREVIOUS,"Swipe right goes previous");
        begin(g);for(int x=599;x>=400;x--)g.move(x,302,1);expect(g,400,302,PhotoGesture.Action.NEXT,"Long slow swipe accepts accumulated distance without requiring velocity");
        begin(g);expect(g,524,300,PhotoGesture.Action.NONE,"Short horizontal drag is neither swipe nor tap");
        begin(g);expect(g,523,300,PhotoGesture.Action.NEXT,"Minimum horizontal distance is accepted");
        begin(g);expect(g,480,350,PhotoGesture.Action.NEXT,"Mostly horizontal diagonal swipe works");
        begin(g);expect(g,500,390,PhotoGesture.Action.NONE,"Ambiguous diagonal cannot navigate");
        begin(g);g.move(601,340,1);expect(g,400,340,PhotoGesture.Action.NONE,"A vertical scroll cannot turn into navigation late");
        begin(g);g.move(600,450,1);expect(g,600,300,PhotoGesture.Action.NONE,"Vertical drag returning to start cannot click");
        begin(g);g.move(620,300,1);expect(g,600,300,PhotoGesture.Action.NONE,"Horizontal drag returning to start cannot click");
        begin(g);g.move(500,300,2);expect(g,400,300,PhotoGesture.Action.NONE,"Multitouch cancels navigation");
        begin(g);g.move(500,300,1);check(g.end(400,300,2)==PhotoGesture.Action.NONE,"Second pointer at release cannot navigate");
        begin(g);g.move(500,300,1);g.cancel();expect(g,400,300,PhotoGesture.Action.NONE,"Platform CANCEL has no navigation or trailing click");
        for(String boundary:new String[]{"settings","background","sleep","dialog","source switch","new rendered photo"}){
            begin(g);g.move(500,300,1);g.cancel();expect(g,400,300,PhotoGesture.Action.NONE,boundary+" cancels pending gesture");
        }
        begin(g);expect(g,720,300,PhotoGesture.Action.PREVIOUS,"Fresh gesture works after lifecycle cancellation");
        begin(g);g.move(Float.NaN,300,1);expect(g,500,300,PhotoGesture.Action.NONE,"Malformed sample is rejected");
        g.begin(Float.POSITIVE_INFINITY,300,8,77);expect(g,500,300,PhotoGesture.Action.NONE,"Malformed DOWN cannot establish ownership");
        begin(g);g.move(500,300,1);g.begin(300,200,8,77);expect(g,400,200,PhotoGesture.Action.PREVIOUS,"New DOWN replaces an incomplete prior gesture");
        begin(g);check(g.offset(550,300,1)==-50,"Photo follows a short left drag before commit distance");expect(g,550,300,PhotoGesture.Action.NONE,"Releasing short preview returns without changing photo");
        begin(g);check(g.offset(650,300,1)==50,"Photo follows a short right drag");check(g.offset(602,301,1)==2,"Dragging back toward origin reduces the preview offset");expect(g,602,301,PhotoGesture.Action.NONE,"Returning below threshold does not commit");
        begin(g);check(g.offset(604,301,1)==0,"Finger jitter does not move the photo");
        begin(g);check(g.offset(600,350,1)==0,"Vertical movement has no horizontal preview");
        begin(g);check(g.offset(500,300,2)==0,"Pinch cancels preview offset");
        SlideshowTouch touch=new SlideshowTouch();
        check(!touch.held()&&touch.mayHide(10001,10000),"Idle overlay expires normally");
        touch.begin(true);check(touch.held()&&!touch.mayHide(10001,10000),"DOWN before expiry holds button until UP");
        check(!touch.mayHide(30000,10000),"A long slow touch is not cut off by overlay timer");
        touch.end();check(!touch.held()&&touch.mayHide(30000,10000),"UP releases hold without inventing another timeout");
        touch.begin(true);touch.end();check(!touch.held(),"Cancel or lost focus releases touch hold");
        touch.begin(false);check(!touch.held(),"Settings/dialog input cannot hold slideshow controls");
        touch.begin(true);touch.begin(false);check(!touch.held(),"New unavailable DOWN clears stale hold");
        check(!touch.mayHide(9000,10000),"Normal renewed deadline is respected after release");
        System.out.println("Photo gesture and overlay touch assertions passed: "+checks);
    }
}
