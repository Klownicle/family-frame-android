package com.klownicle.familyframe;

import android.app.*;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.*;
import org.json.*;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;

/** Owner-approved screenshot/tap support. No remote shell, APK or arbitrary command endpoint. */
final class RemoteSupport implements AutoCloseable {
    private final Activity activity;
    private final Supplier<FrameConfig> configuration;
    private final BooleanSupplier supported,foreground;
    private final SharedPreferences preferences;
    private final Consumer<Boolean> indicator;
    private final ScheduledThreadPoolExecutor worker=new ScheduledThreadPoolExecutor(1);
    private final Handler ui=new Handler(Looper.getMainLooper());
    private volatile boolean closed,approved,asking;
    private volatile String session="";
    private long until;
    private long lastIdlePoll;
    private int captureWidth,captureHeight;
    private AlertDialog prompt;
    RemoteSupport(Activity activity,Supplier<FrameConfig> configuration,BooleanSupplier supported,BooleanSupplier foreground,SharedPreferences preferences,Consumer<Boolean> indicator){
        this.activity=activity;this.configuration=configuration;this.supported=supported;this.foreground=foreground;this.preferences=preferences;this.indicator=indicator;
        worker.scheduleWithFixedDelay(()->poll(),5,1,TimeUnit.SECONDS);
    }
    private void visible(boolean active){ui.post(()->{if(!closed)indicator.accept(active);});}
    private void reset(){approved=false;session="";asking=false;captureWidth=captureHeight=0;ui.post(()->{if(prompt!=null){prompt.dismiss();prompt=null;}indicator.accept(false);});}
    void stop(){String id=session;reset();if(!id.isEmpty()&&!closed)worker.execute(()->decide(id,false));}
    private void decide(String id,boolean allow){
        FrameConfig config=configuration.get();if(config==null)return;
        try{JSONObject body=new JSONObject();body.put("sessionId",id);body.put("approved",allow);new FrameClient(config).json("/api/frame/remote/decision",body,true);
            if(allow&&id.equals(session)&&!closed){approved=true;until=SystemClock.elapsedRealtime()+180000;visible(true);}
        }catch(Exception ignored){if(id.equals(session))reset();}
    }
    private void poll(){
        if(closed||!supported.getAsBoolean())return;
        long now=SystemClock.elapsedRealtime();if(!approved&&now-lastIdlePoll<3000)return;lastIdlePoll=now;
        if(approved&&SystemClock.elapsedRealtime()>=until){stop();return;}
        FrameConfig config=configuration.get();if(config==null||config.deviceToken.isEmpty())return;
        try{
            JSONObject reply=new FrameClient(config).json("/api/frame/remote",null,true),state=reply.optJSONObject("session");
            if(state==null){if(!session.isEmpty())reset();return;}String id=state.optString("sessionId");if(!id.matches("[a-f0-9-]{36}"))return;
            if(!id.equals(session)){reset();session=id;}
            if(!approved){
                if(preferences.getBoolean("allowUnattendedRemote",false)){decide(id,true);return;}
                if(!asking&&foreground.getAsBoolean()){
                    asking=true;ui.post(()->{if(closed||!id.equals(session)||!foreground.getAsBoolean()){asking=false;return;}
                        prompt=new AlertDialog.Builder(activity).setTitle("Allow remote support?")
                            .setMessage("Your frame administrator can view Family Frame's screen and tap its controls for up to three minutes. An indicator and Stop button remain visible. Connection setup and remote-support settings cannot be controlled remotely.")
                            .setNegativeButton("Decline",(d,w)->{reset();worker.execute(()->decide(id,false));})
                            .setPositiveButton("Allow session",(d,w)->worker.execute(()->decide(id,true))).setCancelable(false).create();prompt.show();
                    });
                }return;
            }
            JSONObject command=state.optJSONObject("command");if(command==null)return;
            String commandId=command.optString("id"),kind=command.optString("kind");if(!commandId.matches("[a-f0-9-]{36}"))return;
            if(!foreground.getAsBoolean()){ack(id,commandId,false);return;}
            if("capture".equals(kind))capture(config,id,commandId);
            else if("tap".equals(kind)){
                boolean success=false;
                try{
                    double x=command.optDouble("x",Double.NaN),y=command.optDouble("y",Double.NaN);
                    android.util.DisplayMetrics display=activity.getResources().getDisplayMetrics();
                    if(Double.isNaN(x)||Double.isInfinite(x)||Double.isNaN(y)||Double.isInfinite(y)||x<0||x>1||y<0||y>1||captureWidth!=display.widthPixels||captureHeight!=display.heightPixels||!command.optString("screenshotId").equals(state.optString("screenshotId")))throw new IOException();
                    if(commandId.equals(preferences.getString("lastRemoteTap","")))success=true;
                    else if(id.equals(session)&&approved&&foreground.getAsBoolean()){
                        // Mark before execution: a crash can skip a tap, never replay it twice.
                        if(!preferences.edit().putString("lastRemoteTap",commandId).commit())throw new IOException();
                        MaintenanceProbe.runFixed(new String[]{"/system/xbin/su","0","/system/bin/input","tap",Integer.toString((int)Math.round(x*(captureWidth-1))),Integer.toString((int)Math.round(y*(captureHeight-1)))});success=true;
                    }
                }catch(Exception ignored){}ack(id,commandId,success);
            }else ack(id,commandId,false);
        }catch(Exception ignored){}
    }
    private void ack(String id,String command,boolean success){try{FrameConfig config=configuration.get();if(config==null)return;JSONObject body=new JSONObject();body.put("sessionId",id);body.put("commandId",command);body.put("success",success);new FrameClient(config).json("/api/frame/remote/ack",body,true);}catch(Exception ignored){}}
    private void capture(FrameConfig config,String id,String command){
        Bitmap screenshot=null;
        try{
            if(!id.equals(session)||!approved||!foreground.getAsBoolean())throw new IOException();
            screenshot=captureApp(id);
            ByteArrayOutputStream output=new ByteArrayOutputStream();if(!screenshot.compress(Bitmap.CompressFormat.PNG,100,output)||output.size()>2*1024*1024)throw new IOException();
            if(!id.equals(session)||!approved||!foreground.getAsBoolean())throw new IOException();
            new FrameClient(config).uploadPng("/api/frame/remote/screen?sessionId="+id+"&commandId="+command,output.toByteArray());
        }catch(Exception ignored){ack(id,command,false);}finally{if(screenshot!=null)screenshot.recycle();}
    }
    private Bitmap captureApp(String id)throws Exception{
        CountDownLatch ready=new CountDownLatch(1);AtomicBoolean abandoned=new AtomicBoolean();AtomicReference<Bitmap> captured=new AtomicReference<>();
        ui.post(()->{Bitmap bitmap=null;try{
            if(closed||!id.equals(session)||!approved||!foreground.getAsBoolean())return;
            android.view.View view=activity.getWindow().getDecorView();android.util.DisplayMetrics display=activity.getResources().getDisplayMetrics();int[] origin=new int[2];view.getLocationOnScreen(origin);
            if(view.getWidth()!=display.widthPixels||view.getHeight()!=display.heightPixels||origin[0]!=0||origin[1]!=0)return;
            captureWidth=view.getWidth();captureHeight=view.getHeight();double scale=Math.min(1,960.0/Math.max(captureWidth,captureHeight));
            bitmap=Bitmap.createBitmap(Math.max(1,(int)(captureWidth*scale)),Math.max(1,(int)(captureHeight*scale)),Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);canvas.scale(bitmap.getWidth()/(float)captureWidth,bitmap.getHeight()/(float)captureHeight);view.draw(canvas);
            captured.set(bitmap);bitmap=null;
        }catch(Exception ignored){}finally{if(bitmap!=null)bitmap.recycle();if(abandoned.get()){Bitmap late=captured.getAndSet(null);if(late!=null)late.recycle();}ready.countDown();}});
        if(!ready.await(3,TimeUnit.SECONDS)){abandoned.set(true);Bitmap late=captured.getAndSet(null);if(late!=null)late.recycle();throw new IOException();}
        Bitmap result=captured.getAndSet(null);if(result==null)throw new IOException();return result;
    }
    @Override public void close(){closed=true;reset();worker.shutdownNow();ui.removeCallbacksAndMessages(null);}
}
