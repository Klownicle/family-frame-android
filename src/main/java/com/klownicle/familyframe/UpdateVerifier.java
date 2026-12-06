package com.klownicle.familyframe;

import android.content.Context;
import android.content.pm.*;
import org.json.JSONObject;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;

final class UpdateVerifier {
    static File download(Context context, FrameClient client, JSONObject update) throws Exception {
        File partial = new File(context.getFilesDir(), "update.part"), verified = new File(context.getFilesDir(), "verified-update.apk");
        if(partial.exists()&&!partial.delete())throw new IOException("A previous partial update could not be removed.");
        long size = update.getLong("sizeBytes");
        if (size <= 0 || size > 80L * 1024 * 1024 || context.getFilesDir().getUsableSpace() < size + PhotoStore.FREE_RESERVE)
            throw new IOException("There is not enough room for this update, or the update is too large.");
        try {
            client.download(update.getString("downloadUrl"), partial, size, false);
            if (partial.length() != size) throw new IOException("The software update was incomplete.");
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new FileInputStream(partial)) { byte[] buffer = new byte[32768]; int n; while ((n = in.read(buffer)) != -1) digest.update(buffer, 0, n); }
            StringBuilder hash = new StringBuilder(); for (byte b : digest.digest()) hash.append(String.format(Locale.US, "%02x", b & 255));
            if (!hash.toString().equalsIgnoreCase(update.getString("sha256"))) throw new IOException("The software update failed its integrity check.");
            PackageManager pm = context.getPackageManager();
            PackageInfo installed = pm.getPackageInfo(context.getPackageName(), PackageManager.GET_SIGNATURES);
            PackageInfo incoming = pm.getPackageArchiveInfo(partial.getPath(), PackageManager.GET_SIGNATURES);
            if (incoming == null || !context.getPackageName().equals(incoming.packageName) || incoming.versionCode <= installed.versionCode || incoming.versionCode != update.getInt("versionCode"))
                throw new IOException("This software update does not match this app or is not newer.");
            if (incoming.signatures == null || installed.signatures == null || incoming.signatures.length != installed.signatures.length || incoming.signatures.length == 0)
                throw new IOException("The software update has no matching signing certificate.");
            Set<Signature> signatures = new HashSet<>(Arrays.asList(incoming.signatures));
            if (!signatures.equals(new HashSet<>(Arrays.asList(installed.signatures))))
                throw new IOException("The software update was signed by a different publisher.");
            // Android's installer independently verifies the full APK signature before installation.
            if (verified.exists() && !verified.delete()) throw new IOException("The previous update could not be replaced.");
            if (!partial.renameTo(verified)) throw new IOException("The verified software update could not be saved.");
            return verified;
        } finally { if (partial.exists()) partial.delete(); }
    }
}
