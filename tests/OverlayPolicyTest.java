package com.klownicle.familyframe;
import java.time.Instant;
public final class OverlayPolicyTest {
 public static void main(String[] args){int n=0;long now=Instant.parse("2026-12-07T17:05:00Z").toEpochMilli();
  for(String key:OverlayPolicy.FORMATS){String text=OverlayPolicy.clock(key,"America/New_York",now);if(text.isEmpty()||text.contains("17:05"))throw new AssertionError(key);n++;}
  if(!OverlayPolicy.clock("full-12","America/New_York",now).startsWith("12:05 PM\n"))throw new AssertionError();n++;
  if(!OverlayPolicy.clock("time-12","America/New_York",now).equals("12:05 PM"))throw new AssertionError();n++;
  if(!OverlayPolicy.clock("time-24","Asia/Tokyo",now).equals("02:05"))throw new AssertionError();n++;
  if(!OverlayPolicy.temperature(0,true).equals("32°")||!OverlayPolicy.temperature(0,false).equals("0°"))throw new AssertionError();n++;
  if(!OverlayPolicy.locationKey(0,0).equals("0.0000,0.0000")||!OverlayPolicy.locationKey(-12.3456,65.4321).equals("-12.3456,65.4321"))throw new AssertionError();n++;
  if(OverlayPolicy.usable(now-21600001,now)||OverlayPolicy.usable(now+300001,now)||!OverlayPolicy.usable(now,now))throw new AssertionError();n++;
  if(!OverlayPolicy.description(0,false).equals("Clear night")||!OverlayPolicy.description(95,true).equals("Thunderstorms"))throw new AssertionError();n++;
  if(!OverlayPolicy.DEFAULTS.get("showWeather").equals("false")||!OverlayPolicy.DEFAULTS.get("showClock").equals("false")||!OverlayPolicy.DEFAULTS.get("clockPosition").equals("left")||!OverlayPolicy.DEFAULTS.get("weatherPosition").equals("right"))throw new AssertionError();n++;
  if(!OverlayPolicy.clockFirst(200,60,260,80))throw new AssertionError();n++;
  if(OverlayPolicy.clockFirst(400,120,220,70))throw new AssertionError();n++;
  if(!OverlayPolicy.clockFirst(200,100,250,80))throw new AssertionError();n++;
  if(OverlayPolicy.clockFirst(400,60,300,180))throw new AssertionError("Width wins over area and height");n++;
  if(!OverlayPolicy.clockFirst(300,180,400,60))throw new AssertionError("Narrower tall box goes above wider short box");n++;
  if(OverlayPolicy.clockFirst(300,180,300,60))throw new AssertionError("Equal widths use height");n++;
  if(!OverlayPolicy.clockFirst(300,60,300,60))throw new AssertionError("Equal boxes are stable");n++;
  System.out.println("Passed "+n+" clock formats/time zones, weather display and default-policy checks.");
 }
}
