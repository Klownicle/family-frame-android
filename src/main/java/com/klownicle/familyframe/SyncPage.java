package com.klownicle.familyframe;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Fixed-height, UI-thread-only diagnostics. The owner supplies snapshots and schedules refreshes. */
final class SyncPage extends LinearLayout {
    private static final int PAGE_SIZE = 6;
    private final TextView connection, action, lastSync, available, versions, cache;
    private final TextView passCounts, received, throughput, pageLabel;
    private final TextView[] logTimes = new TextView[PAGE_SIZE], logTexts = new TextView[PAGE_SIZE];
    private final ProgressBar progress;
    private final Button previous, next, syncNow, clearLog;
    private final SimpleDateFormat logClock = new SimpleDateFormat("HH:mm:ss", Locale.US);
    private SyncProgress.Snapshot snapshot;
    private int logPage;

    SyncPage(Context context, Runnable syncAction, Runnable clearAction) {
        super(context);
        setOrientation(VERTICAL);

        LinearLayout status = panel(16);
        addView(status, new LayoutParams(-1, d(148)));
        LinearLayout heading = new LinearLayout(context);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = line("Sync status", 20, FrameUi.TEXT);
        title.setTypeface(null, Typeface.BOLD);
        heading.addView(title, new LayoutParams(0, d(28), 1));
        connection = line("", 15, FrameUi.MUTED);
        connection.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        heading.addView(connection, new LayoutParams(d(350), d(28)));
        status.addView(heading);
        action = line("Waiting for sync information…", 18, FrameUi.TEXT);
        action.setMaxLines(2);
        status.addView(action, new LayoutParams(-1, d(46)));
        progress = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        progress.setProgressTintList(ColorStateList.valueOf(FrameUi.ACCENT));
        progress.setIndeterminateTintList(ColorStateList.valueOf(FrameUi.ACCENT));
        status.addView(progress, new LayoutParams(-1, d(8)));
        lastSync = line("Last successful sync: not yet", 14, FrameUi.MUTED);
        status.addView(lastSync, new LayoutParams(-1, d(26)));

        LinearLayout metrics = new LinearLayout(context);
        LayoutParams metricsParams = new LayoutParams(-1, d(138));
        metricsParams.topMargin = d(12);
        addView(metrics, metricsParams);
        LinearLayout photos = panel(14), transfer = panel(14);
        LayoutParams photosParams = new LayoutParams(0, -1, 1);
        photosParams.rightMargin = d(12);
        metrics.addView(photos, photosParams);
        metrics.addView(transfer, new LayoutParams(0, -1, 1));
        photos.addView(line("This frame’s photo collection", 17, FrameUi.MUTED), new LayoutParams(-1, d(24)));
        available = line("Waiting for a plan", 23, FrameUi.TEXT);
        available.setTypeface(null, Typeface.BOLD);
        photos.addView(available, new LayoutParams(-1, d(32)));
        versions = line("", 15, FrameUi.MUTED);
        photos.addView(versions, new LayoutParams(-1, d(22)));
        cache = line("", 14, FrameUi.MUTED);
        photos.addView(cache, new LayoutParams(-1, d(22)));
        photos.setContentDescription("Saved photos in this frame’s selected collection. The count does not include the whole photo library.");
        transfer.addView(line("Current sync", 17, FrameUi.MUTED), new LayoutParams(-1, d(24)));
        passCounts = line("", 14, FrameUi.TEXT);
        passCounts.setMaxLines(2);
        transfer.addView(passCounts, new LayoutParams(-1, d(40)));
        received = line("", 14, FrameUi.MUTED);
        transfer.addView(received, new LayoutParams(-1, d(22)));
        throughput = line("", 14, FrameUi.MUTED);
        transfer.addView(throughput, new LayoutParams(-1, d(22)));

        LinearLayout log = panel(12);
        LayoutParams logParams = new LayoutParams(-1, 0, 1);
        logParams.topMargin = d(12);
        addView(log, logParams);
        TextView logTitle = line("Recent activity · Up to 100 events · clears on app restart", 17, FrameUi.TEXT);
        log.addView(logTitle, new LayoutParams(-1, d(28)));
        for (int index = 0; index < PAGE_SIZE; index++) {
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            if ((index & 1) == 0) row.setBackground(FrameUi.rounded(context, FrameUi.RAIL, 6));
            row.setPadding(d(8), 0, d(8), 0);
            logTimes[index] = line("", 13, FrameUi.MUTED);
            row.addView(logTimes[index], new LayoutParams(d(82), -1));
            logTexts[index] = line("", 15, FrameUi.TEXT);
            logTexts[index].setMaxLines(2);
            row.addView(logTexts[index], new LayoutParams(0, -1, 1));
            log.addView(row, new LayoutParams(-1, d(42)));
        }
        // All content, including these actions, fits inside the 686dp body.
        LinearLayout footer = new LinearLayout(context);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        previous = FrameUi.button(context, "Previous", () -> { if (logPage > 0) { logPage--; renderLog(); } });
        footer.addView(previous, new LayoutParams(d(118), d(52)));
        pageLabel = line("", 14, FrameUi.MUTED);
        pageLabel.setGravity(Gravity.CENTER);
        footer.addView(pageLabel, new LayoutParams(0, d(52), 1));
        next = FrameUi.button(context, "Next", () -> { if (snapshot != null && (logPage + 1) * PAGE_SIZE < snapshot.entries.size()) { logPage++; renderLog(); } });
        footer.addView(next, new LayoutParams(d(96), d(52)));
        clearLog = FrameUi.button(context, "Clear log", () -> { logPage = 0; clearAction.run(); });
        LayoutParams clearParams = new LayoutParams(d(124), d(52));
        clearParams.leftMargin = d(10);
        footer.addView(clearLog, clearParams);
        syncNow = FrameUi.button(context, "Sync now", syncAction);
        LayoutParams syncParams = new LayoutParams(d(128), d(52));
        syncParams.leftMargin = d(10);
        footer.addView(syncNow, syncParams);
        LayoutParams footerParams = new LayoutParams(-1, d(52));
        footerParams.topMargin = d(8);
        log.addView(footer, footerParams);
        render(null, false, false, "");
    }

