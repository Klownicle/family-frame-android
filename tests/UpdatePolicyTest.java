package com.klownicle.familyframe;

public final class UpdatePolicyTest {
    private static int checks;
    private static void check(boolean value,String description){checks++;if(!value)throw new AssertionError(description);}
    public static void main(String[] args){
        check(UpdatePolicy.newer(7,8),"Newer integer version offered");
        check(UpdatePolicy.newer(7,Long.valueOf(8)),"JSON long integer accepted within Android range");
        check(!UpdatePolicy.newer(8,8),"Just-installed assignment is hidden");
        check(!UpdatePolicy.newer(8,7),"Older assignment is hidden");
        check(!UpdatePolicy.newer(0,8),"Unknown installed version hides offer");
        check(!UpdatePolicy.newer(-1,8),"Invalid installed version hides offer");
        for(Object invalid:new Object[]{null,"9",Double.valueOf(9),Double.valueOf(9.5),Boolean.TRUE,new Object(),Long.MAX_VALUE,Long.valueOf(2147483648L),Integer.valueOf(0),Integer.valueOf(-1)})
            check(!UpdatePolicy.newer(8,invalid),"Malformed/out-of-range assignment is hidden");
        check(UpdatePolicy.newer(Integer.MAX_VALUE-1,Integer.MAX_VALUE),"Highest Android version remains valid");
        System.out.println("Update offering assertions passed: "+checks+". No downloads or installer calls.");
    }
}
