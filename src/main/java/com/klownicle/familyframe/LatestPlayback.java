package com.klownicle.familyframe;

import org.json.JSONObject;

/** A static frame follows the manager's selection, never the order of files on disk. */
final class LatestPlayback {
    static boolean selected(JSONObject settings) {
        return settings != null && "latest".equals(settings.optString("order"));
    }

    static String target(JSONObject manifest) {
        JSONObject settings = manifest.optJSONObject("settings");
        JSONObject playback = manifest.optJSONObject("playback");
        if (!selected(settings) || playback == null ||
                !settings.optString("latestAlbum").equals(playback.optString("latestAlbum"))) return "";
        return playback.isNull("latestId") ? "" : playback.optString("latestId", "");
    }

    static String previous(JSONObject manifest) {
        if (target(manifest).isEmpty()) return "";
        JSONObject playback = manifest.optJSONObject("playback");
        return playback.isNull("latestPreviousId") ? "" : playback.optString("latestPreviousId", "");
    }

    static boolean allows(JSONObject manifest, String id) {
        if (!selected(manifest.optJSONObject("settings"))) return true;
        return !id.isEmpty() && (id.equals(target(manifest)) || id.equals(previous(manifest)));
    }

    private LatestPlayback() {}
}
