package com.klownicle.familyframe;
import java.util.*;
import java.io.IOException;

public final class ClockPolicyTest {
    private static int checks;
    private static void check(boolean condition){if(!condition)throw new AssertionError();checks++;}
    private static void reject(byte[] packet,byte[] request,long elapsed){try{ClockPolicy.response(packet,request,elapsed);throw new AssertionError("Invalid time accepted");}catch(IOException expected){checks++;}}
    private static void timestamp(byte[] bytes,int at,long millis){long seconds=millis/1000+2208988800L,fraction=(millis%1000)*4294967296L/1000;for(int i=3;i>=0;i--){bytes[at+i]=(byte)seconds;seconds>>>=8;bytes[at+4+i]=(byte)fraction;fraction>>>=8;}}
    public static void main(String[] args)throws Exception{
        byte[] request=ClockPolicy.request(new Random(42)),other=ClockPolicy.request(new Random(43));check(request.length==48&&(request[0]&7)==3);check(!Arrays.equals(request,other));
        byte[] reply=new byte[48];reply[0]=0x24;reply[1]=1;System.arraycopy(request,40,reply,24,8);long now=1796576400000L;timestamp(reply,40,now);
        check(ClockPolicy.response(reply,request,100)==now+50);
        reject(Arrays.copyOf(reply,47),request,100);reject(reply,other,100);reject(reply,request,-1);reject(reply,request,5001);
        for(int value:new int[]{0,16,255}){byte[] invalid=reply.clone();invalid[1]=(byte)value;reject(invalid,request,100);}
        for(int flags:new int[]{0xe4,0x23,0x25,0x14}){byte[] invalid=reply.clone();invalid[0]=(byte)flags;reject(invalid,request,100);}
        byte[] zero=reply.clone();Arrays.fill(zero,40,48,(byte)0);reject(zero,request,100);
        byte[] future=reply.clone();timestamp(future,40,2208988800000L);reject(future,request,100);
        byte[] rollover=reply.clone();timestamp(rollover,40,2114380800000L);check(ClockPolicy.response(rollover,request,0)==2114380800000L);
        check(ClockPolicy.allowed(ClockPolicy.MIN_TIME)&&ClockPolicy.allowed(ClockPolicy.MAX_TIME));check(!ClockPolicy.allowed(ClockPolicy.MIN_TIME-1)&&!ClockPolicy.allowed(ClockPolicy.MAX_TIME+1));
        System.out.println("Passed "+checks+" public-time packet and clock-bound assertions. No network/clock operations.");
    }
}
