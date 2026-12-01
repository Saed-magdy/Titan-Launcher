/*
 * Titan Cockpit Launcher
 * Coordinates diagnostics collection, automatic freeze detection and
 * reporting.
 */
package com.dongfeng.shinecockpit.diagnostics;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import com.dongfeng.shinecockpit.MainActivity;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * Owns the settings state of the diagnostics feature and the lifecycle
 * hooks (init, network recovery, JS preview/send).
 */
public final class DiagnosticsManager {
    private static final String TAG = "TitanDiagManager";

    private static final ExecutorService WORK_EXECUTOR = Executors.newSingleThreadExecutor(new ThreadFactory() {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "TitanDiagWork");
            t.setDaemon(true);
            return t;
        }
    });

    private static volatile boolean sInit;
    private static volatile long sPreviewAt;
    private static volatile byte[] sPreviewShot;
    private static volatile String sPreviewNote;
    private static volatile JSONObject sPreviewReport;

    private DiagnosticsManager() {}

    public static synchronized void init(final Context context) {
        final Context app = context.getApplicationContext();
        if (sInit) return;
        sInit = true;
        try {
            FreezeDetector.start(app);
        } catch (Throwable t) {
            Log.w(TAG, "Freeze detector failed to start: " + t.getMessage());
        }
        ReportSender.flushPending(app);
    }

    public static void onNetworkAvailable(final Context context) {
        ReportSender.flushPending(context);
    }

    public static boolean isAutoReportsEnabled(final Context context) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(
                    DiagnosticsConfig.PREFS, Context.MODE_PRIVATE);
            return prefs.getBoolean(DiagnosticsConfig.PREF_AUTO_REPORTS, true);
        } catch (Throwable t) {
            return true;
        }
    }

    public static boolean setAutoReportsEnabled(final Context context, boolean enabled) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(
                    DiagnosticsConfig.PREFS, Context.MODE_PRIVATE);
            prefs.edit().putBoolean(DiagnosticsConfig.PREF_AUTO_REPORTS, enabled).apply();
            Log.i(TAG, "Auto reports enabled: " + enabled);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "Failed to set auto reports: " + t.getMessage());
            return false;
        }
    }

    public static boolean isAutoScreenshotsEnabled(final Context context) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(
                    DiagnosticsConfig.PREFS, Context.MODE_PRIVATE);
            return prefs.getBoolean(DiagnosticsConfig.PREF_AUTO_SCREENSHOTS, true);
        } catch (Throwable t) {
            return true;
        }
    }

    public static boolean setAutoScreenshotsEnabled(final Context context, boolean enabled) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(
                    DiagnosticsConfig.PREFS, Context.MODE_PRIVATE);
            prefs.edit().putBoolean(DiagnosticsConfig.PREF_AUTO_SCREENSHOTS, enabled).apply();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isNoticeSeen(final Context context) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(
                    DiagnosticsConfig.PREFS, Context.MODE_PRIVATE);
            return prefs.getBoolean(DiagnosticsConfig.PREF_NOTICE_SEEN, false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean markNoticeSeen(final Context context) {
        try {
            context.getSharedPreferences(DiagnosticsConfig.PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(DiagnosticsConfig.PREF_NOTICE_SEEN, true)
                    .apply();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static JSONObject getInfoJson(final Context context) {
        try {
            JSONObject info = new JSONObject();
            info.put("autoReports", isAutoReportsEnabled(context));
            info.put("autoScreenshots", isAutoScreenshotsEnabled(context));
            info.put("noticeSeen", isNoticeSeen(context));
            info.put("endpointConfigured", isEndpointConfigured());
            info.put("logcatAvailable", ReportCollector.hasReadLogs(context));
            info.put("pending", ReportSender.pendingCount(context));
            info.put("deviceModel", Build.MODEL == null ? "" : Build.MODEL);
            try {
                String rawStatus = context.getSharedPreferences(DiagnosticsConfig.PREFS, Context.MODE_PRIVATE)
                        .getString(DiagnosticsConfig.PREF_LAST_STATUS, "idle");
                String parsedState = "idle";
                String parsedDetail = "";
                if (rawStatus != null && !rawStatus.isEmpty()) {
                    int sep = rawStatus.indexOf('|');
                    if (sep > 0) {
                        parsedState = rawStatus.substring(0, sep);
                        parsedDetail = rawStatus.substring(sep + 1);
                    } else {
                        parsedState = rawStatus;
                    }
                }
                info.put("state", parsedState);
                info.put("lastMessage", parsedDetail);
            } catch (Throwable ignored) {
                info.put("state", "idle");
            }
            try {
                android.content.pm.PackageInfo pi = context.getPackageManager()
                        .getPackageInfo(context.getPackageName(), 0);
                info.put("versionName", pi.versionName);
                info.put("versionCode", pi.versionCode);
            } catch (Throwable ignored) {}
            info.put("time", System.currentTimeMillis());
            return info;
        } catch (Throwable t) {
            JSONObject fallback = new JSONObject();
            try {
                fallback.put("autoReports", true);
                fallback.put("autoScreenshots", true);
                fallback.put("noticeSeen", true);
                fallback.put("endpointConfigured", false);
                fallback.put("logcatAvailable", false);
                fallback.put("pending", 0);
                fallback.put("deviceModel", Build.MODEL == null ? "" : Build.MODEL);
                fallback.put("state", "idle");
                fallback.put("versionName", "2.1.8");
                fallback.put("versionCode", 12);
                fallback.put("time", System.currentTimeMillis());
            } catch (Throwable ignored) {}
            return fallback;
        }
    }

    public static boolean isEndpointConfigured() {
        return DiagnosticsConfig.ENDPOINT_URL != null
                && DiagnosticsConfig.ENDPOINT_URL.startsWith("https://")
                && DiagnosticsConfig.ENDPOINT_URL.length() > 20;
    }

    /**
     * Prepares a manual report off the WebView JS thread and delivers the
     * preview JSON to window.onDiagnosticsPreview(...).
     */
    public static void previewAsync(final Context context, final String note) {
        final Context app = context.getApplicationContext();
        WORK_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                JSONObject preview = preview(app, note);
                try {
                    String js = "if (typeof window.onDiagnosticsPreview === 'function') { window.onDiagnosticsPreview("
                            + preview.toString() + "); }";
                    MainActivity act = MainActivity.getActiveInstance();
                    if (act != null) act.evalWebViewJs(js);
                } catch (Throwable t) {
                    Log.w(TAG, "Failed to dispatch preview callback: " + t.getMessage());
                }
            }
        });
    }

    /**
     * Prepares a manual report: captures the current screen for review and
     * keeps the screenshot separate from the cached report JSON so it is only
     * attached in send() when the user explicitly opts in.
     */
    public static JSONObject preview(final Context context, final String note) {
        final Context app = context.getApplicationContext();
        try {
            JSONObject report = ReportCollector.build(app, "manual", note, null, null, true, null);
            byte[] shot = ScreenshotCapturer.captureJpeg(
                    app, MainActivity.getActiveInstance(), DiagnosticsConfig.SCREENSHOT_MAX_WIDTH);
            synchronized (DiagnosticsManager.class) {
                sPreviewReport = report;
                sPreviewShot = shot;
                sPreviewNote = note;
                sPreviewAt = System.currentTimeMillis();
            }
            JSONObject out = new JSONObject();
            out.put("ok", true);
            out.put("screenshot", ScreenshotCapturer.toDataUrl(shot));
            out.put("shotPresent", shot != null && shot.length > 0);
            out.put("sizeBytes", report.toString().length());
            out.put("shotBytes", shot != null ? shot.length : 0);
            out.put("events", report.optJSONArray("events") != null ? report.optJSONArray("events").length() : 0);
            out.put("threads", report.optString("threadDump").length());
            out.put("logcat", report.optString("logcat").length());
            out.put("systemLogs", report.optString("systemLogs").length());
            out.put("state", report.optJSONObject("state") != null
                    ? report.optJSONObject("state").optString("source", "") : "");
            return out;
        } catch (Throwable t) {
            Log.w(TAG, "Preview build failed: " + t.getMessage());
            JSONObject fallback = new JSONObject();
            try {
                fallback.put("ok", false);
                fallback.put("error", t.getClass().getSimpleName());
                fallback.put("screenshot", "");
                fallback.put("shotPresent", false);
                fallback.put("sizeBytes", 0);
                fallback.put("shotBytes", 0);
                fallback.put("events", 0);
                fallback.put("threads", 0);
                fallback.put("logcat", 0);
                fallback.put("systemLogs", 0);
                fallback.put("state", "error");
            } catch (Throwable ignored) {}
            return fallback;
        }
    }

    /** Sends a manual report on the background diagnostics worker. */
    public static void sendAsync(final Context context, final String note, final boolean includeScreenshot) {
        final Context app = context.getApplicationContext();
        final String safeNote = note == null ? "" : note;
        WORK_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                send(app, safeNote, includeScreenshot);
            }
        });
    }

    public static synchronized void send(final Context context, final String note, final boolean includeScreenshot) {
        final Context app = context.getApplicationContext();
        final String reportNote = note == null ? "" : note;
        final long now = System.currentTimeMillis();
        JSONObject report;
        byte[] shot = sPreviewShot;
        try {
            if (sPreviewReport != null && now - sPreviewAt < 180000L) {
                report = ReportCollector.copyForSend(sPreviewReport);
                // Always apply the latest user note and strip any pre-existing screenshots
                // so user consent and edits made after preview are strictly respected.
                report.put("note", ReportCollector.sanitize(reportNote, DiagnosticsConfig.MAX_NOTE_CHARS));
                report.remove("screenshots");
                if (includeScreenshot) {
                    byte[] toAttach = (shot != null && shot.length > 0)
                            ? shot
                            : ScreenshotCapturer.captureJpeg(
                                    app, MainActivity.getActiveInstance(), DiagnosticsConfig.SCREENSHOT_MAX_WIDTH);
                    if (toAttach != null && toAttach.length > 0) {
                        ReportCollector.addScreenshot(report, toAttach);
                    }
                }
            } else {
                report = ReportCollector.build(app, "manual", reportNote, null, null, true, null);
                if (includeScreenshot) {
                    byte[] captured = ScreenshotCapturer.captureJpeg(
                            app, MainActivity.getActiveInstance(), DiagnosticsConfig.SCREENSHOT_MAX_WIDTH);
                    if (captured != null && captured.length > 0) {
                        ReportCollector.addScreenshot(report, captured);
                    }
                }
            }
        } catch (Throwable t) {
            report = ReportCollector.build(app, "manual", reportNote, null, null, true, null);
            if (includeScreenshot) {
                byte[] captured = ScreenshotCapturer.captureJpeg(
                        app, MainActivity.getActiveInstance(), DiagnosticsConfig.SCREENSHOT_MAX_WIDTH);
                if (captured != null && captured.length > 0) {
                    ReportCollector.addScreenshot(report, captured);
                }
            }
        }
        sPreviewReport = null;
        sPreviewShot = null;
        sPreviewNote = null;
        sPreviewAt = 0L;

        notifyStatus(app, "sending", "", report.optString("reportId", ""));
        ReportSender.submit(app, report, true, new ReportSender.Callback() {
            @Override
            public void onStatus(String state, String message, String reportId) {
                notifyStatus(app, state, message, reportId);
            }
        });
    }

    public static synchronized void setPreviewForSend(JSONObject report, byte[] shot, String note) {
        sPreviewReport = report;
        sPreviewShot = shot;
        sPreviewNote = note;
        sPreviewAt = System.currentTimeMillis();
    }

    public static void notifyStatus(final Context context, final String state, final String message, final String reportId) {
        try {
            JSONObject o = new JSONObject();
            o.put("state", state);
            o.put("message", message == null ? "" : message);
            o.put("reportId", reportId == null ? "" : reportId);
            o.put("at", System.currentTimeMillis());
            String js = "if (typeof window.onDiagnosticsStatus === 'function') { window.onDiagnosticsStatus("
                    + o.toString() + "); }";
            MainActivity act = MainActivity.getActiveInstance();
            if (act != null) act.evalWebViewJs(js);
        } catch (Throwable ignored) {}
    }
}
