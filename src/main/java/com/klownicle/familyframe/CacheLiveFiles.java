package com.klownicle.familyframe;

import java.io.File;
import java.util.*;

/** Process-wide pins survive Activity/store replacement. No network lock is taken here. */
final class CacheLiveFiles {
    private static final Map<String,Integer> pins=new HashMap<>();
    private static final Map<String,String> photoStages=new HashMap<>();
    static synchronized void pin(File file){String key=file.getAbsolutePath();pins.put(key,pins.getOrDefault(key,0)+1);}
    static synchronized void release(File file){String key=file.getAbsolutePath();int count=pins.getOrDefault(key,0);if(count<=1)pins.remove(key);else pins.put(key,count-1);}
    static synchronized boolean pinned(File file){return pins.getOrDefault(file.getAbsolutePath(),0)>0;}
    static synchronized boolean stage(File directory,File partial){
        String parent=directory.getAbsolutePath();if(!parent.equals(partial.getParentFile().getAbsolutePath())||photoStages.containsKey(parent))return false;
        photoStages.put(parent,partial.getAbsolutePath());pin(partial);return true;
    }
    static synchronized void releaseStage(File directory,File partial){
        String parent=directory.getAbsolutePath();if(partial.getAbsolutePath().equals(photoStages.get(parent))){photoStages.remove(parent);release(partial);}
    }
}
