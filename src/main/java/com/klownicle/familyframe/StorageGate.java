package com.klownicle.familyframe;

import java.io.*;

/** All photo/APK downloads share one writer gate. Other apps' writes cannot be controlled. */
final class StorageGate {
    static final Object WRITER=new Object();
    static final class Full extends IOException {Full(){super("The frame needs at least 1 GB of free storage.");}}
    static void require(File directory,long incoming)throws Full{if(!CachePolicy.canWrite(directory.getUsableSpace(),incoming))throw new Full();}
}
