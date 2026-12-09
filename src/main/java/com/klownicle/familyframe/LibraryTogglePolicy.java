package com.klownicle.familyframe;
import java.util.*;
final class LibraryTogglePolicy {
    static boolean mayDisable(Set<String> attached,Set<String> disabled,String source){for(String id:attached)if(!id.equals(source)&&!disabled.contains(id))return true;return false;}
    private LibraryTogglePolicy(){}
}
