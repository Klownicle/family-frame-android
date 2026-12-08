package com.klownicle.familyframe;

import android.content.Context;
import java.io.*;
import java.util.concurrent.*;

/** Serial controller for a pipe-owned root helper; EOF or an eight-second missed lease restores light. */
final class BacklightControl implements AutoCloseable {
    private final Context context;private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private volatile boolean active,sleeping,closed;private volatile String status="";
    private java.lang.Process process;private BufferedWriter input;private BlockingQueue<String> replies;private volatile long retryAt;private boolean proven;
    BacklightControl(Context context){this.context=context.getApplicationContext();worker.scheduleWithFixedDelay(()->tick(),0,2,TimeUnit.SECONDS);}
    void request(boolean active,boolean sleeping){boolean changed=this.active!=active||this.sleeping!=sleeping;if(this.sleeping&&!sleeping)retryAt=0;this.active=active;this.sleeping=sleeping;if(changed&&!closed)try{worker.execute(()->tick());}catch(RejectedExecutionException ignored){}}
    String status(){return status;}
    private ProcessBuilder helper(boolean restore)throws Exception{
        String apk=context.getApplicationInfo().sourceDir;if(apk==null||!apk.matches("/data/app/[A-Za-z0-9_./+=-]+/base\\.apk")||!new File(apk).getCanonicalPath().equals(apk))throw new IOException();
        java.util.List<String> command=new java.util.ArrayList<>(java.util.Arrays.asList("/system/xbin/su","0","/system/bin/env","CLASSPATH="+apk,"/system/bin/app_process","/system/bin",RootBacklightGuard.class.getName()));if(restore)command.add("restore");return new ProcessBuilder(command).redirectErrorStream(true);
    }
    private void start()throws Exception{
        process=helper(false).start();
        input=new BufferedWriter(new OutputStreamWriter(process.getOutputStream(),"US-ASCII"));replies=new ArrayBlockingQueue<>(32);final java.lang.Process child=process;final BlockingQueue<String> queue=replies;
        Thread reader=new Thread(()->{try(BufferedReader lines=new BufferedReader(new InputStreamReader(child.getInputStream(),"US-ASCII"))){String line;while((line=lines.readLine())!=null)if(line.length()>120||!queue.offer(line))break;}catch(Exception ignored){}finally{queue.offer("closed");}},"backlight-replies");reader.setDaemon(true);reader.start();
        if(!"READY".equals(replies.poll(4,TimeUnit.SECONDS)))throw new IOException();
        proven=true;
    }
    private void tick(){
        try{
            if(closed||!active){stop();return;}
            if(System.nanoTime()/1000000<retryAt)return;
            if(process==null)start();
            String command=active&&sleeping&&!closed?"sleep":"wake";input.write(command);input.newLine();input.flush();
            if(!(command.equals("sleep")?"SLEEP":"AWAKE").equals(replies.poll(3,TimeUnit.SECONDS)))throw new IOException();status="";
        }catch(Exception failure){status="Backlight sleep unavailable; check display";retryAt=System.nanoTime()/1000000+30000;stop();}
    }
    private void stop(){
        try{if(input!=null)input.close();}catch(Exception ignored){}input=null;
        boolean abnormal=false;try{if(process!=null)abnormal=!process.waitFor(10,TimeUnit.SECONDS)||process.exitValue()!=0;}catch(InterruptedException interrupted){Thread.currentThread().interrupt();abnormal=true;}
        process=null;replies=null;
        // A killed helper cannot run its finally block. Retry only the same guarded restore operation.
        if(abnormal&&proven)try{java.lang.Process restore=helper(true).start();restore.getOutputStream().close();restore.waitFor(4,TimeUnit.SECONDS);}catch(Exception ignored){}
        proven=false;
    }
    @Override public void close(){closed=true;active=false;sleeping=false;try{worker.execute(()->stop());}catch(RejectedExecutionException ignored){}worker.shutdown();}
}
