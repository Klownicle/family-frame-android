package com.klownicle.familyframe;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
/** Minimal host persistence adapter; no credentials and no Android atomicity claims. */
final class FrameConfig {
    static String read(InputStream input,int limit)throws IOException{try(InputStream in=input;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))>=0){if(out.size()+n>limit)throw new IOException();out.write(buffer,0,n);}return new String(out.toByteArray(),StandardCharsets.UTF_8);}}
    static void writeAtomic(File file,String text)throws IOException{Files.write(file.toPath(),text.getBytes(StandardCharsets.UTF_8));}
}
