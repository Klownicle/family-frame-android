package com.klownicle.familyframe;

import java.io.IOException;
import java.util.Arrays;
import java.util.Random;

/** Bounded SNTP response validation, independent of the possibly incorrect device clock. */
final class ClockPolicy {
    static final long MIN_TIME=1577836800000L,MAX_TIME=2145916799000L; // 2020 through 2037; this device's 32-bit alarm service.
    static boolean allowed(long millis){return millis>=MIN_TIME&&millis<=MAX_TIME;}
    static byte[] request(Random random){byte[] packet=new byte[48];packet[0]=0x23;byte[] nonce=new byte[8];random.nextBytes(nonce);System.arraycopy(nonce,0,packet,40,8);return packet;}
    static long response(byte[] packet,byte[] request,long elapsed)throws IOException{
        if(packet.length<48||request.length!=48||elapsed<0||elapsed>5000)throw new IOException("Invalid time response.");
        int flags=packet[0]&255,version=(flags>>3)&7;
        if((flags>>6)==3||(flags&7)!=4||(version!=3&&version!=4)||(packet[1]&255)<1||(packet[1]&255)>15)throw new IOException("Time server is not synchronized.");
        if(!Arrays.equals(Arrays.copyOfRange(packet,24,32),Arrays.copyOfRange(request,40,48)))throw new IOException("Time response did not match the request.");
        long seconds=unsigned(packet,40),fraction=unsigned(packet,44);if(seconds==0&&fraction==0)throw new IOException("Empty time response.");
        if(seconds<2208988800L)seconds+=4294967296L;
        long millis=(seconds-2208988800L)*1000L+(fraction*1000L>>>32)+elapsed/2;
        if(!allowed(millis))throw new IOException("Time response outside supported range.");return millis;
    }
    private static long unsigned(byte[] bytes,int at){long value=0;for(int i=0;i<4;i++)value=(value<<8)|(bytes[at+i]&255);return value;}
}