    void render(SyncProgress.Snapshot state, boolean connected, boolean hasRoute, String lastSuccessfulSync) {
        snapshot = state;
        text(connection, !hasRoute ? "Offline · no network connection" : connected ? "Controller reached recently" : "Network detected · no recent contact");
        text(lastSync, "Last successful sync: " + syncTime(lastSuccessfulSync));
        if (state == null) {
            text(action, "Waiting for sync information…");
            text(available, "Waiting for a plan"); text(versions, ""); text(cache, "");
            text(passCounts, "No sync recorded yet."); text(received, "Received: —"); text(throughput, "Download average this sync: —");
            progress.setVisibility(INVISIBLE); enabled(syncNow, true); renderLog(); return;
        }
        text(action, state.action == null || state.action.isEmpty() ? state.running ? "Syncing photos…" : "Waiting for the next sync" : state.action);
        text(available, state.planned ? count(state.playable) + " of " + count(state.eligible) + " saved" : count(state.playable) + " saved · target pending");
        text(versions, "Up to date: " + count(state.current) + " · Older saved copies: " + count(state.fallback));
        text(cache, "Waiting to retry: " + count(state.waitingRetry) + " · " + cacheLabel(state.cacheState));
        text(passCounts, count(state.downloaded) + " verified saves · " + count(state.notRetained) + " deferred · " + count(state.failures) + " errors");
        text(received, "Received, including retries: " + bytes(state.receivedBytes));
        // Keep the measured request-time average visible between short transfers.
        // A new sync resets its counters; this never represents live bandwidth.
        boolean sampledRate = state.receivedBytes > 0 && state.activeMillis > 0;
        String speed = sampledRate ? bytes(state.receivedBytes * 1000d / state.activeMillis) + "/s" : "unavailable until this sync has a download sample";
        text(throughput, "Download average this sync: " + (sampledRate ? speed : "—"));
        String speedDescription = "Download average this sync: " + speed + ". Photo bytes divided by time spent on download requests, including server waits and retries. This is a request-time average, not current live bandwidth.";
        if (!TextUtils.equals(throughput.getContentDescription(), speedDescription)) throughput.setContentDescription(speedDescription);
        // The bar means playable candidates, not percent of the entire library or
        // transfer bytes. A planning pass has no honest denominator yet.
        progress.setVisibility(state.planned && state.eligible > 0 || state.running && !state.planned ? VISIBLE : INVISIBLE);
        boolean planning = state.running && !state.planned;
        if (progress.isIndeterminate() != planning) progress.setIndeterminate(planning);
        if (!planning) {
            int value = state.eligible > 0 ? (int)Math.max(0, Math.min(1000, 1000d * state.playable / state.eligible)) : 0;
            if (progress.getProgress() != value) progress.setProgress(value);
        }
        String description = planning ? "Checking this frame’s selected collection" : count(state.playable) + " of " + count(state.eligible) + " photos in this frame’s selected collection saved";
        if (!TextUtils.equals(progress.getContentDescription(), description)) progress.setContentDescription(description);
        enabled(syncNow, !state.running);
        renderLog();
    }

