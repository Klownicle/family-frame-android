package com.klownicle.familyframe;

import android.os.SystemClock;
import java.io.IOException;
import java.net.*;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** Public time requests carry no frame credentials. HTTPS certificate/hostname verification stays enabled. */
final class DeviceClock {
    static final class Sample {final long millis;final String source;Sample(long millis,String source){this.millis=millis;this.source=source;}}
    static Sample fetch()throws Exception{
        for(String server:new String[]{"162.159.200.1","162.159.200.123","time.nist.gov","time.cloudflare.com"})try{
            byte[] request=ClockPolicy.request(new SecureRandom()),buffer=new byte[512];
            try(DatagramSocket socket=new DatagramSocket()){
                socket.connect(InetAddress.getByName(server),123);socket.setSoTimeout(3500);long started=SystemClock.elapsedRealtime();
                socket.send(new DatagramPacket(request,request.length));DatagramPacket reply=new DatagramPacket(buffer,buffer.length);socket.receive(reply);
                return new Sample(ClockPolicy.response(Arrays.copyOf(buffer,reply.getLength()),request,SystemClock.elapsedRealtime()-started),server+" (NTP)");
            }
        }catch(Exception ignored){}
        // A validated HTTPS Date is useful on networks that block UDP/123. It cannot bypass an invalid device date.
        HttpsURLConnection connection=(HttpsURLConnection)new URL("https://www.time.gov/").openConnection();
        try{connection.setInstanceFollowRedirects(false);connection.setRequestMethod("HEAD");connection.setConnectTimeout(4000);connection.setReadTimeout(4000);connection.setUseCaches(false);connection.setRequestProperty("User-Agent","FamilyFrame-Time/1.0");int code=connection.getResponseCode();long date=connection.getDate();if(code<200||code>=400||!ClockPolicy.allowed(date))throw new IOException("Public time unavailable.");return new Sample(date,"time.gov (HTTPS Date)");}finally{connection.disconnect();}
    }
    static void set(long millis)throws Exception{
        if(!ClockPolicy.allowed(millis))throw new IOException("Choose a date between 2020 and 2037.");
        String output=MaintenanceProbe.runFixed(new String[]{"/system/xbin/su","0","/system/bin/service","call","alarm","2","i64",Long.toString(millis)});
        if(!output.contains("00000001")||Math.abs(System.currentTimeMillis()-millis)>10000)throw new IOException("Android did not confirm the time update.");
    }
    static void zone(String zone)throws Exception{
        if(!Arrays.asList(TimeZone.getAvailableIDs()).contains(zone))throw new IOException("Unknown time zone.");
        MaintenanceProbe.runFixed(new String[]{"/system/xbin/su","0","/system/bin/service","call","alarm","3","s16",zone});TimeZone.setDefault(null);
    }
    static String certificate(FrameConfig config)throws Exception{
        if(config==null||!config.serverUrl.startsWith("https://"))return "The configured connection uses HTTP. It has no HTTPS certificate.";
        HttpsURLConnection connection=(HttpsURLConnection)new URL(config.serverUrl+"/healthz").openConnection();
        try{connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(6000);connection.setReadTimeout(6000);connection.setRequestMethod("HEAD");connection.getResponseCode();Certificate[] chain=connection.getServerCertificates();if(chain.length==0||!(chain[0] instanceof X509Certificate))throw new IOException();
            X509Certificate leaf=(X509Certificate)chain[0];leaf.checkValidity();SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'",Locale.US);fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
            return "HTTPS certificate and hostname verified.\n\nHost: "+new URI(config.serverUrl).getHost()+"\nValid from: "+fmt.format(leaf.getNotBefore())+"\nValid until: "+fmt.format(leaf.getNotAfter())+"\nFrame clock: "+fmt.format(new Date())+"\n\nThis checks TLS. The proxy header and frame login are separate checks.";
        }finally{connection.disconnect();}
    }
}
