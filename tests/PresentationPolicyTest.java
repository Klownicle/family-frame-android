package com.klownicle.familyframe;

import java.io.IOException;
import java.net.SocketTimeoutException;

public final class PresentationPolicyTest {
    private static int checks;
    private static void check(boolean condition,String name){checks++;if(!condition)throw new AssertionError(name);}
    public static void main(String[] args){
        for(String value:new String[]{null,"","  ","null"," NULL "})check("Camera".equals(DisplayText.album(value)),"Missing/literal-null album uses Camera");
        check("Summer".equals(DisplayText.album(" Summer ")),"Real album preserved without edge spaces");
        check(java.util.Arrays.equals(new int[]{5,10,15,20,30,60,300},DisplayText.durationChoices(20)),"Exact nonpreset server duration remains selectable");
        check(DisplayText.durationChoices(15).length==6,"Preset duration not duplicated");
        check(DisplayText.durationChoices(3600)[6]==3600,"Maximum valid controller duration visible");
        check("20 seconds".equals(DisplayText.duration(20))&&"1 minute".equals(DisplayText.duration(60)),"Visible duration agrees with effective seconds");
        check("0 MB".equals(DisplayText.bytes(-1)),"Unavailable negative byte values are bounded");
        check("512 MB".equals(DisplayText.bytes(512L*1024*1024)),"Current cache ceiling represented correctly");
        check("1.5 GB".equals(DisplayText.bytes(1536L*1024*1024)),"Readable binary GiB quantity with concise GB UI label");
        check(!DisplayText.exactBudget(1073741824L).equals(DisplayText.exactBudget(1116691497L)),"Custom budget remains distinguishable from rounded preset");
        check(DisplayText.coherentStorage(1000,400,500,50),"Consistent same-volume storage sample accepted");
        check(!DisplayText.coherentStorage(1000,600,500,0)&&!DisplayText.coherentStorage(0,0,0,0),"Inconsistent or missing sample cannot produce numeric chart labels");
        check(!DisplayText.coherentStorage(Long.MAX_VALUE,1,Long.MAX_VALUE,Long.MAX_VALUE),"Storage consistency guard avoids sum overflow");
        check(DisplayText.percent(256,512)==50,"Storage fraction");check(DisplayText.percent(999,512)==100,"Overlimit bar bounded");check(DisplayText.percent(-1,512)==0,"Negative usage bounded");check(DisplayText.percent(1,0)==0,"Missing total safe");
        check("192.168.1.178".equals(DisplayText.ipv4(0xb201a8c0)),"API27 little-endian WiFi address including signed high byte");
        check("json failure type=SocketTimeoutException http=unknown".equals(TransportDiagnostics.failure(false,SocketTimeoutException.class,0)),"Timeout category contains no request data");
        check("download failure type=IOException http=403".equals(TransportDiagnostics.failure(true,IOException.class,403)),"Only operation class and numeric HTTP status logged");
        check(TransportDiagnostics.failure(false,IOException.class,-1).endsWith("unknown"),"Negative status not emitted");
        check(TransportDiagnostics.failure(false,IOException.class,600).endsWith("unknown"),"Unexpected status not emitted");
        check("json failure type=Unknown http=200".equals(TransportDiagnostics.failure(false,null,200)),"Unknown exception type safe");
        IOException sensitive=new IOException("https://private.example/api/photos/SECRET-ID?token=SECRET headers and private response");
        check(!TransportDiagnostics.failure(false,sensitive.getClass(),500).contains("SECRET"),"Exception message cannot enter diagnostic formatter");
        System.out.println("Presentation and diagnostic privacy assertions passed: "+checks);
    }
}
