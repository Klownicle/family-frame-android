package com.klownicle.familyframe;

/** Pure guards and retry timing for the pinned, start-only VPN recovery path. */
final class VpnRecoveryPolicy {
    static final String PACKAGE="com.celzero.bravedns";
    static final String SERVICE="com.celzero.bravedns.service.BraveVPNService";
    static final int VERSION=20000070;
    static final String SIGNER="1f32d432e81a1dc5c00aafeb0c6636cd7819965d174420e59db9675dff7a88e9";
    static boolean pinned(int version,int signers,String digest){return version==VERSION&&signers==1&&SIGNER.equals(digest);}
    enum Transport { CONNECTED, MISSING, UNKNOWN }
    static final class Guard {
        final String owner,iface;
        Guard(String owner,String iface){this.owner=owner;this.iface=iface;}
        boolean permitsStart(){return "NONE".equals(owner)||"RETHINK".equals(owner);}
        boolean matchesConnected(String interfaceName){return "RETHINK".equals(owner)&&!"-".equals(iface)&&iface.equals(interfaceName);}
    }
    static Guard parseGuard(String result){
        if(result==null)throw new IllegalArgumentException();
        String[] fields=result.trim().split("\\|",-1);
        if(fields.length!=10||!"FRAME_VPN_GUARD".equals(fields[0])||!"1".equals(fields[1])
            ||!("1".equals(fields[2])||"2".equals(fields[2]))||!"true".equals(fields[3])||!"true".equals(fields[4])
            ||!"false".equals(fields[5])||!"false".equals(fields[6])||!"false".equals(fields[9]))throw new IllegalArgumentException();
        if(!("NONE".equals(fields[7])||"RETHINK".equals(fields[7])||"OTHER".equals(fields[7]))
            ||!fields[8].matches("-|[A-Za-z][A-Za-z0-9_.-]{0,31}")||("NONE".equals(fields[7])&&!"-".equals(fields[8])))throw new IllegalArgumentException();
        return new Guard(fields[7],fields[8]);
    }
    private long missingSince=-1,healthySince=-1,nextAttempt;
    private int attempts;
    synchronized boolean observe(long now,boolean foreground,Transport transport){
        if(!foreground){missingSince=-1;healthySince=-1;return false;}
        if(transport==Transport.CONNECTED){
            missingSince=-1;if(healthySince<0)healthySince=now;
            if(now-healthySince>=60000){attempts=0;nextAttempt=0;}
            return false;
        }
        healthySince=-1;
        if(transport!=Transport.MISSING){missingSince=-1;return false;}
        if(missingSince<0)missingSince=now;
        return now-missingSince>=5000&&now>=nextAttempt;
    }
    synchronized void attempted(long now){attempts=Math.min(attempts+1,5);nextAttempt=now+Math.min(300000,30000L<<(attempts-1));}
    synchronized long nextAttempt(){return nextAttempt;}
}
