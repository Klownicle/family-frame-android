package com.klownicle.familyframe;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.text.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public final class MainActivity extends Activity {
    private static final int INK=FrameUi.BG, PAPER=FrameUi.TEXT, MINT=FrameUi.ACCENT, MUTED=FrameUi.MUTED;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ScheduledThreadPoolExecutor workers = new ScheduledThreadPoolExecutor(3);
    private final ScheduledThreadPoolExecutor clockWorker = new ScheduledThreadPoolExecutor(1);
    private volatile boolean clockReady;
    private final AtomicBoolean manualSyncRequested=new AtomicBoolean(), checkingUpdate=new AtomicBoolean();
    private volatile JSONObject manuallyCheckedUpdate;
    private volatile boolean hasManualUpdateCheck;
    private Runnable updatePageRefresh;
    private String updateCheckStatus="";
    private boolean remoteSessionActive;
    private SharedSettingSync sharedSettings;
    private InfoOverlay infoOverlay;private GeographicPage geographicPage;private volatile JSONObject weatherResponse;private volatile String weatherFrame="",weatherStatus="";private final AtomicBoolean weatherBusy=new AtomicBoolean();
    private boolean settingsTouching,settingsRefreshPending;
    private final AtomicBoolean syncing = new AtomicBoolean(), updating = new AtomicBoolean(), updatePermissionChanging = new AtomicBoolean(), clearingCache = new AtomicBoolean();
    private static final StartupUpdate startupUpdate = new StartupUpdate();
    private static StartupWifi startupWifi;
    private AlertDialog startupWifiDialog;
    private boolean initialSetupPending;
    private SharedPreferences maintenancePreferences;
    private AlertDialog startupUpdateDialog;
    private View updateNotice;
    private volatile boolean freshUpdateCheck;
    private volatile boolean freshManifest, resumed, permissionSetupChecked, permissionSetupNeeded, permissionPromptOpen;
    private final AtomicInteger generation = new AtomicInteger();
    private final Object sessionLock = new Object();
    private final Random random = new Random();
    private final Deque<String> previousPhotos = new ArrayDeque<>(), forwardPhotos = new ArrayDeque<>();
    private final NewPhotoQueue newPhotos = new NewPhotoQueue(12);
    private CoalescingSync syncRequests;
    private final CacheFailureRecovery cacheFailureRecovery=new CacheFailureRecovery();
    private VpnRecovery vpnRecovery;
    private RemoteSupport remoteSupport;
    private View remoteIndicator;
    private ConnectivityManager connectivity;
    private ConnectivityManager.NetworkCallback networkCallback;
    private Network defaultNetwork;
    private boolean defaultValidated;
    private volatile boolean hasNetworkRoute;
    private volatile FrameConfig config;
    private PhotoStore store;
    private OnlinePlayback onlinePlayback;
    private final AtomicBoolean onlineBusy=new AtomicBoolean();
    private long onlineRetryAt;
    private boolean onlineSelectionPending;
    private String playbackMode="offline";
    private HiddenStore hidden;
    private HiddenGalleryPage hiddenGallery;
    private SyncPage syncPage;
    private DateTimePage dateTimePage;
    private final AtomicBoolean timeSyncBusy=new AtomicBoolean();
    private volatile boolean timeStartupPending=true;
    private volatile String timeStatus="";
    private volatile long lastTimeAttempt;
    private CachedLibraryPage cachedLibrary;
    private long cachedLibraryRefreshed;
    private final AtomicBoolean cacheRemoving=new AtomicBoolean();
    private final SyncProgress syncProgress=new SyncProgress();
    private int hiddenPageIndex,hiddenPageSequence;
    private final AtomicBoolean galleryLoading=new AtomicBoolean();
    private boolean hideDialogOpen;
    private AlertDialog hideConfirmation;
    private FrameUi.IconButton hideButton;
    private SharedPreferences preferences;
    private FrameLayout root,slideshow;
    private volatile View settingsPage;
    private WifiPage wifiPage;
    private PhotoSurface picture;
    private LinearLayout controls, header, empty;
    private TextView details, badge, title, emptyTitle, emptyNote;
    private Button emptySetup;
    private FrameUi.IconButton pauseButton;
    private volatile String currentId = "", syncError = "", lastSync = "";
    private String renderedId="",renderedCollection="";
    private JSONObject renderedPhoto;
    private volatile boolean sleeping, destroyed;
    private boolean paused, setupOpen, wakeTouch;
    private BacklightControl backlight;
    private DimmingControl dimming;private TextView dimmingStatus;
    private long nextPhotoAt, controlsUntil, wakeUntil;
    private final RenderGate renderGate=new RenderGate();
    private final SlideshowTouch slideshowTouch=new SlideshowTouch();
    private volatile long lastContact,lastServerFailure;
    private int syncCursor;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        immersive();
        preferences = getSharedPreferences("display", MODE_PRIVATE);
        dimming=new DimmingControl(getSharedPreferences("dimming",MODE_PRIVATE));
        maintenancePreferences=getSharedPreferences("maintenance",MODE_PRIVATE);
        store = new PhotoStore(this);
        lastSync = preferences.getString("lastSyncAt", "");
        try { config = FrameConfig.load(this); } catch (Exception ignored) { syncError = "Saved connection needs attention."; }
        String cachedIdentity=store.manifest().optString("frameId","");
        if(config==null||config.deviceToken.isEmpty()||config.frameId.isEmpty()||!config.frameId.equals(cachedIdentity)) {
            try{store.clear();}catch(IOException ignored){syncError="The previous photo cache needs attention.";}
        }
        try{hidden=HiddenStore.open(this);if(config!=null&&!config.frameId.isEmpty()){hidden.bindFrame(config.frameId);if(config.frameId.equals(store.manifest().optString("frameId"))&&store.manifest().has("collectionId")){hidden.bind(config.frameId,store.collectionId());hidden.snapshot(store.manifest().optJSONObject("hiddenState"));}}applyHidden();}catch(Exception failure){hidden=null;Set<String> blocked=new HashSet<>(photoIds(store.all()));store.setHidden(blocked,Collections.emptyMap());syncError="Hidden preferences need owner attention.";}
        store.setBudget(effectiveCacheBudget());
        onlinePlayback=new OnlinePlayback(this,store);
        sharedSettings=new SharedSettingSync(preferences,store,sessionLock,()->config,()->generation.get(),()->{
            store.setBudget(effectiveCacheBudget());ui.post(()->{if(destroyed)return;applyDisplaySettings();applyPhotoPlacement(renderedPhoto);resetDeadline();updateSleep();if(renderedPhoto!=null)updateDetails(renderedPhoto);settingsRefreshPending=true;});pollWeather();
        });
        workers.scheduleWithFixedDelay(()->sharedSettings.sync(),1,10,TimeUnit.SECONDS);
        newPhotos.seed(store.collectionId(),photoIds(store.all()),store.manifest().has("frameId"));
        syncRequests=new CoalescingSync(new CoalescingSync.Scheduler(){
            public long now(){return SystemClock.elapsedRealtime();}
            public CoalescingSync.Cancellation schedule(Runnable task,long delay){ScheduledFuture<?> future=workers.schedule(task,delay,TimeUnit.MILLISECONDS);return ()->future.cancel(false);}
        },()->sync(),2000);
        buildSlideshow();
        backlight=new BacklightControl(this);
        applyDisplaySettings();showPhoto(1);hideControls();
        initialSetupPending=config==null||config.deviceToken.isEmpty();
        if(startupWifi==null)startupWifi=new StartupWifi(SystemClock.elapsedRealtime());
        workers.scheduleWithFixedDelay(() -> requestSync(0), 10, 10, TimeUnit.SECONDS);
        clockWorker.execute(()->{try{if(maintenancePreferences.getBoolean("startupTimeSync",true)){long floor=ClockRecovery.bootstrap(System.currentTimeMillis(),maintenancePreferences.getLong("timeSyncedAt",0));if(floor>0){DeviceClock.set(floor);timeStatus="Restored last synchronized time; checking current public time...";}}}catch(Exception ignored){}finally{clockReady=true;requestSync(0);requestTimeSync(false);}});
        clockWorker.scheduleWithFixedDelay(()->requestTimeSync(false),10,10,TimeUnit.SECONDS);
        workers.scheduleWithFixedDelay(() -> heartbeat(), 5, 30, TimeUnit.SECONDS);
        watchConnectivity();
        workers.execute(()->HardwareInfo.load());
        workers.scheduleWithFixedDelay(()->pollWeather(),3,60,TimeUnit.SECONDS);
        workers.scheduleWithFixedDelay(()->pollUpdateOffer(),5,60,TimeUnit.SECONDS);
        vpnRecovery=new VpnRecovery(this,()->requestSync(750));
        
        remoteSupport=new RemoteSupport(this,()->config,()->store!=null&&store.manifest().optInt("protocolVersion",1)>=2,()->resumed&&hasWindowFocus()&&!setupOpen&&!permissionPromptOpen&&(settingsPage==null||!"remote".equals(settingsPage.getTag())),maintenancePreferences,active->showRemoteIndicator(active));
        checkUpdatePermissionSetup();
        ui.post(tick);
    }

    @Override protected void onResume() { super.onResume();if(store!=null&&!store.active()){recreate();return;} resumed=true;immersive();updateSleep();refreshCountdown();requestSync(750);if(vpnRecovery!=null)vpnRecovery.resume(); }
    @Override protected void onPause(){resumed=false;wakeTouch=false;updateSleep();refreshCountdown();if(startupWifiDialog!=null)startupWifiDialog.dismiss();if(startupUpdateDialog!=null)startupUpdateDialog.dismiss();if(vpnRecovery!=null)vpnRecovery.pause();super.onPause();}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);if(root!=null){closeSettings();showControls();}}
    @Override public void onWindowFocusChanged(boolean focused) { super.onWindowFocusChanged(focused); if (focused) immersive();updateSleep();refreshCountdown(); }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        // Physical/approved remote touch activity renews the idle timer, including drags
        // and the wake tap's release. Playback, polling and cancelled input do not.
        if(action!=MotionEvent.ACTION_CANCEL)wakeUntil=SleepPolicy.touchWakeUntil(isSleepScheduled(),SystemClock.elapsedRealtime(),effectiveInt("sleepWakeMinutes",1,1,30),wakeUntil);
        if(wakeTouch){if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)wakeTouch=false;return true;}
        if(action==MotionEvent.ACTION_DOWN&&sleeping){wakeTouch=true;wakeUntil=SleepPolicy.wakeUntil(SystemClock.elapsedRealtime(),effectiveInt("sleepWakeMinutes",1,1,30));updateSleep();showControls();return true;}
        if(action==MotionEvent.ACTION_DOWN)settingsTouching=true;
        if(action==MotionEvent.ACTION_DOWN){
            slideshowTouch.begin(resumed&&hasWindowFocus()&&settingsPage==null&&!setupOpen&&!sleeping&&!hideDialogOpen);
            if(slideshowTouch.held()&&controls!=null&&controls.getVisibility()==View.VISIBLE)controlsUntil=SystemClock.elapsedRealtime()+10000;
        }
        try{return super.dispatchTouchEvent(event);}finally{if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){slideshowTouch.end();settingsTouching=false;}}
    }
    @Override protected void onDestroy() {
        if(wifiPage!=null)wifiPage.close();if(hiddenGallery!=null)hiddenGallery.close();if(cachedLibrary!=null)cachedLibrary.close();
        destroyed = true;syncProgress.close();if(hideConfirmation!=null)hideConfirmation.dismiss();if(store!=null)store.retire();if(startupWifiDialog!=null)startupWifiDialog.dismiss();if(startupUpdateDialog!=null)startupUpdateDialog.dismiss(); generation.incrementAndGet();
        if(syncRequests!=null)syncRequests.close();
        if(backlight!=null)backlight.close();if(vpnRecovery!=null)vpnRecovery.close();if(remoteSupport!=null)remoteSupport.close();
        if(connectivity!=null&&networkCallback!=null){try{connectivity.unregisterNetworkCallback(networkCallback);}catch(Exception ignored){}networkCallback=null;}
        ui.removeCallbacksAndMessages(null); workers.shutdownNow();clockWorker.shutdownNow();
        clearPhoto();super.onDestroy();
    }
    @Override public void onBackPressed(){if(settingsPage!=null)closeSettings();else showSettings();}
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results){super.onRequestPermissionsResult(requestCode,permissions,results);if(requestCode==WifiPage.LOCATION_REQUEST&&wifiPage!=null)wifiPage.permissionResult();}
    private void immersive() { getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION); }
    private void requestSync(long delay){if(!destroyed&&syncRequests!=null)syncRequests.request(delay);}
    private void requestManualSync(){manualSyncRequested.set(true);requestSync(0);}
    private void watchConnectivity(){
        connectivity=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);if(connectivity==null)return;
        networkCallback=new ConnectivityManager.NetworkCallback(){
            @Override public void onAvailable(Network network){defaultNetwork=network;defaultValidated=false;hasNetworkRoute=true;workers.execute(()->pollWeather());requestSync(750);requestTimeSync(false);}
            @Override public void onCapabilitiesChanged(Network network,NetworkCapabilities capabilities){
                if(!network.equals(defaultNetwork))return;
                boolean validated=capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                if(validated&&!defaultValidated){requestSync(750);requestTimeSync(false);}defaultValidated=validated;
            }
            @Override public void onLost(Network network){if(network.equals(defaultNetwork)){defaultNetwork=null;defaultValidated=false;hasNetworkRoute=false;weatherResponse=null;weatherStatus="Weather unavailable: no network connection.";ui.post(()->refreshInfoOverlay());}}
        };
        try{connectivity.registerDefaultNetworkCallback(networkCallback);}catch(Exception ignored){networkCallback=null;}
    }
    private List<String> photoIds(List<JSONObject> photos){List<String> ids=new ArrayList<>();for(JSONObject photo:photos)ids.add(photo.optString("id"));return ids;}
    private void serverContact(int session){synchronized(sessionLock){if(session==generation.get())lastContact=SystemClock.elapsedRealtime();}}
    private void serverFailure(int session,long started){synchronized(sessionLock){if(session==generation.get()&&lastContact<=started)lastServerFailure=SystemClock.elapsedRealtime();}}

    private final Runnable tick = new Runnable() { public void run() {
        if (destroyed) return;
        if(settingsRefreshPending&&!settingsTouching&&(geographicPage==null||!geographicPage.editing())){settingsRefreshPending=false;if(dateTimePage!=null)dateTimePage.shared(sharedSettings.snapshot());if(settingsPage!=null&&Arrays.asList("display","libraries","librarySources","dimming","geographic","sleep","storage","memories").contains(settingsPage.getTag()))showSection((String)settingsPage.getTag(),false);}
        updateSleep();updateDisplayBrightness();
        if (LatestPlayback.selected(settings())) {
            if (!sleeping && !setupOpen && settingsPage == null && !hideDialogOpen &&
                    !slideshowTouch.held() && !picture.interacting()) showLatest();
        } else {
            if(renderedPhoto!=null&&!playbackAllows(renderedPhoto)){renderGate.next();clearPhoto();currentId="";previousPhotos.clear();forwardPhotos.clear();nextPhotoAt=0;requestSync(0);}
            prefetchOnline();
            if (!sleeping && !paused && !setupOpen && !hideDialogOpen && !slideshowTouch.held() && !picture.interacting() && settingsPage==null && SystemClock.elapsedRealtime() >= nextPhotoAt) showPhoto(1);
        }
        if (!remoteSessionActive && !setupOpen && !hideDialogOpen && slideshowTouch.mayHide(SystemClock.elapsedRealtime(),controlsUntil)) hideControls();
        refreshStatus();refreshInfoOverlay();maybeStartup();ui.postDelayed(this, 1000);
    }};

    private void saveOverlaySettings(Map<String,String> values){sharedSettings.save(values);refreshInfoOverlay();workers.schedule(()->{sharedSettings.sync();pollWeather();},700,TimeUnit.MILLISECONDS);}
    private void pollWeather(){pollWeather(false);}
    private void pollWeather(boolean refresh){
        if(sharedSettings==null||!weatherBusy.compareAndSet(false,true))return;
        try{JSONObject desired=sharedSettings.snapshot();FrameConfig active=config;int session=generation.get();
            if(!desired.optBoolean("showWeather")||!desired.optBoolean("weatherLocationSet")){weatherResponse=null;weatherStatus="";return;}
            if(!clockReady||!hasNetworkRoute){weatherResponse=null;weatherStatus="Weather unavailable: waiting for network and correct time.";return;}
            if(active==null||active.deviceToken.isEmpty()){weatherResponse=null;weatherStatus="Weather unavailable: connect this frame to its controller.";return;}
            String key=OverlayPolicy.locationKey(desired.optDouble("weatherLatitude",0),desired.optDouble("weatherLongitude",0));JSONObject result=new FrameClient(active).json("/api/frame/weather"+(refresh?"?refresh=true":""),null,true);
            if(session!=generation.get()||config==null||!active.frameId.equals(config.frameId))return;
            JSONObject latest=sharedSettings.snapshot();if(!latest.optBoolean("showWeather")||!key.equals(OverlayPolicy.locationKey(latest.optDouble("weatherLatitude",0),latest.optDouble("weatherLongitude",0)))){weatherResponse=null;weatherStatus="Checking the selected weather location...";if(latest.optBoolean("showWeather")&&!destroyed)workers.schedule(()->pollWeather(),1,TimeUnit.SECONDS);return;}
            if(!key.equals(result.optString("locationKey"))){weatherResponse=null;weatherStatus="Weather unavailable: waiting for the saved location to sync.";return;}
            if(result.optBoolean("stale",true)||result.optJSONObject("reading")==null){weatherResponse=null;weatherStatus="Weather unavailable: "+result.optString("error","the weather service could not be reached.")+" Retrying automatically"+(result.optInt("retryAfterSeconds",0)>0?" in up to "+result.optInt("retryAfterSeconds")+" seconds.":".");return;}
            if(!OverlayPolicy.usable(java.time.Instant.parse(result.getJSONObject("reading").getString("fetchedAt")).toEpochMilli(),System.currentTimeMillis())){weatherResponse=null;weatherStatus="Weather unavailable: check the frame date and time.";return;}
            weatherFrame=active.frameId;weatherResponse=result;weatherStatus="Weather connected · refreshes about every 15 minutes.";
        }catch(Exception ignored){weatherResponse=null;weatherStatus="Weather unavailable: check network, controller connection and date/time. Retrying automatically.";}finally{weatherBusy.set(false);ui.post(()->{if(!destroyed)refreshInfoOverlay();});}
    }
    private void refreshInfoOverlay(){if(infoOverlay==null||sharedSettings==null)return;JSONObject desired=sharedSettings.snapshot();JSONObject response=hasNetworkRoute&&config!=null&&config.frameId.equals(weatherFrame)?weatherResponse:null;infoOverlay.render(desired,response,System.currentTimeMillis());
        float right=controls!=null&&controls.getVisibility()==View.VISIBLE?-dp(96):0,left=details!=null&&details.getVisibility()==View.VISIBLE?-(Math.max(details.getHeight(),dp(56))+dp(16)):0;infoOverlay.avoid(left,right);
        if(geographicPage!=null)geographicPage.status(desired.optBoolean("showWeather")?weatherStatus:"Weather overlay is off.");
    }
    private void buildSlideshow() {
        root = new FrameLayout(this); root.setBackgroundColor(Color.BLACK); setContentView(root);
        slideshow = new FrameLayout(this);root.addView(slideshow,new FrameLayout.LayoutParams(-1,-1));
        picture = new PhotoSurface(this);picture.fill(true);
        picture.setContentDescription("Photo. Swipe left for next or right for previous. Tap to show controls.");
        picture.gestures(new PhotoSurface.Gestures(){
            public boolean available(){return photoInputReady();}
            public boolean mayBegin(float x,float y){return !overOverlay(controls,x,y)&&!overOverlay(header,x,y)&&!overOverlay(details,x,y)&&!overOverlay(hideButton,x,y)&&(infoOverlay==null||!infoOverlay.hit(x,y));}
            public void navigate(int direction){if(photoInputReady()){showPhoto(direction);showControls();}}
            public void interacted(){resetDeadline(true);}
        });
        slideshow.addView(picture, new FrameLayout.LayoutParams(-1,-1));
        picture.setOnClickListener(v -> { if (controls.getVisibility() == View.VISIBLE) hideControls();else showControls(); });
        empty = column(); empty.setGravity(Gravity.CENTER); empty.setPadding(dp(50),dp(30),dp(50),dp(30));
        empty.setBackgroundColor(INK);
        TextView eyebrow = label("FAMILY FRAME",16,MINT); eyebrow.setLetterSpacing(.18f); empty.addView(eyebrow);
        boolean connected=config!=null&&!config.deviceToken.isEmpty();
        emptyTitle = label(connected?"Loading your photos...":"A little closer to home.",38,PAPER); emptyTitle.setGravity(Gravity.CENTER); marginAdd(empty,emptyTitle,18);
        emptyNote = label(connected?"Your saved connection is ready. Photos will appear when playback resumes.":"Set up your frame to start receiving photos.",20,MUTED); emptyNote.setGravity(Gravity.CENTER); marginAdd(empty,emptyNote,12);
        emptySetup = button(connected?"Slideshow settings":"Set up this frame", () -> {if(config==null||config.deviceToken.isEmpty())showSetup();else {showSettings();showSection("libraries",false);}}); marginAdd(empty,emptySetup,28);
        slideshow.addView(empty,new FrameLayout.LayoutParams(-1,-1));
        empty.setOnClickListener(v -> showControls());
        details=label("",21,PAPER);details.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);details.setPadding(dp(22),dp(14),dp(22),dp(14));details.setMaxLines(2);details.setEllipsize(android.text.TextUtils.TruncateAt.END);
        details.setBackground(FrameUi.rounded(this,0xE0202B2D,18));FrameLayout.LayoutParams detailParams=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.LEFT);detailParams.leftMargin=dp(28);detailParams.rightMargin=dp(400);detailParams.bottomMargin=dp(28);slideshow.addView(details,detailParams);details.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,oright,ob)->refreshInfoOverlay());
        header=row();header.setPadding(dp(16),dp(12),dp(16),dp(12));header.setBackground(FrameUi.rounded(this,0xE0202B2D,16));
        title=label("Family Frame",20,PAPER);title.setMaxLines(1);title.setEllipsize(android.text.TextUtils.TruncateAt.END);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        badge=label("",15,MINT);badge.setMaxLines(2);badge.setGravity(Gravity.END);header.addView(badge,new LinearLayout.LayoutParams(dp(390),-2));
        FrameLayout.LayoutParams headerParams=new FrameLayout.LayoutParams(dp(900),dp(64),Gravity.TOP|Gravity.CENTER_HORIZONTAL);headerParams.topMargin=dp(24);slideshow.addView(header,headerParams);
        controls=row();controls.setGravity(Gravity.CENTER);controls.setPadding(dp(12),dp(8),dp(12),dp(8));controls.setBackground(FrameUi.rounded(this,0xED202B2D,24));controls.setClickable(true);
        addControl(new FrameUi.IconButton(this,"previous","Previous photo",()->{showPhoto(-1);showControls();}));
        pauseButton=new FrameUi.IconButton(this,"pause","Pause slideshow",()->{if(!paused)picture.pauseCountdown();paused=!paused;pauseButton.symbol(paused?"play":"pause",paused?"Resume slideshow":"Pause slideshow");resetDeadline();showControls();});addControl(pauseButton);
        addControl(new FrameUi.IconButton(this,"next","Next photo",()->{showPhoto(1);showControls();}));
        addControl(new FrameUi.IconButton(this,"settings","Frame settings",()->showSettings()));
        FrameLayout.LayoutParams controlParams=new FrameLayout.LayoutParams(dp(348),dp(80),Gravity.BOTTOM|Gravity.RIGHT);controlParams.rightMargin=dp(28);controlParams.bottomMargin=dp(28);slideshow.addView(controls,controlParams);
        infoOverlay=new InfoOverlay(this);FrameLayout.LayoutParams infoParams=new FrameLayout.LayoutParams(-1,-1);slideshow.addView(infoOverlay,infoParams);infoOverlay.onTap(()->{if(controls.getVisibility()==View.VISIBLE)hideControls();else showControls();});
        hideButton=new FrameUi.IconButton(this,"hide","Hide this image",()->confirmHide());hideButton.setBackground(FrameUi.touchBackground(this,0xE0202B2D,16,false));FrameLayout.LayoutParams hideParams=new FrameLayout.LayoutParams(dp(64),dp(64),Gravity.TOP|Gravity.RIGHT);hideParams.rightMargin=dp(28);hideParams.topMargin=dp(24);slideshow.addView(hideButton,hideParams);

    }

    private void addControl(View control){controls.addView(control,new LinearLayout.LayoutParams(dp(80),dp(64)));}
    private void hideControls(){controlsUntil=0;if(hideButton!=null)hideButton.setVisibility(View.GONE);controls.setVisibility(View.GONE);header.setVisibility(View.GONE);details.setVisibility(View.GONE);refreshInfoOverlay();}
    private void showControls(){if(hideButton!=null)hideButton.setVisibility(renderedPhoto!=null&&hidden!=null&&!setupOpen&&!sleeping?View.VISIBLE:View.GONE);controlsUntil=SystemClock.elapsedRealtime()+10000;controls.setVisibility(View.VISIBLE);header.setVisibility(View.VISIBLE);details.setVisibility(details.getText().length()>0?View.VISIBLE:View.GONE);refreshInfoOverlay();}
    private void resetDeadline(){resetDeadline(true);}
    private void resetDeadline(boolean mirror){nextPhotoAt=SystemClock.elapsedRealtime()+effectiveInt("intervalSeconds",15,5,3600)*1000L;if(mirror&&picture!=null)picture.resetCountdown(nextPhotoAt,paused);}
    private void refreshCountdown(){if(picture!=null){boolean interactive=resumed&&hasWindowFocus()&&settingsPage==null&&!setupOpen&&!sleeping&&!hideDialogOpen&&!destroyed;picture.countdownVisible(preferences!=null&&preferences.getBoolean("photoCountdown",true)&&interactive&&!LatestPlayback.selected(settings()));if(!interactive){picture.cancelGesture();slideshowTouch.end();}}}
    private boolean photoInputReady(){return resumed&&hasWindowFocus()&&!destroyed&&settingsPage==null&&!setupOpen&&!sleeping&&!hideDialogOpen&&renderedPhoto!=null&&store.active()&&renderedCollection.equals(store.collectionId())&&store.contains(renderedId)&&playbackAllows(renderedPhoto);}
    private boolean overOverlay(View view,float x,float y){return view!=null&&view.getVisibility()==View.VISIBLE&&x>=view.getLeft()+view.getTranslationX()&&x<view.getRight()+view.getTranslationX()&&y>=view.getTop()+view.getTranslationY()&&y<view.getBottom()+view.getTranslationY();}

    private boolean onlineAllowed(){return !LatestPlayback.selected(settings())&&onlinePlayback!=null&&onlinePlayback.enabled()&&onlinePlayback.total()>0&&hasNetworkRoute&&clockReady&&config!=null&&!config.deviceToken.isEmpty();}
    private Set<String> disabledSourcePreferences(){Set<String> disabled=new HashSet<>();for(Map.Entry<String,?> entry:preferences.getAll().entrySet())if(entry.getKey().startsWith("libraryDisabled_")&&Boolean.TRUE.equals(entry.getValue()))disabled.add(entry.getKey().substring("libraryDisabled_".length()));JSONArray libraries=store.manifest().optJSONArray("libraries");if(libraries!=null)for(int i=0;i<libraries.length();i++){JSONObject item=libraries.optJSONObject(i);if(item!=null&&!preferences.contains("libraryDisabled_"+item.optString("sourceId"))&&!item.optBoolean("enabled",true))disabled.add(item.optString("sourceId"));}return disabled;}
    private JSONObject playbackSettings(){return sharedSettings==null?settings():sharedSettings.snapshot();}
    private JSONObject playbackLibraries(){return LibraryPlayback.localManifest(store.manifest(),disabledSourcePreferences());}
    private Set<String> disabledSources(){Set<String> disabled=disabledSourcePreferences();String active=LibraryRotation.active(playbackLibraries(),playbackSettings(),disabled,System.currentTimeMillis());if(active!=null){JSONArray libraries=store.manifest().optJSONArray("libraries");if(libraries!=null)for(int i=0;i<libraries.length();i++){JSONObject p=libraries.optJSONObject(i);if(p!=null&&!active.equals(p.optString("sourceId")))disabled.add(p.optString("sourceId"));}}return disabled;}
    private boolean playbackAllows(JSONObject photo){return LatestPlayback.allows(store.manifest(),photo.optString("id"))&&TodayPlayback.allows(photo,LibraryPlayback.settings(playbackSettings(),photo),System.currentTimeMillis())&&LibraryRotation.allows(photo,playbackLibraries(),playbackSettings(),disabledSourcePreferences(),System.currentTimeMillis())&&!disabledSources().contains(photo.optString("sourceId"));}
    private List<JSONObject> playbackAvailable(){return LibraryPlayback.offlineAvailable(store.offlinePhotos(),store.manifest(),playbackSettings(),disabledSourcePreferences(),System.currentTimeMillis());}
    private void prefetchOnline(){prefetchOnline(false);}
    private void prefetchOnline(boolean interactive){
        if(destroyed||(!interactive&&paused)||sleeping||settingsPage!=null||setupOpen||hideDialogOpen||!resumed||!onlineAllowed()||SystemClock.elapsedRealtime()<onlineRetryAt||onlinePlayback.hasReady()||!onlineBusy.compareAndSet(false,true))return;
        FrameConfig active=config;int session=generation.get();String keep=currentId;Set<String> disabled=disabledSources();
        workers.execute(()->{boolean success=false;try{onlinePlayback.prepare(new FrameClient(active),keep,disabled,SystemClock.elapsedRealtime());success=onlinePlayback.hasReady();}catch(Exception ignored){}final boolean done=success;
            ui.post(()->{onlineBusy.set(false);if(destroyed||session!=generation.get())return;onlineRetryAt=done?0:SystemClock.elapsedRealtime()+15000;
                if(onlineSelectionPending&&settingsPage==null&&!sleeping&&!setupOpen&&!hideDialogOpen){onlineSelectionPending=false;showPhoto(1);}
            });});
    }
    private void rememberSelection(JSONObject chosen,int direction){
        String id=chosen.optString("id");if(!currentId.isEmpty()&&!currentId.equals(id)){Deque<String> remember=direction<0?forwardPhotos:previousPhotos;remember.addLast(currentId);while(remember.size()>200)remember.removeFirst();}
        playbackMode=chosen.has("_onlineScope")?"online":"offline";renderPhoto(chosen);
    }
    private void showLatest() {
        previousPhotos.clear();
        forwardPhotos.clear();
        onlineSelectionPending = false;
        String id = LatestPlayback.target(store.manifest());
        JSONObject photo = id.isEmpty() ? null : store.availablePhoto(id);
        if (photo == null && !id.isEmpty()) {
            String prior = LatestPlayback.previous(store.manifest());
            if (!prior.isEmpty()) {
                photo = store.availablePhoto(prior);
                if (photo != null) id = prior;
            }
        }
        if (photo != null && playbackAllows(photo)) {
            playbackMode = hasNetworkRoute && lastContact > lastServerFailure ? "online" : "offline";
            if (id.equals(currentId) && !id.equals(renderedId)) return;
            if (id.equals(renderedId) && store.canDisplay(renderedPhoto)) return;
            renderPhoto(photo);
            return;
        }
        // Never substitute an unrelated cached photo while waiting for this album.
        if (!currentId.isEmpty() || renderedPhoto != null) {
            renderGate.next();
            clearPhoto();
            currentId = "";
            details.setText("");
        }
        empty.setVisibility(View.VISIBLE);
        emptyTitle.setText("Waiting for the latest photo");
        emptyNote.setText(id.isEmpty() ? "Check that the shared album has photos and its library is enabled."
            : "The latest photo will appear when its download finishes.");
        emptySetup.setText("Slideshow settings");
    }

    private void showPhoto(int direction) {
        if(sleeping)return;
        if (LatestPlayback.selected(settings())) { showLatest(); return; }
        resetDeadline(false);renderGate.begin(renderedId,previousPhotos,forwardPhotos);
        Deque<String> history=direction<0?previousPhotos:forwardPhotos;
        while(!history.isEmpty()){
            String id=history.removeLast();JSONObject cached=store.availablePhoto(id);
            if(cached!=null&&playbackAllows(cached)){rememberSelection(cached,direction);return;}
            JSONObject old=onlineAllowed()?onlinePlayback.remembered(id):null;
            if(old!=null&&playbackAllows(old)&&!disabledSources().contains(old.optString("sourceId"))&&store.visible(id)&&!onlineBusy.get()){
                onlineBusy.set(true);FrameConfig active=config;int session=generation.get();String keep=currentId;long request=renderGate.next();
                workers.execute(()->{JSONObject restored=null;try{restored=onlinePlayback.loadHistory(new FrameClient(active),old,keep);}catch(Exception ignored){}final JSONObject result=restored;
                    ui.post(()->{onlineBusy.set(false);if(destroyed||session!=generation.get()||!renderGate.current(request))return;if(result!=null&&store.canDisplay(result)&&playbackAllows(result)&&!disabledSources().contains(result.optString("sourceId"))){rememberSelection(result,direction);}else{onlineRetryAt=SystemClock.elapsedRealtime()+15000;showPhoto(direction);}});});return;
            }
        }
        if(direction>0&&onlineAllowed()){
            try{JSONObject next=onlinePlayback.take(SystemClock.elapsedRealtime());if(next!=null&&playbackAllows(next)&&!disabledSources().contains(next.optString("sourceId"))&&store.visible(next.optString("id"))){rememberSelection(next,direction);return;}}catch(Exception ignored){onlineRetryAt=SystemClock.elapsedRealtime()+15000;}
            if(SystemClock.elapsedRealtime()>=onlineRetryAt){onlineSelectionPending=true;prefetchOnline(true);if(onlineBusy.get())return;onlineSelectionPending=false;}
        }
        List<JSONObject> available=playbackAvailable();
        if(available.isEmpty()){
            previousPhotos.clear();forwardPhotos.clear();currentId="";renderGate.next();clearPhoto();empty.setVisibility(View.VISIBLE);details.setText("");emptySetup.setText(config==null||config.deviceToken.isEmpty()?"Set up this frame":"Slideshow settings");
            emptyTitle.setText(hidden==null?"Hidden preferences need attention.":config==null?"A little closer to home.":LibraryRotation.enabled(playbackSettings())?"Waiting for this library's photos.":TodayPlayback.selected(settings())?"Waiting for today's photos.":"Your photos will appear here.");
            emptyNote.setText(LibraryRotation.enabled(playbackSettings())?LibraryRotation.label(playbackLibraries(),playbackSettings(),disabledSourcePreferences(),System.currentTimeMillis())+". Only this library plays during the current period.":config==null?"Set up your frame to start receiving photos.":TodayPlayback.selected(settings())?(hasNetworkRoute?"Photos taken today in your shared albums or Camera uploads will appear as they arrive.":"No saved photos taken today. Connect to receive new photos."):"Share an album or photos to this frame from your management page.");return;
        }
        JSONObject activeSettings=playbackSettings();String previous=currentId;
        String order=activeSettings.optString("order","shuffle");if("today".equals(order)||"chronological".equals(order))Collections.sort(available,LibraryPlayback::compare);
        int at=-1;for(int i=0;i<available.size();i++)if(previous.equals(available.get(i).optString("id"))){at=i;break;}
        int target="on-this-day".equals(order)?DayPlayback.next(random,matchingToday(available),at,activeSettings.optInt("onThisDayWeightPercent",50)):PlaybackChoice.next(random,available.size(),at,!("chronological".equals(order)||"today".equals(order)),direction);
        rememberSelection(available.get(target),direction);
    }

    /** Decode selection separately so a revision race can retry the same photo without advancing history/timing. */
    private void renderPhoto(JSONObject chosen) {
        String id=chosen.optString("id"),collection=chosen.optString("_cacheCollection","legacy"),cacheEpoch=chosen.optString("_cacheGeneration",""); currentId=id;
        long request=renderGate.next();
        workers.execute(()->{
            Bitmap decoded=null;boolean acquired=false;
            try(PhotoStore.DecodeLease lease=store.acquire(chosen)){
                if(lease!=null){acquired=true;File file=lease.file;BitmapFactory.Options options=new BitmapFactory.Options(); options.inJustDecodeBounds=true; BitmapFactory.decodeFile(file.getPath(),options);
                int sample=1; while(options.outWidth/sample>2560 || options.outHeight/sample>1600)sample*=2;
                options.inJustDecodeBounds=false; options.inSampleSize=sample; options.inPreferredConfig=Bitmap.Config.RGB_565;
                decoded=BitmapFactory.decodeFile(file.getPath(),options);}
            } catch(Exception ignored) { }
            final Bitmap ready=decoded;final boolean hadLease=acquired;
            ui.post(()->{
                if(destroyed || sleeping || !renderGate.current(request) || !store.active() || !cacheEpoch.equals(store.generation()) || !collection.equals(store.collectionId()) || !store.contains(id)||!playbackAllows(chosen)||disabledSources().contains(chosen.optString("sourceId"))){if(ready!=null)ready.recycle();return;}
                if(!hadLease||!store.canDisplay(chosen)){
                    if(ready!=null)ready.recycle();JSONObject latest=store.availablePhoto(id);
                    if(latest!=null)renderPhoto(latest);
                    else {currentId=renderedId;requestSync(0);}
                    return;
                }
                if(ready==null){currentId=renderedId;store.discard(chosen);syncError="A cached photo could not be displayed. It will be downloaded again.";return;}
                applyPhotoPlacement(chosen);
                picture.show(ready,focus(chosen),preferences.getBoolean("photoFade",true),nextPhotoAt,paused);renderedId=id;renderedCollection=collection;renderedPhoto=chosen;renderGate.commit();
                empty.setVisibility(View.GONE); updateDetails(chosen);if(controls.getVisibility()==View.VISIBLE&&!setupOpen&&!sleeping&&hidden!=null)hideButton.setVisibility(View.VISIBLE);
            });
        });
    }

    private void clearPhoto(){renderGate.commit();if(hideButton!=null)hideButton.setVisibility(View.GONE);picture.clear();renderedId="";renderedCollection="";renderedPhoto=null;}

    private void applyPhotoPlacement(JSONObject photo){if(picture==null)return;JSONObject settings=LibraryPlayback.settings(playbackSettings(),photo);picture.fill("cover".equals(settings.optString("fit","cover")));picture.alignment(settings.optString("photoAlignment","bottom"));}
    private FocusRegion focus(JSONObject photo){
        if(!PhotoIdentity.validRevision(photo.optString("mediaRevision","")))return null;
        JSONObject box=photo.optJSONObject("focusRegion");if(box==null)return null;
        return FocusRegion.create(box.optDouble("left",Double.NaN),box.optDouble("top",Double.NaN),box.optDouble("right",Double.NaN),box.optDouble("bottom",Double.NaN),box.optDouble("imageAspectRatio",Double.NaN));
    }

    private void updateDetails(JSONObject photo) {
        List<String> parts=new ArrayList<>();
        if(settings().optBoolean("showAlbum",true)&&!photo.optString("sourceName").isEmpty())parts.add(photo.optString("sourceName"));
        if(settings().optBoolean("showAlbum",true))parts.add(DisplayText.album(photo.isNull("albumName")?null:photo.optString("albumName")));
        if(settings().optBoolean("showDate",true)&&!photo.optString("takenAt").isEmpty()) {
            String date=photo.optString("takenAt");
            try { date=java.time.OffsetDateTime.parse(date).format(java.time.format.DateTimeFormatter.ofPattern("MMMM d, yyyy")); } catch(Exception ignored) { if(date.length()>10)date=date.substring(0,10); }
            parts.add(date);
        }
        details.setText(android.text.TextUtils.join("  ·  ",parts));details.setVisibility(controls.getVisibility()==View.VISIBLE&&!parts.isEmpty()?View.VISIBLE:View.GONE);
    }

    private Set<String> attachedLibraryIds(){Set<String> ids=new LinkedHashSet<>();JSONArray items=store.manifest().optJSONArray("libraries");if(items!=null)for(int i=0;i<items.length();i++){JSONObject item=items.optJSONObject(i);if(item!=null&&!item.optString("sourceId").isEmpty())ids.add(item.optString("sourceId"));}return ids;}
    private void ensureLibraryEnabled(){JSONArray items=store.manifest().optJSONArray("libraries");if(items==null||items.length()==0)return;String first="";for(int i=0;i<items.length();i++){JSONObject item=items.optJSONObject(i);if(item==null||item.optString("sourceId").isEmpty())continue;String source=item.optString("sourceId");if(first.isEmpty())first=source;if(!preferences.getBoolean("libraryDisabled_"+source,!item.optBoolean("enabled",true)))return;}if(!first.isEmpty())preferences.edit().putBoolean("libraryDisabled_"+first,false).putBoolean("pendingLibrary_"+first,true).commit();}
    private void applyHidden(){ensureLibraryEnabled();if(hidden!=null){Set<String> ids=new HashSet<>(hidden.ids());for(JSONObject photo:store.knownPhotos()){String source=photo.optString("sourceId","");if(!source.isEmpty()&&preferences.getBoolean("libraryDisabled_"+source,false))ids.add(photo.optString("id"));}store.setHidden(ids,hidden.previews());}}
    private void flushLibraryChoices(FrameClient client)throws Exception{
        if(preferences.contains("pendingDayWeight")){int selected=preferences.getInt("pendingDayWeight",50);client.json("/api/frame/day-mix",new JSONObject().put("weightPercent",selected),true);synchronized(sessionLock){if(preferences.getInt("pendingDayWeight",-1)==selected)preferences.edit().remove("pendingDayWeight").commit();}}
        if(preferences.contains("pendingDayBufferSize")){int selected=preferences.getInt("pendingDayBufferSize",24);client.json("/api/frame/day-buffer",new JSONObject().put("photos",selected),true);synchronized(sessionLock){if(preferences.getInt("pendingDayBufferSize",-1)==selected)preferences.edit().remove("pendingDayBufferSize").commit();}}

        List<Map.Entry<String,?>> pending=new ArrayList<>();for(Map.Entry<String,?> entry:preferences.getAll().entrySet())if(entry.getKey().startsWith("pendingLibrary_")&&entry.getValue() instanceof Boolean)pending.add(entry);pending.sort((a,b)->Boolean.compare((Boolean)b.getValue(),(Boolean)a.getValue()));
        for(Map.Entry<String,?> entry:pending){
            String source=entry.getKey().substring("pendingLibrary_".length());boolean enabled=(Boolean)entry.getValue();JSONObject request=new JSONObject();request.put("sourceId",source);request.put("enabled",enabled);
            try{client.json("/api/frame/libraries",request,true);}catch(FrameClient.HttpFailure failure){if(failure.status==409&&!enabled){preferences.edit().putBoolean("libraryDisabled_"+source,false).remove(entry.getKey()).commit();ui.post(()->toast("At least one library must stay enabled."));continue;}if(failure.status!=404)throw failure;}
            // Preserve an opposite toggle made while this request was in flight.
            synchronized(sessionLock){if(preferences.contains(entry.getKey())&&preferences.getBoolean(entry.getKey(),!enabled)==enabled)preferences.edit().remove(entry.getKey()).commit();}
        }
    }
    private void showRemoteIndicator(boolean active){
        remoteSessionActive=active;if(controls!=null&&active&&settingsPage==null)showControls();else if(!active)controlsUntil=SystemClock.elapsedRealtime()+12000;
        if(root==null||destroyed)return;if(remoteIndicator!=null){root.removeView(remoteIndicator);remoteIndicator=null;}
        if(active){Button stop=button("Remote support active - tap to stop",()->{if(remoteSupport!=null)remoteSupport.stop();});FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(dp(440),dp(48),Gravity.TOP|Gravity.CENTER_HORIZONTAL);params.topMargin=dp(8);root.addView(stop,params);remoteIndicator=stop;}
    }
    private void remotePage(LinearLayout body){
        marginAdd(body,label("Remote support requires approval on this device by default. Only Family Frame screens can be captured and tapped, for up to three minutes.",18,MUTED),12);
        Switch allow=new Switch(this);allow.setText("Allow Unattended Remote Session");FrameUi.switchStyle(allow);allow.setChecked(maintenancePreferences.getBoolean("allowUnattendedRemote",false));marginAdd(body,allow,20);
        allow.setOnCheckedChangeListener((view,on)->{allow.setOnCheckedChangeListener(null);allow.setChecked(!on);new AlertDialog.Builder(this).setTitle(on?"Allow unattended remote support?":"Require approval for every session?").setMessage(on?"Your administrator can start screenshot-and-tap sessions without asking each time. The session indicator and Stop control remain available. This setting can only be changed on this device.":"Every new remote session will need approval on the frame.").setNegativeButton("Cancel",(d,w)->showSection("remote",false)).setPositiveButton("Confirm",(d,w)->{maintenancePreferences.edit().putBoolean("allowUnattendedRemote",on).commit();if(!on&&remoteSupport!=null)remoteSupport.stop();showSection("remote",false);}).setOnCancelListener(d->showSection("remote",false)).show();});
        marginAdd(body,button("Stop remote session",()->{if(remoteSupport!=null)remoteSupport.stop();toast("Remote support stopped.");}),20);
        marginAdd(body,label("Connection setup and this page cannot be operated remotely. Screenshot files are temporary; the manager discards them when the session stops or expires.",16,MUTED),18);
    }
    private void librariesPage(LinearLayout body){playbackPage(body);}
    private void librarySourcesPage(LinearLayout body){
        marginAdd(body,button("Back to Slideshow configuration",()->showSection("libraries",false)),0);ensureLibraryEnabled();
        marginAdd(body,label("Choose libraries, alignment and Photo Fit. The main Photo Order applies to every library. Offline edits apply immediately and sync when connected.",17,MUTED),8);
        JSONArray libraries=store.manifest().optJSONArray("libraries");if(libraries==null||libraries.length()==0){marginAdd(body,label("Library controls will appear after the next manager update and sync.",17,MUTED),16);return;}
        ScrollView scroll=new ScrollView(this);LinearLayout list=column();scroll.addView(list);body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        for(int i=0;i<libraries.length();i++){JSONObject item=libraries.optJSONObject(i);if(item==null)continue;String source=item.optString("sourceId");if(source.isEmpty())continue;Switch toggle=new Switch(this);toggle.setText(item.optString("name","Photo library"));FrameUi.switchStyle(toggle);toggle.setTextSize(16);toggle.setMaxLines(2);toggle.setChecked(!preferences.getBoolean("libraryDisabled_"+source,!item.optBoolean("enabled",true)));LinearLayout line=row();line.setPadding(dp(12),dp(8),dp(12),dp(8));line.setBackground(FrameUi.rounded(this,FrameUi.CARD,12));line.addView(toggle,new LinearLayout.LayoutParams(0,dp(76),1.3f));LinearLayout fields=row();line.addView(fields,new LinearLayout.LayoutParams(0,-2,2));marginAdd(list,line,12);
            final boolean[] restoring={false};toggle.setOnCheckedChangeListener((view,on)->{if(restoring[0])return;if(!on&&!LibraryTogglePolicy.mayDisable(attachedLibraryIds(),disabledSourcePreferences(),source)){restoring[0]=true;toggle.setChecked(true);restoring[0]=false;toast("At least one library must stay enabled.");return;}synchronized(sessionLock){preferences.edit().putBoolean("libraryDisabled_"+source,!on).putBoolean("pendingLibrary_"+source,on).commit();applyHidden();}if(renderedPhoto!=null&&source.equals(renderedPhoto.optString("sourceId"))&&!on){renderGate.next();clearPhoto();currentId="";}requestManualSync();toast(on?"Library enabled.":"Library disabled on this frame.");});
            libraryOverrideChoice(fields,source,"Image Alignment","alignment",new String[]{"Default","Top","Bottom"},new String[]{"default","top","bottom"});
            libraryOverrideChoice(fields,source,"Photo Fit","fit",new String[]{"Default","Fit","Fill"},new String[]{"default","contain","cover"});
        }
    }
    private void libraryOverrideChoice(LinearLayout parent,String source,String title,String key,String[] labels,String[] values){
        JSONObject all=playbackSettings().optJSONObject("libraryOverrides"),override=all==null?null:all.optJSONObject(source);final String selected=override==null?"default":override.optString(key,"default");int at=0;for(int i=0;i<values.length;i++)if(values[i].equals(selected))at=i;
        LinearLayout cell=column();cell.setPadding(dp(6),0,dp(6),0);cell.addView(label(title,14,MUTED),new LinearLayout.LayoutParams(-1,dp(24)));Spinner spinner=new Spinner(this);spinner.setContentDescription(title);spinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));spinner.setSelection(at);cell.addView(spinner,new LinearLayout.LayoutParams(-1,dp(52)));parent.addView(cell,new LinearLayout.LayoutParams(0,-2,1));
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){String previous=selected;public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int position,long id){String value=values[position];if(value.equals(previous))return;previous=value;try{JSONObject next=playbackSettings().optJSONObject("libraryOverrides");next=next==null?new JSONObject():new JSONObject(next.toString());JSONObject entry=next.optJSONObject(source);entry=entry==null?new JSONObject():new JSONObject(entry.toString());entry.put(key,value);next.put(source,entry);saveSharedSetting("libraryOverrides",next.toString());requestManualSync();}catch(Exception ignored){toast("Could not save library override.");}}});
    }
    private boolean hiddenScope(String frame,String collection,int session){return !destroyed&&store.active()&&session==generation.get()&&config!=null&&frame.equals(config.frameId)&&collection.equals(store.collectionId())&&hidden!=null&&hidden.matches(frame,collection);}
    private void confirmHide(){
        if(renderedPhoto==null||hidden==null||config==null||setupOpen||sleeping||hideDialogOpen)return;
        final JSONObject selected;try{selected=new JSONObject(renderedPhoto.toString());}catch(Exception invalid){return;}
        final String id=selected.optString("id"),collection=renderedCollection,frame=config.frameId;final int session=generation.get();
        renderGate.freeze(renderedId,previousPhotos,forwardPhotos);currentId=renderedId;picture.finishTransition();
        Bitmap snapshot=null;try{snapshot=picture.thumbnail();}catch(Exception|OutOfMemoryError ignored){}final Bitmap preview=snapshot;final AtomicBoolean saving=new AtomicBoolean();hideDialogOpen=true;
        hideConfirmation=new AlertDialog.Builder(this).setTitle("Hide this image?").setMessage("This photo will stop appearing on this frame. You can restore it in Hidden Images. Your Immich library will not change.")
            .setNegativeButton("Cancel",null).setPositiveButton("Hide image",(dialog,which)->{
                saving.set(true);workers.execute(()->{boolean saved=false;
                    try{synchronized(sessionLock){if(!hiddenScope(frame,collection,session)||!store.contains(id))return;selected.put("available",true);String revision=selected.optString("mediaRevision","");if(!PhotoIdentity.validRevision(revision))revision="";
                        selected.put("previewUrl","/api/frame/hidden/"+Uri.encode(id)+"/preview?collectionId="+Uri.encode(collection)+(revision.isEmpty()?"":"&mediaRevision="+revision));
                        hidden.choose(frame,collection,id,true,selected);applyHidden();saved=true;}
                        if(preview!=null)try{store.hiddenPreview(null,id,selected.optString("mediaRevision",""),null,preview);}catch(Exception ignored){}
                    }catch(Exception failure){}finally{if(preview!=null)preview.recycle();final boolean complete=saved;ui.post(()->{hideDialogOpen=false;hideConfirmation=null;if(!hiddenScope(frame,collection,session))return;
                        if(complete){previousPhotos.removeIf(id::equals);forwardPhotos.removeIf(id::equals);newPhotos.manifest(collection,photoIds(store.all()));if(id.equals(renderedId)){renderGate.next();clearPhoto();currentId="";showPhoto(1);}toast("Image hidden on this frame.");requestSync(0);}else toast("The hidden preference could not be saved. Please try again.");showControls();});}
                });
            }).create();
        hideConfirmation.setOnDismissListener(dialog->{if(!saving.get()){hideDialogOpen=false;hideConfirmation=null;if(preview!=null)preview.recycle();resetDeadline();}});hideConfirmation.show();
    }
    private void restoreHidden(String id){
        if(hidden==null||config==null)return;final String frame=config.frameId,collection=store.collectionId();final int session=generation.get();
        workers.execute(()->{boolean saved=false;try{synchronized(sessionLock){if(!hiddenScope(frame,collection,session)||!hidden.hidden(id))return;hidden.choose(frame,collection,id,false,null);applyHidden();saved=true;}}catch(Exception ignored){}
            final boolean complete=saved;ui.post(()->{if(!hiddenScope(frame,collection,session))return;if(complete){loadHiddenPage(hiddenPageIndex,true);toast("Restore saved. The photo returns after the frame syncs.");requestSync(0);}else toast("The restore preference could not be saved. Please try again.");});
        });
    }
    private void loadHiddenPage(int requested,boolean network){
        final HiddenGalleryPage gallery=hiddenGallery;if(gallery==null)return;
        if(hidden==null||config==null){gallery.render(Collections.emptyList(),0,0,"Hidden preferences need owner attention.");return;}
        List<HiddenStore.Row> all=hidden.rows();hiddenPageIndex=Math.max(0,Math.min(requested,Math.max(0,(all.size()-1)/6)));final int page=hiddenPageIndex,token=++hiddenPageSequence,session=generation.get();
        final String frame=config.frameId,collection=store.collectionId(),epoch=store.generation();final FrameConfig active=config;
        final List<HiddenStore.Row> rows=new ArrayList<>(all.subList(Math.min(all.size(),page*6),Math.min(all.size(),page*6+6)));
        List<HiddenGalleryPage.Item> items=new ArrayList<>();for(HiddenStore.Row row:rows){JSONObject meta=row.metadata;String name=!row.available?"Unavailable image":meta==null?"Hidden image":DisplayText.album(meta.isNull("albumName")?null:meta.optString("albumName"));String date=meta==null?"":meta.optString("takenAt","");if(date.length()>10)date=date.substring(0,10);items.add(new HiddenGalleryPage.Item(row.id,name,date,!row.available?"No longer shared to this frame":row.pending?"Saved locally · waiting to sync":"Hidden on this frame",row.available));}
        gallery.render(items,page,all.size(),hidden.status());
        for(HiddenStore.Row row:rows)if(row.available&&row.metadata!=null){final String revision=row.metadata.optString("mediaRevision","");workers.execute(()->{
            Bitmap image=null;try(PhotoStore.DecodeLease lease=store.thumbnail(row.id,revision)){if(lease!=null){BitmapFactory.Options options=new BitmapFactory.Options();options.inPreferredConfig=Bitmap.Config.RGB_565;image=BitmapFactory.decodeFile(lease.file.getPath(),options);}}catch(Exception ignored){}
            final Bitmap ready=image;ui.post(()->{if(hiddenGallery==gallery&&hiddenPageSequence==token&&hiddenScope(frame,collection,session)&&epoch.equals(store.generation())&&revision.equals(hidden.previews().get(row.id)))gallery.image(row.id,ready);else if(ready!=null)ready.recycle();});
        });}
        if(!network||!galleryLoading.compareAndSet(false,true))return;
        workers.execute(()->{try{
            FrameClient client=new FrameClient(active);long until=SystemClock.elapsedRealtime()+15000;Set<Integer> offsets=new LinkedHashSet<>();for(HiddenStore.Row row:rows)if(row.serverIndex>=0)offsets.add((row.serverIndex/6)*6);
            for(int offset:offsets){if(!hiddenScope(frame,collection,session)||SystemClock.elapsedRealtime()>until)return;long barrier=hidden.barrier();JSONObject reply=client.json("/api/frame/hidden?collectionId="+Uri.encode(collection)+"&offset="+offset+"&limit=6",null,true);synchronized(sessionLock){if(!hiddenScope(frame,collection,session))return;hidden.page(reply,barrier);applyHidden();}}
            List<HiddenStore.Row> fresh=hidden.rows();for(int i=page*6;i<Math.min(fresh.size(),page*6+6);i++){
                if(!hiddenScope(frame,collection,session)||!epoch.equals(store.generation())||SystemClock.elapsedRealtime()>until)return;HiddenStore.Row row=fresh.get(i);if(!row.available||row.metadata==null||row.pending)continue;
                String url=row.metadata.optString("previewUrl","");if(url.isEmpty())continue;try{store.hiddenPreview(client,row.id,row.metadata.optString("mediaRevision",""),url,null);}catch(Exception ignored){}
            }
        }catch(Exception ignored){}finally{galleryLoading.set(false);ui.post(()->{if(hiddenGallery==gallery&&hiddenScope(frame,collection,session))loadHiddenPage(hiddenPageIndex,token!=hiddenPageSequence);});}});
    }

    private void sync() {
        FrameConfig active=config;boolean manualPass=manualSyncRequested.getAndSet(false); if(active==null || active.deviceToken.isEmpty() || destroyed || !clockReady || !store.active() || (settingsPage!=null&&!manualPass) || !syncing.compareAndSet(false,true))return;
        int session=generation.get();long requestStarted=SystemClock.elapsedRealtime();
        PhotoStore.Progress initial=store.progress();SyncProgress.Scope progressScope=progressScope(initial);long pass=syncProgress.begin(progressScope,progressCounts(initial));
        try {
            FrameClient client=new FrameClient(active);flushLibraryChoices(client);HiddenSync.flush(hidden,client,active.frameId,store.collectionId(),()->!destroyed&&store.active()&&session==generation.get());syncProgress.phase(pass,SyncProgress.Action.MANIFEST);JSONObject incoming=client.json("/api/frame/manifest?protocol=3&online="+Uri.encode(store.onlineIds())+"&secondary="+Uri.encode(store.secondaryIds()),null,true);
            String incomingIdentity=incoming.getString("frameId");
            if(!active.frameId.isEmpty()&&!active.frameId.equals(incomingIdentity))throw new IOException("The server returned a different frame identity.");
            final boolean collectionChanged=!store.collectionId().equals(incoming.optString("collectionId","legacy"));
            synchronized(sessionLock) {
                if(session!=generation.get() || destroyed || !store.active())return;
                if(incoming.optLong("configVersion",0)<store.manifest().optLong("configVersion",0))return;
                String oldFrame=store.manifest().optString("frameId"); String newFrame=incoming.getString("frameId");
                if(!oldFrame.isEmpty()&&!oldFrame.equals(newFrame))store.clear();
                if(active.frameId.isEmpty()) {
                    FrameConfig bound=new FrameConfig(active.serverUrl,active.deviceToken,active.headers,active.allowInsecureHttp,newFrame);
                    bound.save(this);config=bound;
                }
                if(hidden==null)throw new IOException("Hidden preferences need owner attention.");hidden.bind(newFrame,incoming.optString("collectionId","legacy"));hidden.snapshot(incoming.optJSONObject("hiddenState"));
                store.accept(incoming,true);applyHidden();newPhotos.manifest(store.collectionId(),photoIds(store.all()));serverContact(session);syncError="";
                applyRemoteOverrides(incoming.optJSONObject("settings"));store.setBudget(effectiveCacheBudget());store.beginCycle();
            }
            PhotoStore.Progress planned=store.progress();progressScope=progressScope(planned);syncProgress.plan(pass,progressScope,progressCounts(planned));
            final SyncProgress.Scope transferScope=progressScope;
            FrameClient photoClient=new FrameClient(active,new FrameClient.TransferObserver(){
                public void started(){if(session==generation.get()&&!destroyed)syncProgress.transferStart(pass,transferScope);}
                public void received(int bytes){if(session==generation.get()&&!destroyed)syncProgress.received(pass,transferScope,bytes);}
                public void finished(){if(session==generation.get()&&!destroyed)syncProgress.transferEnd(pass,transferScope);}
            });
            ui.post(()->{if(!destroyed&&session==generation.get()){
                picture.finishTransition();
                if(!renderedId.isEmpty()&&(!renderedCollection.equals(store.collectionId())||!store.contains(renderedId))){renderGate.next();clearPhoto();currentId="";details.setText("");}
                if(collectionChanged){renderGate.next();clearPhoto();currentId="";previousPhotos.clear();forwardPhotos.clear();details.setText("");}
                freshManifest=true;hasManualUpdateCheck=false;updateCheckStatus="";applyDisplaySettings();title.setText(incoming.optString("name","Family Frame"));
                applyPhotoPlacement(renderedPhoto);
                if(!currentId.isEmpty()&&!store.contains(currentId)){renderGate.next();clearPhoto();currentId="";details.setText("");}
                if(currentId.isEmpty() || LatestPlayback.selected(settings()))showPhoto(1);
                else if(renderedPhoto!=null)updateDetails(renderedPhoto);
                if(hiddenGallery!=null)loadHiddenPage(hiddenPageIndex,true);
            }});
            int failedPhotos=0;boolean storageFull=false;
            List<JSONObject> assigned=store.work(SystemClock.elapsedRealtime());SyncBatch batch=new SyncBatch(assigned.size(),0,SystemClock.elapsedRealtime(),15000);int index;
            while((index=batch.next(SystemClock.elapsedRealtime()))>=0) {
                if((settingsPage!=null&&!manualPass)||onlineBusy.get())break;
                syncCursor=batch.cursor();JSONObject photo=assigned.get(index);
                if(session!=generation.get()||destroyed||Thread.currentThread().isInterrupted())return;
                try {
                    boolean previouslyCurrent=store.hasCurrent(photo);
                    if(!store.fetch(photoClient,photo)){storageFull=true;syncProgress.deferred(pass,progressScope);updateSyncCounts(pass,progressScope);break;}
                    if(!previouslyCurrent&&store.hasCurrent(photo))syncProgress.saved(pass,progressScope);
                    else if(!store.hasCurrent(photo))syncProgress.deferred(pass,progressScope);
                    updateSyncCounts(pass,progressScope);
                }catch(Exception failure){
                    if(session!=generation.get()||destroyed||Thread.currentThread().isInterrupted())return;
                    store.failed(photo,SystemClock.elapsedRealtime());failedPhotos++;syncProgress.failure(pass,progressScope,syncFailure(failure),httpStatus(failure),true);updateSyncCounts(pass,progressScope);
                    try{
                        if(cacheFailureRecovery.replace(client,store,photo,failure,progressScope.collection,progressScope.generation,()->session==generation.get()&&!destroyed,SystemClock.elapsedRealtime())){
                            syncProgress.replaced(pass,progressScope);if(manualPass)manualSyncRequested.set(true);requestSync(0);break;
                        }
                    }catch(Exception replacementFailed){/* Keep saved photos and normal connection retry; never clear the cache. */}
                    continue;
                }
                if(session!=generation.get()||destroyed)return;
                String photoCollection=photo.optString("_cacheCollection","legacy"),photoId=photo.optString("id");
                if(photoCollection.equals(store.collectionId())&&store.hasCurrent(photo))newPhotos.downloaded(photoCollection,photoId);
                if (LatestPlayback.selected(settings())) {
                    if (photoId.equals(LatestPlayback.target(store.manifest())))
                        ui.post(() -> { if (!destroyed && session == generation.get() && settingsPage == null && !sleeping && !hideDialogOpen) showPhoto(1); });
                } else if(currentId.isEmpty())ui.post(()->{if(!destroyed&&currentId.isEmpty())showPhoto(1);});
            }
            if(session!=generation.get()||destroyed)return;
            synchronized(sessionLock){if(session==generation.get()){
                boolean complete=store.finishCycle();int waiting=store.failureCount();
                syncError=waiting>0?waiting+" photo(s) could not be downloaded. Saved photos remain available; retrying shortly.":"";
                if(complete){lastSync=java.time.Instant.now().toString();preferences.edit().putString("lastSyncAt",lastSync).apply();}
                PhotoStore.Progress finalCounts=store.progress();syncProgress.finish(pass,progressScope(finalCounts),progressCounts(finalCounts));
            }}
        } catch(Exception failure) { if(session==generation.get()){if(failure instanceof javax.net.ssl.SSLHandshakeException){timeStartupPending=true;requestTimeSync(false);}serverFailure(session,requestStarted);syncError="Cannot sync right now. Saved photos will keep playing. Check Wi-Fi or the saved connection.";syncProgress.failure(pass,progressScope,syncFailure(failure),httpStatus(failure),false);PhotoStore.Progress sample=store.progress();syncProgress.finish(pass,progressScope(sample),progressCounts(sample));} }
        finally { syncProgress.cancel(pass);syncing.set(false); }
    }

    private SyncProgress.Scope progressScope(PhotoStore.Progress p){return new SyncProgress.Scope(p.frame,p.collection,p.generation);}
    private SyncProgress.Counts progressCounts(PhotoStore.Progress p){return new SyncProgress.Counts(p.eligible,p.playable,p.current,p.fallback,p.waitingRetry,p.state);}
    private void updateSyncCounts(long pass,SyncProgress.Scope scope){PhotoStore.Progress p=store.progress();if(scope.same(progressScope(p)))syncProgress.cache(pass,scope,progressCounts(p));}
    private int httpStatus(Exception failure){return failure instanceof FrameClient.HttpFailure?((FrameClient.HttpFailure)failure).status:0;}
    private SyncProgress.Failure syncFailure(Exception failure){int status=httpStatus(failure);return status==401||status==403?SyncProgress.Failure.AUTHORIZATION:status>0?SyncProgress.Failure.HTTP:failure instanceof java.net.SocketTimeoutException?SyncProgress.Failure.TIMEOUT:failure instanceof java.net.ConnectException||failure instanceof java.net.UnknownHostException?SyncProgress.Failure.CONNECTION:failure instanceof StorageGate.Full?SyncProgress.Failure.STORAGE:SyncProgress.Failure.OTHER;}

    private void heartbeat() {
        FrameConfig active=config; int session=generation.get();long requestStarted=SystemClock.elapsedRealtime(); if(active==null||active.deviceToken.isEmpty()||destroyed||!store.active())return;
        try {
            JSONObject state=new JSONObject(); state.put("uptimeSeconds",SystemClock.elapsedRealtime()/1000);
            android.content.pm.PackageInfo pkg=getPackageManager().getPackageInfo(getPackageName(),0);
            state.put("appVersion",pkg.versionName);state.put("versionCode",pkg.versionCode);List<JSONObject> cachedPhotos,inventoryPhotos;String inventoryCollection;boolean inventorySupported;synchronized(sessionLock){cachedPhotos=store.available();inventoryPhotos=store.primaryInventoryPhotos();inventoryCollection=store.collectionId();inventorySupported=store.manifest().optInt("protocolVersion",1)>=2;}state.put("cachedPhotos",cachedPhotos.size());state.put("playbackMode",playbackMode);state.put("playbackTotal",onlinePlayback.total());
            if(inventorySupported){
                JSONObject inventory=new JSONObject();inventory.put("collectionId",inventoryCollection);JSONArray ids=new JSONArray();for(JSONObject photo:inventoryPhotos)ids.put(photo.optString("id"));inventory.put("photoIds",ids);state.put("inventory",inventory);
                android.util.DisplayMetrics display=getResources().getDisplayMetrics();ActivityManager.MemoryInfo memory=new ActivityManager.MemoryInfo();((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(memory);
                JSONObject device=new JSONObject();device.put("manufacturer",Build.MANUFACTURER);device.put("model",Build.MODEL);device.put("chipset",HardwareInfo.chipset());device.put("board",HardwareInfo.board());device.put("androidVersion",Build.VERSION.RELEASE);device.put("firmware",Build.DISPLAY);device.put("architecture",Build.SUPPORTED_ABIS.length==0?"unknown":Build.SUPPORTED_ABIS[0]);device.put("apiLevel",Build.VERSION.SDK_INT);device.put("screenWidth",display.widthPixels);device.put("screenHeight",display.heightPixels);device.put("densityDpi",display.densityDpi);device.put("memoryTotalBytes",memory.totalMem);state.put("device",device);
            }
            state.put("lastSyncAt",lastSync.isEmpty()?JSONObject.NULL:lastSync);state.put("currentPhotoId",currentId.isEmpty()?JSONObject.NULL:currentId);
            PhotoStore.Snapshot disk=store.snapshot(syncing.get());boolean coherent=DisplayText.coherentStorage(disk.total,disk.available,disk.photos,disk.staging,disk.secondaryBytes);state.put("storageTotalBytes",coherent?disk.total:JSONObject.NULL);state.put("storageAvailableBytes",coherent?disk.available:JSONObject.NULL);state.put("photoBytes",coherent?disk.photos:JSONObject.NULL);state.put("photoStagingBytes",coherent?disk.staging:JSONObject.NULL);state.put("secondaryCacheBytes",coherent?disk.secondaryBytes:JSONObject.NULL);state.put("secondaryCachePhotos",disk.secondaryPhotos);state.put("secondaryCacheAvailableBytes",coherent?disk.secondaryAvailable:JSONObject.NULL);state.put("secondaryCacheState",disk.secondaryState);state.put("cacheBudgetBytes",disk.budget);state.put("cacheState",coherent?disk.state:"unknown");
            if(dimming!=null)state.put("dimming",dimming.telemetry());state.put("weatherError",sharedSettings.snapshot().optBoolean("showWeather")&&!weatherStatus.isEmpty()&&weatherStatus.startsWith("Weather unavailable")?weatherStatus:JSONObject.NULL);state.put("isSleeping",sleeping);state.put("freeBytes",getFilesDir().getUsableSpace());String issue=syncError.isEmpty()&&vpnRecovery!=null?vpnRecovery.status():syncError;if(issue.isEmpty()&&backlight!=null)issue=backlight.status();state.put("error",issue.isEmpty()?JSONObject.NULL:issue);
            new FrameClient(active).json("/api/frame/heartbeat",state,true);serverContact(session);
        } catch(Exception ignored) {serverFailure(session,requestStarted);}
    }

    private long effectiveCacheBudget(){long value=settings().optLong("cacheBudgetBytes",CachePolicy.DEFAULT_BUDGET);try{value=Long.parseLong(preferences.getString("local_cacheBudgetBytes",Long.toString(value)));}catch(Exception ignored){}return CachePolicy.budget(value);}
    private JSONObject settings() { JSONObject s=store.manifest().optJSONObject("settings");return s==null?new JSONObject():s; }
    private int effectiveInt(String key,int fallback,int minimum,int maximum) {
        int value=settings().optInt(key,fallback);try{value=Integer.parseInt(preferences.getString("local_"+key,Integer.toString(value)));}catch(Exception ignored){}
        return Math.max(minimum,Math.min(maximum,value));
    }
    private String effectiveString(String key,String fallback) { return preferences.getString("local_"+key,settings().optString(key,fallback)); }
    private void applyRemoteOverrides(JSONObject incoming) {
        if(incoming==null)return; SharedPreferences.Editor edit=preferences.edit();
        for(String key:SharedSettingSync.KEYS) {
            String value=incoming.optString(key,""); if(!value.equals(preferences.getString("remote_"+key,""))){if(!preferences.getBoolean("pendingSetting_"+key,false))edit.remove("local_"+key);edit.putString("remote_"+key,value);}
        }
        edit.apply();
    }
    private void updateDisplayBrightness(){
        int brightness=effectiveInt("brightness",75,0,100);
        if(clockReady&&sharedSettings!=null&&dimming!=null){DimmingPolicy.Result result=dimming.evaluate(sharedSettings.snapshot(),brightness,System.currentTimeMillis(),SystemClock.elapsedRealtime());brightness=result.brightness;if(result.restore!=null){sharedSettings.save("brightness",Integer.toString(result.restore));workers.schedule(()->sharedSettings.sync(),650,TimeUnit.MILLISECONDS);settingsRefreshPending=true;}if(dimmingStatus!=null){dimmingStatus.setText(result.text);dimmingStatus.setVisibility(effectiveBoolean("simulatedDimmingEnabled",false)?View.VISIBLE:View.GONE);}}
        WindowManager.LayoutParams attributes=getWindow().getAttributes();float requested=Math.max(.01f,brightness/100f);if(Math.abs(attributes.screenBrightness-requested)>.0001f){attributes.screenBrightness=requested;getWindow().setAttributes(attributes);}
    }
    private boolean effectiveBoolean(String key,boolean fallback){return sharedSettings!=null?sharedSettings.snapshot().optBoolean(key,fallback):fallback;}
    private void applyDisplaySettings() {
        updateDisplayBrightness();
        boolean latest = LatestPlayback.selected(settings());
        if (latest && paused) {
            paused = false;
            pauseButton.symbol("pause", "Pause slideshow");
        }
        for (int i = 0; i < 3; i++) controls.getChildAt(i).setVisibility(latest ? View.GONE : View.VISIBLE);
        if (controls.getLayoutParams().width != dp(latest ? 108 : 348)) {
            controls.getLayoutParams().width = dp(latest ? 108 : 348);
            controls.requestLayout();
        }
        picture.staticMode(latest);
        refreshCountdown();
        picture.setContentDescription(latest ? "Latest photo. Tap to show controls."
            : "Photo. Swipe left for next or right for previous. Tap to show controls.");
        AudioManager audio=(AudioManager)getSystemService(AUDIO_SERVICE);int volume=effectiveInt("volume",30,0,100);
        try{audio.setStreamVolume(AudioManager.STREAM_MUSIC,Math.round(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)*volume/100f),0);}catch(SecurityException ignored){}
    }
    private boolean isSleepScheduled(){return clockReady&&config!=null&&store.manifest().has("settings")&&SleepPolicy.scheduled(effectiveString("sleepStart","22:00"),effectiveString("sleepEnd","07:00"),effectiveString("timezone","America/New_York"),System.currentTimeMillis());}
    private void updateSleep() {
        if(picture==null)return;
        boolean interactive=resumed&&hasWindowFocus()&&!setupOpen&&settingsPage==null;
        boolean scheduled=isSleepScheduled();
        boolean shouldSleep=SleepPolicy.asleep(scheduled,interactive,SystemClock.elapsedRealtime(),wakeUntil);
        if(shouldSleep!=sleeping){
            sleeping=shouldSleep;
            if(sleeping){renderGate.freeze(renderedId,previousPhotos,forwardPhotos);currentId=renderedId;onlineSelectionPending=false;slideshowTouch.end();picture.cancelGesture();picture.pauseCountdown();picture.finishTransition();hideControls();}
            resetDeadline();
            if(!sleeping&&interactive&&renderedPhoto==null)showPhoto(1);
        }
        if(backlight!=null)backlight.request(resumed&&hasWindowFocus(),sleeping);
        if(updateNotice!=null)updateNotice.setVisibility(sleeping?View.GONE:View.VISIBLE);
        refreshCountdown();
    }
    private int minute(String value) throws Exception { if(!value.matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]"))throw new Exception();String[] p=value.split(":");return Integer.parseInt(p[0])*60+Integer.parseInt(p[1]); }
    private void refreshStatus() {
        boolean online=lastContact>0&&lastContact>=lastServerFailure&&SystemClock.elapsedRealtime()-lastContact<90000;
        String protection=vpnRecovery==null?"":vpnRecovery.status();if(protection.isEmpty()&&backlight!=null)protection=backlight.status();
        SyncProgress.Snapshot status=syncProgress.snapshot();String progress=status.planned?"Syncing photos · "+status.playable+" of "+status.eligible+" saved":"Checking shared photos…";
        String text=config==null?"Not connected":!protection.isEmpty()?protection:syncing.get()?progress:online?("online".equals(playbackMode)?"Online library · "+onlinePlayback.total()+" photos":"Server connected · saved photos"):hasNetworkRoute?"Server unavailable · saved photos":"Offline · saved photos";
        if(!text.contentEquals(badge.getText()))badge.setText(text);
        badge.setTextColor(online?MINT:MUTED);
        if(syncPage!=null)syncPage.render(status,online,hasNetworkRoute,lastSync);
        if(dateTimePage!=null)dateTimePage.render(settings().optString("timezone","America/New_York"),timeStatus.isEmpty()?"Last time source: "+maintenancePreferences.getString("timeSource","Not synchronized yet"):timeStatus,timeSyncBusy.get());
        if(cachedLibrary!=null&&SystemClock.elapsedRealtime()-cachedLibraryRefreshed>3000){cachedLibraryRefreshed=SystemClock.elapsedRealtime();cachedLibrary.show(store.available());}
    }

    private void showSettings(){showSection("display",false);}
    private void showWifi(){showSection("wifi",false);}
    private void showAbout(){showSection("about",false);}
    private void showSection(String section,boolean pendingInstall){
        if("wifi".equals(section)&&startupWifi!=null)startupWifi.engage();
        dimmingStatus=null;removeSettingsPage();SettingsShell page=new SettingsShell(this,section,store.manifest().optString("name","Your frame"),()->closeSettings(),key->showSection(key,false));settingsPage=page;
        LinearLayout body=page.body;
        if("display".equals(section))displayPage(body);
        else if("libraries".equals(section))librariesPage(body);
        else if("librarySources".equals(section))librarySourcesPage(body);
        else if("dimming".equals(section))dimmingPage(body);
        else if("geographic".equals(section)){geographicPage=new GeographicPage(this,sharedSettings.snapshot(),values->saveOverlaySettings(values),()->showSection("geographic",false),()->workers.execute(()->{sharedSettings.sync();pollWeather(true);}),(query,success,failure)->{FrameConfig active=config;int session=generation.get();workers.execute(()->{try{if(active==null||active.deviceToken.isEmpty())throw new IllegalStateException();JSONObject result=new FrameClient(active).json("/api/frame/locations?query="+java.net.URLEncoder.encode(query,"UTF-8"),null,true);ui.post(()->{if(!destroyed&&session==generation.get())success.accept(result);});}catch(Exception ignored){ui.post(()->{if(!destroyed&&session==generation.get())failure.accept("Location search unavailable. Check your connection, or enter coordinates.");});}});});body.addView(geographicPage,new LinearLayout.LayoutParams(-1,-1));refreshInfoOverlay();}
        else if("remote".equals(section))remotePage(body);
        else if("memories".equals(section))dayMixPage(body);
        else if("sleep".equals(section))sleepPage(body);
        else if("time".equals(section)){dateTimePage=new DateTimePage(this,maintenancePreferences.getBoolean("startupTimeSync",true),sharedSettings.snapshot(),new DateTimePage.Actions(){public void automatic(boolean on){maintenancePreferences.edit().putBoolean("startupTimeSync",on).apply();}public void sync(){requestTimeSync(true);}public void manual(){setManualTime();}public void zone(){chooseTimezone();}public void setting(String key,String value){saveOverlaySettings(Collections.singletonMap(key,value));}});body.addView(dateTimePage,new LinearLayout.LayoutParams(-1,-1));refreshStatus();}
        else if("wifi".equals(section)){wifiPage=new WifiPage(this,()->closeSettings());body.addView(wifiPage,new LinearLayout.LayoutParams(-1,-1));}
        else if("storage".equals(section))storagePage(body,page);
        else if("cached".equals(section)){cachedLibrary=new CachedLibraryPage(this,store,new CachedLibraryPage.Actions(){public void refresh(){if(cachedLibrary!=null)cachedLibrary.show(store.available());}public void remove(JSONObject photo){removeCachedPhoto(photo);}});body.addView(cachedLibrary,new LinearLayout.LayoutParams(-1,-1));cachedLibrary.show(store.available());cachedLibraryRefreshed=SystemClock.elapsedRealtime();}
        else if("hidden".equals(section)){hiddenGallery=new HiddenGalleryPage(this,new HiddenGalleryPage.Actions(){public void page(int index){loadHiddenPage(index,true);}public void unhide(String id){restoreHidden(id);}});body.addView(hiddenGallery,new LinearLayout.LayoutParams(-1,-1));loadHiddenPage(0,true);}
        else if("sync".equals(section)){syncPage=new SyncPage(this,()->requestManualSync(),()->{syncProgress.clearLog();refreshStatus();});body.addView(syncPage,new LinearLayout.LayoutParams(-1,-1));refreshStatus();}
        else if("connection".equals(section))connectionPage(body);
        else if("updates".equals(section))updatesPage(body,page,pendingInstall);
        else aboutPage(body,page,false);
        attachSettingsPage(page);
    }
    private LinearLayout card(LinearLayout parent,String heading){LinearLayout card=FrameUi.card(this);if(!heading.isEmpty()){TextView text=label(heading,21,PAPER);text.setTypeface(null,Typeface.BOLD);marginAdd(card,text,0);}marginAdd(parent,card,12);return card;}
    private void displayPage(LinearLayout body){
        LinearLayout levels=card(body,"Make yourself comfortable");addSlider(levels,"Brightness","brightness",75);addSlider(levels,"Volume","volume",30);
        choice(levels,"Touch-wake duration",new String[]{"1 minute","2 minutes","5 minutes","10 minutes","15 minutes","30 minutes"},SleepPolicy.wakeMinutes(effectiveInt("sleepWakeMinutes",1,1,30)),SleepPolicy.WAKE_MINUTES,value->saveSharedSetting("sleepWakeMinutes",Integer.toString(value)));
        marginAdd(levels,label("During scheduled sleep the backlight is off and playback pauses. Tap once to wake; each touch restarts this idle timer. The wake tap does not press other controls.",17,MUTED),12);
        LinearLayout dim=card(body,"Simulated evening light");dimmingToggle(dim);marginAdd(dim,button("Configure simulated dimming",()->showSection("dimming",false)),8);dimmingStatus=label(dimming.status(),17,MINT);marginAdd(dim,dimmingStatus,10);dimmingStatus.setVisibility(effectiveBoolean("simulatedDimmingEnabled",false)?View.VISIBLE:View.GONE);
    }
    private void dimmingToggle(LinearLayout parent){Switch enabled=new Switch(this);enabled.setText("Simulated light dimming before sleep");FrameUi.switchStyle(enabled);enabled.setChecked(effectiveBoolean("simulatedDimmingEnabled",false));marginAdd(parent,enabled,8);enabled.setOnCheckedChangeListener((view,on)->{saveSharedSetting("simulatedDimmingEnabled",Boolean.toString(on));if(settingsPage!=null)showSection((String)settingsPage.getTag(),false);});}
    private void dimmingPage(LinearLayout body){
        marginAdd(body,button("Back to Display & sound",()->showSection("display",false)),0);LinearLayout dim=card(body,"An evening fade");dimmingToggle(dim);boolean enabled=effectiveBoolean("simulatedDimmingEnabled",false);
        Spinner hours=choice(dim,"Hours before sleep",new String[]{"1 hour","2 hours","3 hours","4 hours","5 hours","6 hours"},effectiveInt("simulatedDimmingHours",3,1,6),new int[]{1,2,3,4,5,6},value->saveSharedSetting("simulatedDimmingHours",Integer.toString(value)));hours.setEnabled(enabled);
        Switch resume=new Switch(this);resume.setText("Return to brightness schedule if changed");FrameUi.switchStyle(resume);resume.setChecked(effectiveBoolean("dimmingReturnEnabled",true));resume.setEnabled(enabled);marginAdd(dim,resume,8);resume.setOnCheckedChangeListener((view,on)->{saveSharedSetting("dimmingReturnEnabled",Boolean.toString(on));showSection("dimming",false);});
        int[] minutes=new int[60];String[] labels=new String[60];for(int i=0;i<60;i++){minutes[i]=i+1;labels[i]=i==0?"1 minute":(i+1)+" minutes";}Spinner delay=choice(dim,"Return after",labels,effectiveInt("dimmingReturnMinutes",15,1,60),minutes,value->saveSharedSetting("dimmingReturnMinutes",Integer.toString(value)));delay.setEnabled(enabled&&effectiveBoolean("dimmingReturnEnabled",true));
        dimmingStatus=label(dimming.status(),17,MINT);marginAdd(dim,dimmingStatus,12);dimmingStatus.setVisibility(enabled?View.VISIBLE:View.GONE);
        marginAdd(dim,label("Enabling mid-window catches up immediately. Brightness changes are temporary; with Return off they cancel dimming for this cycle. Normal brightness is restored for wake. The lowest visible level depends on the screen; backlight-off still occurs at scheduled sleep.",16,MUTED),12);
    }
    private void playbackPage(LinearLayout body){
        LinearLayout photos=card(body,"Photo playback");
        int[] values=DisplayText.durationChoices(effectiveInt("intervalSeconds",15,5,3600));String[] durationLabels=new String[values.length];for(int i=0;i<values.length;i++)durationLabels[i]=DisplayText.duration(values[i]);
        choice(photos,"Photo display time",durationLabels,effectiveInt("intervalSeconds",15,5,3600),values,value->{saveSharedSetting("intervalSeconds",Integer.toString(value));resetDeadline();});
        choice(photos,"Photo sizing",new String[]{"Fill screen (protect faces)","Fit whole photo"},"cover".equals(effectiveString("fit","cover"))?1:0,new int[]{1,0},value->{saveSharedSetting("fit",value==1?"cover":"contain");applyPhotoPlacement(renderedPhoto);});
        choice(photos,"Image alignment",new String[]{"Bottom","Top"},"top".equals(effectiveString("photoAlignment","bottom"))?1:0,new int[]{0,1},value->saveSharedSetting("photoAlignment",value==1?"top":"bottom"));
        String order=settings().optString("order","shuffle");
        List<String> orders = Arrays.asList("shuffle", "chronological", "on-this-day", "today", "latest");
        choice(photos, "Photo order", new String[]{"Shuffle", "Chronological", "Photos On This Day (Mixed)", "Today", "Latest Only (Static)"},
            Math.max(0, orders.indexOf(order)), new int[]{0,1,2,3,4}, value -> changePhotoOrder(orders.get(value)));
        String alternate=effectiveString("alternateLibraries","off");choice(photos,"Alternate Libraries",new String[]{"Off - mix libraries","Daily","Weekly","Monthly"},"daily".equals(alternate)?1:"weekly".equals(alternate)?2:"monthly".equals(alternate)?3:0,new int[]{0,1,2,3},value->saveSharedSetting("alternateLibraries",value==1?"daily":value==2?"weekly":value==3?"monthly":"off"));
        marginAdd(photos,label(LibraryRotation.label(playbackLibraries(),playbackSettings(),disabledSourcePreferences(),System.currentTimeMillis()),15,MUTED),2);
        LinearLayout actions=row();Button memories=button("On This Day (Settings)",()->showSection("memories",false)),libraries=button("Libraries",()->showSection("librarySources",false));LinearLayout.LayoutParams actionParams=new LinearLayout.LayoutParams(0,dp(52),1);actionParams.rightMargin=dp(12);actions.addView(memories,actionParams);actions.addView(libraries,new LinearLayout.LayoutParams(0,dp(52),1));marginAdd(photos,actions,8);
        LinearLayout options=row();
        Switch fade=new Switch(this);fade.setText("Smooth photo transitions");FrameUi.switchStyle(fade);fade.setChecked(preferences.getBoolean("photoFade",true));fade.setOnCheckedChangeListener((v,on)->preferences.edit().putBoolean("photoFade",on).apply());options.addView(fade,new LinearLayout.LayoutParams(0,dp(52),1));
        Switch countdown=new Switch(this);countdown.setText("Photo countdown line");FrameUi.switchStyle(countdown);countdown.setChecked(preferences.getBoolean("photoCountdown",true));countdown.setOnCheckedChangeListener((view,on)->{preferences.edit().putBoolean("photoCountdown",on).apply();refreshCountdown();});options.addView(countdown,new LinearLayout.LayoutParams(0,dp(52),1));marginAdd(photos,options,10);
    }
    private Spinner choice(LinearLayout body,String heading,String[] labels,int selected,int[] values,java.util.function.IntConsumer changed){
        LinearLayout line=row();line.addView(label(heading,18,PAPER),new LinearLayout.LayoutParams(0,dp(56),1));Spinner spinner=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels);spinner.setAdapter(adapter);
        int at=0;for(int i=0;i<values.length;i++)if(values[i]==selected)at=i;spinner.setSelection(at);line.addView(spinner,new LinearLayout.LayoutParams(dp("Photo order".equals(heading)?510:330),dp(56)));marginAdd(body,line,6);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){int previous=selected;public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int position,long id){int value=values[position];if(value!=previous){previous=value;changed.accept(value);}}});return spinner;
    }
    private boolean[] matchingToday(List<JSONObject> photos){
        Calendar now=Calendar.getInstance(TimeZone.getTimeZone(settings().optString("timezone","America/New_York")));String today=String.format(Locale.US,"%02d-%02d",now.get(Calendar.MONTH)+1,now.get(Calendar.DAY_OF_MONTH));boolean[] matching=new boolean[photos.size()];for(int i=0;i<photos.size();i++){String date=photos.get(i).optString("takenAt");matching[i]=date.length()>=10&&today.equals(date.substring(5,10));}return matching;
    }
    private void dayMixPage(LinearLayout body){
        marginAdd(body,button("Back to Slideshow configuration",()->showSection("libraries",false)),0);
        List<JSONObject> pool=playbackAvailable();boolean[] matching=matchingToday(pool);int same=0;for(boolean match:matching)if(match)same++;int desired=preferences.getInt("pendingDayWeight",settings().optInt("onThisDayWeightPercent",50));
        LinearLayout mix=card(body,"A familiar day, with some variety");marginAdd(mix,label(same+" matching photos ready · "+(pool.size()-same)+" other photos ready",20,PAPER),10);
        marginAdd(mix,label("Target "+desired+"% · effective emphasis "+DayPlayback.weight(desired,same,pool.size()-same)+"%. A small matching set receives less emphasis, and the same photo never repeats immediately when another is available.",17,MUTED),12);
        int[] weights={0,10,25,50,75,100};String[] names={"0% - ordinary shuffle","10%","25%","50%","75%","100% target"};choice(mix,"On This Day target",names,desired,weights,value->changeDayWeight(value));
        LinearLayout prefetch=card(body,"Extra online photos");int current=preferences.getInt("pendingDayBufferSize",settings().optInt("onThisDayBufferPhotos",24));TreeSet<Integer> choices=new TreeSet<>(Arrays.asList(0,2,8,24,50,100,current));int[] counts=new int[choices.size()];String[] labels=new String[choices.size()];int at=0;for(int value:choices){counts[at]=value;labels[at]=value==0?"Cached matches only":value+" extra photos";at++;}choice(prefetch,"Online prefetch",labels,current,counts,value->changeDayBuffer(value));
        marginAdd(prefetch,label("Downloaded extras are temporary and rotate through server matches. They share the byte budget, preserve the main random cache, and stop downloading when there is no spare allowance.",17,MUTED),12);
    }
    private void changeDayWeight(int weight){
        preferences.edit().putInt("pendingDayWeight",weight).commit();workers.execute(()->{try{synchronized(sessionLock){JSONObject manifest=new JSONObject(store.manifest().toString());JSONObject settings=manifest.optJSONObject("settings");if(settings!=null)settings.put("onThisDayWeightPercent",weight);store.accept(manifest,true);applyHidden();}}catch(Exception ignored){}ui.post(()->{if(!destroyed&&settingsPage!=null&&"memories".equals(settingsPage.getTag()))showSection("memories",false);});requestManualSync();});
    }
    private void changeDayBuffer(int count){
        if(count<0||count>100)return;preferences.edit().putInt("pendingDayBufferSize",count).commit();
        workers.execute(()->{try{synchronized(sessionLock){JSONObject manifest=new JSONObject(store.manifest().toString());JSONObject settings=manifest.optJSONObject("settings");if(settings!=null)settings.put("onThisDayBufferPhotos",count);store.accept(manifest,true);applyHidden();}}catch(Exception ignored){}requestManualSync();});toast("Online prefetch saved. Main cached photos are kept.");
    }
    private void changePhotoOrder(String order){
        if(config==null)return;final FrameConfig active=config;final int session=generation.get();
        workers.execute(()->{boolean success=false;try{JSONObject request=new JSONObject();request.put("order",order);new FrameClient(active).json("/api/frame/playback-order",request,true);success=true;}catch(Exception ignored){}
            final boolean done=success;ui.post(()->{if(destroyed||session!=generation.get())return;if(done){previousPhotos.clear();forwardPhotos.clear();requestManualSync();toast("Photo order saved.");}else {toast("Could not save photo order. Check the connection and try again.");if(settingsPage!=null&&"display".equals(settingsPage.getTag()))showSection("display",false);}});
        });
    }
    private void sleepPage(LinearLayout body){
        LinearLayout times=card(body,"A quiet end to the day");TextView schedule=label(effectiveString("sleepStart","22:00")+"  —  "+effectiveString("sleepEnd","07:00"),46,PAPER);marginAdd(times,schedule,22);
        marginAdd(times,label("Timezone: "+settings().optString("timezone","America/New_York"),19,MUTED),12);
        marginAdd(times,button("Change sleep hours",()->showSleepEditor()),28);
        LinearLayout info=card(body,"Always ready for a visit");marginAdd(info,label("Sleep switches the backlight off and pauses playback while Android stays awake. Tap to wake temporarily; choose the duration in Display & sound (default 1 minute). The display returns at the scheduled wake time. Matching sleep and wake times disable scheduled sleep.",20,MUTED),12);
    }
    private void storagePage(LinearLayout body,View page){
        LinearLayout disk=card(body,"Storage at a glance");TextView capacity=label("Reading storage…",28,PAPER);marginAdd(disk,capacity,12);
        StorageChart chart=new StorageChart(this);LinearLayout.LayoutParams chartParams=new LinearLayout.LayoutParams(-1,dp(30));chartParams.topMargin=dp(18);disk.addView(chart,chartParams);
        TextView legend=label("",18,MUTED);marginAdd(disk,legend,14);TextView count=label("",17,MUTED);marginAdd(disk,count,12);
        LinearLayout budgetCard=card(body,"Space for your photos");TextView explanation=label("Primary cache limit includes replacement working space. Secondary cache uses spare space automatically; both preserve at least 1 GiB free.",17,MUTED);marginAdd(budgetCard,explanation,8);
        LinearLayout line=row();line.addView(label("Photo cache limit",18,PAPER),new LinearLayout.LayoutParams(0,dp(56),1));Spinner limit=new Spinner(this);
        TreeSet<Long> values=new TreeSet<>(Arrays.asList(64L,128L,256L,512L,1024L,2048L,4096L,8192L,16384L));List<Long> bytes=new ArrayList<>();for(long mib:values)bytes.add(mib*1024*1024);long selected=effectiveCacheBudget();if(!bytes.contains(selected)){bytes.add(selected);Collections.sort(bytes);}String[] names=new String[bytes.size()];int selectedAt=0;for(int i=0;i<bytes.size();i++){names[i]=DisplayText.exactBudget(bytes.get(i));if(bytes.get(i)==selected)selectedAt=i;}
        limit.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names));limit.setSelection(selectedAt);line.addView(limit,new LinearLayout.LayoutParams(dp(300),dp(56)));marginAdd(budgetCard,line,12);
        limit.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){long previous=selected;public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int position,long id){long value=bytes.get(position);if(value==previous)return;previous=value;saveSharedSetting("cacheBudgetBytes",Long.toString(value));workers.execute(()->{store.setBudget(value);ui.post(()->{if(!destroyed&&settingsPage==page)showSection("storage",false);});});requestSync(0);}});
        TextView usage=label("",17,MUTED);marginAdd(budgetCard,usage,10);
        Button clear=button("Clear saved photo cache",()->confirmClearCache());clear.setEnabled(!clearingCache.get());marginAdd(budgetCard,clear,18);
        marginAdd(body,label("Clearing removes both primary and secondary caches from this frame only. Your login, settings and shared albums are kept; photos download again when the controller is reachable.",16,MUTED),18);
        workers.execute(()->{PhotoStore.Snapshot stats=store.snapshot(syncing.get());int ready=store.available().size(),assigned=store.all().size();ui.post(()->{if(!destroyed&&settingsPage==page){
            long photos=stats.photos+stats.staging;chart.values(stats.total,stats.available,stats.photos,stats.staging,stats.secondaryBytes);capacity.setText(DisplayText.bytes(stats.total)+" total internal data storage");
            if(DisplayText.coherentStorage(stats.total,stats.available,stats.photos,stats.staging,stats.secondaryBytes))legend.setText("Photos "+DisplayText.bytes(photos)+"   ·   Secondary "+DisplayText.bytes(stats.secondaryBytes)+"   ·   Other "+DisplayText.bytes(stats.total-stats.available-photos-stats.secondaryBytes)+"   ·   Free "+DisplayText.bytes(stats.available));else{capacity.setText("Storage details unavailable");legend.setText("A consistent storage sample is not available yet.");}
            count.setText(ready+" photos ready · "+assigned+" eligible · "+stats.state.replace('-',' ')+"\nSecondary: "+stats.secondaryPhotos+" photos · "+("full".equals(stats.secondaryState)?"Full — uncached photos stream using more bandwidth":"Growing into spare space"));usage.setText((DisplayText.coherentStorage(stats.total,stats.available,stats.photos,stats.staging,stats.secondaryBytes)?DisplayText.bytes(photos)+" used of ":"Cache use unavailable · ")+DisplayText.exactBudget(stats.budget)+" applied limit"+(stats.requested!=stats.budget?" · requested "+DisplayText.exactBudget(stats.requested):""));
        }});});
    }
    private void confirmClearCache(){
        new AlertDialog.Builder(this).setTitle("Clear this frame's saved photos?").setMessage("Both the primary and secondary photo caches will be cleared. Your saved connection, settings and shared albums stay unchanged. The screen may be empty until photos download again.")
            .setNegativeButton("Cancel",null).setPositiveButton("Clear cache",(d,w)->{
                if(!clearingCache.compareAndSet(false,true))return;
                workers.execute(()->{int clearedSession=-1;try{synchronized(sessionLock){clearedSession=generation.incrementAndGet();syncProgress.invalidate();store.clearPhotos();lastSync="";preferences.edit().remove("lastSyncAt").apply();syncError="";}}catch(Exception ignored){clearedSession=-1;}
                    final int complete=clearedSession;clearingCache.set(false);ui.post(()->{if(destroyed)return;if(complete<0){toast("The cache could not be cleared. Your saved connection is unchanged.");requestSync(0);return;}
                        if(complete!=generation.get())return;renderGate.next();clearPhoto();currentId="";previousPhotos.clear();forwardPhotos.clear();newPhotos.seed(store.collectionId(),photoIds(store.all()),true);showPhoto(1);toast("Photo cache cleared. Checking for fresh photos…");if(settingsPage!=null&&"storage".equals(settingsPage.getTag()))showSection("storage",false);requestSync(0);
                    });
                });
            }).show();
    }
    private void connectionPage(LinearLayout body){
        LinearLayout saved=card(body,"Your frame connection");TextView address=label(config==null?"Not connected":config.serverUrl,22,PAPER);address.setMaxLines(2);address.setEllipsize(android.text.TextUtils.TruncateAt.END);marginAdd(saved,address,16);
        marginAdd(saved,label(config==null?"Connect with a one-time code from your frame management page.":"Your frame login and proxy header are saved privately on this device.",18,MUTED),14);
        marginAdd(saved,button("Connection setup",()->showSetup()),24);
        marginAdd(saved,button("Check server certificate",()->checkServerCertificate()),14);
        LinearLayout sync=card(body,"Fresh photos from home");marginAdd(sync,label(syncError.isEmpty()?store.available().size()+" photos saved on this frame":syncError,19,MUTED),14);
        marginAdd(sync,button("Sync photos now",()->{requestManualSync();toast("Checking for new photos…");}),20);
    }
    private void aboutPage(LinearLayout body,View page,boolean maintenance){
        body.removeAllViews();LinearLayout tabs=row();Button device=button("Device information",()->aboutPage(body,page,false)),controls=button("Maintenance controls",()->aboutPage(body,page,true));LinearLayout.LayoutParams tab=new LinearLayout.LayoutParams(0,dp(52),1);tab.rightMargin=dp(12);tabs.addView(device,tab);tabs.addView(controls,new LinearLayout.LayoutParams(0,dp(52),1));marginAdd(body,tabs,12);
        if(!maintenance){
            LinearLayout info=card(body,"About your frame");String version="Unknown";try{android.content.pm.PackageInfo pkg=getPackageManager().getPackageInfo(getPackageName(),0);version=pkg.versionName+" ("+pkg.versionCode+")";}catch(Exception ignored){}
            aboutRow(info,"Family Frame",version);aboutRow(info,"Hardware",Build.MANUFACTURER+" "+Build.MODEL);aboutRow(info,"Chipset",HardwareInfo.chipset().isEmpty()?"Not reported":HardwareInfo.chipset());aboutRow(info,"Board",HardwareInfo.board());aboutRow(info,"Android",Build.VERSION.RELEASE+" · API "+Build.VERSION.SDK_INT);aboutRow(info,"Firmware",Build.DISPLAY);
            android.util.DisplayMetrics display=getResources().getDisplayMetrics();aboutRow(info,"Display",display.widthPixels+" × "+display.heightPixels+" · "+display.densityDpi+" dpi");ActivityManager.MemoryInfo memory=new ActivityManager.MemoryInfo();((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(memory);aboutRow(info,"Memory",DisplayText.bytes(memory.availMem)+" free / "+DisplayText.bytes(memory.totalMem));
            aboutRow(info,"Network protection",vpnRecovery==null?"Checking…":vpnRecovery.status().isEmpty()?"Expected VPN connection observed":vpnRecovery.status());
            marginAdd(body,button("Date & time settings",()->showSection("time",false)),12);
            marginAdd(body,button("App update settings",()->showAppUpdates(false)),12);return;
        }
        LinearLayout usb=card(body,"");addUsbDebuggingControls(usb,page);
        LinearLayout tools=card(body,"");LinearLayout actions=row();Button check=button("Check maintenance access",()->{});actions.addView(check,new LinearLayout.LayoutParams(0,dp(52),1));Button chooser=button("Open startup chooser",()->{try{startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));}catch(Exception ignored){toast("The startup chooser is not available.");}});LinearLayout.LayoutParams chooserParams=new LinearLayout.LayoutParams(0,dp(52),1);chooserParams.leftMargin=dp(12);actions.addView(chooser,chooserParams);tools.addView(actions);
        TextView access=label("Maintenance access not checked",16,MUTED);marginAdd(tools,access,10);TextView network=label("Checking configured network-ADB ports…",16,MUTED);marginAdd(tools,network,8);
        check.setOnClickListener(v->{check.setEnabled(false);workers.execute(()->{boolean rootAccess=false;try{rootAccess=MaintenanceProbe.rootAvailable();}catch(Exception ignored){}final boolean allowed=rootAccess;ui.post(()->{if(!destroyed&&settingsPage==page&&access.isAttachedToWindow()){access.setText(allowed?"Maintenance access available · app UID "+android.os.Process.myUid():"Maintenance access unavailable");check.setEnabled(true);}});});});
        workers.execute(()->{String result=MaintenanceProbe.networkAdb();ui.post(()->{if(!destroyed&&settingsPage==page&&network.isAttachedToWindow())network.setText("Network ADB: "+result);});});
        LinearLayout power=row();Button restart=button("Restart",()->confirmPower(false)),off=button("Power off",()->confirmPower(true));restart.setEnabled(false);off.setEnabled(false);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,dp(52),1);rp.rightMargin=dp(12);power.addView(restart,rp);power.addView(off,new LinearLayout.LayoutParams(0,dp(52),1));marginAdd(tools,power,18);
        TextView hint=label("Checking Android power controls…",15,MUTED);marginAdd(tools,hint,8);workers.execute(()->{MaintenanceProbe.PowerSupport support=MaintenanceProbe.powerSupport();ui.post(()->{if(!destroyed&&settingsPage==page&&hint.isAttachedToWindow()){restart.setEnabled(support.restart);off.setEnabled(support.shutdown);hint.setText(support.restart||support.shutdown?"A confirmation is required before the frame stops.":"Use the frame's physical power button for power controls.");}});});
    }
    private void removeSettingsPage(){dimmingStatus=null;geographicPage=null;updatePageRefresh=null;dateTimePage=null;if(cachedLibrary!=null){cachedLibrary.close();cachedLibrary=null;}syncPage=null;hiddenPageSequence++;if(hiddenGallery!=null){hiddenGallery.close();hiddenGallery=null;}if(wifiPage!=null){wifiPage.close();wifiPage=null;}if(settingsPage!=null){root.removeView(settingsPage);settingsPage=null;}}
    private void requestTimeSync(boolean manual){
        if(destroyed||(!manual&&(!timeStartupPending||!maintenancePreferences.getBoolean("startupTimeSync",true))))return;
        long now=SystemClock.elapsedRealtime();if(!ClockRecovery.due(now,lastTimeAttempt)){if(manual)ui.post(()->toast("Please wait a moment before another time request."));return;}
        if(!timeSyncBusy.compareAndSet(false,true))return;lastTimeAttempt=now;timeStatus="Contacting a public time service…";
        clockWorker.execute(()->{boolean success=false;try{DeviceClock.Sample sample=DeviceClock.fetch();if(destroyed)return;DeviceClock.set(sample.millis);maintenancePreferences.edit().putString("timeSource",sample.source).putLong("timeSyncedAt",System.currentTimeMillis()).commit();timeStatus="Time synchronized with "+sample.source+". System and hardware clocks updated.";timeStartupPending=false;success=true;}catch(Exception ignored){timeStatus="Time sync unavailable; retrying automatically. Check Wi-Fi or use Set date & time. Saved photos remain available.";}finally{timeSyncBusy.set(false);final boolean done=success;ui.post(()->{if(destroyed)return;refreshStatus();if(done){resetDeadline();requestSync(0);}if(manual)toast(done?"Date and time synchronized.":"Time sync unavailable. You can set the clock manually.");});}});
    }
    private void setManualTime(){
        Calendar selected=Calendar.getInstance(TimeZone.getTimeZone(settings().optString("timezone","America/New_York")));
        android.app.DatePickerDialog date=new android.app.DatePickerDialog(this,(picker,year,month,day)->{
            selected.set(Calendar.YEAR,year);selected.set(Calendar.MONTH,month);selected.set(Calendar.DAY_OF_MONTH,day);
            new android.app.TimePickerDialog(this,(clock,hour,minute)->{selected.set(Calendar.HOUR_OF_DAY,hour);selected.set(Calendar.MINUTE,minute);selected.set(Calendar.SECOND,0);selected.set(Calendar.MILLISECOND,0);long millis=selected.getTimeInMillis();
                new AlertDialog.Builder(this).setTitle("Set the frame clock?").setMessage("This updates Android and the hardware clock. Startup time sync can adjust it again when the app next starts.").setNegativeButton("Cancel",null).setPositiveButton("Set time",(dialog,which)->{workers.execute(()->{boolean success=false;try{DeviceClock.set(millis);timeStatus="Date and time set manually.";success=true;}catch(Exception ignored){timeStatus="Android could not set the clock. Check maintenance access.";}final boolean done=success;ui.post(()->{if(!destroyed){refreshStatus();if(done){resetDeadline();requestSync(0);}toast(done?"Date and time updated.":"Could not set date and time.");}});});}).show();
            },selected.get(Calendar.HOUR_OF_DAY),selected.get(Calendar.MINUTE),true).show();
        },selected.get(Calendar.YEAR),selected.get(Calendar.MONTH),selected.get(Calendar.DAY_OF_MONTH));date.getDatePicker().setMinDate(ClockPolicy.MIN_TIME);date.getDatePicker().setMaxDate(ClockPolicy.MAX_TIME);date.show();
    }
    private void chooseTimezone(){
        if(config==null){toast("Connect this frame before changing its time zone.");return;}final FrameConfig active=config;final int session=generation.get();String[] zones=TimeZone.getAvailableIDs();Arrays.sort(zones);int at=Arrays.asList(zones).indexOf(settings().optString("timezone","America/New_York"));final int[] selected={Math.max(0,at)};
        new AlertDialog.Builder(this).setTitle("Time zone").setSingleChoiceItems(zones,selected[0],(dialog,which)->selected[0]=which).setNegativeButton("Cancel",null).setPositiveButton("Save",(dialog,which)->{
            String zone=zones[selected[0]];workers.execute(()->{boolean saved=false,androidSet=false;try{JSONObject request=new JSONObject();request.put("timezone",zone);new FrameClient(active).json("/api/frame/timezone",request,true);saved=true;DeviceClock.zone(zone);androidSet=true;}catch(Exception ignored){}final boolean done=saved,systemSet=androidSet;ui.post(()->{if(destroyed||session!=generation.get())return;if(done){requestSync(0);timeStatus=systemSet?"Time zone saved. Updating frame settings…":"Time zone saved on the server; Android time-zone control needs maintenance access.";}toast(done?"Time zone saved.":"Could not save the time zone. Check the connection.");});});
        }).show();
    }
    private void checkServerCertificate(){
        final FrameConfig active=config;toast("Checking the server certificate…");workers.execute(()->{String result;try{result=DeviceClock.certificate(active);}catch(Exception ignored){result="Certificate check failed. Verify the frame's date/time, Wi-Fi and server address. HTTPS verification remains enabled.";}final String message=result;ui.post(()->{if(!destroyed)new AlertDialog.Builder(this).setTitle("Server certificate").setMessage(message).setPositiveButton("Close",null).show();});});
    }
    private void removeCachedPhoto(JSONObject photo){
        if(config==null||cacheRemoving.get())return;
        final FrameConfig active=config;final int session=generation.get();final String collection=store.collectionId(),id=photo.optString("id");
        new AlertDialog.Builder(this).setTitle("Replace this cached photo?").setMessage("Remove this photo from the current cache selection and download another eligible photo if available. It can return after assignments change. Your Immich library and Hidden Images stay unchanged. An online connection is required.")
            .setNegativeButton("Cancel",null).setPositiveButton("Remove & replace",(dialog,which)->{
                if(!cacheRemoving.compareAndSet(false,true))return;
                workers.execute(()->{boolean success=false;
                    try{if(destroyed||session!=generation.get()||!collection.equals(store.collectionId()))return;JSONObject request=new JSONObject();request.put("collectionId",collection);request.put("photoId",id);new FrameClient(active).json("/api/frame/cache/replace",request,true);success=true;}catch(Exception ignored){}
                    finally{cacheRemoving.set(false);final boolean done=success;ui.post(()->{if(destroyed||session!=generation.get()||!collection.equals(store.collectionId()))return;if(done){toast("Replacement requested. Updating cached photos…");requestSync(0);}else toast("Could not request a replacement. Check the connection and refresh the list.");});}
                });
            }).show();
    }
    private void attachSettingsPage(View page){picture.finishTransition();slideshow.setVisibility(View.INVISIBLE);page.setClickable(true);root.addView(page,new FrameLayout.LayoutParams(-1,-1));if(remoteIndicator!=null)remoteIndicator.bringToFront();updateSleep();}
    private void closeSettings(){removeSettingsPage();slideshow.setVisibility(View.VISIBLE);resetDeadline();showControls();updateSleep();requestSync(0);}
    private TextView aboutRow(LinearLayout body,String key,String value){LinearLayout row=row();row.setPadding(0,dp(9),0,dp(9));row.addView(label(key,18,MUTED),new LinearLayout.LayoutParams(dp(210),-2));TextView text=label(value,18,PAPER);text.setMaxLines(2);text.setEllipsize(android.text.TextUtils.TruncateAt.END);row.addView(text,new LinearLayout.LayoutParams(0,-2,1));body.addView(row);return text;}
    private void addUsbDebuggingControls(LinearLayout body,View page){
        UsbDebugging debugging=UsbDebugging.forOwner(this);
        TextView state=aboutRow(body,"USB debugging","Checking Android setting…");
        Switch toggle=new Switch(this);toggle.setText("USB debugging");toggle.setTextColor(PAPER);toggle.setTextSize(18);FrameUi.switchStyle(toggle);toggle.setPadding(0,dp(12),dp(12),dp(12));toggle.setEnabled(false);body.addView(toggle,new LinearLayout.LayoutParams(-1,dp(56)));
        TextView note=label("Checking owner maintenance access…",16,MUTED);marginAdd(body,note,6);
        Button refresh=button("Refresh USB status",()->{});marginAdd(body,refresh,12);
        final UsbDebugging.Snapshot[] observed={new UsbDebugging.Snapshot(UsbDebugging.State.UNKNOWN,false)};
        java.util.function.BiConsumer<UsbDebugging.Snapshot,String> render=(snapshot,message)->{
            observed[0]=snapshot;state.setText(snapshot.state==UsbDebugging.State.ON?"On · saved Android setting":snapshot.state==UsbDebugging.State.OFF?"Off · saved Android setting":"Status unavailable");
            toggle.setVisibility(snapshot.state==UsbDebugging.State.UNKNOWN?View.INVISIBLE:View.VISIBLE);
            toggle.setChecked(snapshot.state==UsbDebugging.State.ON);toggle.setEnabled(snapshot.canChange);toggle.setAlpha(snapshot.canChange?1f:.5f);refresh.setEnabled(true);
            note.setText(message!=null?message:snapshot.canChange?"Computer access over USB. Turning it off requires confirmation; you can turn it back on here.":"Changes are unavailable. Owner access and a readable Android setting are required. Frameo's ADB Access setting remains another option.");
        };
        Runnable inspect=()->{
            toggle.setEnabled(false);refresh.setEnabled(false);note.setText("Checking Android USB debugging…");
            workers.execute(()->{UsbDebugging.Snapshot snapshot=debugging.inspect();ui.post(()->{if(!destroyed&&settingsPage==page)render.accept(snapshot,null);});});
        };
        refresh.setOnClickListener(v->inspect.run());
        toggle.setOnClickListener(v->{
            UsbDebugging.Snapshot current=observed[0];toggle.setChecked(current.state==UsbDebugging.State.ON);
            if(!current.canChange)return;boolean enable=current.state!=UsbDebugging.State.ON;
            new AlertDialog.Builder(this).setTitle(enable?"Turn USB debugging on?":"Turn USB debugging off?")
                .setMessage(enable?"A computer connected by USB can request debugging access. Approve its authorization prompt only if you trust that computer.":"This disconnects the computer's USB debugging access. Keep this page open, then use this touchscreen switch to turn it on again when needed. Your saved photos keep playing.")
                .setNegativeButton("Cancel",null).setPositiveButton(enable?"Turn on":"Turn off",(dialog,which)->{
                    toggle.setEnabled(false);refresh.setEnabled(false);note.setText("Applying and verifying the Android USB setting…");
                    workers.execute(()->{UsbDebugging.Result result=debugging.request(enable);ui.post(()->{if(!destroyed&&settingsPage==page)render.accept(result.snapshot,result.message);});});
                }).show();
        });
        inspect.run();
    }
    private void confirmPower(boolean shutdown){
        new AlertDialog.Builder(this).setTitle(shutdown?"Power off the frame?":"Restart the frame?")
            .setMessage(shutdown?"Android will shut down. Wait until the screen is off before unplugging power.":"Photos will stop briefly while Android shuts down and starts again.")
            .setNegativeButton("Cancel",null).setPositiveButton(shutdown?"Power off":"Restart",(dialog,which)->{
                toast(shutdown?"Requesting Android shutdown…":"Requesting Android restart…");
                workers.execute(()->{try{MaintenanceProbe.requestPower(shutdown);}catch(Exception ignored){ui.post(()->{if(!destroyed)toast("Android has not completed the request. Use the physical power button if needed.");});}});
            }).show();
    }

    private void saveSharedSetting(String key,String value){sharedSettings.save(key,value);updateDisplayBrightness();if("photoAlignment".equals(key)||"fit".equals(key)||"libraryOverrides".equals(key))applyPhotoPlacement(renderedPhoto);if(!destroyed)workers.schedule(()->sharedSettings.sync(),650,TimeUnit.MILLISECONDS);}
    private void addSlider(LinearLayout body,String title,String key,int fallback) {
        TextView heading=label(title+" · "+effectiveInt(key,fallback,0,100)+"%",17,PAPER);marginAdd(body,heading,16);
        SeekBar slider=new SeekBar(this);slider.setMax(100);slider.setProgress(effectiveInt(key,fallback,0,100));body.addView(slider,new LinearLayout.LayoutParams(-1,dp(48)));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int value,boolean user){if(user){saveSharedSetting(key,Integer.toString(value));heading.setText(title+" · "+value+"%");applyDisplaySettings();}}});
    }

    private void showSleepEditor() {
        LinearLayout body=column();body.setPadding(dp(24),dp(12),dp(24),dp(12));
        body.addView(label("Use 24-hour times, such as 22:00 and 07:00. Matching times disable sleep.",17,MUTED));
        EditText start=field("Sleep at (HH:mm)",effectiveString("sleepStart","22:00"),false),end=field("Wake at (HH:mm)",effectiveString("sleepEnd","07:00"),false);body.addView(start);body.addView(end);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Sleep schedule").setView(body).setPositiveButton("Save",null).setNegativeButton("Cancel",null).create();dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{minute(start.getText().toString());minute(end.getText().toString());Map<String,String> times=new HashMap<>();times.put("sleepStart",start.getText().toString());times.put("sleepEnd",end.getText().toString());sharedSettings.save(times);workers.schedule(()->sharedSettings.sync(),650,TimeUnit.MILLISECONDS);updateSleep();dialog.dismiss();if(settingsPage!=null&&"sleep".equals(settingsPage.getTag()))showSection("sleep",false);}catch(Exception ignored){toast("Enter both times in HH:mm format.");}});
    }

    private void showSetup() {
        if(setupOpen)return;initialSetupPending=false;setupOpen=true;updateSleep();
        LinearLayout body=column();body.setPadding(dp(26),dp(14),dp(26),dp(20));
        body.addView(label("Connect your frame",29,PAPER));marginAdd(body,label("Server address and saved registration are independent. Enter a setup code only to connect or replace the registration.",17,MUTED),8);
        FrameConfig saved=config;
        EditText server=field("Frame server URL",saved==null?"https://frames.qslaboratory.com":saved.serverUrl,false);marginAdd(body,server,14);
        String headerName="x-immich-client",headerValue="";
        if(saved!=null&&!saved.headers.isEmpty()){Map.Entry<String,String> h=saved.headers.entrySet().iterator().next();headerName=h.getKey();headerValue=h.getValue();}
        EditText name=field("Proxy header name (optional)",headerName,false),value=field("Proxy header value",headerValue,true),code=field(saved==null?"One-time setup code":"Setup code (leave blank to keep saved login)","",false);
        body.addView(name);body.addView(value);body.addView(code);
        CheckBox insecure=new CheckBox(this);insecure.setText("Allow Insecure HTTP Connections");insecure.setTextSize(14);insecure.setChecked(saved!=null&&saved.allowInsecureHttp);marginAdd(body,insecure,8);
        TextView explanation=label("Your login is saved privately on this frame. Your Immich password is never needed.",15,MUTED);marginAdd(body,explanation,10);
        TextView error=label("",15,Color.rgb(255,190,170));marginAdd(body,error,8);
        ScrollView scroll=new ScrollView(this);scroll.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(this).setView(scroll).setPositiveButton("Save connection",null).setNegativeButton("Cancel",null).setNeutralButton("Wi-Fi settings",(d,w)->showWifi()).create();
        dialog.setOnDismissListener(d->{setupOpen=false;showControls();updateSleep();});dialog.show();dialog.getWindow().setLayout(dp(720),dp(690));
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if(saved==null){
            maintenancePreferences.edit().putBoolean("updatePermissionPromptSeen",true).apply();
            marginAdd(body,label("Required for app updates",21,PAPER),18);
            addAppUpdateControls(body,()->setupOpen&&dialog.isShowing(),snapshot->{});
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try {
                Map<String,String> headers=new LinkedHashMap<>();
                if(saved!=null){headers.putAll(saved.headers);if(!saved.headers.isEmpty())headers.remove(saved.headers.keySet().iterator().next());}
                if(!name.getText().toString().trim().isEmpty()&&!value.getText().toString().isEmpty())headers.put(name.getText().toString().trim(),value.getText().toString());
                String enrollment=code.getText().toString().trim();FrameConfig draft=new FrameConfig(server.getText().toString(),"",headers,insecure.isChecked());
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);error.setText(enrollment.isEmpty()?"Saving connection…":"Connecting frame…");
                workers.execute(()->{
                    try {
                        String token=saved==null?"":saved.deviceToken,frameIdentity=saved==null?"":saved.frameId;
                        if(!enrollment.isEmpty()){JSONObject request=new JSONObject();request.put("code",enrollment);JSONObject response=new FrameClient(draft).json("/api/enroll",request,false);token=response.getString("deviceToken");frameIdentity=response.getString("frameId");}
                        FrameConfig paired=new FrameConfig(draft.serverUrl,token,draft.headers,draft.allowInsecureHttp,frameIdentity);
                        synchronized(sessionLock) {
                            // Invalidate the old recipient's durable manifest before saving new credentials.
                            // A crash between these operations can leave an empty old frame, never old photos under a new login.
                            if(!enrollment.isEmpty()){store.clear();newPhotos.seed("legacy",Collections.emptyList(),false);preferences.edit().clear().apply();lastSync="";}
                            paired.save(this);generation.incrementAndGet();syncProgress.invalidate();config=paired;if(hidden!=null){hidden.bindFrame(paired.frameId);if(paired.frameId.equals(store.manifest().optString("frameId"))&&store.manifest().has("collectionId"))hidden.bind(paired.frameId,store.collectionId());applyHidden();}lastContact=0;lastServerFailure=0;syncError="";
                        }
                        ui.post(()->{if(!destroyed){dialog.dismiss();currentId="";previousPhotos.clear();forwardPhotos.clear();showPhoto(1);toast(enrollment.isEmpty()?"Connection saved.":"Frame connected. Your login is saved.");requestSync(0);}});
                    } catch(Exception ignored){ui.post(()->{if(!destroyed){error.setText("Could not connect. Check the address, header and setup code, then try again.");dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);}});}
                });
            }catch(Exception e){error.setText("Check the URL and header. HTTP requires Allow Insecure HTTP Connections. Device registration uses its own setup code.");}
        });
    }

    private JSONObject availableUpdate(){
        try{
            JSONObject offered=hasManualUpdateCheck?manuallyCheckedUpdate:store.manifest().optJSONObject("update");
            int installed=getPackageManager().getPackageInfo(getPackageName(),0).versionCode;
            return offered!=null&&UpdatePolicy.newer(installed,offered.opt("versionCode"))?offered:null;
        }catch(Exception ignored){return null;}
    }
    private void checkUpdatesNow(){
        FrameConfig active=config;final int session=generation.get();if(active==null){toast("Connect this frame first.");return;}if(!checkingUpdate.compareAndSet(false,true))return;
        updateCheckStatus="";if(updatePageRefresh!=null)updatePageRefresh.run();
        workers.execute(()->{boolean success=false;try{JSONObject manifest=new FrameClient(active).json(store.manifest().optInt("protocolVersion",1)>=2?"/api/frame/update":"/api/frame/manifest?protocol=2",null,true);if(!active.frameId.equals(manifest.optString("frameId")))throw new IOException();if(session!=generation.get())return;manuallyCheckedUpdate=manifest.optJSONObject("update");hasManualUpdateCheck=true;success=true;}catch(Exception ignored){}finally{checkingUpdate.set(false);final boolean done=success;ui.post(()->{if(destroyed||session!=generation.get())return;updateCheckStatus=done?(availableUpdate()==null?"No newer update is assigned.":"A newer update is available."):"Update check failed. Check date/time and the connection.";if(updatePageRefresh!=null)updatePageRefresh.run();});}});
    }
    private void prepareUpdate(JSONObject update) {
        if(!updating.compareAndSet(false,true)){toast("An update is already being checked.");return;}
        FrameConfig active=config;if(active==null){updating.set(false);return;}toast("Downloading and checking the update…");
        workers.execute(()->{
            try {
                UpdateVerifier.download(this,new FrameClient(active),update);
                ui.post(()->{if(destroyed)return;new AlertDialog.Builder(this).setTitle("Update ready").setMessage("The update matches this app's signing certificate. Android will ask you to confirm installation. Your saved photos and connection will be kept.").setPositiveButton("Install",(d,w)->installVerified()).setNegativeButton("Later",null).show();});
            }catch(Exception ignored){ui.post(()->{if(!destroyed)toast("The update could not be verified. The current app has been kept.");});}
            finally{updating.set(false);}
        });
    }
    private void installVerified() {
        boolean allowed=false;try{allowed=getPackageManager().canRequestPackageInstalls();}catch(Exception ignored){}
        if(!allowed){showAppUpdates(true);return;}
        try { Intent install=new Intent(Intent.ACTION_INSTALL_PACKAGE).setDataAndType(UpdateProvider.URI,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(install); }
        catch(Exception ignored){toast("The Android software installer is not available on this frame.");}
    }

    private void showAppUpdates(boolean pendingInstall){showSection("updates",pendingInstall);}
    private void updatesPage(LinearLayout body,View page,boolean pendingInstall){
        LinearLayout permissionCard=card(body,"App installation permission");
        marginAdd(permissionCard,label("Family Frame requests updates. You confirm every installation in Android.",17,MUTED),8);
        Button proceed=button("Continue installation",()->installVerified());proceed.setEnabled(false);
        addAppUpdateControls(permissionCard,()->settingsPage==page,snapshot->proceed.setEnabled(snapshot.state==AppUpdatePermission.State.ON&&!updatePermissionChanging.get()));
        if(pendingInstall)marginAdd(permissionCard,proceed,12);
        LinearLayout startup=card(body,"");Switch automatic=new Switch(this);automatic.setText("Check for an update at startup");FrameUi.switchStyle(automatic);automatic.setChecked(maintenancePreferences.getBoolean("startupUpdates",true));automatic.setOnCheckedChangeListener((view,checked)->maintenancePreferences.edit().putBoolean("startupUpdates",checked).apply());startup.addView(automatic);
        marginAdd(startup,label("Check for the latest offered update at each startup. The notice stays until you choose Update or Do Not Update. It never installs automatically.",17,MUTED),8);
        Button check=button("Check for updates now",()->checkUpdatesNow());marginAdd(startup,check,12);
        TextView result=label("",17,MUTED);result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);marginAdd(startup,result,14);
        Button offered=button("Software update",()->{JSONObject update=availableUpdate();if(update!=null)prepareUpdate(update);});marginAdd(startup,offered,10);
        updatePageRefresh=()->{if(destroyed||settingsPage!=page)return;boolean busy=checkingUpdate.get();check.setEnabled(!busy);check.setText(busy?"Checking for updates…":"Check for updates now");JSONObject update=availableUpdate();offered.setVisibility(update==null?View.GONE:View.VISIBLE);if(update!=null)offered.setText("Software update: "+update.optString("versionName","available"));result.setText(busy?"Checking for an assigned software update…":!updateCheckStatus.isEmpty()?updateCheckStatus:update==null?"No newer update is currently assigned.":"A newer update is available.");};updatePageRefresh.run();
    }
    private void addAppUpdateControls(LinearLayout body,java.util.function.BooleanSupplier active,java.util.function.Consumer<AppUpdatePermission.Snapshot> changed){
        AppUpdatePermission permission=AppUpdatePermission.forOwner(this);
        Switch toggle=new Switch(this);toggle.setText("Allow Family Frame app updates");toggle.setTextColor(PAPER);toggle.setTextSize(19);FrameUi.switchStyle(toggle);toggle.setEnabled(false);marginAdd(body,toggle,18);
        TextView note=label("Checking Android permission and owner access…",16,MUTED);marginAdd(body,note,8);
        Button refresh=button("Refresh app update permission",()->{});marginAdd(body,refresh,12);
        final AppUpdatePermission.Snapshot[] observed={new AppUpdatePermission.Snapshot(AppUpdatePermission.State.UNKNOWN,false)};
        java.util.function.BiConsumer<AppUpdatePermission.Snapshot,String> render=(snapshot,message)->{
            observed[0]=snapshot;boolean busy=updatePermissionChanging.get();toggle.setChecked(snapshot.state==AppUpdatePermission.State.ON);
            toggle.setVisibility(snapshot.state==AppUpdatePermission.State.UNKNOWN?View.INVISIBLE:View.VISIBLE);toggle.setEnabled(snapshot.canChange&&!busy);refresh.setEnabled(true);
            note.setText((snapshot.state==AppUpdatePermission.State.ON?"On · Android confirmed. ":snapshot.state==AppUpdatePermission.State.OFF?"Off · Android confirmed. ":"Permission status unavailable. ")+(message!=null?message:snapshot.canChange?"A confirmation is required to change this setting.":"Owner maintenance access and an unrestricted Android installation policy are required to change it."));changed.accept(snapshot);
        };
        Runnable inspect=()->{toggle.setEnabled(false);refresh.setEnabled(false);workers.execute(()->{AppUpdatePermission.Snapshot result=permission.inspect();ui.post(()->{if(!destroyed&&active.getAsBoolean())render.accept(result,null);});});};
        refresh.setOnClickListener(v->inspect.run());
        toggle.setOnClickListener(v->{
            AppUpdatePermission.Snapshot current=observed[0];toggle.setChecked(current.state==AppUpdatePermission.State.ON);if(!current.canChange||updatePermissionChanging.get())return;
            boolean enable=current.state!=AppUpdatePermission.State.ON;
            new AlertDialog.Builder(this).setTitle(enable?"Allow Family Frame app updates?":"Turn app update permission off?")
                .setMessage(enable?"Only Family Frame gains permission to request an app installation. Every downloaded update is checked against this app's signing certificate, and Android still asks you to confirm installation.":"Family Frame cannot request app installations until you turn this on again here. Photos and new photo downloads continue.")
                .setNegativeButton("Cancel",null).setPositiveButton(enable?"Allow":"Turn off",(dialog,which)->{
                    if(!updatePermissionChanging.compareAndSet(false,true))return;toggle.setEnabled(false);refresh.setEnabled(false);changed.accept(new AppUpdatePermission.Snapshot(AppUpdatePermission.State.UNKNOWN,false));note.setText("Applying and verifying Android permission…");
                    workers.execute(()->{AppUpdatePermission.Result result=permission.request(enable);updatePermissionChanging.set(false);ui.post(()->{if(!destroyed&&active.getAsBoolean())render.accept(result.snapshot,result.message);});});
                }).show();
        });inspect.run();
    }
    private void checkUpdatePermissionSetup(){
        workers.execute(()->{AppUpdatePermission.Snapshot result=AppUpdatePermission.forOwner(this).inspect();ui.post(()->{if(!destroyed){permissionSetupChecked=true;permissionSetupNeeded=result.state==AppUpdatePermission.State.OFF;}});});
    }
    private StartupWifi.Association wifiAssociation(){
        try{
            android.net.wifi.WifiManager wifi=(android.net.wifi.WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);
            if(wifi==null)return StartupWifi.Association.UNKNOWN;
            if(!wifi.isWifiEnabled())return StartupWifi.Association.DISCONNECTED;
            android.net.wifi.WifiInfo info=wifi.getConnectionInfo();
            if(info==null)return StartupWifi.Association.UNKNOWN;
            return info.getNetworkId()>=0&&info.getSupplicantState()==android.net.wifi.SupplicantState.COMPLETED?StartupWifi.Association.ASSOCIATED:StartupWifi.Association.DISCONNECTED;
        }catch(Exception ignored){return StartupWifi.Association.UNKNOWN;}
    }
    private void maybeStartup(){
        if(!resumed||startupWifi==null)return;
        if(startupWifi.finished()&&!startupWifi.offlineChosen()&&!initialSetupPending){maybeStartupUpdate();return;}
        StartupWifi.Association association=wifiAssociation();
        boolean busy=hideDialogOpen||setupOpen||settingsPage!=null||permissionPromptOpen||startupUpdateDialog!=null||updating.get();
        StartupWifi.Action action=startupWifi.poll(association,SystemClock.elapsedRealtime(),busy);
        if(action==StartupWifi.Action.DISMISS&&startupWifiDialog!=null)startupWifiDialog.dismiss();
        if(action==StartupWifi.Action.SHOW){showStartupWifi();return;}
        if(!startupWifi.finished()||startupWifiDialog!=null||busy)return;
        if(initialSetupPending){if(association==StartupWifi.Association.ASSOCIATED)showSetup();return;}
        if(!startupWifi.offlineChosen())maybeStartupUpdate();
    }
    private void showStartupWifi(){
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Connect this frame to Wi-Fi?")
            .setMessage("Choose a network to receive new photos. You can continue offline and enjoy photos already saved on this frame.")
            .setPositiveButton("Connect to Wi-Fi",(d,w)->{if(startupWifi.connect(SystemClock.elapsedRealtime()))showWifi();})
            .setNegativeButton("Continue offline",(d,w)->startupWifi.dismiss()).create();
        startupWifiDialog=dialog;dialog.setOnDismissListener(d->{startupWifi.dismiss();if(startupWifiDialog==dialog)startupWifiDialog=null;});dialog.show();
        Runnable countdown=new Runnable(){public void run(){
            if(destroyed||!dialog.isShowing())return;long now=SystemClock.elapsedRealtime();
            if(startupWifi.expire(now)){dialog.dismiss();hideControls();return;}
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText("Continue offline ("+startupWifi.secondsLeft(now)+"s)");ui.postDelayed(this,250);
        }};countdown.run();
    }
    private void maybeStartupUpdate(){
        if(!resumed||sleeping||hideDialogOpen||setupOpen||settingsPage!=null||permissionPromptOpen||updating.get()||!permissionSetupChecked)return;
        if(permissionSetupNeeded&&!maintenancePreferences.getBoolean("updatePermissionPromptSeen",false)){
            maintenancePreferences.edit().putBoolean("updatePermissionPromptSeen",true).apply();permissionPromptOpen=true;
            AlertDialog prompt=new AlertDialog.Builder(this).setTitle("Finish app update setup")
                .setMessage("Family Frame needs Android permission to request software updates. You can enable it here with owner confirmation. Photos keep working if you do this later.")
                .setPositiveButton("Review setting",(d,w)->showAppUpdates(false)).setNegativeButton("Later",null).create();
            prompt.setOnDismissListener(d->permissionPromptOpen=false);prompt.show();return;
        }
        if(!freshManifest&&!freshUpdateCheck)return;
        JSONObject offered=availableUpdate();int installed=0;try{installed=getPackageManager().getPackageInfo(getPackageName(),0).versionCode;}catch(Exception ignored){}
        boolean enabled=maintenancePreferences.getBoolean("startupUpdates",true);
        boolean fresh=startupUpdate.offer(enabled,false,installed,offered==null?null:offered.opt("versionCode"),SystemClock.elapsedRealtime());
        if(offered==null){if(updateNotice!=null){root.removeView(updateNotice);updateNotice=null;}return;}
        if(!enabled||!fresh&&(updateNotice!=null||!startupUpdate.pending(offered.opt("versionCode"))))return;
        if(updateNotice!=null)root.removeView(updateNotice);
        LinearLayout banner=FrameUi.column(this);banner.setClickable(true);banner.setPadding(dp(18),dp(12),dp(18),dp(12));banner.setBackground(FrameUi.rounded(this,0xF01F2B2D,16));
        banner.addView(label("Family Frame "+offered.optString("versionName","")+" update available",22,PAPER));
        banner.addView(label("Ready when you are. Installation requires your confirmation.",16,MUTED));
        LinearLayout actions=row();Button install=button("Update",()->{if(startupUpdate.install(SystemClock.elapsedRealtime())){root.removeView(banner);if(updateNotice==banner)updateNotice=null;prepareUpdate(offered);}}),decline=button("Do Not Update",()->{startupUpdate.dismiss();root.removeView(banner);if(updateNotice==banner)updateNotice=null;});
        LinearLayout.LayoutParams first=new LinearLayout.LayoutParams(0,dp(52),1);first.rightMargin=dp(12);actions.addView(install,first);actions.addView(decline,new LinearLayout.LayoutParams(0,dp(52),1));banner.addView(actions);
        FrameLayout.LayoutParams placement=new FrameLayout.LayoutParams(dp(720),-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);placement.topMargin=dp(88);root.addView(banner,placement);updateNotice=banner;if(remoteIndicator!=null)remoteIndicator.bringToFront();
    }
    private void pollUpdateOffer(){
        FrameConfig active=config;int session=generation.get();if(active==null||active.deviceToken.isEmpty()||!clockReady||!hasNetworkRoute||!maintenancePreferences.getBoolean("startupUpdates",true)||!checkingUpdate.compareAndSet(false,true))return;
        try{JSONObject result=new FrameClient(active).json("/api/frame/update",null,true);if(!active.frameId.equals(result.optString("frameId"))||session!=generation.get())return;manuallyCheckedUpdate=result.optJSONObject("update");hasManualUpdateCheck=true;freshUpdateCheck=true;ui.post(()->{if(!destroyed&&session==generation.get())maybeStartupUpdate();});}catch(Exception ignored){}finally{checkingUpdate.set(false);}
    }

    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout row(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private TextView label(String text,int size,int color){TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setTextColor(color);return v;}
    private Button button(String text,Runnable action){return FrameUi.button(this,text,action);}
    private EditText field(String hint,String text,boolean secret){EditText f=new EditText(this);f.setSingleLine(true);f.setTextSize(17);f.setHint(hint);f.setText(text);f.setTextColor(PAPER);f.setHintTextColor(MUTED);f.setPadding(dp(8),dp(12),dp(8),dp(12));f.setInputType(secret?InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);f.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);return f;}
    private void marginAdd(LinearLayout body,View view,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);body.addView(view,p);}
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
}
