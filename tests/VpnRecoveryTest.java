package com.klownicle.familyframe;

public final class VpnRecoveryTest {
    private static int checks;
    private static void check(boolean condition,String name){checks++;if(!condition)throw new AssertionError(name);}
    private static final String GOOD="FRAME_VPN_GUARD|1|1|true|true|false|false|RETHINK|tun2|false";
    private static void refused(String line){try{VpnRecoveryPolicy.parseGuard(line);throw new AssertionError("Unsafe guard accepted");}catch(IllegalArgumentException expected){checks++;}}
    public static void main(String[] args){
        check(VpnRecoveryPolicy.pinned(20000070,1,VpnRecoveryPolicy.SIGNER),"Pinned build");
        check(!VpnRecoveryPolicy.pinned(20000071,1,VpnRecoveryPolicy.SIGNER),"Other version refused");
        check(!VpnRecoveryPolicy.pinned(20000070,2,VpnRecoveryPolicy.SIGNER),"Multiple signers refused");
        check(!VpnRecoveryPolicy.pinned(20000070,1,"other"),"Other signer refused");
        VpnRecoveryPolicy.Guard guard=VpnRecoveryPolicy.parseGuard(GOOD);
        check(guard.permitsStart()&&guard.matchesConnected("tun2"),"Pinned-owner saved firewall guard");
        check(!guard.matchesConnected("tun3"),"Interface must match Android");
        check(VpnRecoveryPolicy.parseGuard(GOOD.replace("|1|1|","|1|2|")).permitsStart(),"DNS+firewall mode supported");
        VpnRecoveryPolicy.Guard absent=VpnRecoveryPolicy.parseGuard(GOOD.replace("RETHINK|tun2","NONE|-"));
        check(absent.permitsStart()&&!absent.matchesConnected("tun2"),"Absent config can start but is not proof of recovery");
        VpnRecoveryPolicy.Guard other=VpnRecoveryPolicy.parseGuard(GOOD.replace("RETHINK","OTHER"));
        check(!other.permitsStart()&&!other.matchesConnected("tun2"),"Other VPN must not be replaced");
        for(String invalid:new String[]{null,"",GOOD+"|extra",GOOD.replace("FRAME_VPN_GUARD","other"),GOOD.replace("|1|1|","|1|0|"),GOOD.replace("|1|1|","|1|3|"),GOOD.replace("|true|true|","|false|true|"),GOOD.replace("|true|true|","|true|false|"),GOOD.replace("|true|true|","|1|true|"),GOOD.replace("|false|false|","|true|false|"),GOOD.replace("|false|false|","|false|true|"),GOOD.replace("|tun2|false","|tun2|true"),GOOD.replace("RETHINK","UNKNOWN"),GOOD.replace("tun2","tun2\nline"),GOOD.replace("RETHINK|tun2","NONE|tun2")})refused(invalid);
        VpnRecoveryPolicy policy=new VpnRecoveryPolicy();
        check(!policy.observe(0,true,VpnRecoveryPolicy.Transport.MISSING),"First missing sample debounces");
        check(!policy.observe(4999,true,VpnRecoveryPolicy.Transport.MISSING),"Missing waits five seconds");
        check(policy.observe(5000,true,VpnRecoveryPolicy.Transport.MISSING),"Stable absence permits guarded attempt");
        policy.attempted(5000);check(policy.nextAttempt()==35000,"First backoff thirty seconds");
        check(!policy.observe(34999,true,VpnRecoveryPolicy.Transport.MISSING),"No repeated service-start storm");
        check(policy.observe(35000,true,VpnRecoveryPolicy.Transport.MISSING),"Retry after backoff");
        long[] waits={60000,120000,240000,300000,300000};long now=35000;
        for(long delay:waits){policy.attempted(now);check(policy.nextAttempt()==now+delay,"Bounded exponential retry");now=policy.nextAttempt();}
        VpnRecoveryPolicy uncertain=new VpnRecoveryPolicy();uncertain.observe(0,true,VpnRecoveryPolicy.Transport.MISSING);
        check(!uncertain.observe(5000,true,VpnRecoveryPolicy.Transport.UNKNOWN),"Unknown transport cannot start");
        check(!uncertain.observe(6000,true,VpnRecoveryPolicy.Transport.MISSING)&&uncertain.observe(11000,true,VpnRecoveryPolicy.Transport.MISSING),"Unknown resets absence debounce");
        VpnRecoveryPolicy paused=new VpnRecoveryPolicy();paused.observe(0,true,VpnRecoveryPolicy.Transport.MISSING);
        check(!paused.observe(6000,false,VpnRecoveryPolicy.Transport.MISSING),"Background never starts");
        check(!paused.observe(7000,true,VpnRecoveryPolicy.Transport.MISSING)&&paused.observe(12000,true,VpnRecoveryPolicy.Transport.MISSING),"Resume debounces again");
        VpnRecoveryPolicy flap=new VpnRecoveryPolicy();flap.observe(0,true,VpnRecoveryPolicy.Transport.MISSING);flap.attempted(5000);
        check(!flap.observe(6000,true,VpnRecoveryPolicy.Transport.CONNECTED),"Connected VPN never receives start");
        flap.observe(7000,true,VpnRecoveryPolicy.Transport.MISSING);check(!flap.observe(12000,true,VpnRecoveryPolicy.Transport.MISSING),"A brief recovery does not erase crash-loop backoff");
        flap.observe(20000,true,VpnRecoveryPolicy.Transport.CONNECTED);flap.observe(80000,true,VpnRecoveryPolicy.Transport.CONNECTED);
        flap.observe(81000,true,VpnRecoveryPolicy.Transport.MISSING);check(flap.observe(86000,true,VpnRecoveryPolicy.Transport.MISSING),"Stable minute resets backoff");
        flap.attempted(86000);check(flap.nextAttempt()==116000,"Stable recovery restores first retry delay");
        System.out.println("VPN guard/backoff assertions passed: "+checks+". No service or device calls.");
    }
}
