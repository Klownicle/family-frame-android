package com.klownicle.familyframe;

import android.os.IBinder;
import android.os.Process;
import android.util.Xml;
import java.io.File;
import java.io.FileInputStream;
import java.util.HashMap;
import java.util.Map;
import org.xmlpull.v1.XmlPullParser;

/** Root app_process entry: fixed read-only preferences and Android VPN identity; no settings or policy writes. */
public final class RootVpnGuard {
    private static final String PREFS="/data/user/0/com.celzero.bravedns/shared_prefs/com.celzero.bravedns_preferences.xml";
    public static void main(String[] args){
        try{
            if(Process.myUid()!=0||args==null||args.length!=0)throw new Exception();
            File file=new File(PREFS);if(!file.isFile()||file.length()>1048576)throw new Exception();
            Map<String,String> values=new HashMap<>();
            try(FileInputStream input=new FileInputStream(file)){
                XmlPullParser parser=Xml.newPullParser();parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);parser.setInput(input,"UTF-8");
                int event;
                while((event=parser.next())!=XmlPullParser.END_DOCUMENT){
                    if(event!=XmlPullParser.START_TAG)continue;
                    String name=parser.getAttributeValue(null,"name");
                    if(!("brave_mode".equals(name)||"block_unknown_connections".equals(name)||"block_new_app".equals(name)||"allow_bypass".equals(name)||"private_ips".equals(name)))continue;
                    if(parser.getDepth()!=2||values.containsKey(name))throw new Exception();
                    String value=parser.getAttributeValue(null,"value");
                    if("brave_mode".equals(name)){if(!"int".equals(parser.getName())||value==null||!value.matches("[0-9]+"))throw new Exception();}
                    else if(!"boolean".equals(parser.getName())||!("true".equals(value)||"false".equals(value)))throw new Exception();
                    values.put(name,value);
                }
            }
            // Missing bypass/private-ip values are false only for the exact pinned website build.
            // Mode and unknown/new-app blocks are never inferred from defaults.
            String mode=values.get("brave_mode"),unknown=values.get("block_unknown_connections"),fresh=values.get("block_new_app");
            String bypass=values.containsKey("allow_bypass")?values.get("allow_bypass"):"false";
            String privateIps=values.containsKey("private_ips")?values.get("private_ips"):"false";
            IBinder binder=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"connectivity");
            Object connectivity=Class.forName("android.net.IConnectivityManager$Stub").getMethod("asInterface",IBinder.class).invoke(null,binder);
            Object config=Class.forName("android.net.IConnectivityManager").getMethod("getVpnConfig",int.class).invoke(connectivity,0);
            String owner="NONE",iface="-";boolean actualBypass=false;
            if(config!=null){
                Class<?> type=Class.forName("com.android.internal.net.VpnConfig");
                owner=VpnRecoveryPolicy.PACKAGE.equals(type.getField("user").get(config))&&!type.getField("legacy").getBoolean(config)?"RETHINK":"OTHER";
                String interfaceName=(String)type.getField("interfaze").get(config);if(interfaceName!=null&&!interfaceName.isEmpty())iface=interfaceName;
                actualBypass=type.getField("allowBypass").getBoolean(config);
            }
            String result="FRAME_VPN_GUARD|1|"+mode+"|"+unknown+"|"+fresh+"|"+bypass+"|"+privateIps+"|"+owner+"|"+iface+"|"+actualBypass;
            VpnRecoveryPolicy.parseGuard(result);System.out.println(result);
        }catch(Throwable ignored){System.out.println("FRAME_VPN_GUARD_ERROR");System.exit(2);}
    }
    private RootVpnGuard(){}
}
