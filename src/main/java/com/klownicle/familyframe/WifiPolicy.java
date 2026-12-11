package com.klownicle.familyframe;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** API 27 supports the personal/open network cases used by this frame. */
final class WifiPolicy {
    enum Security { OPEN, WPA2_PERSONAL, ENTERPRISE, UNSUPPORTED }
    static Security security(String capabilities) {
        String value=capabilities==null?"":capabilities.toUpperCase(Locale.US);
        if(value.contains("EAP"))return Security.ENTERPRISE;
        if(value.contains("PSK")&&(value.contains("WPA2")||value.contains("RSN")))return Security.WPA2_PERSONAL;
        if(value.contains("WEP")||value.contains("WPA")||value.contains("PSK")||value.contains("SAE")||value.contains("OWE"))return Security.UNSUPPORTED;
        return Security.OPEN;
    }
    static boolean validPassword(String password) {
        if(password==null||password.indexOf('\r')>=0||password.indexOf('\n')>=0||password.indexOf('\0')>=0)return false;
        if(password.matches("[0-9a-fA-F]{64}"))return true;
        int bytes=password.getBytes(StandardCharsets.UTF_8).length;
        return bytes>=8&&bytes<=63;
    }
    static String quoted(String value){return "\""+value.replace("\\","\\\\").replace("\"","\\\"")+"\"";}
    static String psk(String password){return password.matches("[0-9a-fA-F]{64}")?password:quoted(password);}
    static boolean sameSavedNetwork(int expectedId,String expectedSsid,String expectedSecurity,int actualId,String actualSsid,String actualSecurity){
        return expectedId>=0&&expectedId==actualId&&expectedSsid!=null&&!expectedSsid.isEmpty()&&expectedSsid.equals(actualSsid)
            &&expectedSecurity!=null&&!expectedSecurity.isEmpty()&&expectedSecurity.equals(actualSecurity);
    }
    static boolean savedMatch(String requested,String saved,Security security,int networkId,boolean onlyNone,boolean onlyPsk,boolean rsn,boolean sharedAuth){
        if(requested==null||saved==null||networkId<0||!quoted(requested).equals(saved))return false;
        return security==Security.WPA2_PERSONAL?onlyPsk&&rsn:security==Security.OPEN&&onlyNone&&!sharedAuth;
    }
}
