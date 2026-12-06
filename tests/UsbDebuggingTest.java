package com.klownicle.familyframe;

import java.io.IOException;

public final class UsbDebuggingTest {
    private static int checks;
    private static void check(boolean value,String description){checks++;if(!value)throw new AssertionError(description);}
    private static final class Fake implements UsbDebugging.Backend {
        boolean ownerRoot=true,throwRoot,throwRead,throwWrite,writeThenThrow,requested;
        String setting="1",functions="mtp,adb";
        int writes,usbReads,applyAfterReads=1;
        long clock;
        public boolean ownerHasRoot()throws Exception{if(throwRoot)throw new IOException();return ownerRoot;}
        public String readSetting()throws Exception{if(throwRead)throw new IOException();return setting;}
        public String readUsbFunctions(){usbReads++;if(writes>0&&usbReads>=applyAfterReads)functions=requested?"mtp,adb":"mtp";return functions;}
        public void write(boolean enabled)throws Exception{
            writes++;requested=enabled;
            if(throwWrite&&!writeThenThrow)throw new IOException();
            setting=enabled?"1":"0";
            if(throwWrite)throw new IOException();
        }
        public long now(){return clock;}
        public void pause(long millis){clock+=millis;}
    }
    public static void main(String[] args){
        check(UsbDebugging.parseSetting("0")==UsbDebugging.State.OFF,"Explicit off");
        check(UsbDebugging.parseSetting("1")==UsbDebugging.State.ON,"Explicit on");
        for(String invalid:new String[]{null,"","null","2","true","Permission denied"})check(UsbDebugging.parseSetting(invalid)==UsbDebugging.State.UNKNOWN,"Unknown setting never becomes off");
        check(UsbDebugging.parseUsbFunctions("mtp,adb")==UsbDebugging.State.ON,"adb function present");
        check(UsbDebugging.parseUsbFunctions("mtp")==UsbDebugging.State.OFF,"Other USB function retained");
        check(UsbDebugging.parseUsbFunctions("none")==UsbDebugging.State.OFF,"USB none is explicit off");
        check(UsbDebugging.parseUsbFunctions("notadb")==UsbDebugging.State.OFF,"Match exact function token");
        check(UsbDebugging.parseUsbFunctions("")==UsbDebugging.State.UNKNOWN,"Unreadable USB state is unknown");
        Fake normal=new Fake();normal.applyAfterReads=4;
        UsbDebugging.Result off=new UsbDebugging(normal).request(false);
        check(off.verified&&off.snapshot.state==UsbDebugging.State.OFF&&normal.writes==1&&normal.clock==750,"Wait for delayed USB observer before confirming off");
        check("mtp".equals(normal.functions),"Only adb removed");
        UsbDebugging.Result on=new UsbDebugging(normal).request(true);
        check(on.verified&&on.snapshot.state==UsbDebugging.State.ON&&normal.writes==2,"Touch path can enable again");
        Fake noOwner=new Fake();noOwner.ownerRoot=false;
        UsbDebugging.Result denied=new UsbDebugging(noOwner).request(false);
        check(!denied.verified&&!denied.snapshot.canChange&&noOwner.writes==0&&denied.snapshot.state==UsbDebugging.State.ON,"No root/owner means no mutation, still reads state");
        Fake rootFailure=new Fake();rootFailure.throwRoot=true;
        check(!new UsbDebugging(rootFailure).request(false).snapshot.canChange&&rootFailure.writes==0,"Root failure disables change");
        Fake unreadable=new Fake();unreadable.throwRead=true;
        check(new UsbDebugging(unreadable).request(false).snapshot.state==UsbDebugging.State.UNKNOWN&&unreadable.writes==0,"Read failure must never be written over");
        Fake rejected=new Fake();rejected.throwWrite=true;
        UsbDebugging.Result rejection=new UsbDebugging(rejected).request(false);
        check(!rejection.verified&&rejection.snapshot.state==UsbDebugging.State.ON&&rejected.writes==1,"Command failure does not optimistically flip state or retry");
        Fake uncertain=new Fake();uncertain.throwWrite=true;uncertain.writeThenThrow=true;
        UsbDebugging.Result changed=new UsbDebugging(uncertain).request(false);
        check(!changed.verified&&changed.snapshot.state==UsbDebugging.State.OFF&&uncertain.writes==1,"Read actual state even after uncertain command failure");
        Fake neverApplied=new Fake();neverApplied.applyAfterReads=Integer.MAX_VALUE;
        UsbDebugging.Result timeout=new UsbDebugging(neverApplied).request(false);
        check(!timeout.verified&&timeout.snapshot.state==UsbDebugging.State.OFF&&neverApplied.clock==5000&&neverApplied.writes==1,"Saved value alone does not prove USB observer applied; timeout never retries mutation");
        Fake same=new Fake();
        check(new UsbDebugging(same).request(true).verified&&same.writes==0,"Already-applied target needs no redundant write");
        System.out.println("USB debugging state/failure assertions passed: "+checks);
    }
}
