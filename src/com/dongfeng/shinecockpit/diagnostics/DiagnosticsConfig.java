/*
 * Titan Cockpit Launcher
 * Diagnostics and error reporting configuration.
 */
package com.dongfeng.shinecockpit.diagnostics;

/**
 * Central configuration for the optional diagnostics feature.
 *
 * The endpoint is a Google Apps Script Web App deployed by the developer.
 * It must never contain an email password: the script runs inside the
 * developer's Google account and sends the mail from there.
 */
public final class DiagnosticsConfig {
    /**
     * Web App URL and shared token injected at build time into generated
     * DiagnosticsSecrets.java from private build.local.ps1 / env vars so live
     * credentials are never committed to public source control.
     */
    public static final String ENDPOINT_URL = DiagnosticsSecrets.ENDPOINT_URL;
    public static final String ENDPOINT_TOKEN = DiagnosticsSecrets.ENDPOINT_TOKEN;

    public static final String PREFS = "TitanDiagnostics";
    public static final String PREF_AUTO_REPORTS = "auto_reports";
    public static final String PREF_AUTO_SCREENSHOTS = "auto_screenshots";
    public static final String PREF_DEVICE_ID = "device_id";
    public static final String PREF_NOTICE_SEEN = "notice_seen";
    public static final String PREF_LAST_STATUS = "last_status";
    public static final String PREF_LAST_STATUS_AT = "last_status_at";
    public static final String PREF_FREEZE_TIMES = "freeze_times";
    public static final String PREF_LAST_FREEZE_HASH = "last_freeze_hash";
    public static final String PREF_LAST_FREEZE_HASH_AT = "last_freeze_hash_at";
    public static final String PREF_LAST_PREVIEW_AT = "last_preview_at";

    public static final String PREF_SHINE_WAVE = "shine_wave_integrated_prefs";

    public static final int MAX_EVENTS = 300;
    public static final int MAX_EVENT_LINE = 220;

    /** Main thread unresponsive for this long while the launcher is on screen. */
    public static final long FREEZE_THRESHOLD_MS = 8000L;
    /** Do not watch for freezes during the first seconds after process start. */
    public static final long FREEZE_GRACE_MS = 25000L;
    /** Minimum quiet time between two automatic freeze reports. */
    public static final long FREEZE_COOLDOWN_MS = 10L * 60L * 1000L;
    public static final int MAX_FREEZE_REPORTS_PER_DAY = 3;
    /** Same main-thread stack is not reported twice inside this window. */
    public static final long FREEZE_DEDUPE_WINDOW_MS = 60L * 60L * 1000L;

    public static final long SECOND_SCREENSHOT_DELAY_MS = 3000L;
    public static final int SCREENSHOT_MAX_WIDTH = 720;
    public static final int SCREENSHOT_QUALITY = 65;
    public static final int MAX_SCREENSHOTS = 2;

    public static final int MAX_PENDING_REPORTS = 5;
    /** Reports larger than this are trimmed before sending. */
    public static final int MAX_REPORT_BYTES = 2500000;

    public static final int MAX_LOGCAT_LINES = 400;
    public static final int MAX_LOGCAT_CHARS = 90000;
    public static final int MAX_SYSTEM_LOG_CHARS = 120000;
    public static final int MAX_THREAD_DUMP_CHARS = 220000;
    public static final int MAX_NOTE_CHARS = 1500;

    public static final int HTTP_CONNECT_TIMEOUT_MS = 15000;
    public static final int HTTP_READ_TIMEOUT_MS = 20000;

    public static final String PENDING_DIR = "diagnostics/pending";

    private DiagnosticsConfig() {}
}
