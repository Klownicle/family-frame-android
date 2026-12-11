package com.klownicle.familyframe;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.NetworkInfo;
import android.net.wifi.*;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;

/** A self-contained Wi-Fi page. Never opens Android Settings or changes networks on entry. */
final class WifiPage extends LinearLayout {
    static final int LOCATION_REQUEST=7301;
    private static final int INK=FrameUi.BG,PAPER=FrameUi.TEXT,MINT=FrameUi.ACCENT,MUTED=FrameUi.MUTED;
    private final Activity activity;
    private final WifiManager wifi;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final LinearLayout content,networks;
    private final TextView status,note,connectionDetails;
    private final Button scan,permission,enable,disconnect,known;
    private boolean knownMode,forgetting;
    private final TextView listHeading;
    private int disconnectingNetwork=-1,disconnectAttempt;
    private boolean registered,closed,scanning;
    private int pendingNetwork=-1,previousNetwork=-1;
    private boolean createdNetwork;
    private long scanAt;
    private int connectionAttempt;
    private Runnable connectionTimeout;
    private final BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent intent){
        if(closed)return;
        if(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION.equals(intent.getAction())){
            scanning=false;showNetworks(intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED,false));
        }
        if(WifiManager.SUPPLICANT_STATE_CHANGED_ACTION.equals(intent.getAction())&&intent.getIntExtra(WifiManager.EXTRA_SUPPLICANT_ERROR,-1)==WifiManager.ERROR_AUTHENTICATING&&pendingNetwork>=0)
            connectionFailed("The password was not accepted. Please check it and try again.");
        refreshStatus();
    }};

    WifiPage(Activity activity,Runnable back) {
        super(activity);this.activity=activity;wifi=(WifiManager)activity.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        setOrientation(VERTICAL);setBackgroundColor(INK);
        content=FrameUi.column(activity);addView(content,new LayoutParams(-1,-1));
        LinearLayout current=FrameUi.card(activity);content.addView(current,new LayoutParams(-1,-2));
        status=text("Checking Wi-Fi…",24,PAPER);status.setMaxLines(1);status.setEllipsize(android.text.TextUtils.TruncateAt.END);current.addView(status);
        connectionDetails=text("",17,MUTED);connectionDetails.setMaxLines(2);add(current,connectionDetails,10);
        LinearLayout actions=new LinearLayout(activity);actions.setGravity(Gravity.CENTER_VERTICAL);add(current,actions,18);
        scan=button("Refresh networks",()->scan());actions.addView(scan,new LayoutParams(0,dp(50),1));
        disconnect=button("Disconnect",()->confirmDisconnect());LayoutParams disconnectParams=new LayoutParams(0,dp(50),1);disconnectParams.leftMargin=dp(12);actions.addView(disconnect,disconnectParams);
        enable=button("Turn on Wi-Fi",()->confirmEnable());LayoutParams enableParams=new LayoutParams(0,dp(50),1);enableParams.leftMargin=dp(12);actions.addView(enable,enableParams);
        known=button("Known Networks",()->{knownMode=!knownMode;renderList();});LayoutParams knownParams=new LayoutParams(0,dp(50),1);knownParams.leftMargin=dp(12);actions.addView(known,knownParams);
        permission=button("Allow network scanning",()->activity.requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION},LOCATION_REQUEST));add(current,permission,12);
        note=text("Choose a network below. Back to photos is always available in the sidebar.",16,MUTED);note.setMaxLines(3);add(content,note,16);
        listHeading=text("NEARBY NETWORKS",13,MINT);listHeading.setLetterSpacing(.12f);add(content,listHeading,18);
        ScrollView list=new ScrollView(activity);list.setFillViewport(false);networks=new LinearLayout(activity);networks.setOrientation(VERTICAL);list.addView(networks);LayoutParams listParams=new LayoutParams(-1,0,1);listParams.topMargin=dp(12);content.addView(list,listParams);
        IntentFilter filter=new IntentFilter();filter.addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);filter.addAction(WifiManager.SUPPLICANT_STATE_CHANGED_ACTION);
        try{activity.registerReceiver(receiver,filter);registered=true;}catch(Exception ignored){note.setText("Wi-Fi status is unavailable. You can still return to settings.");}
        refreshStatus();
        // Existing scan results may be displayed, but opening this page never enables or connects Wi-Fi.
        if(wifi!=null&&wifi.isWifiEnabled()&&hasPermission())showNetworks(false);
    }

    @Override protected void onDetachedFromWindow(){close();super.onDetachedFromWindow();}
    void close(){if(closed)return;closed=true;handler.removeCallbacksAndMessages(null);if(registered){try{activity.unregisterReceiver(receiver);}catch(Exception ignored){}registered=false;}}
    void permissionResult(){if(closed)return;refreshStatus();if(hasPermission())scan();else{note.setText("Network scanning permission was not granted. Back to settings is always available.");if(!knownMode)networks.removeAllViews();}}
    private boolean hasPermission(){return activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;}
    private void refreshStatus(){
        if(wifi==null){status.setText("Wi-Fi is not available on this device.");scan.setEnabled(false);known.setEnabled(false);permission.setVisibility(GONE);enable.setVisibility(GONE);disconnect.setVisibility(GONE);return;}
        boolean enabled=wifi.isWifiEnabled();
        permission.setVisibility(enabled&&!hasPermission()?VISIBLE:GONE);enable.setVisibility(enabled?GONE:VISIBLE);scan.setEnabled(enabled&&hasPermission()&&!scanning);
        try{
            WifiInfo info=wifi.getConnectionInfo();
            if(pendingNetwork>=0&&info!=null&&info.getNetworkId()==pendingNetwork&&info.getSupplicantState()==SupplicantState.COMPLETED){pendingNetwork=-1;createdNetwork=false;connectionAttempt++;cancelConnectionTimeout();note.setText("Connected. You can return to your photos.");}
            String name=info==null?null:info.getSSID();
            boolean connected=enabled&&info!=null&&info.getNetworkId()>=0&&info.getSupplicantState()==SupplicantState.COMPLETED;
            if(disconnectingNetwork>=0&&(!connected||info.getNetworkId()!=disconnectingNetwork)){disconnectingNetwork=-1;note.setText("Disconnected from that network. Android may reconnect automatically; you can also select a saved network here.");}
            disconnect.setVisibility(connected?VISIBLE:GONE);disconnect.setEnabled(connected&&pendingNetwork<0&&disconnectingNetwork<0&&!forgetting);
            if(connected){String signal=new String[]{"Weak signal","Fair signal","Good signal","Strong signal"}[WifiManager.calculateSignalLevel(info.getRssi(),4)];String address=info.getIpAddress()==0?"IP address pending":DisplayText.ipv4(info.getIpAddress());connectionDetails.setText(signal+"  ·  "+address+(info.getLinkSpeed()>0?"  ·  "+info.getLinkSpeed()+" Mbps":""));}
            else connectionDetails.setText(enabled?"Saved photos continue while disconnected.":"Wi-Fi is off. Saved photos remain available.");

            if(!enabled){status.setText("Wi-Fi is off");note.setText("Turn on Wi-Fi when you are ready to connect. Saved photos are still available.");if(!knownMode)networks.removeAllViews();}
            else if(pendingNetwork>=0)status.setText("Connecting to your network…");
            else if(info!=null&&info.getNetworkId()>=0&&info.getSupplicantState()==SupplicantState.COMPLETED)status.setText(name==null||"<unknown ssid>".equals(name)?"Connected to Wi-Fi":"Connected to "+unquote(name));
            else status.setText("Choose a Wi-Fi network");
            if(enabled&&!hasPermission())note.setText("Android uses location permission to list nearby Wi-Fi networks. Tap Allow network scanning to continue.");
        }catch(SecurityException ignored){status.setText("Wi-Fi permission is unavailable.");}
        if(knownMode)showKnownNetworks();
    }
    private void renderList(){
        known.setText(knownMode?"Nearby Networks":"Known Networks");listHeading.setText(knownMode?"KNOWN NETWORKS":"NEARBY NETWORKS");
        if(knownMode)note.setText("All saved networks, including those out of range. Forget removes the saved connection and password.");
        networks.removeAllViews();if(knownMode)showKnownNetworks();else showNetworks(false);
    }
    private WifiConfiguration savedById(int id){List<WifiConfiguration> saved=wifi.getConfiguredNetworks();if(saved==null)throw new IllegalStateException("Saved networks unavailable");for(WifiConfiguration c:saved)if(c.networkId==id)return c;return null;}
    private boolean sameSaved(WifiConfiguration expected,WifiConfiguration actual){return actual!=null&&WifiPolicy.sameSavedNetwork(expected.networkId,expected.SSID,RootWifiForget.identity(expected),actual.networkId,actual.SSID,RootWifiForget.identity(actual));}
    private void showKnownNetworks(){
        if(closed||wifi==null||!knownMode)return;networks.removeAllViews();
        try{
            List<WifiConfiguration> saved=wifi.getConfiguredNetworks();
            if(saved==null){networks.addView(text("Saved networks are unavailable. Turn on Wi-Fi and try again.",18,MUTED));return;}
            List<WifiConfiguration> ordered=new ArrayList<>();for(WifiConfiguration c:saved)if(c.networkId>=0&&c.SSID!=null&&!c.SSID.isEmpty())ordered.add(c);
            Collections.sort(ordered,(a,b)->a.SSID.compareToIgnoreCase(b.SSID));WifiInfo current=wifi.getConnectionInfo();
            if(ordered.isEmpty())networks.addView(text("No known networks. Connect to a nearby network to save it here.",18,MUTED));
            for(WifiConfiguration c:ordered){
                LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(18),dp(10),dp(12),dp(10));row.setBackground(FrameUi.rounded(activity,FrameUi.CARD,12));
                boolean connected=current!=null&&current.getNetworkId()==c.networkId&&current.getSupplicantState()==SupplicantState.COMPLETED;
                TextView title=text(unquote(c.SSID)+"\n"+(connected?"Connected":"Saved network"),18,PAPER);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);row.addView(title,new LayoutParams(0,-2,1));
                Button forget=button("Forget",()->confirmForget(c));forget.setTextColor(0xFFFFB5AD);forget.setBackground(FrameUi.touchBackground(activity,0xFF553631,12,false));forget.setContentDescription("Forget "+unquote(c.SSID));forget.setEnabled(!forgetting&&pendingNetwork<0);row.addView(forget,new LayoutParams(dp(116),dp(52)));
                LayoutParams p=new LayoutParams(-1,dp(78));p.bottomMargin=dp(10);networks.addView(row,p);
            }
        }catch(Exception ignored){networks.addView(text("Android could not list saved networks. Try again after Wi-Fi is available.",18,MUTED));}
    }
    private void confirmForget(WifiConfiguration expected){
        if(closed||forgetting||pendingNetwork>=0)return;
        new AlertDialog.Builder(activity).setTitle("Forget "+unquote(expected.SSID)+"?")
            .setMessage("Remove this saved network and its password so the frame will not reconnect to it automatically. If connected, it will disconnect. Android may select another saved network. Cached photos remain available; reconnecting to this network requires setup again.")
            .setNegativeButton("Cancel",null).setPositiveButton("Forget network",(dialog,which)->forget(expected)).show();
    }
    private void forget(WifiConfiguration expected){
        if(closed||forgetting||pendingNetwork>=0)return;forgetting=true;note.setText("Forgetting saved network…");showKnownNetworks();
        new Thread(()->{
            String message;
            try{
                if(!sameSaved(expected,savedById(expected.networkId)))throw new IllegalStateException("Changed");
                boolean removed=false;try{removed=wifi.removeNetwork(expected.networkId);}catch(SecurityException ignored){}
                if(!removed){
                    // Android may refuse app access to a network originally saved by Frameo.
                    // Fixed API27 helper rechecks the exact identity before its single removal.
                    if(Build.VERSION.SDK_INT!=27||!MaintenanceProbe.foregroundOwner()||!sameSaved(expected,savedById(expected.networkId)))throw new SecurityException("Removal unavailable");
                    String ssid=android.util.Base64.encodeToString(expected.SSID.getBytes(java.nio.charset.StandardCharsets.UTF_8),android.util.Base64.URL_SAFE|android.util.Base64.NO_WRAP);
                    String identity=android.util.Base64.encodeToString(RootWifiForget.identity(expected).getBytes(java.nio.charset.StandardCharsets.UTF_8),android.util.Base64.URL_SAFE|android.util.Base64.NO_WRAP);
                    String result=MaintenanceProbe.runFixed(new String[]{"/system/xbin/su","1000","/system/bin/env","CLASSPATH="+activity.getApplicationInfo().sourceDir,"/system/bin/app_process","/system/bin",RootWifiForget.class.getName(),Integer.toString(expected.networkId),ssid,identity});
                    if(!"FORGOTTEN".equals(result.trim()))throw new IllegalStateException("Not confirmed");
                }
                if(sameSaved(expected,savedById(expected.networkId)))throw new IllegalStateException("Still saved");
                message="Network forgotten. It will not reconnect unless you set it up again.";
            }catch(Exception ignored){message="Could not confirm that the network was forgotten. Check Known Networks before retrying; Android may require owner access for networks saved by another app.";}
            final String result=message;handler.post(()->{forgetting=false;if(closed)return;refreshStatus();showKnownNetworks();note.setText(result);});
        },"ForgetWifi").start();
    }
    private void confirmDisconnect(){
        if(wifi==null||pendingNetwork>=0)return;
        WifiInfo current;try{current=wifi.getConnectionInfo();}catch(SecurityException ignored){note.setText("Android could not read the connected network.");return;}
        if(current==null||current.getNetworkId()<0||current.getSupplicantState()!=SupplicantState.COMPLETED){refreshStatus();return;}
        final int target=current.getNetworkId();
        new AlertDialog.Builder(activity).setTitle("Disconnect from this Wi-Fi network?")
            .setMessage("Disconnect from the current network now. Android or the frame firmware may reconnect to a saved network automatically. Your downloaded photos keep playing.")
            .setNegativeButton("Cancel",null).setPositiveButton("Disconnect",(dialog,which)->{
                try{
                    WifiInfo actual=wifi.getConnectionInfo();
                    if(actual==null||actual.getNetworkId()!=target||pendingNetwork>=0){note.setText("The connection changed. Check its current status before disconnecting.");refreshStatus();return;}
                    // API27 disableNetwork disconnects only the selected network, preserving its saved credentials.
                    // Do not issue an untargeted disconnect that could drop a newly connected different network.
                    if(!wifi.disableNetwork(target)){note.setText("Android did not allow this network to be disconnected.");return;}
                    final int attempt=++disconnectAttempt;disconnectingNetwork=target;note.setText("Disconnect requested. Waiting for Android's connection status…");refreshStatus();
                    handler.postDelayed(()->{if(!closed&&disconnectAttempt==attempt&&disconnectingNetwork==target){disconnectingNetwork=-1;refreshStatus();note.setText("The disconnect could not be confirmed. Check the current connection before retrying.");}},5000);
                }catch(SecurityException ignored){note.setText("Android did not allow this network change.");}
            }).show();
    }
    private void confirmEnable(){new AlertDialog.Builder(activity).setTitle("Turn on Wi-Fi?").setMessage("Android may reconnect to a previously saved network. Turn on Wi-Fi only when you are ready for the frame to go online.").setNegativeButton("Cancel",null).setPositiveButton("Turn on",(d,w)->{
        try{if(!wifi.setWifiEnabled(true))note.setText("Android could not turn on Wi-Fi. Try again later.");else note.setText("Turning on Wi-Fi…");}catch(SecurityException ignored){note.setText("Android did not allow Wi-Fi to be turned on.");}
    }).show();}
    private void scan(){
        if(closed||wifi==null)return;
        if(!wifi.isWifiEnabled()){refreshStatus();return;}
        if(!hasPermission()){permissionResult();return;}
        if(SystemClock.elapsedRealtime()-scanAt<12000){note.setText("Please wait a few seconds before refreshing again.");return;}
        scanAt=SystemClock.elapsedRealtime();
        try{scanning=wifi.startScan();scan.setEnabled(!scanning);note.setText(scanning?"Looking for nearby networks…":"A fresh scan is unavailable. Showing the last scan, if any.");if(!scanning)showNetworks(false);}
        catch(SecurityException ignored){scanning=false;note.setText("Android could not scan. Check that network scanning permission is allowed.");}
        handler.postDelayed(()->{if(!closed&&scanning){scanning=false;showNetworks(false);refreshStatus();}},12000);
    }
    private void showNetworks(boolean fresh){
        if(knownMode){showKnownNetworks();return;}
        if(closed||wifi==null||!wifi.isWifiEnabled()||!hasPermission())return;
        List<ScanResult> results;
        try{results=wifi.getScanResults();}catch(SecurityException ignored){note.setText("Android did not allow this Wi-Fi scan.");return;}
        Map<String,ScanResult> strongest=new LinkedHashMap<>();
        if(results!=null)for(ScanResult result:results){if(result.SSID==null||result.SSID.isEmpty())continue;String key=result.SSID+'\0'+WifiPolicy.security(result.capabilities);ScanResult previous=strongest.get(key);if(previous==null||result.level>previous.level)strongest.put(key,result);}
        List<ScanResult> visible=new ArrayList<>(strongest.values());Collections.sort(visible,(a,b)->Integer.compare(b.level,a.level));networks.removeAllViews();
        if(visible.isEmpty()){
            TextView empty=text("No networks found yet. Refresh the list or move closer to your router.",18,MUTED);networks.addView(empty);
            int location=Settings.Secure.getInt(activity.getContentResolver(),Settings.Secure.LOCATION_MODE,Settings.Secure.LOCATION_MODE_OFF);
            if(location==Settings.Secure.LOCATION_MODE_OFF)add(networks,text("Android location services are off. This device may need them enabled before it can list networks.",16,MUTED),12);
        }
        for(ScanResult result:visible){
            WifiPolicy.Security security=WifiPolicy.security(result.capabilities);String securityLabel=security==WifiPolicy.Security.OPEN?"Open network":security==WifiPolicy.Security.WPA2_PERSONAL?"Password protected":security==WifiPolicy.Security.ENTERPRISE?"Enterprise · needs administrator":"Not supported by this frame";
            int strength=WifiManager.calculateSignalLevel(result.level,4);String signal=new String[]{"Weak signal","Fair signal","Good signal","Strong signal"}[strength];
            Button item=button(result.SSID+"\n"+securityLabel+" · "+signal,()->choose(result,security));item.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);item.setPadding(dp(18),dp(10),dp(18),dp(10));item.setTextSize(17);item.setMaxLines(2);item.setEllipsize(android.text.TextUtils.TruncateAt.END);LayoutParams p=new LayoutParams(-1,dp(74));p.bottomMargin=dp(10);networks.addView(item,p);
        }
        if(fresh)note.setText("Choose a network. Saved networks can reconnect without entering a password.");else if(!visible.isEmpty())note.setText("Showing the last available scan. Tap Refresh networks for an updated list.");
        scan.setEnabled(!scanning);
    }
    private void choose(ScanResult result,WifiPolicy.Security security){
        if(forgetting){note.setText("Wait for the saved network change to finish.");return;}
        if(security==WifiPolicy.Security.ENTERPRISE||security==WifiPolicy.Security.UNSUPPORTED){new AlertDialog.Builder(activity).setTitle("Network setup needed").setMessage(security==WifiPolicy.Security.ENTERPRISE?"This network uses an enterprise login. The frame currently supports WPA2 personal and open networks. Ask the person setting up your frame for a compatible network.":"This network's security mode is not supported by this Android frame. Use a WPA2 personal network.").setPositiveButton("Back to networks",null).show();return;}
        int saved=-1;try{saved=findSaved(result.SSID,security);}catch(SecurityException ignored){}
        if(saved>=0){
            final int selected=saved;AlertDialog.Builder prompt=new AlertDialog.Builder(activity).setTitle(result.SSID)
                .setMessage("This network is saved on your frame. Reconnect using its saved settings?")
                .setNegativeButton("Cancel",null).setPositiveButton("Reconnect",(d,w)->connectSaved(result.SSID,security,selected));
            if(security==WifiPolicy.Security.WPA2_PERSONAL)prompt.setNeutralButton("Change password",(d,w)->enterPassword(result,security));
            prompt.show();return;
        }
        enterPassword(result,security);
    }
    private int findSaved(String ssid,WifiPolicy.Security security){
        if(wifi==null)return -1;List<WifiConfiguration> saved=wifi.getConfiguredNetworks();
        if(saved!=null)for(WifiConfiguration entry:saved){
            // Read identity/security metadata only. Do not access, copy or log preSharedKey/wepKeys.
            boolean one=entry.allowedKeyManagement.cardinality()==1;
            if(WifiPolicy.savedMatch(ssid,entry.SSID,security,entry.networkId,one&&entry.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.NONE),
                one&&entry.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.WPA_PSK),entry.allowedProtocols.get(WifiConfiguration.Protocol.RSN),entry.allowedAuthAlgorithms.get(WifiConfiguration.AuthAlgorithm.SHARED)))return entry.networkId;
        }
        return -1;
    }
    private void connectSaved(String ssid,WifiPolicy.Security security,int expectedId){
        if(wifi==null||!wifi.isWifiEnabled()||pendingNetwork>=0||forgetting){note.setText("Finish the current network change, then try again.");return;}
        try{
            if(findSaved(ssid,security)!=expectedId){note.setText("The saved network changed. Select it again before reconnecting.");return;}
            WifiInfo before=wifi.getConnectionInfo();previousNetwork=before==null||before.getSupplicantState()!=SupplicantState.COMPLETED?-1:before.getNetworkId();createdNetwork=false;
            beginConnection(expectedId,false);
        }catch(SecurityException ignored){connectionFailed("Android did not allow this saved network to reconnect.");}
    }
    private void enterPassword(ScanResult result,WifiPolicy.Security security){
        LinearLayout body=new LinearLayout(activity);body.setOrientation(VERTICAL);body.setPadding(dp(24),dp(12),dp(24),dp(8));
        TextView explanation=text(security==WifiPolicy.Security.OPEN?"This network has no Wi-Fi password. Connect to it?":"Enter this network's Wi-Fi password.",18,MUTED);body.addView(explanation);
        EditText password=new EditText(activity);password.setSingleLine(true);password.setTextSize(20);password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);password.setHint("Wi-Fi password");password.setSaveEnabled(false);password.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);if(security!=WifiPolicy.Security.OPEN)add(body,password,15);
        TextView error=text("",16,Color.rgb(255,190,170));add(body,error,8);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(result.SSID).setView(body).setNegativeButton("Cancel",null).setPositiveButton("Connect",null).create();dialog.show();dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String secret=password.getText().toString();if(security!=WifiPolicy.Security.OPEN&&!WifiPolicy.validPassword(secret)){error.setText("Enter an 8–63 byte password, or a 64-digit hexadecimal key.");return;}password.setText("");dialog.dismiss();connect(result.SSID,security,secret);});
    }
    private void connect(String ssid,WifiPolicy.Security security,String password){
        if(wifi==null||!wifi.isWifiEnabled()||pendingNetwork>=0||forgetting){note.setText("Finish the current network change, then try again.");return;}
        try{
            WifiInfo before=wifi.getConnectionInfo();previousNetwork=before==null||before.getSupplicantState()!=SupplicantState.COMPLETED?-1:before.getNetworkId();
            WifiConfiguration selected=new WifiConfiguration();selected.SSID=WifiPolicy.quoted(ssid);selected.status=WifiConfiguration.Status.ENABLED;
            if(security==WifiPolicy.Security.OPEN)selected.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
            else{selected.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK);selected.allowedProtocols.set(WifiConfiguration.Protocol.RSN);selected.preSharedKey=WifiPolicy.psk(password);}
            List<WifiConfiguration> existing=wifi.getConfiguredNetworks();int existingId=-1;
            if(existing!=null)for(WifiConfiguration saved:existing)if(selected.SSID.equals(saved.SSID)&&saved.allowedKeyManagement.get(security==WifiPolicy.Security.OPEN?WifiConfiguration.KeyMgmt.NONE:WifiConfiguration.KeyMgmt.WPA_PSK)){existingId=saved.networkId;break;}
            createdNetwork=existingId<0;selected.networkId=existingId;
            int id=createdNetwork?wifi.addNetwork(selected):wifi.updateNetwork(selected);
            if(id<0){note.setText("Android could not save this network. A network saved by another app may need to be changed by the device administrator.");return;}
            beginConnection(id,true);
        }catch(SecurityException ignored){connectionFailed("Android did not allow this network change.");}
    }
    private void beginConnection(int id,boolean persist){
        pendingNetwork=id;final int attempt=++connectionAttempt;cancelConnectionTimeout();
        if(!wifi.enableNetwork(id,true)||!wifi.reconnect()){connectionFailed("Android could not start the connection. Please try again.");return;}
        if(persist)wifi.saveConfiguration();
        note.setText("Connecting using the saved network settings…");refreshStatus();
        if(pendingNetwork>=0){connectionTimeout=()->{if(!closed&&pendingNetwork==id&&connectionAttempt==attempt)connectionFailed("Could not connect. Check the signal or choose Change password, then try again.");};handler.postDelayed(connectionTimeout,30000);}
    }
    private void connectionFailed(String message){
        connectionAttempt++;cancelConnectionTimeout();
        int attempted=pendingNetwork;pendingNetwork=-1;
        if(wifi!=null&&attempted>=0){try{if(createdNetwork)wifi.removeNetwork(attempted);if(previousNetwork>=0)wifi.enableNetwork(previousNetwork,true);}catch(SecurityException ignored){}}
        createdNetwork=false;refreshStatus();note.setText(message);
    }
    private void cancelConnectionTimeout(){if(connectionTimeout!=null){handler.removeCallbacks(connectionTimeout);connectionTimeout=null;}}
    private String unquote(String value){return value.length()>1&&value.startsWith("\"")&&value.endsWith("\"")?value.substring(1,value.length()-1):value;}
    private TextView text(String value,int size,int color){TextView v=new TextView(activity);v.setText(value);v.setTextSize(size);v.setTextColor(color);return v;}
    private Button button(String value,Runnable action){return FrameUi.button(activity,value,action);}
    private void add(LinearLayout parent,View view,int top){LayoutParams p=new LayoutParams(-1,-2);p.topMargin=dp(top);parent.addView(view,p);}
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
