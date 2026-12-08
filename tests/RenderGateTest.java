package com.klownicle.familyframe;
import java.util.*;
public final class RenderGateTest {
    private static int checks;private static void check(boolean condition,String name){checks++;if(!condition)throw new AssertionError(name);}
    public static void main(String[] args){
        RenderGate gate=new RenderGate();Deque<String> previous=new ArrayDeque<>(Arrays.asList("old")),forward=new ArrayDeque<>(Arrays.asList("next"));
        gate.begin("displayed-A",previous,forward);previous.addLast("displayed-A");forward.removeLast();long pending=gate.next();
        check(gate.current(pending),"Pending selection is current before confirmation");gate.freeze("displayed-A",previous,forward);
        check(!gate.current(pending),"RedX confirmation rejects a decode already queued for another photo");
        check(new ArrayList<>(previous).equals(Arrays.asList("old"))&&new ArrayList<>(forward).equals(Arrays.asList("next")),"Canceling pending selection restores both history directions");
        gate.begin("displayed-A",previous,forward);previous.addLast("displayed-A");long first=gate.next();gate.begin("displayed-A",previous,forward);previous.addLast("never-displayed-B");long second=gate.next();gate.freeze("displayed-A",previous,forward);
        check(!gate.current(first)&&!gate.current(second),"Freeze rejects all queued selections in a pending chain");check(previous.size()==1,"History restores from the actual displayed-photo origin, not an intermediate pending photo");
        gate.begin("displayed-A",previous,forward);long accepted=gate.next();gate.commit();previous.addLast("displayed-A");gate.freeze("displayed-B",previous,forward);
        check(previous.peekLast().equals("displayed-A")&&!gate.current(accepted),"Committed transition history is preserved when hiding the newly rendered photo");
        gate.begin("B",previous,forward);long stale=gate.next();long retry=gate.next();check(!gate.current(stale)&&gate.current(retry),"Same-asset revision retry supersedes only prior decode token");gate.commit();
        RenderGate startup=new RenderGate();Deque<String> startupPrevious=new ArrayDeque<>(),startupForward=new ArrayDeque<>();
        startup.begin("",startupPrevious,startupForward);long initialDecode=startup.next();startupPrevious.addLast("never-rendered");startup.freeze("",startupPrevious,startupForward);
        check(!startup.current(initialDecode)&&startupPrevious.isEmpty(),"Sleep before the first bitmap cancels pending startup selection and restores history");
        startup.begin("",startupPrevious,startupForward);long firstWakeDecode=startup.next();check(startup.current(firstWakeDecode)&&!startup.current(initialDecode),"Wake can accept a fresh first bitmap instead of the canceled startup request");startup.commit();
        System.out.println("Rendered-photo confirmation fence assertions passed: "+checks);
    }
}
