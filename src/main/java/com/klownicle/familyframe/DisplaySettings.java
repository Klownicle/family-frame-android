package com.klownicle.familyframe;
import java.util.*;
final class DisplaySettings {
    static final Map<String,String> DEFAULTS;
    static{Map<String,String> m=new LinkedHashMap<>();m.put("simulatedDimmingEnabled","false");m.put("simulatedDimmingHours","3");m.put("dimmingReturnEnabled","true");m.put("dimmingReturnMinutes","15");m.put("photoAlignment","bottom");DEFAULTS=Collections.unmodifiableMap(m);}
    static Object value(String key,String text){if(key.endsWith("Enabled"))return Boolean.parseBoolean(text);if(key.endsWith("Hours")||key.endsWith("Minutes"))return Integer.parseInt(text);return text;}
    private DisplaySettings(){}
}
