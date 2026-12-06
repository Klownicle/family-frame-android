package com.klownicle.familyframe;

import android.content.Context;
import android.util.AtomicFile;
import org.json.JSONObject;
import java.io.*;
import java.net.URI;
import java.util.*;

/** Private enrollment configuration. No configuration values are logged. */
final class FrameConfig {
    final String serverUrl, deviceToken, frameId;
    final Map<String,String> headers;
    final boolean allowInsecureHttp;

    FrameConfig(String url, String token, Map<String,String> proxyHeaders, boolean insecure) throws Exception {
        this(url,token,proxyHeaders,insecure,"");
    }
    FrameConfig(String url, String token, Map<String,String> proxyHeaders, boolean insecure, String identity) throws Exception {
        URI uri = new URI(url.trim());
        String scheme = uri.getScheme();
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null ||
                !("https".equalsIgnoreCase(scheme) || (insecure && "http".equalsIgnoreCase(scheme))) ||
                !(uri.getPath() == null || uri.getPath().isEmpty() || "/".equals(uri.getPath())))
            throw new IOException("Enter an HTTPS server address without a path, or enable Allow Insecure HTTP Connections.");
        serverUrl = uri.getScheme().toLowerCase(Locale.US) + "://" + uri.getRawAuthority();
        if (token == null || token.length() > 4096 || token.indexOf('\n') >= 0 || token.indexOf('\r') >= 0)
            throw new IOException("The saved login is invalid. Please set up the frame again.");
        deviceToken = token;
        if(identity==null||identity.length()>80||(!identity.isEmpty()&&!identity.matches("[A-Za-z0-9_-]+")))
            throw new IOException("The saved frame identity is invalid.");
        frameId=identity;
        allowInsecureHttp = insecure;
        Map<String,String> validated = new LinkedHashMap<>();
        if (proxyHeaders.size() > 8) throw new IOException("Use no more than eight proxy headers.");
        for (Map.Entry<String,String> h : proxyHeaders.entrySet()) {
            String name = h.getKey().trim(), value = h.getValue();
            String lower = name.toLowerCase(Locale.US);
            if (!name.matches("[A-Za-z0-9!#$%&'*+.^_`|~-]{1,100}") ||
                    Arrays.asList("authorization","host","cookie","content-length","content-type","connection","transfer-encoding","accept","location").contains(lower) ||
                    value == null || value.length() > 4096 || !value.matches("[\\x20-\\x7E]*"))
                throw new IOException("A proxy header is invalid or uses a reserved name.");
            validated.put(name, value);
        }
        headers = Collections.unmodifiableMap(validated);
    }

    static FrameConfig load(Context context) throws Exception {
        File f = new File(context.getFilesDir(), "config.json");
        InputStream input;
        try{input=new AtomicFile(f).openRead();}
        catch(FileNotFoundException missing){
            if(!f.exists()&&!new File(f.getPath()+".bak").exists())return null;
            throw missing;
        }
        JSONObject json = new JSONObject(read(input, 65536));
        Map<String,String> headers = new LinkedHashMap<>();
        JSONObject h = json.optJSONObject("proxyHeaders");
        if (h != null) { Iterator<String> keys = h.keys(); while (keys.hasNext()) { String k = keys.next(); headers.put(k, h.getString(k)); } }
        return new FrameConfig(json.getString("serverUrl"), json.optString("deviceToken"), headers, json.optBoolean("allowInsecureHttp", false),json.optString("frameId",""));
    }

    void save(Context context) throws Exception {
        JSONObject json = new JSONObject();
        json.put("serverUrl", serverUrl); json.put("deviceToken", deviceToken);
        json.put("frameId",frameId);
        json.put("proxyHeaders", new JSONObject(headers)); json.put("allowInsecureHttp", allowInsecureHttp);
        writeAtomic(new File(context.getFilesDir(), "config.json"), json.toString());
    }

    static String read(InputStream in, int maximum) throws IOException {
        try (InputStream input = in; ByteArrayOutputStream result = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192]; int n, total = 0;
            while ((n = input.read(buffer)) != -1) { total += n; if (total > maximum) throw new IOException("Response is too large."); result.write(buffer, 0, n); }
            return new String(result.toByteArray(), "UTF-8");
        }
    }

    static void writeAtomic(File target, String value) throws IOException {
        AtomicFile atomic = new AtomicFile(target); FileOutputStream out = null;
        try { out = atomic.startWrite(); out.write(value.getBytes("UTF-8")); atomic.finishWrite(out); }
        catch (IOException e) { if (out != null) atomic.failWrite(out); throw e; }
    }
}
