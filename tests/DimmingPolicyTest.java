package com.klownicle.familyframe;
import java.time.*;
import java.util.*;
public final class DimmingPolicyTest {
 static int checks;static void check(boolean yes,String message){checks++;if(!yes)throw new AssertionError(message);}
 static long at(String iso){return Instant.parse(iso).toEpochMilli();}
 static DimmingPolicy.Config config(boolean on,boolean resume){return new DimmingPolicy.Config(on,2,resume,15,"20:00","08:00","America/New_York");}
 static DimmingPolicy.Result eval(DimmingPolicy p,DimmingPolicy.Config c,int b,String iso,long elapsed){return p.evaluate(c,b,at(iso),elapsed);}
 static DimmingPolicy copy(DimmingPolicy p){DimmingPolicy n=new DimmingPolicy();n.signature=p.signature;n.previousBase=p.previousBase;n.manualCycle=p.manualCycle;n.untilWall=p.untilWall;n.untilElapsed=p.untilElapsed;n.cancelled=p.cancelled;n.baseline=p.baseline;n.baselineCycle=p.baselineCycle;n.baselineClosed=p.baselineClosed;return n;}
 public static void main(String[] args){
  check("false".equals(DisplaySettings.DEFAULTS.get("simulatedDimmingEnabled")),"Simulation defaults Off");
  DimmingPolicy p=new DimmingPolicy();DimmingPolicy.Config on=config(true,true);
  check(eval(p,config(false,true),70,"2026-12-09T23:00:00Z",1).brightness==70,"Off preserves configured brightness");
  DimmingPolicy.Result half=eval(p,on,70,"2026-12-10T00:00:00Z",2);check(half.brightness==35&&half.percent==50&&half.phase.equals("dimming"),"Enabling at7pm catches up halfway through a6-8pm window");
  check(half.restore==null,"Automatic fading never overwrites the normal setting");
  DimmingPolicy boot=new DimmingPolicy();check(eval(boot,on,70,"2026-12-10T00:00:00Z",3).brightness==35,"Startup mid-window catches up immediately");
  check(eval(new DimmingPolicy(),on,70,"2026-12-09T22:59:59Z",4).phase.equals("waiting"),"Before window waits at normal level");
  check(eval(new DimmingPolicy(),on,70,"2026-12-09T23:00:00Z",5).brightness==70,"Start boundary uses full baseline");
  int prior=71;DimmingPolicy fade=new DimmingPolicy();for(int minute=0;minute<120;minute++){int b=fade.evaluate(on,70,at("2026-12-09T23:00:00Z")+minute*60000L,minute*60000L).brightness;check(b<=prior&&b>=0,"Fade is gradual and never increases");prior=b;}
  check(eval(fade,on,70,"2026-12-10T01:00:00Z",8000000).phase.equals("sleeping"),"Exact sleep boundary ends simulation");
  check(eval(fade,on,70,"2026-12-10T13:00:00Z",9000000).brightness==70,"Morning wake returns to pre-simulation brightness");
  DimmingPolicy held=new DimmingPolicy();eval(held,on,70,"2026-12-09T23:00:00Z",1000);
  DimmingPolicy.Result manual=eval(held,on,80,"2026-12-10T00:00:00Z",3601000);check(manual.brightness==80&&manual.phase.equals("override")&&manual.percent==50,"Brightness edit is immediate while progress continues");
  check(eval(copy(held),on,80,"2026-12-10T00:10:00Z",4201000).phase.equals("override"),"Manual hold survives app restart");
  DimmingPolicy.Result resumed=eval(held,on,80,"2026-12-10T00:15:00Z",4501000);check(resumed.brightness==26&&Integer.valueOf(70).equals(resumed.restore),"After hold return to original baseline curve, not the temporary override");
  check(eval(held,on,70,"2026-12-10T00:16:00Z",4561000).restore==null,"Returning normal setting cannot restart the manual hold");
  DimmingPolicy cancelled=new DimmingPolicy();DimmingPolicy.Config noReturn=config(true,false);eval(cancelled,noReturn,70,"2026-12-09T23:00:00Z",1);
  check(eval(cancelled,noReturn,90,"2026-12-10T00:00:00Z",3600001).phase.equals("cancelled"),"Return Off cancels the current cycle after an edit");
  check(eval(copy(cancelled),noReturn,90,"2026-12-10T00:45:00Z",6300001).brightness==90,"Cancellation survives restart until sleep");
  DimmingPolicy.Result night=eval(cancelled,noReturn,90,"2026-12-10T01:00:00Z",7200001);check(night.brightness==70&&Integer.valueOf(70).equals(night.restore),"Temporary edit is restored for sleep/wake");
  check(eval(cancelled,noReturn,70,"2026-12-11T00:00:00Z",90000001).phase.equals("dimming"),"Cancellation is scoped to one sleep cycle");
  DimmingPolicy reboot=new DimmingPolicy();eval(reboot,noReturn,70,"2026-12-09T23:00:00Z",1);eval(reboot,noReturn,90,"2026-12-10T00:00:00Z",3600001);DimmingPolicy.Result morning=eval(copy(reboot),noReturn,90,"2026-12-10T14:00:00Z",1000);check(morning.brightness==70&&Integer.valueOf(70).equals(morning.restore),"Boot after a skipped sleep restores the saved baseline");
  DimmingPolicy.Result outside=eval(new DimmingPolicy(),on,55,"2026-12-10T14:00:00Z",2);check(outside.brightness==55&&outside.restore==null,"Outside simulation a new normal brightness is respected");
  DimmingPolicy disabled=new DimmingPolicy();eval(disabled,on,70,"2026-12-09T23:00:00Z",1);eval(disabled,on,90,"2026-12-10T00:00:00Z",3600001);check(Integer.valueOf(70).equals(eval(disabled,config(false,true),90,"2026-12-10T00:01:00Z",3660001).restore),"Disabling simulation restores baseline immediately");
  for(int hours=1;hours<=6;hours++){DimmingPolicy.Config c=new DimmingPolicy.Config(true,hours,true,60,"20:00","08:00","America/New_York");long sleep=at("2026-12-10T01:00:00Z");DimmingPolicy.Result r=new DimmingPolicy().evaluate(c,70,sleep-hours*1800000L,1);check(r.brightness==35&&r.percent==50,"All1-6hour windows have the expected midpoint");}
  DimmingPolicy.Config overnight=new DimmingPolicy.Config(true,6,true,15,"02:00","08:00","America/New_York");check(eval(new DimmingPolicy(),overnight,70,"2026-12-10T04:00:00Z",1).brightness==35,"Dimming can start on the previous date");
  for(String instant:new String[]{"2026-03-08T06:30:00Z","2026-11-01T07:30:00Z"})check(eval(new DimmingPolicy(),new DimmingPolicy.Config(true,3,true,15,"04:00","08:00","America/New_York"),70,instant,1).brightness==35,"DST windows use actual elapsed hours");
  check(eval(new DimmingPolicy(),new DimmingPolicy.Config(true,2,true,15,"00:00","00:00","UTC"),70,"2026-12-10T00:00:00Z",1).phase.equals("no-schedule"),"No sleep schedule means no dimming");
  Set<String> attached=new HashSet<>(Arrays.asList("a","b"));check(!LibraryTogglePolicy.mayDisable(attached,new HashSet<>(Arrays.asList("b")),"a"),"Offline last enabled library cannot be disabled");check(LibraryTogglePolicy.mayDisable(attached,Collections.emptySet(),"a"),"One of multiple enabled libraries may be disabled");
  System.out.println("Passed "+checks+" dimming/startup/baseline/override/library assertions.");
 }
}
