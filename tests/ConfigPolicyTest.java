package com.klownicle.familyframe;

import java.io.*;
import java.lang.reflect.*;
import java.net.HttpURLConnection;
import java.util.*;

/** Host JVM tests for policies that do not call Android APIs. No network requests. */
public final class ConfigPolicyTest {
    private static int passed;
    public static void main(String[] args) throws Exception {
        expectValid("https://frames.example.test", false);
        expectValid("https://frames.example.test:8443/", false);
        expectValid("http://127.0.0.1:8095", true);
        expectInvalid("http://frames.example.test", false);
        expectInvalid("https://user:password@frames.example.test", false);
        expectInvalid("https://frames.example.test/another-service", false);
        expectInvalid("https://frames.example.test?token=secret", false);
        expectInvalid("https://frames.example.test#fragment", false);
        expectInvalid("file:///etc/passwd", true);
        Map<String,String> valid=new LinkedHashMap<>(); valid.put("x-immich-client","private-test-value");
        FrameConfig config=new FrameConfig("https://frames.example.test","device-test-token",valid,false);passed++;
        for(String header:Arrays.asList("Authorization","Host","Cookie","Content-Length","Connection","bad\nheader")) {
            Map<String,String> invalid=new LinkedHashMap<>();invalid.put(header,"value");
            try{new FrameConfig("https://frames.example.test","token",invalid,false);throw new AssertionError("Accepted reserved header");}catch(IOException expected){passed++;}
        }
        Map<String,String> injected=new LinkedHashMap<>();injected.put("x-immich-client","value\r\nAuthorization: other");
        try{new FrameConfig("https://frames.example.test","token",injected,false);throw new AssertionError("Accepted header injection");}catch(IOException expected){passed++;}
        FrameClient client=new FrameClient(config);Method open=FrameClient.class.getDeclaredMethod("open",String.class,String.class,boolean.class);open.setAccessible(true);
        for(String address:Arrays.asList("https://other.example/api/photo","//other.example/api/photo","/api/\\other.example","/api/photo#fragment","/outside")) {
            try{open.invoke(client,address,"GET",true);throw new AssertionError("Accepted unsafe URL");}catch(InvocationTargetException expected){if(!(expected.getCause() instanceof IOException))throw expected;passed++;}
        }
        HttpURLConnection connection=(HttpURLConnection)open.invoke(client,"/api/frame/photos/one","GET",true);
        if(connection.getInstanceFollowRedirects())throw new AssertionError("Redirect following enabled");passed++;
        if(!"private-test-value".equals(connection.getRequestProperty("x-immich-client")))throw new AssertionError("Proxy header missing");passed++;
        if(connection.getConnectTimeout()<=0||connection.getReadTimeout()<=0)throw new AssertionError("Missing timeout");passed++;
        connection.disconnect();
        try{FrameConfig.read(new ByteArrayInputStream(new byte[33]),32);throw new AssertionError("Unbounded response");}catch(IOException expected){passed++;}
        SyncBatch large=new SyncBatch(1000,0,0,15000);
        if(large.next(0)!=0||large.next(15000)!=-1)throw new AssertionError("Batch ignored time budget");passed++;
        SyncBatch afterSlowFailure=new SyncBatch(1000,large.cursor(),16000,15000);
        if(afterSlowFailure.next(16000)!=1)throw new AssertionError("Slow first photo starves later photos");passed++;
        SyncBatch wrapping=new SyncBatch(3,2,0,15000);
        if(wrapping.next(0)!=2||wrapping.next(1)!=0||wrapping.next(2)!=1||wrapping.next(3)!=-1)throw new AssertionError("Batch repeats or skips a source position");passed++;
        if(new SyncBatch(0,90,0,15000).next(1)!=-1)throw new AssertionError("Empty assignment produced a photo");passed++;
        FrameConfig bound=new FrameConfig("https://frames.example.test","token",Collections.emptyMap(),false,"frame-123");
        if(!"frame-123".equals(bound.frameId))throw new AssertionError("Identity not retained");passed++;
        if(PhotoIdentity.filename("source-one","same-asset").equals(PhotoIdentity.filename("source-two","same-asset")))throw new AssertionError("Collections share an asset cache path");passed++;
        if(!PhotoIdentity.filename("source-one","same-asset").equals(PhotoIdentity.filename("source-one","same-asset")))throw new AssertionError("Cache identity is unstable");passed++;
        if(!PhotoIdentity.filename("../../source","../asset").matches("[0-9a-f]{64}_[0-9a-f]{64}\\.photo"))throw new AssertionError("Unsafe cache filename");passed++;
        if(!"ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad".equals(PhotoIdentity.hash("abc")))throw new AssertionError("Cache hash encoding changed");passed++;
        if(WifiPolicy.security("[WPA2-PSK-CCMP][ESS]")!=WifiPolicy.Security.WPA2_PERSONAL)throw new AssertionError("WPA2 personal not recognized");passed++;
        if(WifiPolicy.security("[WPA2-EAP-CCMP][ESS]")!=WifiPolicy.Security.ENTERPRISE)throw new AssertionError("Enterprise treated as personal");passed++;
        if(WifiPolicy.security("[ESS]")!=WifiPolicy.Security.OPEN)throw new AssertionError("Open network not recognized");passed++;
        if(WifiPolicy.security("[WEP][ESS]")!=WifiPolicy.Security.UNSUPPORTED||WifiPolicy.security("[WPA3-SAE-CCMP]")!=WifiPolicy.Security.UNSUPPORTED)throw new AssertionError("Unsupported security accepted");passed++;
        if(WifiPolicy.validPassword("short")||WifiPolicy.validPassword("pass\nword")||!WifiPolicy.validPassword("a-valid-password"))throw new AssertionError("Password bounds failed");passed++;
        if(!"\"a\\\"b\\\\c\"".equals(WifiPolicy.quoted("a\"b\\c")))throw new AssertionError("Wi-Fi quoting failed");passed++;
        System.out.println("Passed "+passed+" configuration and transport policy assertions. No network requests were sent.");
    }
    private static void expectValid(String url,boolean insecure)throws Exception{new FrameConfig(url,"token",Collections.emptyMap(),insecure);passed++;}
    private static void expectInvalid(String url,boolean insecure)throws Exception{try{new FrameConfig(url,"token",Collections.emptyMap(),insecure);throw new AssertionError("Accepted unsafe URL");}catch(IOException expected){passed++;}}
}
