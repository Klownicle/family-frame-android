package com.klownicle.familyframe;

import android.net.wifi.WifiConfiguration;
import android.os.*;
import android.util.Base64;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** API27 system-UID helper: remove one confirmed saved identity via Android's Wi-Fi service.
 * No credential reads, supplicant-file edits, untargeted disconnects or connection changes.
 */
public final class RootWifiForget {
    static String identity(WifiConfiguration config){return config.allowedKeyManagement.toString()+"|"+config.allowedProtocols.toString()+"|"+config.allowedAuthAlgorithms.toString();}
    private static List<?> configurations(Object service,Class<?> api)throws Exception{
        Object slice=api.getMethod("getConfiguredNetworks").invoke(service);
        if(slice==null)throw new IllegalStateException("Saved list unavailable");
        return (List<?>)slice.getClass().getMethod("getList").invoke(slice);
    }
    public static void main(String[] args){try{forget(args);}catch(Exception ignored){System.out.println("NOT_FORGOTTEN");System.exit(1);}}
    private static void forget(String[] args)throws Exception{
        if(Build.VERSION.SDK_INT!=27||android.os.Process.myUid()!=1000||args.length!=3)throw new SecurityException("Unsupported Wi-Fi control");
        int id=Integer.parseInt(args[0]);if(id<0||args[1].length()>1024||args[2].length()>1024)throw new SecurityException("Invalid saved identity");
        String ssid=new String(Base64.decode(args[1],Base64.URL_SAFE|Base64.NO_WRAP),StandardCharsets.UTF_8);
        String security=new String(Base64.decode(args[2],Base64.URL_SAFE|Base64.NO_WRAP),StandardCharsets.UTF_8);
        Class<?> api=Class.forName("android.net.wifi.IWifiManager");
        Object binder=Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"wifi");
        Object service=Class.forName("android.net.wifi.IWifiManager$Stub").getMethod("asInterface",IBinder.class).invoke(null,binder);
        boolean found=false;
        for(Object item:configurations(service,api)){WifiConfiguration c=(WifiConfiguration)item;if(c.networkId==id){found=WifiPolicy.sameSavedNetwork(id,ssid,security,c.networkId,c.SSID,identity(c));break;}}
        if(!found)throw new SecurityException("Saved identity changed");
        if(!Boolean.TRUE.equals(api.getMethod("removeNetwork",int.class).invoke(service,id)))throw new IllegalStateException("Removal refused");
        for(Object item:configurations(service,api)){WifiConfiguration c=(WifiConfiguration)item;if(WifiPolicy.sameSavedNetwork(id,ssid,security,c.networkId,c.SSID,identity(c)))throw new IllegalStateException("Removal not confirmed");}
        System.out.println("FORGOTTEN");
    }
}
