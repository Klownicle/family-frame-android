package com.klownicle.familyframe;
public final class StartupUpdateTest {
 private static int checks;private static void check(boolean yes,String message){checks++;if(!yes)throw new AssertionError(message);}
 public static void main(String[] args){
  check(StartupUpdate.enabled(null)&&StartupUpdate.enabled(true)&&!StartupUpdate.enabled(false),"Defaults on, explicit opt-out");
  StartupUpdate policy=new StartupUpdate();check(!policy.offer(false,false,31,32,0),"Disabled suppresses");check(!policy.offer(true,true,31,32,0),"Defer in busy UI");
  for(Object value:new Object[]{null,30,31,"32",32.0})check(!policy.offer(true,false,31,value,0),"Reject missing/old/malformed version");
  check(policy.offer(true,false,31,32,1000),"New version offers");check(policy.pending(32),"Notice pending");check(!policy.offer(true,false,31,32,999999999L)&&policy.pending(32),"No timeout or duplicate prompt, still pending days later");
  policy.dismiss();check(!policy.pending(32)&&!policy.install(1000000000L),"Do Not Update cannot install");check(!policy.offer(true,false,31,32,1000000001L),"Dismissed version stays dismissed this session");
  check(policy.offer(true,false,31,33,1000000002L),"Higher version re-prompts");check(policy.pending(33)&&!policy.pending(32),"Latest notice replaces old version");check(policy.install(Long.MAX_VALUE),"Only explicit update action, no deadline");check(!policy.install(Long.MAX_VALUE),"Cannot install twice");
  StartupUpdate reboot=new StartupUpdate();check(reboot.offer(true,false,31,33,0),"Cold launch/reboot prompts again for latest even previously dismissed");check(!new StartupUpdate().offer(false,false,31,33,0),"Reboot honors startup opt-out");
  StartupUpdate empty=new StartupUpdate();check(!empty.offer(true,false,31,null,0)&&empty.offer(true,false,31,34,60000),"Newly approved release discovered after startup still prompts");
  System.out.println("Persistent update-notice policy assertions passed: "+checks);
 }
}
