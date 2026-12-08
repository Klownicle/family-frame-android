package com.klownicle.familyframe;

import android.os.Build;
import android.os.Process;
import java.io.*;
import java.nio.channels.FileLock;
import java.util.concurrent.*;

/** Private pipe protocol. Writes only the verified frame's backlight power, never Android sleep. */
public final class RootBacklightGuard {
    private static final File POWER=new File("/sys/class/backlight/backlight/bl_power");
    private static void power(boolean off)throws IOException{
        try(FileOutputStream output=new FileOutputStream(POWER)){output.write(off?'4':'0');}
        try(BufferedReader input=new BufferedReader(new FileReader(POWER))){if(!(off?"4":"0").equals(input.readLine()))throw new IOException();}
    }
    public static void main(String[] args){
        boolean owner=false;
        try{
            boolean restoreOnly=args.length==1&&"restore".equals(args[0]);
            if(Process.myUid()!=0||!(args.length==0||restoreOnly)||!BacklightHardware.supports(Build.VERSION.SDK_INT,POWER.getCanonicalPath(),new File("/sys/class/backlight/backlight/device/driver").getCanonicalPath())||!POWER.canRead()||!POWER.canWrite())throw new IOException();
            try(BufferedReader value=new BufferedReader(new FileReader(POWER))){String state=value.readLine();if(!"0".equals(state)&&!"4".equals(state))throw new IOException();}
            File lockFile=new File("/data/local/tmp/family-frame-backlight.lock");if(!lockFile.getCanonicalPath().equals(lockFile.getPath()))throw new IOException();
            try(RandomAccessFile lockHandle=new RandomAccessFile(lockFile,"rw");FileLock lock=lockHandle.getChannel().tryLock()){
                if(lock==null)throw new IOException();owner=true;
                try{
                    power(false);System.out.println("READY");System.out.flush();
                    if(restoreOnly)return;
                    BlockingQueue<String> input=new ArrayBlockingQueue<>(16);
                    Thread reader=new Thread(()->{try{BufferedReader lines=new BufferedReader(new InputStreamReader(System.in,"US-ASCII"));String line;while((line=lines.readLine())!=null){if(line.length()>8||!input.offer(line))break;}}catch(Exception ignored){}finally{input.clear();input.offer("closed");}},"backlight-pipe");reader.setDaemon(true);reader.start();
                    SleepPolicy.Lease lease=new SleepPolicy.Lease();lease.command("wake",System.nanoTime()/1000000);
                    while(true){String command=input.poll(250,TimeUnit.MILLISECONDS);long now=System.nanoTime()/1000000;if(command==null){if(lease.expired(now))break;continue;}if("closed".equals(command))break;boolean off=lease.command(command,now);power(off);System.out.println(off?"SLEEP":"AWAKE");System.out.flush();}
                }finally{power(false);owner=false;}
            }
        }catch(Exception failure){System.out.println("UNAVAILABLE");System.out.flush();}
        finally{if(owner)try{power(false);}catch(Exception ignored){}}
    }
}
