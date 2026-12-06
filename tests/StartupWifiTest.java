package com.klownicle.familyframe;

public final class StartupWifiTest {
    private static int checks;
    private static void check(boolean condition,String name){checks++;if(!condition)throw new AssertionError(name);}
    private static StartupWifi.Association OFF=StartupWifi.Association.DISCONNECTED,ON=StartupWifi.Association.ASSOCIATED,UNKNOWN=StartupWifi.Association.UNKNOWN;
    public static void main(String[] args){
        StartupWifi grace=new StartupWifi(100);
        check(grace.poll(OFF,8099,false)==StartupWifi.Action.NONE&&!grace.finished(),"Eight-second boot grace");
        check(grace.poll(OFF,8100,false)==StartupWifi.Action.SHOW,"Disconnected after grace offers choice");
        check(grace.secondsLeft(8100)==15&&!grace.finished(),"Visible choice starts15-second clock");
        check(!grace.expire(23099),"No early timeout");check(grace.expire(23100)&&grace.offlineChosen()&&grace.finished(),"Idle timeout chooses offline");
        check(!grace.connect(23100),"Timeout never opens Wi-Fi");check(grace.poll(OFF,30000,false)==StartupWifi.Action.NONE,"No repeat prompt while disconnected");
        grace.poll(ON,31000,false);check(!grace.offlineChosen(),"Later association releases deferred startup work without another prompt");
        StartupWifi hotspot=new StartupWifi(0);check(hotspot.poll(ON,1,false)==StartupWifi.Action.NONE&&hotspot.finished(),"Associated hotspot needs no Internet validation");
        check(hotspot.poll(OFF,9000,false)==StartupWifi.Action.NONE,"No repeat on later route loss in same process");
        StartupWifi automatic=new StartupWifi(0);automatic.poll(OFF,8000,false);check(automatic.poll(ON,9000,false)==StartupWifi.Action.DISMISS&&automatic.finished()&&!automatic.offlineChosen(),"Auto association dismisses without navigation");
        automatic.dismiss();check(!automatic.offlineChosen(),"Dialog dismiss callback cannot undo connected decision");
        StartupWifi busy=new StartupWifi(0);check(busy.poll(OFF,9000,true)==StartupWifi.Action.NONE&&!busy.finished(),"Other modal/settings defer rather than stack");
        check(busy.poll(OFF,10000,false)==StartupWifi.Action.SHOW,"Offer once native UI is idle");check(busy.connect(10001)&&busy.finished(),"Explicit Connect ends startup timer");
        check(!busy.expire(30000)&&busy.poll(OFF,40000,false)==StartupWifi.Action.NONE,"Engaged Wi-Fi page cannot time out or re-prompt");
        StartupWifi unknown=new StartupWifi(0);check(unknown.poll(UNKNOWN,8000,false)==StartupWifi.Action.NONE&&unknown.finished(),"Unknown association does not falsely request network change");
        StartupWifi manual=new StartupWifi(0);manual.engage();check(manual.poll(OFF,9000,false)==StartupWifi.Action.NONE&&manual.finished(),"Manual Wi-Fi page satisfies startup decision");
        StartupWifi cancel=new StartupWifi(0);cancel.poll(OFF,8000,false);cancel.dismiss();check(cancel.finished()&&cancel.offlineChosen(),"Cancel/leaving the activity returns offline");
        StartupWifi deadline=new StartupWifi(0);deadline.poll(OFF,8000,false);check(!deadline.connect(23000)&&deadline.offlineChosen(),"Late Connect cannot navigate after timeout");
        System.out.println("Startup Wi-Fi policy assertions passed: "+checks);
    }
}
