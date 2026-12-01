/*
 * Titan Cockpit Launcher
 * Best-effort capture of a crash into a diagnosable report.
 */
package com.dongfeng.shinecockpit.diagnostics;

import android.content.Context;
import android.util.Log;

import org.json.JSONObject;

/**
 * Crash capture: builds a lightweight report from the current thread dump,
 * stack trace and recent events, and queues it for delivery.
 * Must be fast: the launcher crash handler runs inside the uncaught
 * exception path, before the usual restart logic.
 */
public final class CrashReporter {
    private static final String TAG = "TitanDiagCrash";

    private CrashReporter() {}

    public static void capture(Context context, Throwable throwable) {
        if (context == null || throwable == null) return;
        final Context app = context.getApplicationContext();
        if (!DiagnosticsManager.isAutoReportsEnabled(app)) {
            return;
        }
        try {
            String stackTrace = ReportCollector.captureStackTrace(throwable);
            JSONObject extra = new JSONObject();
            extra.put("crashThread", Thread.currentThread().getName());
            extra.put("crashMessage", String.valueOf(throwable.getMessage() == null ? "null" : throwable.getMessage()));
            extra.put("stackTrace", stackTrace);

            JSONObject report = ReportCollector.build(
                    app, "crash", "", extra, ReportCollector.captureThreadDump(), false, null);
            ReportSender.queueNow(app, report);
        } catch (Throwable t) {
            Log.e(TAG, "Crash capture failed: " + t.getMessage());
        }
    }
}
