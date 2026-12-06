package com.klownicle.familyframe;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.SystemClock;
import android.os.UserManager;
import java.io.File;
import java.security.MessageDigest;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Foreground-only recovery of the pinned VPN. Never stops it, changes policy or opens another activity. */
final class VpnRecovery {
    private final Context context;
    private final ConnectivityManager connectivity;
    private final Runnable restored;
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private final VpnRecoveryPolicy policy=new VpnRecoveryPolicy();
    private volatile boolean resumed,closed,requestProof;
    private volatile String status="Checking network protection";
    private boolean connectionVerified;
    private String lastExaminedConnection="";
    private long nextConnectedCheck;
    VpnRecovery(Context context,Runnable restored){
        this.context=context.getApplicationContext();this.restored=restored;
        connectivity=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
        worker.scheduleWithFixedDelay(()->tick(),0,5,TimeUnit.SECONDS);
    }
    void resume(){requestProof=true;resumed=true;}
    void pause(){resumed=false;policy.observe(SystemClock.elapsedRealtime(),false,VpnRecoveryPolicy.Transport.UNKNOWN);}
    void close(){closed=true;resumed=false;worker.shutdownNow();}
    String status(){return status;}
    private boolean active(){return resumed&&!closed&&!Thread.currentThread().isInterrupted();}
    private void tick(){
        if(!active())return;
        long now=SystemClock.elapsedRealtime();
        try{
            Transport transport=transport();boolean due=policy.observe(now,true,transport.state);
            if(transport.state==VpnRecoveryPolicy.Transport.CONNECTED){
                if(requestProof||!transport.key.equals(lastExaminedConnection)){nextConnectedCheck=0;requestProof=false;lastExaminedConnection=transport.key;}
                if(now>=nextConnectedCheck){
                    nextConnectedCheck=now+30000;
                    VpnRecoveryPolicy.Guard guard=guards();
                    Transport after=transport();
                    if(!active()||after.state!=VpnRecoveryPolicy.Transport.CONNECTED||!guard.matchesConnected(after.iface))throw new Exception();
                    boolean newlyRestored=!connectionVerified;connectionVerified=true;status="";nextConnectedCheck=SystemClock.elapsedRealtime()+300000;
                    if(newlyRestored)restored.run();
                }
                return;
            }
            connectionVerified=false;nextConnectedCheck=0;
            if(transport.state!=VpnRecoveryPolicy.Transport.MISSING){status="Connection needs owner help";return;}
            if(!"Connection needs owner help".equals(status))status="Restoring connection · saved photos";
            if(!due)return;
            policy.attempted(now);
            VpnRecoveryPolicy.Guard guard=guards();
            if(!guard.permitsStart())throw new Exception();
            // Recheck transport, package and saved lockdown immediately before the only mutation.
            verifyPackage();verifyLockdown();
            if(!active()||transport().state!=VpnRecoveryPolicy.Transport.MISSING)return;
            MaintenanceProbe.runFixed(new String[]{"/system/xbin/su","0","/system/bin/am","start-foreground-service","--user","0","-n",VpnRecoveryPolicy.PACKAGE+"/"+VpnRecoveryPolicy.SERVICE});
            status="Restoring connection · saved photos";
            // An am exit is only a request. A later tick must verify Android's owner and connected interface.
        }catch(Exception ignored){connectionVerified=false;policy.observe(SystemClock.elapsedRealtime(),active(),VpnRecoveryPolicy.Transport.UNKNOWN);if(active())status="Connection needs owner help";}
    }
    private VpnRecoveryPolicy.Guard guards()throws Exception{
        if(Build.VERSION.SDK_INT!=27)throw new Exception();
        UserManager users=(UserManager)context.getSystemService(Context.USER_SERVICE);
        if(users==null||!users.isSystemUser()||!MaintenanceProbe.rootAvailable()||!MaintenanceProbe.foregroundOwner())throw new Exception();
        verifyPackage();verifyLockdown();
        String apk=context.getApplicationInfo().sourceDir;
        if(apk==null||!apk.matches("/data/app/[A-Za-z0-9_./+=-]+/base\\.apk")||!new File(apk).isFile()||!new File(apk).getCanonicalPath().equals(apk))throw new Exception();
        String output=MaintenanceProbe.runFixed(new String[]{"/system/xbin/su","0","/system/bin/env","CLASSPATH="+apk,"/system/bin/app_process","/system/bin",RootVpnGuard.class.getName()});
        VpnRecoveryPolicy.Guard guard=VpnRecoveryPolicy.parseGuard(output);
        verifyPackage();verifyLockdown();return guard;
    }
    @SuppressWarnings("deprecation") private void verifyPackage()throws Exception{
        PackageManager pm=context.getPackageManager();PackageInfo info=pm.getPackageInfo(VpnRecoveryPolicy.PACKAGE,PackageManager.GET_SIGNATURES);
        int count=info.signatures==null?0:info.signatures.length;
        String digest=count==1?hex(MessageDigest.getInstance("SHA-256").digest(info.signatures[0].toByteArray())):"";
        int enabled=pm.getApplicationEnabledSetting(VpnRecoveryPolicy.PACKAGE);
        if(info.applicationInfo==null||!info.applicationInfo.enabled||!(enabled==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT||enabled==PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            ||!VpnRecoveryPolicy.pinned(info.versionCode,count,digest))throw new Exception();
        ServiceInfo service=pm.getServiceInfo(new ComponentName(VpnRecoveryPolicy.PACKAGE,VpnRecoveryPolicy.SERVICE),0);
        if(!service.enabled||!service.exported||!"android.permission.BIND_VPN_SERVICE".equals(service.permission))throw new Exception();
    }
    private void verifyLockdown()throws Exception{
        String app=MaintenanceProbe.runFixed(new String[]{"/system/xbin/su","0","/system/bin/settings","--user","0","get","secure","always_on_vpn_app"}).trim();
        String lockdown=MaintenanceProbe.runFixed(new String[]{"/system/xbin/su","0","/system/bin/settings","--user","0","get","secure","always_on_vpn_lockdown"}).trim();
        if(!VpnRecoveryPolicy.PACKAGE.equals(app)||!"1".equals(lockdown))throw new Exception();
    }
    @SuppressWarnings("deprecation") private Transport transport()throws Exception{
        if(connectivity==null)throw new Exception();Network[] networks=connectivity.getAllNetworks();if(networks==null)throw new Exception();
        Transport found=null;
        for(Network network:networks){
            NetworkCapabilities caps=connectivity.getNetworkCapabilities(network);if(caps==null)throw new Exception();
            if(!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
            if(found!=null)return new Transport(VpnRecoveryPolicy.Transport.UNKNOWN,"","");
            NetworkInfo info=connectivity.getNetworkInfo(network);LinkProperties links=connectivity.getLinkProperties(network);
            String iface=links==null?null:links.getInterfaceName();
            boolean connected=info!=null&&info.isConnected()&&iface!=null&&iface.matches("[A-Za-z][A-Za-z0-9_.-]{0,31}");
            found=new Transport(connected?VpnRecoveryPolicy.Transport.CONNECTED:VpnRecoveryPolicy.Transport.UNKNOWN,iface,Long.toString(network.getNetworkHandle())+":"+iface);
        }
        return found==null?new Transport(VpnRecoveryPolicy.Transport.MISSING,"",""):found;
    }
    private static String hex(byte[] input){char[] out=new char[input.length*2];char[] digits="0123456789abcdef".toCharArray();for(int i=0;i<input.length;i++){out[i*2]=digits[(input[i]&255)>>>4];out[i*2+1]=digits[input[i]&15];}return new String(out);}
    private static final class Transport {final VpnRecoveryPolicy.Transport state;final String iface,key;Transport(VpnRecoveryPolicy.Transport state,String iface,String key){this.state=state;this.iface=iface;this.key=key;}}
}
