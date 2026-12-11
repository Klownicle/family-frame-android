package com.klownicle.familyframe;

import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.util.Map;

/** Only this class sends credentials. Redirects are rejected, never followed. */
final class FrameClient {
    static final class HttpFailure extends IOException {final int status;HttpFailure(int status,String message){super(message);this.status=status;}}
    interface TransferObserver {void started();void received(int bytes);void finished();}
    private final FrameConfig config;
    private final TransferObserver observer;
    FrameClient(FrameConfig config) { this(config,null); }
    FrameClient(FrameConfig config,TransferObserver observer) { this.config = config;this.observer=observer; }
    private void observe(int bytes){if(observer==null)return;try{if(bytes<0)observer.started();else if(bytes==0)observer.finished();else observer.received(bytes);}catch(RuntimeException ignored){}}

    private HttpURLConnection open(String relative, String method, boolean authenticate) throws Exception {
        if (!relative.startsWith("/api/") || relative.startsWith("//") || relative.contains("\\") || relative.contains("#"))
            throw new IOException("The server returned an invalid download address.");
        URI base = new URI(config.serverUrl), resolved = base.resolve(relative);
        if (!base.getScheme().equals(resolved.getScheme()) || !base.getRawAuthority().equals(resolved.getRawAuthority()) || resolved.getUserInfo() != null)
            throw new IOException("A download attempted to leave the frame server.");
        HttpURLConnection connection = (HttpURLConnection) resolved.toURL().openConnection();
        connection.setInstanceFollowRedirects(false); connection.setConnectTimeout(12000); connection.setReadTimeout(20000);
        connection.setRequestMethod(method); connection.setUseCaches(false);
        connection.setRequestProperty("Accept", "application/json, image/*, application/octet-stream");
        if (authenticate && !config.deviceToken.isEmpty()) connection.setRequestProperty("Authorization", "Bearer " + config.deviceToken);
        for (Map.Entry<String,String> header : config.headers.entrySet()) connection.setRequestProperty(header.getKey(), header.getValue());
        return connection;
    }

    JSONObject json(String path, JSONObject body, boolean auth) throws Exception {
        HttpURLConnection connection=null;int status=0;
        try {
            connection=open(path,body==null?"GET":"POST",auth);
            if (body != null) {
                byte[] bytes = body.toString().getBytes("UTF-8"); connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json"); connection.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = connection.getOutputStream()) { out.write(bytes); }
            }
            int code = connection.getResponseCode();status=code;check(code);
            if (code == 204) return new JSONObject();
            String content = connection.getContentType();
            if (content == null || !content.toLowerCase(java.util.Locale.US).contains("application/json"))
                throw new IOException("The server returned a sign-in page instead of the frame service. Check the server address and proxy header.");
            return new JSONObject(FrameConfig.read(connection.getInputStream(), 4 * 1024 * 1024));
        } catch(Exception failure){
            android.util.Log.w("FamilyFrameTransport",TransportDiagnostics.failure(false,failure.getClass(),status));throw failure;
        } finally { if(connection!=null)connection.disconnect(); }
    }

    void uploadPng(String path,byte[] png)throws Exception{
        if(png.length>2*1024*1024)throw new IOException("Screenshot is too large.");HttpURLConnection connection=open(path,"POST",true);
        try{connection.setDoOutput(true);connection.setRequestProperty("Content-Type","image/png");connection.setFixedLengthStreamingMode(png.length);try(OutputStream out=connection.getOutputStream()){out.write(png);}check(connection.getResponseCode());}finally{connection.disconnect();}
    }
    void download(String path,File destination,long maximum,boolean imageOnly)throws Exception{
        synchronized(StorageGate.WRITER){downloadLocked(path,destination,maximum,imageOnly);}
    }
    private void downloadLocked(String path, File destination, long maximum, boolean imageOnly) throws Exception {
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
        HttpURLConnection connection=null;int status=0;
        long started=System.nanoTime(),deadlineNanos=(imageOnly?15L:180L)*1000000000L;
        boolean observed=imageOnly&&observer!=null;if(observed)observe(-1);
        try {
            connection=open(path,"GET",true);
            if(imageOnly){connection.setConnectTimeout(10000);connection.setReadTimeout(10000);}
            status=connection.getResponseCode();check(status);
            String type = connection.getContentType();
            if (imageOnly && (type == null || !(type.startsWith("image/jpeg") || type.startsWith("image/png") || type.startsWith("image/webp"))))
                throw new PhotoRejected("The server returned an unsupported photo format.");
            long length = connection.getContentLengthLong();
            if (length > maximum) throw new PhotoRejected("The download exceeds the frame's size limit.");
            StorageGate.require(destination.getParentFile(),Math.max(0,length));
            try (InputStream in = connection.getInputStream(); FileOutputStream out = new FileOutputStream(destination)) {
                byte[] buffer = new byte[32768]; int n; long total = 0;
                while ((n = in.read(buffer)) != -1) {
                    if(observed&&n>0)observe(n);
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                    if(System.nanoTime()-started>deadlineNanos)throw new IOException("The download took too long; it will be retried.");
                    total += n; if (total > maximum) throw new PhotoRejected("The download exceeds the frame's size limit.");
                    StorageGate.require(destination.getParentFile(),n);out.write(buffer, 0, n);
                }
                if(observed){observe(0);observed=false;}
                out.getFD().sync();StorageGate.require(destination.getParentFile(),0);
            }
        } catch(Exception failure){
            android.util.Log.w("FamilyFrameTransport",TransportDiagnostics.failure(true,failure.getClass(),status));throw failure;
        } finally { if(observed)observe(0);if(connection!=null)connection.disconnect(); }
    }

    private static void check(int status) throws IOException {
        if (status >= 200 && status < 300) return;
        if (status == 401 || status == 403) throw new HttpFailure(status,"Connection was not authorized. Check the saved login and proxy header.");
        if (status == 429) throw new HttpFailure(status,"Too many attempts. Wait a moment before trying again.");
        if (status >= 300 && status < 400) throw new HttpFailure(status,"The server redirected the request. Enter the final HTTPS frame address and check its proxy rule.");
        throw new HttpFailure(status,"The frame server could not complete the request (" + status + ").");
    }
}
