/*
 * Titan Cockpit Launcher
 * Watches the main thread and reports real freezes automatically.
 */
package com.dongfeng.shinecockpit.diagnostics;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;

import com.dongfeng.shinecockpit.MainActivity;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * A background watchdog that sends a heartbeat to the UI thread. If the main
 * thread stops answering for longer than FREEZE_THRESHOLD_MS while the
 * launcher is actually on screen, it captures the frozen screen and a full
 * thread dump and submits a report.
 *
 * This is the mechanism that would have caught the 2.1.7 audio-policy
 * deadlock automatically.
 */
public final class FreezeDetector {
    private static final String TAG = "TitanFreezeWatch";

    private static volatile boolean sStarted;
    private static volatile boolean sInEpisode;
    private static volatile long sLastBeat;
    private static volatile long sCooldownUntil;
    private static volatile long sProcessStart;
    private static Context sApp;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static final Runnable HEARTBEAT = new Runnable() {
        @Override
        public void run() {
            sLastBeat = SystemClock.elapsedRealtime();
        }
    };

    private FreezeDetector() {}

    public static synchronized void start(Context context) {
        if (sStarted) return;
        sStarted = true;
        sApp = context.getApplicationContext();
        sProcessStart = SystemClock.elapsedRealtime();
        sLastBeat = sProcessStart;
        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                loop();
            }
        }, "TitanFreezeWatch");
        thread.setDaemon(true);
        thread.start();
    }

    private static void loop() {
        while (true) {
            try {
                long now = SystemClock.elapsedRealtime();
                if (!DiagnosticsManager.isAutoReportsEnabled(sApp)) {
                    sLastBeat = now;
                    sleep(2000);
                    continue;
                }
                if (!shouldWatch()) {
                    // Do not interpret background time / screen-off time as a freeze.
                    sLastBeat = now;
                    sleep(1500);
                    continue;
                }
                if (now - sProcessStart < DiagnosticsConfig.FREEZE_GRACE_MS) {
                    MAIN.post(HEARTBEAT);
                    sleep(1000);
                    continue;
                }

                MAIN.post(HEARTBEAT);

                if (!sInEpisode
                        && now - sLastBeat > DiagnosticsConfig.FREEZE_THRESHOLD_MS
                        && now >= sCooldownUntil) {
                    runFreezeEpisode();
                }
                sleep(1000);
            } catch (InterruptedException ie) {
                return;
            } catch (Throwable t) {
                Log.w(TAG, "Freeze watchdog loop error: " + t.getMessage());
                try {
                    sleep(2000);
                } catch (InterruptedException ie) {
                    return;
                }
            }
        }
    }

    private static boolean shouldWatch() {
        try {
            if (!MainActivity.isUiForeground()) return false;
            PowerManager pm = (PowerManager) sApp.getSystemService(Context.POWER_SERVICE);
            return pm == null || pm.isInteractive();
        } catch (Throwable t) {
            return false;
        }
    }

    private static void runFreezeEpisode() {
        sInEpisode = true;
        try {
            if (SystemClock.elapsedRealtime() - sLastBeat <= DiagnosticsConfig.FREEZE_THRESHOLD_MS) {
                return;
            }
            DiagnosticsLog.log("freeze", "main thread stalled more than "
                    + DiagnosticsConfig.FREEZE_THRESHOLD_MS + "ms");

            String signature = ReportCollector.mainThreadSignature();
            if (isDuplicate(signature)) {
                DiagnosticsLog.log("freeze", "duplicate stack inside dedupe window; skipped");
                sCooldownUntil = SystemClock.elapsedRealtime()
                        + DiagnosticsConfig.FREEZE_COOLDOWN_MS;
                return;
            }
            if (!acquireDailyQuota()) {
                DiagnosticsLog.log("freeze", "daily automatic report limit reached; skipped");
                sCooldownUntil = SystemClock.elapsedRealtime()
                        + DiagnosticsConfig.FREEZE_COOLDOWN_MS;
                return;
            }

            long detectedAt = SystemClock.elapsedRealtime();
            // Capture the frozen frame and thread states immediately, before
            // anything has a chance to recover.
            String threadDump = ReportCollector.captureThreadDump();
            boolean withScreenshots = DiagnosticsManager.isAutoScreenshotsEnabled(sApp);
            byte[] firstShot = withScreenshots
                    ? ScreenshotCapturer.captureSystemJpeg(
                            sApp, DiagnosticsConfig.SCREENSHOT_MAX_WIDTH)
                    : null;

            sleep(DiagnosticsConfig.SECOND_SCREENSHOT_DELAY_MS);

            long stillFrozenMs = SystemClock.elapsedRealtime() - sLastBeat;
            byte[] secondShot = null;
            if (withScreenshots && stillFrozenMs > DiagnosticsConfig.FREEZE_THRESHOLD_MS) {
                secondShot = ScreenshotCapturer.captureSystemJpeg(
                        sApp, DiagnosticsConfig.SCREENSHOT_MAX_WIDTH);
            }

            JSONObject extra = new JSONObject();
            extra.put("thresholdMs", DiagnosticsConfig.FREEZE_THRESHOLD_MS);
            extra.put("detectedAtElapsedMs", detectedAt);
            extra.put("stillFrozenAfterMs", stillFrozenMs);
            extra.put("secondScreenshot", secondShot != null);

            JSONObject report = ReportCollector.build(
                    sApp, "freeze", "", extra, threadDump, true, firstShot);
            ReportCollector.addScreenshot(report, secondShot);

            rememberSignature(signature);
            DiagnosticsLog.log("freeze", "sending automatic freeze report"
                    + " (stillFrozen=" + stillFrozenMs + "ms, shots="
                    + (firstShot != null ? "1" : "0") + (secondShot != null ? "+1" : "") + ")");

            ReportSender.submit(sApp, report, true, new ReportSender.Callback() {
                @Override
                public void onStatus(String state, String message, String reportId) {
                    DiagnosticsLog.log("freeze", "report " + state + " (" + message + ")");
                }
            });

            // Wait for the UI thread to come back before re-arming the detector.
            // Keep posting HEARTBEAT so sLastBeat updates as soon as the main thread recovers.
            long waitStart = SystemClock.elapsedRealtime();
            while (SystemClock.elapsedRealtime() - sLastBeat > 3000L
                    && SystemClock.elapsedRealtime() - waitStart < 60000L) {
                if (!shouldWatch()) break;
                MAIN.post(HEARTBEAT);
                sleep(500);
            }
        } catch (Throwable t) {
            Log.w(TAG, "Freeze episode failed: " + t.getMessage());
            DiagnosticsLog.log("freeze", "episode error " + t.getClass().getSimpleName());
        } finally {
            sCooldownUntil = SystemClock.elapsedRealtime() + DiagnosticsConfig.FREEZE_COOLDOWN_MS;
            sInEpisode = false;
        }
    }

    private static boolean isDuplicate(String signature) {
        if (signature == null || signature.isEmpty()) return false;
        try {
            SharedPreferences prefs = sApp.getSharedPreferences(
                    DiagnosticsConfig.PREFS, Context.MODE_PRIVATE);
            String last = prefs.getString(DiagnosticsConfig.PREF_LAST_FREEZE_HASH, "");
            long at = prefs.getLong(DiagnosticsConfig.PREF_LAST_FREEZE_HASH_AT, 0L);
            return signature.equals(last)
                    && System.currentTimeMillis() - at < DiagnosticsConfig.FREEZE_DEDUPE_WINDOW_MS;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void rememberSignature(String signature) {
        if (signature == null || signature.isEmpty()) return;
        try {
            sApp.getSharedPreferences(DiagnosticsConfig.PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(DiagnosticsConfig.PREF_LAST_FREEZE_HASH, signature)
                    .putLong(DiagnosticsConfig.PREF_LAST_FREEZE_HASH_AT, System.currentTimeMillis())
                    .apply();
        } catch (Throwable ignored) {}
    }

    private static boolean acquireDailyQuota() {
        try {
            SharedPreferences prefs = sApp.getSharedPreferences(
                    DiagnosticsConfig.PREFS, Context.MODE_PRIVATE);
            long now = System.currentTimeMillis();
            long cutoff = now - 24L * 60L * 60L * 1000L;
            String raw = prefs.getString(DiagnosticsConfig.PREF_FREEZE_TIMES, "");
            List<Long> keep = new ArrayList<>();
            if (raw != null && !raw.isEmpty()) {
                for (String part : raw.split(",")) {
                    try {
                        long value = Long.parseLong(part.trim());
                        if (value >= cutoff) keep.add(value);
                    } catch (Throwable ignored) {}
                }
            }
            if (keep.size() >= DiagnosticsConfig.MAX_FREEZE_REPORTS_PER_DAY) {
                return false;
            }
            keep.add(now);
            StringBuilder sb = new StringBuilder();
            for (Long value : keep) {
                if (sb.length() > 0) sb.append(',');
                sb.append(value);
            }
            prefs.edit().putString(DiagnosticsConfig.PREF_FREEZE_TIMES, sb.toString()).apply();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void sleep(long ms) throws InterruptedException {
        Thread.sleep(ms);
    }
}
