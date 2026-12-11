package com.klownicle.familyframe;

public final class SavedWifiTest {
    private static int checks;
    private static void check(boolean condition,String name){checks++;if(!condition)throw new AssertionError(name);}
    public static void main(String[] args){
        String ssid="Family hotspot",stored=WifiPolicy.quoted(ssid);
        check(WifiPolicy.savedMatch(ssid,stored,WifiPolicy.Security.WPA2_PERSONAL,0,false,true,true,false),"Saved WPA2 ID0 matches without a password");
        check(!WifiPolicy.savedMatch("Other",stored,WifiPolicy.Security.WPA2_PERSONAL,0,false,true,true,false),"Different SSID cannot reuse credentials");
        check(!WifiPolicy.savedMatch(ssid,stored,WifiPolicy.Security.WPA2_PERSONAL,-1,false,true,true,false),"Invalid saved ID rejected");
        check(!WifiPolicy.savedMatch(ssid,stored,WifiPolicy.Security.WPA2_PERSONAL,1,true,false,true,false),"Open saved config cannot be reused as password-protected");
        check(!WifiPolicy.savedMatch(ssid,stored,WifiPolicy.Security.WPA2_PERSONAL,1,false,true,false,false),"WPA1-only config does not satisfy WPA2 scan");
        check(WifiPolicy.savedMatch(ssid,stored,WifiPolicy.Security.OPEN,2,true,false,false,false),"Saved open network supported");
        check(!WifiPolicy.savedMatch(ssid,stored,WifiPolicy.Security.OPEN,2,true,false,false,true),"Shared-auth legacy config not treated as open");
        check(!WifiPolicy.savedMatch(ssid,stored,WifiPolicy.Security.ENTERPRISE,2,false,false,true,false),"Enterprise remains unsupported");
        check(!WifiPolicy.savedMatch(ssid,stored,WifiPolicy.Security.UNSUPPORTED,2,true,false,false,false),"Unsupported security remains unsupported");
        check(!WifiPolicy.savedMatch(null,stored,WifiPolicy.Security.OPEN,2,true,false,false,false),"Missing requested SSID rejected");
        check(!WifiPolicy.savedMatch(ssid,null,WifiPolicy.Security.OPEN,2,true,false,false,false),"Missing saved SSID rejected");
        String quoted="The \"home\" network";check(WifiPolicy.savedMatch(quoted,WifiPolicy.quoted(quoted),WifiPolicy.Security.WPA2_PERSONAL,3,false,true,true,false),"Quoted SSID matching preserves exact identity");
        String security="{1}|{1}|{}";
        check(WifiPolicy.sameSavedNetwork(0,stored,security,0,stored,security),"Forget accepts exact confirmed identity, including network zero");
        check(!WifiPolicy.sameSavedNetwork(-1,stored,security,-1,stored,security),"Forget rejects invalid network IDs");
        check(!WifiPolicy.sameSavedNetwork(3,stored,security,4,stored,security),"Forget cannot follow a changed ID");
        check(!WifiPolicy.sameSavedNetwork(3,stored,security,3,WifiPolicy.quoted("Other"),security),"Reused ID cannot remove another SSID");
        check(!WifiPolicy.sameSavedNetwork(3,stored,security,3,stored,"{0}|{}|{}"),"Reused ID with different security is rejected");
        check(!WifiPolicy.sameSavedNetwork(3,null,security,3,null,security),"Missing SSID fails closed");
        check(!WifiPolicy.sameSavedNetwork(3,stored,null,3,stored,null),"Missing security fails closed");
        check(WifiPolicy.sameSavedNetwork(3,WifiPolicy.quoted(quoted),security,3,WifiPolicy.quoted(quoted),security),"Exact quoted identity retained when forgetting");
        System.out.println("Saved Wi-Fi metadata matching assertions passed: "+checks);
    }
}
