package com.klownicle.familyframe;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Asset IDs are meaningful only inside the controller's source collection. */
final class PhotoIdentity {
    private static final char[] HEX="0123456789abcdef".toCharArray();
    static String filename(String collectionId,String photoId){return hash(collectionId)+"_"+hash(photoId)+".photo";}
    static String filename(String collectionId,String generation,String photoId){return generation.isEmpty()?filename(collectionId,photoId):hash(collectionId)+"_"+hash(generation)+"_"+hash(photoId)+".photo";}
    static boolean validRevision(String revision){if(revision==null||revision.length()!=64)return false;for(int i=0;i<revision.length();i++){char c=revision.charAt(i);if(!((c>='0'&&c<='9')||(c>='a'&&c<='f')))return false;}return true;}
    static boolean boundRevision(String revision,String imageUrl){
        if(!validRevision(revision))return false;
        try{
            java.net.URI uri=new java.net.URI(imageUrl);if(uri.isAbsolute()||uri.getRawAuthority()!=null||uri.getFragment()!=null||uri.getRawQuery()==null)return false;
            int found=0;for(String part:uri.getRawQuery().split("&")){String[] pair=part.split("=",2);String key=java.net.URLDecoder.decode(pair[0],"UTF-8");
                if("mediaRevision".equalsIgnoreCase(key)){found++;if(pair.length!=2||!revision.equals(java.net.URLDecoder.decode(pair[1],"UTF-8")))return false;}}
            return found==1;
        }catch(Exception invalid){return false;}
    }
    static String filename(String collectionId,String generation,String photoId,String revision){
        if(revision==null||revision.isEmpty())return filename(collectionId,generation,photoId);
        if(!validRevision(revision))throw new IllegalArgumentException("Invalid media revision");
        // One hash for a length-delimited asset/revision tuple keeps UUID staging names under255 bytes.
        return "r_"+hash(collectionId)+"_"+hash(generation)+"_"+hash(photoId.length()+":"+photoId+revision)+".photo";
    }
    static String hash(String value){
        try{byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));char[] result=new char[bytes.length*2];for(int i=0;i<bytes.length;i++){int b=bytes[i]&255;result[i*2]=HEX[b>>>4];result[i*2+1]=HEX[b&15];}return new String(result);}
        catch(Exception e){throw new IllegalStateException(e);}
    }
}
