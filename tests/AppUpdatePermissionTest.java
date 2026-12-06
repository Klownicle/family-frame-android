package com.klownicle.familyframe;

import java.io.IOException;

public final class AppUpdatePermissionTest {
    private static int checks;
    private static void check(boolean condition,String name){checks++;if(!condition)throw new AssertionError(name);}
    private static final class Fake implements AppUpdatePermission.Backend {
        boolean guard=true,allowed,throwGuard,throwRead,throwWrite,writeThenThrow,requested;
        int writes,reads,applyAfter=1;long clock;
        public boolean canChange()throws Exception{if(throwGuard)throw new IOException();return guard;}
        public boolean isAllowed()throws Exception{if(throwRead)throw new IOException();if(writes>0&&++reads>=applyAfter)allowed=requested;return allowed;}
        public void write(boolean enable)throws Exception{writes++;requested=enable;if(throwWrite){if(writeThenThrow)allowed=enable;else applyAfter=Integer.MAX_VALUE;throw new IOException();}}
        public long now(){return clock;}
        public void pause(long millis){clock+=millis;}
    }
    private static boolean identity(String name,int appUid,int packageUid,String[] packages,String[] signers,boolean declared){return AppUpdatePermission.ownedIdentity(name,appUid,packageUid,packages,signers,declared);}
    public static void main(String[] args){
        String pkg=AppUpdatePermission.PACKAGE,signer=AppUpdatePermission.SIGNER;String[] packages={pkg},signers={signer};
        check(identity(pkg,10048,10048,packages,signers,true),"Exact dedicated owner app identity accepted");
        check(!identity("other",10048,10048,packages,signers,true),"Other package rejected");
        check(!identity(pkg,110048,110048,packages,signers,true),"Secondary Android user rejected");
        check(!identity(pkg,0,0,packages,signers,true),"Root process identity rejected");
        check(!identity(pkg,10048,10049,packages,signers,true),"Package UID mismatch rejected");
        check(!identity(pkg,10048,10048,new String[]{pkg,"other"},signers,true),"Shared UID rejected");
        check(!identity(pkg,10048,10048,null,signers,true),"Missing UID packages rejected");
        check(!identity(pkg,10048,10048,packages,new String[]{"different"},true),"Different signer rejected");
        check(!identity(pkg,10048,10048,packages,new String[]{signer,signer},true),"Additional signer rejected");
        check(!identity(pkg,10048,10048,packages,null,true),"Missing signer rejected");
        check(!identity(pkg,10048,10048,packages,signers,false),"Missing declared permission rejected");
        Fake normal=new Fake();normal.applyAfter=4;
        AppUpdatePermission.Result on=new AppUpdatePermission(normal).request(true);
        check(on.verified&&on.snapshot.state==AppUpdatePermission.State.ON&&normal.writes==1&&normal.clock==750,"Wait for real allowed readback");
        check(new AppUpdatePermission(normal).request(false).verified&&normal.writes==2&&!normal.allowed,"Off also verified from Android readback");
        Fake denied=new Fake();denied.guard=false;
        check(!new AppUpdatePermission(denied).request(true).verified&&denied.writes==0,"Failed root/owner/restriction guard prevents mutation");
        Fake failedGuard=new Fake();failedGuard.throwGuard=true;
        check(!new AppUpdatePermission(failedGuard).inspect().canChange&&failedGuard.writes==0,"Guard exceptions fail closed");
        Fake unknown=new Fake();unknown.throwRead=true;
        check(new AppUpdatePermission(unknown).request(true).snapshot.state==AppUpdatePermission.State.UNKNOWN&&unknown.writes==0,"Unreadable permission never becomes off or writable");
        Fake failed=new Fake();failed.throwWrite=true;
        AppUpdatePermission.Result failure=new AppUpdatePermission(failed).request(true);
        check(!failure.verified&&failure.snapshot.state==AppUpdatePermission.State.OFF&&failed.writes==1,"Command rejection rereads actual state with no retry");
        Fake uncertain=new Fake();uncertain.throwWrite=true;uncertain.writeThenThrow=true;
        AppUpdatePermission.Result actual=new AppUpdatePermission(uncertain).request(true);
        check(!actual.verified&&actual.snapshot.state==AppUpdatePermission.State.ON&&uncertain.writes==1,"Command uncertainty shows actual changed state without claiming verified request");
        Fake timeout=new Fake();timeout.applyAfter=Integer.MAX_VALUE;
        AppUpdatePermission.Result late=new AppUpdatePermission(timeout).request(true);
        check(!late.verified&&late.snapshot.state==AppUpdatePermission.State.OFF&&timeout.clock==3000&&timeout.writes==1,"Bounded verification does not retry write");
        Fake already=new Fake();already.allowed=true;
        check(new AppUpdatePermission(already).request(true).verified&&already.writes==0,"Already allowed does not rewrite operation");
        System.out.println("App update permission assertions passed: "+checks);
    }
}
