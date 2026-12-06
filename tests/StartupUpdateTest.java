package com.klownicle.familyframe;

public final class StartupUpdateTest {
    private static int checks;
    private static void check(boolean condition,String name){checks++;if(!condition)throw new AssertionError(name);}
    public static void main(String[] args){
        check(StartupUpdate.enabled(null),"Startup check defaults on");check(StartupUpdate.enabled(true),"Explicit on");check(!StartupUpdate.enabled(false),"Explicit off");
        StartupUpdate disabled=new StartupUpdate();check(!disabled.offer(false,false,9,10,0),"Disabled suppresses startup offer");check(!disabled.offer(true,false,9,10,100),"Re-enabling does not create repeat prompt in same launch");
        StartupUpdate busy=new StartupUpdate();check(!busy.offer(true,true,9,10,0),"Permission/setup UI defers offer");check(busy.offer(true,false,9,10,100),"Offer after setup closes");
        check(!busy.offer(true,false,9,11,200),"New poll never repeats startup prompt");
        for(Object candidate:new Object[]{null,8,9,"10",10.0}){StartupUpdate none=new StartupUpdate();check(!none.offer(true,false,9,candidate,0),"Missing/old/malformed update does not offer");check(!none.offer(true,false,9,10,1),"No later poll spam after first decision");}
        StartupUpdate timeout=new StartupUpdate();check(timeout.offer(true,false,9,10,1000),"New release offered");check(timeout.secondsLeft(1000)==15,"15-second countdown");check(timeout.secondsLeft(15999)==1&&!timeout.expire(15999),"Does not expire early");check(timeout.expire(16000),"Dismiss at deadline");check(!timeout.install(16000),"Expiry never installs");check(!timeout.expire(17000),"No duplicate dismissal");
        StartupUpdate clicked=new StartupUpdate();clicked.offer(true,false,9,10,1000);check(clicked.install(2000),"Explicit pre-deadline action permits verified download flow");check(!clicked.install(2001),"Duplicate action cannot install twice");check(!clicked.expire(17000),"Timer cannot act after explicit choice");
        StartupUpdate later=new StartupUpdate();later.offer(true,false,9,10,0);later.dismiss();check(!later.install(1),"Not now/cancel prevents installation");
        StartupUpdate late=new StartupUpdate();late.offer(true,false,9,10,0);check(!late.install(15000),"Click at deadline cannot bypass timeout");
        System.out.println("Startup update decision assertions passed: "+checks);
    }
}
