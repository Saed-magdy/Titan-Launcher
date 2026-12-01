/*
 * Titan Cockpit Launcher
 * Small in-memory event log used by the crash/freeze reporter.
 */
package com.dongfeng.shinecockpit.diagnostics;

import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Keeps the last few hundred important launcher events (source switches,
 * audio routing, radio tuning, errors). It is deliberately in memory only:
 * the reporter reads it from a background thread at the moment of a freeze
 * or crash, so no disk I/O is added to the UI thread.
 */
public final class DiagnosticsLog {
    private static final String TAG = "TitanDiag";
    private static final ArrayDeque<String> EVENTS = new ArrayDeque<>();
    private static final SimpleDateFormat TIME = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);

    private DiagnosticsLog() {}

    public static void log(String category, String message) {
        try {
            String line;
            synchronized (EVENTS) {
                line = TIME.format(new Date()) + " [" + safe(category) + "] " + safe(message);
                EVENTS.addLast(line);
                while (EVENTS.size() > DiagnosticsConfig.MAX_EVENTS) {
                    EVENTS.removeFirst();
                }
            }
            Log.d(TAG, line);
        } catch (Throwable ignored) {}
    }

    public static List<String> snapshot() {
        synchronized (EVENTS) {
            return new ArrayList<>(EVENTS);
        }
    }

    public static String snapshotText() {
        StringBuilder sb = new StringBuilder();
        for (String line : snapshot()) {
            sb.append(line).append('\n');
        }
        return sb.toString();
    }

    private static String safe(String value) {
        if (value == null) return "";
        String v = value.replace('\n', ' ').replace('\r', ' ').trim();
        if (v.length() > DiagnosticsConfig.MAX_EVENT_LINE) {
            v = v.substring(0, DiagnosticsConfig.MAX_EVENT_LINE) + "...";
        }
        return v;
    }
}
