package com.klownicle.familyframe;

/** Deliberately excludes exception messages, request addresses, payloads and credentials. */
final class TransportDiagnostics {
    static String failure(boolean download,Class<?> kind,int status){
        String name=kind==null?"Unknown":kind.getSimpleName();
        if(!name.matches("[A-Za-z0-9_$]{1,64}"))name="Unknown";
        return (download?"download":"json")+" failure type="+name+" http="+(status>=100&&status<=599?Integer.toString(status):"unknown");
    }
}
