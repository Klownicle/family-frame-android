package com.klownicle.familyframe;

import java.util.*;

/** A short first-view queue for additions to an established collection, never an automatic display action. */
final class NewPhotoQueue {
    private final int capacity;
    private String collection="";
    private boolean baseline;
    private Set<String> known=new HashSet<>();
    private final Set<String> awaitingDownload=new HashSet<>();
    private final LinkedHashSet<String> ready=new LinkedHashSet<>();
    NewPhotoQueue(int capacity){this.capacity=capacity;}
    synchronized void seed(String collection,Collection<String> ids,boolean valid){
        this.collection=collection;baseline=valid;known=new HashSet<>(ids);awaitingDownload.clear();ready.clear();
    }
    synchronized void manifest(String collection,Collection<String> ids){
        Set<String> assigned=new HashSet<>(ids);
        if(!baseline||!this.collection.equals(collection)){seed(collection,ids,true);return;}
        for(String id:assigned)if(!known.contains(id))awaitingDownload.add(id);
        awaitingDownload.retainAll(assigned);ready.retainAll(assigned);known=assigned;
    }
    synchronized void downloaded(String collection,String id){
        if(!this.collection.equals(collection)||!known.contains(id)||!awaitingDownload.remove(id))return;
        ready.add(id);
        while(ready.size()>capacity)ready.remove(ready.iterator().next());
    }
    synchronized String take(String collection,Set<String> available,String current){
        if(!this.collection.equals(collection))return null;
        Iterator<String> iterator=ready.iterator();
        while(iterator.hasNext()){
            String next=iterator.next();iterator.remove();
            if(available.contains(next)&&!next.equals(current))return next;
        }
        return null;
    }
    synchronized int size(){return ready.size();}
}
