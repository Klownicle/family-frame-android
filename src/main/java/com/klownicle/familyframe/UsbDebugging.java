package com.klownicle.familyframe;

import android.content.Context;
import android.os.SystemClock;
import android.os.UserManager;
import android.provider.Settings;

/** Explicit owner-only USB debugging changes, confirmed from Android state rather than the requested value. */
final class UsbDebugging {
    enum State { UNKNOWN, OFF, ON }
    interface Backend {
        boolean ownerHasRoot() throws Exception;
        String readSetting() throws Exception;
        String readUsbFunctions() throws Exception;
        void write(boolean enabled) throws Exception;
        long now();
        void pause(long millis) throws Exception;
    }
    static final class Snapshot {
        final State state;
        final boolean canChange;
        Snapshot(State state,boolean canChange){this.state=state;this.canChange=canChange;}
    }
    static final class Result {
        final Snapshot snapshot;
        final boolean verified;
        final String message;
        Result(Snapshot snapshot,boolean verified,String message){this.snapshot=snapshot;this.verified=verified;this.message=message;}
    }
    private final Backend backend;
    UsbDebugging(Backend backend){this.backend=backend;}
    static UsbDebugging forOwner(Context context){
        Context app=context.getApplicationContext();
        return new UsbDebugging(new Backend(){
            public boolean ownerHasRoot() throws Exception {
                UserManager users=(UserManager)app.getSystemService(Context.USER_SERVICE);
                return users!=null&&users.isSystemUser()&&!users.hasUserRestriction(UserManager.DISALLOW_DEBUGGING_FEATURES)
                    &&MaintenanceProbe.rootAvailable()&&MaintenanceProbe.foregroundOwner();
            }
            public String readSetting(){return Settings.Global.getString(app.getContentResolver(),Settings.Global.ADB_ENABLED);}
            public String readUsbFunctions() throws Exception{return MaintenanceProbe.usbFunctions();}
            public void write(boolean enabled) throws Exception{MaintenanceProbe.writeUsbDebugging(enabled);}
            public long now(){return SystemClock.elapsedRealtime();}
            public void pause(long millis) throws Exception{Thread.sleep(millis);}
        });
    }
    static State parseSetting(String value){return "1".equals(value)?State.ON:"0".equals(value)?State.OFF:State.UNKNOWN;}
    static State parseUsbFunctions(String value){
        if(value==null||!value.matches("[A-Za-z0-9_]+(?:,[A-Za-z0-9_]+)*"))return State.UNKNOWN;
        for(String function:value.split(","))if("adb".equals(function))return State.ON;
        return State.OFF;
    }
    private State readState(){try{return parseSetting(backend.readSetting());}catch(Exception ignored){return State.UNKNOWN;}}
    Snapshot inspect(){
        boolean capable=false;try{capable=backend.ownerHasRoot();}catch(Exception ignored){}
        State state=readState();return new Snapshot(state,capable&&state!=State.UNKNOWN);
    }
    Result request(boolean enabled){
        Snapshot before=inspect();State wanted=enabled?State.ON:State.OFF;
        if(!before.canChange)return new Result(before,false,"USB debugging cannot be changed here. Owner access and a readable Android setting are required.");
        try{
            if(before.state!=wanted)backend.write(enabled);
            long deadline=backend.now()+5000;
            do{
                State actual=readState();State functions=parseUsbFunctions(backend.readUsbFunctions());
                if(actual==wanted&&functions==wanted)return new Result(new Snapshot(actual,true),true,
                    enabled?"USB debugging is on. Connect the computer and allow its prompt if asked.":"USB debugging is off. You can turn it on again here using the touchscreen.");
                if(backend.now()>=deadline)break;
                backend.pause(250);
            }while(true);
            Snapshot current=inspect();return new Result(current,false,"Android has not confirmed the USB change. The switch shows the current saved setting; refresh its status before retrying.");
        }catch(Exception ignored){
            Snapshot current=inspect();return new Result(current,false,"The USB change could not be verified. The current saved setting is shown; no automatic retry was made.");
        }
    }
}
