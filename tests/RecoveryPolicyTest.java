package com.klownicle.familyframe;

public final class RecoveryPolicyTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        long good=1796604353602L;
        check(ClockRecovery.bootstrap(1765930000000L,good)==good);
        check(ClockRecovery.bootstrap(good+1000,good)==0);
        check(ClockRecovery.bootstrap(good,0)==0);
        check(ClockRecovery.bootstrap(good,Long.MAX_VALUE)==0);
        check(ClockRecovery.bootstrap(good-60000,good)==0);
        check(ClockRecovery.due(1000,0));check(!ClockRecovery.due(29999,1));check(ClockRecovery.due(30001,1));
        System.out.println("Passed 8 cold-clock recovery assertions.");
    }
}
