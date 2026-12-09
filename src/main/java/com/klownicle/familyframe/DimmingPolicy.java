package com.klownicle.familyframe;

import java.time.*;
import java.util.Locale;

/** Fade ticks derive display brightness. Temporary manual overrides restore the saved normal level. */
final class DimmingPolicy {
    static final class Config {
        final boolean enabled,resume;final int hours,delay;final String start,end,zone;
        Config(boolean enabled,int hours,boolean resume,int delay,String start,String end,String zone){this.enabled=enabled;this.hours=Math.max(1,Math.min(6,hours));this.resume=resume;this.delay=Math.max(1,Math.min(60,delay));this.start=start;this.end=end;this.zone=zone;}
        String signature(){return enabled+"|"+hours+"|"+start+"|"+end+"|"+zone;}
    }
    static final class Result {
        final int brightness;final double percent;final String phase,text;final Integer restore;
        Result(int brightness,double percent,String phase,String text){this(brightness,percent,phase,text,null);}
        Result(int brightness,double percent,String phase,String text,Integer restore){this.brightness=brightness;this.percent=percent;this.phase=phase;this.text=text;this.restore=restore;}
    }
    String signature="",manualCycle="",baselineCycle="";int previousBase=-1,baseline=-1;long untilWall,untilElapsed;boolean cancelled,baselineClosed;
    private static final class Window {long sleep,begin;boolean sleeping;}
    private static Window window(Config c,long wall){
        ZoneId zone=ZoneId.of(c.zone);ZonedDateTime now=Instant.ofEpochMilli(wall).atZone(zone);LocalTime a=LocalTime.parse(c.start),b=LocalTime.parse(c.end);if(a.equals(b))return null;
        Window w=new Window();
        for(int offset=-1;offset<=0;offset++){LocalDate day=now.toLocalDate().plusDays(offset);ZonedDateTime start=day.atTime(a).atZone(zone),end=day.plusDays(b.isAfter(a)?0:1).atTime(b).atZone(zone);if(!now.isBefore(start)&&now.isBefore(end)){w.sleep=start.toInstant().toEpochMilli();w.sleeping=true;w.begin=w.sleep-c.hours*3600000L;return w;}}
        ZonedDateTime next=now.toLocalDate().atTime(a).atZone(zone);if(!next.isAfter(now))next=now.toLocalDate().plusDays(1).atTime(a).atZone(zone);w.sleep=next.toInstant().toEpochMilli();w.begin=w.sleep-c.hours*3600000L;return w;
    }
    Result evaluate(Config c,int configured,long wall,long elapsed){
        int base=Math.max(0,Math.min(100,configured));boolean edited=previousBase>=0&&base!=previousBase,changed=!c.signature().equals(signature);Window w=null;
        try{if(c.enabled)w=window(c,wall);}catch(Exception ignored){}
        boolean active=c.enabled&&w!=null&&!w.sleeping&&wall>=w.begin;String cycle=w==null?"":Long.toString(w.sleep);Integer restore=null;
        if(baseline>=0&&!baselineClosed&&(!active||!cycle.equals(baselineCycle))){if(!edited&&base!=baseline){restore=baseline;base=baseline;}baselineClosed=true;}
        if(changed){signature=c.signature();manualCycle="";untilWall=untilElapsed=0;cancelled=false;edited=false;}
        if(active&&(baselineClosed||!cycle.equals(baselineCycle))){baseline=base;baselineCycle=cycle;baselineClosed=false;}
        previousBase=base;
        if(!c.enabled)return new Result(base,0,"off","Simulated dimming is off.",restore);
        if(w==null)return new Result(base,0,"no-schedule","Set different valid sleep and wake times to use simulated dimming.",restore);
        if(w.sleeping)return new Result(base,100,"sleeping","Simulation complete · scheduled sleep. Touch wake uses normal brightness.",restore);
        if(!active)return new Result(base,0,"waiting","Waiting for the next dimming window · 0% complete.",restore);
        double progress=Math.max(0,Math.min(1,(double)(wall-w.begin)/(w.sleep-w.begin)));
        if(edited){manualCycle=cycle;cancelled=!c.resume;untilWall=wall+c.delay*60000L;untilElapsed=elapsed+c.delay*60000L;}
        if(cycle.equals(manualCycle)&&!c.resume)cancelled=true;
        String prefix=String.format(Locale.US,"Simulation %.0f%% complete",progress*100);
        if(cycle.equals(manualCycle)&&cancelled)return new Result(base,progress*100,"cancelled",prefix+" · cancelled for this sleep cycle after a brightness change.",restore);
        if(cycle.equals(manualCycle)&&wall<untilWall&&elapsed<untilElapsed){long left=Math.min(untilWall-wall,untilElapsed-elapsed);return new Result(base,progress*100,"override",prefix+" · manual brightness; resumes in "+Math.max(1,(left+59999)/60000)+" min.",restore);}
        if(cycle.equals(manualCycle)&&!edited&&base!=baseline){restore=baseline;previousBase=baseline;}
        int requested=(int)Math.round(baseline*(1-progress));return new Result(requested,progress*100,"dimming",prefix+" · requested brightness "+requested+"% (normal "+baseline+"%).",restore);
    }
}
