package com.klownicle.familyframe;
import java.text.SimpleDateFormat;import java.util.*;

/** Shared primitive defaults and pure presentation rules; never uses the photo's EXIF date. */
final class OverlayPolicy {
    static final Map<String,String> DEFAULTS=new LinkedHashMap<>();
    static {String[][] values={{"showWeather","false"},{"weatherLocationSet","false"},{"weatherLatitude","0"},{"weatherLongitude","0"},{"weatherLocationName",""},{"weatherUnits","fahrenheit"},{"weatherTextSize","22"},{"weatherPosition","right"},{"weatherDetails","false"},{"showClock","false"},{"clockFormat","full-12"},{"clockTextSize","26"},{"clockPosition","left"}};for(String[] value:values)DEFAULTS.put(value[0],value[1]);}
    static final String[] FORMATS={"full-12","full-24","compact-12","compact-24","time-12","time-24","date"};
    static final String[] FORMAT_NAMES={"Full date + 12-hour time","Full date + 24-hour time","Short date + 12-hour time","Short date + 24-hour time","Time only · 12-hour","Time only · 24-hour","Date only"};
    static int[] sizes(int current,int[] presets){TreeSet<Integer> values=new TreeSet<>();for(int value:presets)values.add(value);values.add(current);int[] result=new int[values.size()];int i=0;for(int value:values)result[i++]=value;return result;}
    static boolean clockFirst(int clockWidth,int clockHeight,int weatherWidth,int weatherHeight){return clockWidth<weatherWidth||clockWidth==weatherWidth&&clockHeight<=weatherHeight;}
    static Object value(String key,String text){if(key.equals("weatherLatitude")||key.equals("weatherLongitude"))return Double.parseDouble(text);if(key.equals("weatherTextSize")||key.equals("clockTextSize"))return Integer.parseInt(text);if(key.equals("showWeather")||key.equals("weatherLocationSet")||key.equals("weatherDetails")||key.equals("showClock"))return Boolean.parseBoolean(text);return text;}
    static String clock(String format,String zone,long now){String pattern="h:mm a\nEEEE, MMMM d, yyyy";switch(format){case"full-24":pattern="HH:mm\nEEEE, MMMM d, yyyy";break;case"compact-12":pattern="h:mm a\nEEE, MMM d";break;case"compact-24":pattern="HH:mm\nEEE, MMM d";break;case"time-12":pattern="h:mm a";break;case"time-24":pattern="HH:mm";break;case"date":pattern="EEEE, MMMM d, yyyy";}SimpleDateFormat f=new SimpleDateFormat(pattern,Locale.US);f.setTimeZone(TimeZone.getTimeZone(zone));return f.format(new Date(now));}
    static String locationKey(double latitude,double longitude){return String.format(Locale.US,"%.4f,%.4f",latitude,longitude);}
    static boolean usable(long fetched,long now){return fetched>0&&fetched<=now+300000&&fetched>=now-21600000;}
    static String temperature(double c,boolean fahrenheit){return Double.isNaN(c)||Double.isInfinite(c)?"—":Math.round(fahrenheit?c*9/5+32:c)+"°";}
    static String description(int code,boolean day){if(code==0)return day?"Clear sky":"Clear night";if(code==1)return"Mainly clear";if(code==2)return"Partly cloudy";if(code==3)return"Overcast";if(code==45||code==48)return"Fog";if(code>=51&&code<=57)return"Drizzle";if(code>=61&&code<=67)return"Rain";if(code>=71&&code<=77)return"Snow";if(code>=80&&code<=82)return"Rain showers";if(code==85||code==86)return"Snow showers";if(code>=95&&code<=99)return"Thunderstorms";return"Weather unavailable";}
}
