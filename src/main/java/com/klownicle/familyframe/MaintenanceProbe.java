package com.klownicle.familyframe;

import java.io.*;
import java.util.concurrent.TimeUnit;

/** Bounded, fixed maintenance commands only. No remote or arbitrary command input. */
final class MaintenanceProbe {
    static final class PowerSupport {
        final boolean restart,shutdown;
        PowerSupport(boolean restart,boolean shutdown){this.restart=restart;this.shutdown=shutdown;}
    }
    static boolean rootAvailable() throws Exception {
        String result=run(new String[]{"/system/xbin/su","0","id"});
        return result.matches("(?s).*(?:^|\\s)uid=0(?:\\(|\\s|$).*");
    }
    static String networkAdb() {
        try {
            String current=run(new String[]{"/system/bin/getprop","service.adb.tcp.port"}).trim();
            String persistent=run(new String[]{"/system/bin/getprop","persist.adb.tcp.port"}).trim();
            if(positive(current)||positive(persistent))return "TCP configured: "+(positive(current)?current:persistent);
            return "No TCP port configured";
        }catch(Exception ignored){return "Status unavailable";}
    }
    static boolean foregroundOwner() throws Exception {
        return "0".equals(run(new String[]{"/system/xbin/su","0","/system/bin/am","get-current-user"}).trim());
    }
    static String usbFunctions() throws Exception {
        return run(new String[]{"/system/bin/getprop","sys.usb.state"}).trim();
    }
    static void writeUsbDebugging(boolean enabled) throws Exception {
        // Android's USB observer persists and applies the adb function while retaining its other function policy.
        // Do not set USB properties, network-ADB ports, or start/stop adbd ourselves.
        String output=run(new String[]{"/system/xbin/su","0","/system/bin/settings","put","global","adb_enabled",enabled?"1":"0"});
        if(!output.trim().isEmpty())throw new IOException("Android did not confirm the debugging request.");
    }
    static void writeAppUpdatePermission(boolean enabled)throws Exception{
        // AOSP 8.1 ExternalSourcesDetails uses MODE_ALLOWED / MODE_ERRORED for this own-package op.
        // No package name, operation, or shell fragments come from user or controller input.
        String output=run(new String[]{"/system/xbin/su","0","/system/bin/appops","set","--user","0",
            "com.klownicle.familyframe","REQUEST_INSTALL_PACKAGES",enabled?"allow":"deny"});
        if(!output.trim().isEmpty())throw new IOException("Android did not confirm the app-update permission request.");
    }
    static PowerSupport powerSupport(){
        try{
            if(!rootAvailable())return new PowerSupport(false,false);
            // No action argument: this only asks the installed svc command for its help text.
            String help=run(new String[]{"/system/xbin/su","0","/system/bin/svc","power"});
            return new PowerSupport(help.contains("svc power reboot"),help.contains("svc power shutdown"));
        }catch(Exception ignored){return new PowerSupport(false,false);}
    }
    static void requestPower(boolean shutdown) throws Exception {
        PowerSupport support=powerSupport();
        if(shutdown?!support.shutdown:!support.restart)throw new IOException("Android power controls are not available.");
        // These call Android's power-manager shutdown/reboot path; never sysrq, a raw reboot, or a power cut.
        java.lang.Process process=new ProcessBuilder("/system/xbin/su","0","/system/bin/svc","power",shutdown?"shutdown":"reboot").redirectErrorStream(true).start();
        try{
            if(!process.waitFor(12,TimeUnit.SECONDS))throw new IOException("Android has not completed the power request yet.");
            String output=FrameConfig.read(process.getInputStream(),16384);
            if(process.exitValue()!=0||output.contains("Failed")||output.contains("Exception")||output.contains("Permission denied"))throw new IOException("Android did not accept the power request.");
        }finally{process.destroy();}
    }
    private static boolean positive(String value){try{return Integer.parseInt(value)>0;}catch(Exception ignored){return false;}}
    static String runFixed(String[] fixedCommand)throws Exception{return run(fixedCommand);}
    static String captureScreen(String destination)throws Exception{
        // This low-power frame takes about four seconds to encode its display.
        return run(new String[]{"/system/xbin/su","0","/system/bin/screencap","-p",destination},8);
    }
    private static String run(String[] command) throws Exception {return run(command,3);}
    private static String run(String[] command,int timeoutSeconds) throws Exception {
        java.lang.Process process=new ProcessBuilder(command).redirectErrorStream(true).start();
        try {
            if(!process.waitFor(timeoutSeconds,TimeUnit.SECONDS)){process.destroyForcibly();throw new IOException("Maintenance operation timed out.");}
            if(process.exitValue()!=0)throw new IOException("Maintenance operation was not allowed.");
            return FrameConfig.read(process.getInputStream(),16384);
        }finally{process.destroy();}
    }
}
