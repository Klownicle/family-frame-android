package com.klownicle.familyframe;

public final class PhotoCountdownTest {
    private static int checks;private static void check(boolean value,String name){checks++;if(!value)throw new AssertionError(name);}
    private static boolean near(float a,float b){return Math.abs(a-b)<.001f;}
    public static void main(String[] args){
        PhotoCountdown clock=new PhotoCountdown();check(!clock.hasPhoto()&&!clock.animating(0)&&clock.fraction(0)==0,"No accepted image means no line or animation");
        clock.rendered(1000,16000,false);check(near(clock.fraction(1000),1),"Accepted render begins with full remaining line");check(near(clock.fraction(6000),2f/3),"Line tracks actual remaining photo time");
        clock.pause(6000);check(near(clock.fraction(60000),2f/3)&&!clock.animating(60000),"Pause freezes fraction even after original deadline");
        clock.resetDeadline(7000,22000,true);check(near(clock.fraction(7000),2f/3),"Existing playback reset on Pause cannot reset frozen line");
        clock.resetDeadline(60000,75000,false);check(near(clock.fraction(60000),1)&&clock.animating(60000),"Resume mirrors existing fresh-interval playback policy");check(near(clock.fraction(67500),.5f),"Resumed countdown remains monotonic");
        // Requesting another image is not an accepted render: no timer method is called at selection.
        float before=clock.fraction(68000);check(clock.fraction(69000)<before,"Old rendered photo keeps counting while a replacement is pending");
        clock.rendered(70000,83000,false);check(near(clock.fraction(70000),1)&&near(clock.fraction(76500),.5f),"Delayed decode resets at actual render and ends at unchanged playback deadline");
        check(clock.fraction(83000)==0&&!clock.animating(83000)&&clock.fraction(100000)==0,"Expired line becomes empty and stops requesting animation");
        clock.rendered(100000,115000,true);check(near(clock.fraction(300000),1)&&!clock.animating(300000),"Manual Next while paused starts a full frozen line for its actual new image");
        clock.rendered(400000,390000,true);check(near(clock.fraction(400000),1),"Paused slow decode still gets a fresh frozen visual interval");
        clock.resetDeadline(500000,515000,false);check(near(clock.fraction(506000),.6f),"Explicit existing settings/sleep exit deadline reset is mirrored");
        // Hidden/background drawing is suppressed by PhotoSurface without pausing this playback model.
        check(near(clock.fraction(510000),1f/3),"Time spent visually suppressed does not invent a playback pause");
        clock.clear();check(!clock.hasPhoto()&&clock.fraction(510000)==0&&!clock.animating(510000),"Revocation/empty/destroyed surface clears timing with bitmap");
        clock.rendered(600000,590000,false);check(clock.fraction(600000)==0&&!clock.animating(600000),"Already-expired playback never extends slideshow timing");
        clock.rendered(700000,715000,false);check(clock.fraction(699000)==1,"Unexpected earlier sample remains bounded");
        System.out.println("Photo countdown timeline assertions passed: "+checks);
    }
}
