package com.klownicle.familyframe;
import android.content.SharedPreferences;
import org.json.JSONObject;
/** Small durable override state; no growing history and no writes on ordinary fade ticks. */
final class DimmingControl {
    private final SharedPreferences preferences;private final DimmingPolicy policy=new DimmingPolicy();private String saved;
    private volatile DimmingPolicy.Result current=new DimmingPolicy.Result(75,0,"off","Simulated dimming is off.");
    DimmingControl(SharedPreferences preferences){this.preferences=preferences;policy.signature=preferences.getString("signature","");policy.manualCycle=preferences.getString("cycle","");policy.previousBase=preferences.getInt("base",-1);policy.untilWall=preferences.getLong("untilWall",0);policy.untilElapsed=preferences.getLong("untilElapsed",0);policy.cancelled=preferences.getBoolean("cancelled",false);policy.baseline=preferences.getInt("baseline",-1);policy.baselineCycle=preferences.getString("baselineCycle","");policy.baselineClosed=preferences.getBoolean("baselineClosed",false);saved=state();}
    private String state(){return policy.signature+"|"+policy.manualCycle+"|"+policy.previousBase+"|"+policy.untilWall+"|"+policy.untilElapsed+"|"+policy.cancelled+"|"+policy.baseline+"|"+policy.baselineCycle+"|"+policy.baselineClosed;}
    DimmingPolicy.Result evaluate(JSONObject s,int base,long wall,long elapsed){current=policy.evaluate(new DimmingPolicy.Config(s.optBoolean("simulatedDimmingEnabled",false),s.optInt("simulatedDimmingHours",3),s.optBoolean("dimmingReturnEnabled",true),s.optInt("dimmingReturnMinutes",15),s.optString("sleepStart","22:00"),s.optString("sleepEnd","07:00"),s.optString("timezone","America/New_York")),base,wall,elapsed);String next=state();if(!next.equals(saved)){preferences.edit().putString("signature",policy.signature).putString("cycle",policy.manualCycle).putInt("base",policy.previousBase).putLong("untilWall",policy.untilWall).putLong("untilElapsed",policy.untilElapsed).putBoolean("cancelled",policy.cancelled).putInt("baseline",policy.baseline).putString("baselineCycle",policy.baselineCycle).putBoolean("baselineClosed",policy.baselineClosed).apply();saved=next;}return current;}
    String status(){return current.text;}
    JSONObject telemetry(){DimmingPolicy.Result r=current;try{return new JSONObject().put("phase",r.phase).put("percent",r.percent).put("brightness",r.brightness).put("status",r.text);}catch(Exception ignored){return new JSONObject();}}
}