    private void renderLog() {
        List<SyncProgress.Entry> entries = snapshot == null ? null : snapshot.entries;
        int total = entries == null ? 0 : entries.size(), last = total == 0 ? 0 : (total - 1) / PAGE_SIZE;
        logPage = Math.max(0, Math.min(logPage, last));
        for (int row = 0; row < PAGE_SIZE; row++) {
            int index = logPage * PAGE_SIZE + row;
            SyncProgress.Entry entry = index < total ? entries.get(index) : null;
            text(logTimes[row], entry == null ? "" : logClock.format(new Date(entry.wallTime)));
            text(logTexts[row], entry == null ? row == 0 && total == 0 ? "No recent activity. Sync events appear here; no photo names or credentials are logged." : "" : entry.text);
        }
        text(pageLabel, total == 0 ? "No entries" : "Page " + (logPage + 1) + " / " + (last + 1) + " · " + total + " events");
        enabled(previous, logPage > 0); enabled(next, logPage < last); enabled(clearLog, total > 0);
    }

    private LinearLayout panel(int padding) {
        LinearLayout view = FrameUi.column(getContext());
        view.setPadding(d(padding), d(padding), d(padding), d(padding));
        view.setBackground(FrameUi.rounded(getContext(), FrameUi.CARD, 18));
        return view;
    }
    private TextView line(String value, int size, int color) {
        TextView view = FrameUi.text(getContext(), value, size, color);
        view.setGravity(Gravity.CENTER_VERTICAL); view.setMaxLines(1); view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }
    private static void text(TextView view, String value) { String safe = value == null ? "" : value; if (!TextUtils.equals(view.getText(), safe)) view.setText(safe); }
    private static void enabled(Button view, boolean value) { if (view.isEnabled() != value) { view.setEnabled(value); view.setAlpha(value ? 1f : .45f); } }
    private static int count(int value) { return Math.max(0, value); }
    private static String bytes(double value) {
        if (!Double.isFinite(value) || value < 0) return "—";
        if (value >= 1073741824d) return String.format(Locale.US, "%.1f GiB", value / 1073741824d);
        if (value >= 1048576d) return String.format(Locale.US, "%.1f MiB", value / 1048576d);
        if (value >= 1024d) return String.format(Locale.US, "%.1f KiB", value / 1024d);
        return String.format(Locale.US, "%.0f B", value);
    }
    private static String syncTime(String value) {
        if (value == null || value.isEmpty()) return "not yet";
        try { return OffsetDateTime.parse(value).atZoneSameInstant(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d, HH:mm:ss", Locale.US)); }
        catch (RuntimeException invalid) { return "unavailable"; }
    }
    private static String cacheLabel(String value) {
        if ("ready".equals(value)) return "Ready";
        if ("syncing".equals(value)) return "Downloading";
        if ("budget-limited".equals(value)) return "Photo allowance reached";
        if ("storage-limited".equals(value)) return "Storage safeguard active";
        if ("error".equals(value)) return "Retry needed";
        return "Status pending";
    }
    private int d(int value) { return FrameUi.dp(getContext(), value); }
}
