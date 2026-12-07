package com.klownicle.familyframe;
import android.os.Build;import java.util.concurrent.TimeUnit;
/** Cached, non-root property read on a worker. No serial numbers or device identifiers. */
final class HardwareInfo {
 private static volatile String platform="",treeModel="";
 static void load(){Process process=null;try{process=new ProcessBuilder("/system/bin/getprop","ro.board.platform").redirectErrorStream(true).start();if(process.waitFor(2,TimeUnit.SECONDS)){String value=FrameConfig.read(process.getInputStream(),256).trim();if(value.matches("[A-Za-z0-9._ -]{1,100}"))platform=value;}}catch(Exception ignored){}finally{if(process!=null)process.destroy();}try(java.io.InputStream input=new java.io.FileInputStream("/proc/device-tree/model")){String value=FrameConfig.read(input,256).replace((char)0,' ').trim();if(value.matches("[A-Za-z0-9._ /-]{1,150}"))treeModel=value;}catch(Exception ignored){}}
 static String chipset(){return platform.matches("(?i)rk[0-9]{4}[a-z0-9]*")?"Rockchip "+platform.toUpperCase(java.util.Locale.US):platform;}
 static String board(){if(!treeModel.isEmpty()){String model=treeModel.replace("Rockchip ","").replace(" board","").trim();return Build.HARDWARE.toLowerCase(java.util.Locale.US).startsWith("rk30")?"RK30 / "+model:model;}String value=Build.BOARD+" / "+Build.HARDWARE;return value.length()>200?value.substring(0,200):value;}
}
