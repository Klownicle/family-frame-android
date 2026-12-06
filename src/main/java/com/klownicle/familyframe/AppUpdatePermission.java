package com.klownicle.familyframe;

import android.content.Context;
import android.content.pm.*;
import android.os.Build;
import android.os.SystemClock;
import android.os.UserManager;
import java.security.MessageDigest;
import java.util.*;

/** Owner-confirmed permission for this signed package only. Never installs an APK. */
final class AppUpdatePermission {
    static final String PACKAGE="com.klownicle.familyframe";
    static final String SIGNER="fbd7ac190d46864f82ec83266fad580e4d362ab098097bc4eeb7cdfbea86151c";
    enum State { UNKNOWN, OFF, ON }
    interface Backend {
        boolean canChange() throws Exception;
        boolean isAllowed() throws Exception;
        void write(boolean enabled) throws Exception;
        long now();
        void pause(long millis) throws Exception;
    }
    static final class Snapshot {
        final State state;final boolean canChange;
        Snapshot(State state,boolean canChange){this.state=state;this.canChange=canChange;}
    }
    static final class Result {
        final Snapshot snapshot;final boolean verified;final String message;
        Result(Snapshot snapshot,boolean verified,String message){this.snapshot=snapshot;this.verified=verified;this.message=message;}
    }
    private final Backend backend;
    AppUpdatePermission(Backend backend){this.backend=backend;}
    static boolean ownedIdentity(String name,int processUid,int packageUid,String[] uidPackages,String[] signers,boolean declared){
        return PACKAGE.equals(name)&&processUid>=10000&&processUid<100000&&processUid==packageUid&&declared
            &&uidPackages!=null&&uidPackages.length==1&&PACKAGE.equals(uidPackages[0])
            &&signers!=null&&signers.length==1&&SIGNER.equals(signers[0]);
    }
    static AppUpdatePermission forOwner(Context context){
        Context app=context.getApplicationContext();
        return new AppUpdatePermission(new Backend(){
            public boolean canChange()throws Exception{
                UserManager users=(UserManager)app.getSystemService(Context.USER_SERVICE);
                if(Build.VERSION.SDK_INT!=27||users==null||!users.isSystemUser()
                    ||users.hasUserRestriction(UserManager.DISALLOW_INSTALL_APPS)
                    ||users.hasUserRestriction(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES))return false;
                PackageManager pm=app.getPackageManager();
                PackageInfo info=pm.getPackageInfo(app.getPackageName(),PackageManager.GET_SIGNATURES|PackageManager.GET_PERMISSIONS);
                String[] digests=info.signatures==null?null:new String[info.signatures.length];
                if(digests!=null)for(int i=0;i<digests.length;i++){
                    StringBuilder hex=new StringBuilder();
                    for(byte b:MessageDigest.getInstance("SHA-256").digest(info.signatures[i].toByteArray()))hex.append(String.format(Locale.US,"%02x",b&255));
                    digests[i]=hex.toString();
                }
                boolean declared=info.requestedPermissions!=null&&Arrays.asList(info.requestedPermissions).contains("android.permission.REQUEST_INSTALL_PACKAGES");
                return info.applicationInfo!=null&&ownedIdentity(app.getPackageName(),android.os.Process.myUid(),info.applicationInfo.uid,
                    pm.getPackagesForUid(android.os.Process.myUid()),digests,declared)
                    &&MaintenanceProbe.rootAvailable()&&MaintenanceProbe.foregroundOwner();
            }
            public boolean isAllowed(){return app.getPackageManager().canRequestPackageInstalls();}
            public void write(boolean enabled)throws Exception{MaintenanceProbe.writeAppUpdatePermission(enabled);}
            public long now(){return SystemClock.elapsedRealtime();}
            public void pause(long millis)throws Exception{Thread.sleep(millis);}
        });
    }
    private State read(){try{return backend.isAllowed()?State.ON:State.OFF;}catch(Exception ignored){return State.UNKNOWN;}}
    Snapshot inspect(){boolean capable=false;try{capable=backend.canChange();}catch(Exception ignored){}State state=read();return new Snapshot(state,capable&&state!=State.UNKNOWN);}
    Result request(boolean enabled){
        Snapshot before=inspect();State wanted=enabled?State.ON:State.OFF;
        if(!before.canChange)return new Result(before,false,"This setting needs owner maintenance access and an unrestricted Android installation policy.");
        try{
            if(before.state!=wanted)backend.write(enabled);
            long deadline=backend.now()+3000;
            do{
                State actual=read();
                if(actual==wanted)return new Result(new Snapshot(actual,true),true,enabled?
                    "Family Frame may request app updates. Android still asks you to confirm each installation.":
                    "App update requests are off. Saved photos and photo updates continue normally.");
                if(backend.now()>=deadline)break;backend.pause(250);
            }while(true);
            return new Result(inspect(),false,"Android has not confirmed the permission change. Refresh its status before retrying.");
        }catch(Exception ignored){return new Result(inspect(),false,"The change could not be verified. The current Android permission is shown; no automatic retry was made.");}
    }
}
