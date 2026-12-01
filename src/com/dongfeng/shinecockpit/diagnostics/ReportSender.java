/*
 * Titan Cockpit Launcher
 * Sends diagnostics reports over HTTPS and keeps an offline queue.
 */
package com.dongfeng.shinecockpit.diagnostics;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Posts a JSON report to the Apps Script endpoint. Reports are written to a
 * small queue first, so a crash report survives the process dying and an
 * offline car retries when the network comes back.
 */
public final class ReportSender {
    private static final String TAG = "TitanDiagSend";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final int MAX_PENDING_FILE_BYTES = 4 * 1024 * 1024;

    public interface Callback {
        void onStatus(String state, String message, String reportId);
    }

    private static final class PostResult {
        final int httpCode;
        final boolean ok;
        final boolean permanentFailure;
        final String detail;

        PostResult(int httpCode, boolean ok, boolean permanentFailure, String detail) {
            this.httpCode = httpCode;
            this.ok = ok;
            this.permanentFailure = permanentFailure;
            this.detail = detail;
        }
    }

    private ReportSender() {}

    public static void submit(final Context context,
                              final JSONObject report,
                              final boolean queueOnFailure,
                              final Callback callback) {
        final Context app = context.getApplicationContext();
        if (report == null) {
            if (callback != null) callback.onStatus("error", "empty_report", "");
            return;
        }
        final String reportId = report.optString("reportId", "");
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                String state;
                String message;
                try {
                    if (!isConfigured()) {
                        if (queueOnFailure) queueNow(app, report);
                        state = "not_configured";
                        message = "endpoint_not_configured";
                    } else if (!isOnline(app)) {
                        if (queueOnFailure) queueNow(app, report);
                        state = "queued";
                        message = "offline";
                    } else {
                        PostResult res = post(report);
                        if (res.ok) {
                            state = "sent";
                            message = res.detail;
                        } else if (res.permanentFailure) {
                            state = "error";
                            message = res.detail;
                        } else {
                            if (queueOnFailure) queueNow(app, report);
                            state = queueOnFailure ? "queued" : "error";
                            message = res.detail;
                        }
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "Report send failed: " + t.getMessage());
                    if (queueOnFailure) {
                        try {
                            queueNow(app, report);
                        } catch (Throwable ignored) {}
                    }
                    state = queueOnFailure ? "queued" : "error";
                    message = t.getClass().getSimpleName();
                }
                rememberStatus(app, state, message);
                DiagnosticsLog.log("report", state + " " + message + " id=" + reportId);
                if (callback != null) callback.onStatus(state, message, reportId);
            }
        });
    }

    /** Blocking queue write, used by the crash handler before the process exits. */
    public static void queueNow(Context context, JSONObject report) {
        try {
            File dir = pendingDir(context);
            if (dir == null) return;
            prunePending(dir);
            long stamp = System.currentTimeMillis();
            String id = report.optString("reportId", String.valueOf(stamp));
            File file = new File(dir, stamp + "_" + safeFileId(id) + ".json");
            FileOutputStream out = new FileOutputStream(file);
            try {
                out.write(report.toString().getBytes("UTF-8"));
                out.flush();
                out.getFD().sync();
            } finally {
                out.close();
            }
        } catch (Throwable t) {
            Log.w(TAG, "Could not queue report: " + t.getMessage());
        }
    }

    public static void flushPending(final Context context) {
        final Context app = context.getApplicationContext();
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!isConfigured() || !isOnline(app)) return;
                    File dir = pendingDir(app);
                    if (dir == null) return;
                    File[] files = dir.listFiles();
                    if (files == null || files.length == 0) return;
                    List<File> queue = new ArrayList<>(Arrays.asList(files));
                    java.util.Collections.sort(queue, new Comparator<File>() {
                        @Override
                        public int compare(File a, File b) {
                            return a.getName().compareTo(b.getName());
                        }
                    });
                    for (File file : queue) {
                        if (!file.isFile()) continue;
                        JSONObject report = readFile(file);
                        if (report == null) {
                            file.delete();
                            continue;
                        }
                        PostResult res;
                        try {
                            res = post(report);
                        } catch (Throwable t) {
                            break; // still offline / server unavailable
                        }
                        if (res.ok) {
                            file.delete();
                            DiagnosticsLog.log("report", "pending sent id="
                                    + report.optString("reportId", ""));
                        } else if (res.permanentFailure) {
                            // Rejected permanently: do not retry forever.
                            file.delete();
                            DiagnosticsLog.log("report", "pending dropped " + res.detail);
                        } else {
                            // Retryable failure (rate_limited, lock_timeout, quota_exceeded, 5xx).
                            DiagnosticsLog.log("report", "pending deferred " + res.detail);
                            break;
                        }
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "Pending flush failed: " + t.getMessage());
                }
            }
        });
    }

    public static int pendingCount(Context context) {
        try {
            File dir = pendingDir(context);
            if (dir == null) return 0;
            File[] files = dir.listFiles();
            return files == null ? 0 : files.length;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static PostResult post(JSONObject report) throws Exception {
        JSONObject body = new JSONObject(report.toString());
        body.put("token", DiagnosticsConfig.ENDPOINT_TOKEN);
        String json = body.toString();
        if (json.length() > DiagnosticsConfig.MAX_REPORT_BYTES) {
            json = trimReport(body);
        }

        HttpURLConnection connection = null;
        try {
            URL url = new URL(DiagnosticsConfig.ENDPOINT_URL);
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(DiagnosticsConfig.HTTP_CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(DiagnosticsConfig.HTTP_READ_TIMEOUT_MS);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/json");
            byte[] bytes = json.getBytes("UTF-8");
            OutputStream out = connection.getOutputStream();
            try {
                out.write(bytes);
                out.flush();
            } finally {
                out.close();
            }
            int code = connection.getResponseCode();
            String respText = "";
            try {
                InputStream in = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
                if (in != null) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(in, "UTF-8"));
                    try {
                        StringBuilder sb = new StringBuilder();
                        String line;
                        while ((line = reader.readLine()) != null && sb.length() < 4096) {
                            sb.append(line);
                        }
                        respText = sb.toString().trim();
                        Log.i(TAG, "Endpoint response " + code + ": " + respText);
                    } finally {
                        reader.close();
                    }
                }
            } catch (Throwable ignored) {}

            if (code >= 200 && code < 300) {
                // Google Apps Script always returns HTTP 200 even on logical errors
                // such as {"ok":false,"error":"rate_limited"|"lock_timeout"|"unauthorized"}.
                if (respText.startsWith("{")) {
                    try {
                        JSONObject respJson = new JSONObject(respText);
                        boolean ok = respJson.optBoolean("ok", false);
                        String err = respJson.optString("error", "");
                        if (ok) {
                            return new PostResult(code, true, false, "http_" + code);
                        }
                        boolean permanent = "unauthorized".equals(err) || "bad_request".equals(err);
                        return new PostResult(code, false, permanent,
                                err.isEmpty() ? ("server_rejected_" + code) : err);
                    } catch (Throwable parseErr) {
                        return new PostResult(code, false, false, "invalid_json_response");
                    }
                }
                return new PostResult(code, false, false, "non_json_response_" + code);
            }

            boolean permanent = (code >= 400 && code < 500 && code != 429);
            return new PostResult(code, false, permanent, "http_" + code);
        } finally {
            if (connection != null) {
                try {
                    connection.disconnect();
                } catch (Throwable ignored) {}
            }
        }
    }

    private static String trimReport(JSONObject report) throws Exception {
        report.remove("screenshots");
        String json = report.toString();
        if (json.length() > DiagnosticsConfig.MAX_REPORT_BYTES) {
            report.remove("logcat");
            report.remove("systemLogs");
            json = report.toString();
        }
        if (json.length() > DiagnosticsConfig.MAX_REPORT_BYTES) {
            String dump = report.optString("threadDump", "");
            if (dump.length() > 60000) dump = dump.substring(0, 60000) + "\n...<truncated>";
            report.put("threadDump", dump);
            json = report.toString();
        }
        return json;
    }

    private static boolean isConfigured() {
        return DiagnosticsConfig.ENDPOINT_URL != null
                && DiagnosticsConfig.ENDPOINT_URL.startsWith("https://")
                && DiagnosticsConfig.ENDPOINT_URL.length() > 20;
    }

    public static boolean isOnline(Context context) {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(
                    Context.CONNECTIVITY_SERVICE);
            NetworkInfo info = cm != null ? cm.getActiveNetworkInfo() : null;
            return info != null && info.isConnected();
        } catch (Throwable t) {
            return false;
        }
    }

    private static File pendingDir(Context context) {
        try {
            File dir = new File(context.getFilesDir(), DiagnosticsConfig.PENDING_DIR);
            if (!dir.exists() && !dir.mkdirs()) return null;
            return dir;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void prunePending(File dir) {
        try {
            File[] files = dir.listFiles();
            if (files == null || files.length < DiagnosticsConfig.MAX_PENDING_REPORTS) return;
            List<File> queue = new ArrayList<>(Arrays.asList(files));
            java.util.Collections.sort(queue, new Comparator<File>() {
                @Override
                public int compare(File a, File b) {
                    return a.getName().compareTo(b.getName());
                }
            });
            int toDelete = queue.size() - DiagnosticsConfig.MAX_PENDING_REPORTS + 1;
            for (int i = 0; i < toDelete && i < queue.size(); i++) {
                queue.get(i).delete();
            }
        } catch (Throwable ignored) {}
    }

    private static JSONObject readFile(File file) {
        FileInputStream in = null;
        try {
            long len = file.length();
            if (len <= 0 || len > MAX_PENDING_FILE_BYTES) return null;
            in = new FileInputStream(file);
            ByteArrayOutputStream out = new ByteArrayOutputStream((int) len);
            byte[] buf = new byte[8192];
            int n;
            int total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_PENDING_FILE_BYTES) return null;
                out.write(buf, 0, n);
            }
            if (total <= 0) return null;
            return new JSONObject(out.toString("UTF-8"));
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {}
            }
        }
    }

    private static void rememberStatus(Context context, String state, String message) {
        try {
            context.getSharedPreferences(DiagnosticsConfig.PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(DiagnosticsConfig.PREF_LAST_STATUS, state + "|" + message)
                    .putLong(DiagnosticsConfig.PREF_LAST_STATUS_AT, System.currentTimeMillis())
                    .apply();
        } catch (Throwable ignored) {}
    }

    private static String safeFileId(String id) {
        if (id == null) return "report";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < id.length() && sb.length() < 40; i++) {
            char c = id.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '-') {
                sb.append(c);
            }
        }
        return sb.length() == 0 ? "report" : sb.toString();
    }
}
