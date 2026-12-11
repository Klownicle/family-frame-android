package com.klownicle.familyframe;
import java.time.Instant;
public class SleepPolicyTest {
 static int count;static void check(boolean value,String why){count++;if(!value)throw new AssertionError(why);}
 static long at(String date){return Instant.parse(date).toEpochMilli();}
 public static void main(String[] args){
  String power="/sys/devices/platform/backlight/backlight/backlight/bl_power",driver="/sys/bus/platform/drivers/pwm-backlight";
  check(BacklightHardware.supports(27,power,driver),"Supported PWM control is accepted without a firmware string");
  check(BacklightHardware.supports(28,power,driver),"Compatible API level does not require a firmware allowlist");
  check(!BacklightHardware.supports(26,power,driver),"Below-minimum runtime is rejected");
  check(!BacklightHardware.supports(27,power+"-other",driver)&&!BacklightHardware.supports(27,power,driver+"-other"),"Wrong control/driver remain blocked");
  String zone="America/New_York";
  check(SleepPolicy.scheduled("22:00","07:00",zone,at("2026-12-08T03:00:00Z")),"Night sleep begins inclusively at local 22:00");
  check(SleepPolicy.scheduled("22:00","07:00",zone,at("2026-12-08T11:59:59Z")),"Night sleep crosses midnight");
  check(!SleepPolicy.scheduled("22:00","07:00",zone,at("2026-12-08T12:00:00Z")),"Scheduled wake ends sleep exactly at 07:00");
  check(!SleepPolicy.scheduled("00:00","00:00",zone,at("2026-12-08T03:00:00Z")),"Equal times disable sleep");
  check(SleepPolicy.scheduled("10:00","12:00",zone,at("2026-12-08T15:00:00Z"))&&!SleepPolicy.scheduled("10:00","12:00",zone,at("2026-12-08T17:00:00Z")),"Daytime sleep honors both boundaries");
  check(SleepPolicy.scheduled("22:00","07:00",zone,at("2026-03-08T10:59:59Z"))&&!SleepPolicy.scheduled("22:00","07:00",zone,at("2026-03-08T11:00:00Z")),"Spring DST wake follows local hour");
  check(!SleepPolicy.scheduled("22:00","07:00",zone,at("2026-11-01T12:00:00Z")),"Autumn DST wake follows local hour");
  check(!SleepPolicy.scheduled("bad","07:00",zone,0)&&!SleepPolicy.scheduled("22:00","07:00","bad-zone",0),"Invalid schedules do not blank the light");
  long wake=SleepPolicy.wakeUntil(5000,1);check(wake==65000,"Default wake lasts exactly one monotonic minute");
  check(!SleepPolicy.asleep(true,true,64999,wake)&&SleepPolicy.asleep(true,true,65000,wake),"Return to sleep at exact wake deadline");
  check(!SleepPolicy.asleep(false,true,65000,wake),"Schedule end overrides expired temporary wake");
  check(!SleepPolicy.asleep(true,false,65000,wake),"Settings/background windows restore light instead of sleeping");
  for(int n:SleepPolicy.WAKE_MINUTES)check(SleepPolicy.wakeUntil(5000,n)==5000+n*60000L,"Every configured duration has the expected deadline");
  check(SleepPolicy.wakeMinutes(0)==1&&SleepPolicy.wakeMinutes(3)==1&&SleepPolicy.wakeMinutes(999)==1,"Malformed legacy/local durations fall back to one minute");
  long idle=SleepPolicy.touchWakeUntil(true,5000,1,0);
  idle=SleepPolicy.touchWakeUntil(true,64000,1,idle);
  check(idle==124000&&!SleepPolicy.asleep(true,true,65000,idle),"Touch near the original deadline grants a full new idle minute");
  check(!SleepPolicy.asleep(true,true,123999,idle)&&SleepPolicy.asleep(true,true,124000,idle),"Re-sleep follows the latest touch, not the initial wake tap");
  for(int n:SleepPolicy.WAKE_MINUTES){long renewed=SleepPolicy.touchWakeUntil(true,120000,n,idle);check(renewed==120000+n*60000L,"Every configured duration renews from touch activity");}
  for(int touch=0;touch<100;touch++)idle=SleepPolicy.touchWakeUntil(true,200000+touch*1000,1,idle);
  check(idle==359000&&!SleepPolicy.asleep(true,true,300000,idle),"Repeated touches and drag activity keep renewing the timer");
  check(SleepPolicy.touchWakeUntil(false,400000,1,idle)==idle,"Daytime touches cannot delay the next scheduled sleep");
  check(!SleepPolicy.asleep(false,true,idle,idle),"Morning wake remains awake even if the touch deadline expires");
  check(SleepPolicy.touchWakeUntil(true,500000,1,1000)==560000,"Touch in settings can renew an expired timer before returning to photos");
  SleepPolicy.Lease lease=new SleepPolicy.Lease();check(!lease.command("wake",1000)&&!lease.expired(8999),"Awake command renews lease");
  check(lease.command("sleep",2000)&&!lease.expired(9999)&&lease.expired(10000),"Missed heartbeat expires after eight seconds");
  check(lease.command("sleep",9000)&&!lease.expired(16999),"Sleep heartbeat renews watchdog without changing schedule");
  check(!lease.command("wake",10000),"Explicit wake immediately requests lamp on");
  try{lease.command("anything",11000);throw new AssertionError("Invalid root command accepted");}catch(IllegalArgumentException expected){count++;}
  System.out.println("Passed "+count+" sleep schedule, touch-wake duration and watchdog policy assertions.");
 }
}
