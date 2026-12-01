/*
 * Titan Cockpit Launcher
 * Builds a sanitized technical report for the diagnostics feature.
 */
package com.dongfeng.shinecockpit.diagnostics;

import android.Manifest;
import android.app.ActivityManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.DropBoxManager;
import android.os.Process;
import android.os.StatFs;
import android.os.SystemClock;
import android.util.Base64;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Collects only the technical data needed to diagnose a launcher problem.
 * Personal data (file paths, music names, Bluetooth names, SSIDs, IPs,
 * identifiers) is stripped before the report leaves the device.
 */
public final class ReportCollector {
    private static final String TAG = "TitanDiagReport";
    private static final String PREF_SHINE_WAVE = "shine_wave_integrated_prefs";

    private static final Pattern PATH_STORAGE = Pattern.compile("(?i)/storage/[^\\s\"'<>\\],;]+");
    private static final Pattern PATH_MNT = Pattern.compile("(?i)/mnt/[^\\s\"'<>\\],;]+");
    private static final Pattern PATH_SDCARD = Pattern.compile("(?i)/sdcard/[^\\s\"'<>\\],;]+");
    private static final Pattern URI_CONTENT = Pattern.compile("(?i)content://[^\\s\"'<>]+");
    private static final Pattern URI_FILE = Pattern.compile("(?i)file://[^\\s\"'<>]+");
    private static final Pattern MAC = Pattern.compile("\\b([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}\\b");
    private static final Pattern IPV4 = Pattern.compile("\\b\\d{1,3}(\\.\\d{1,3}){3}\\b");
    private static final Pattern EMAIL = Pattern.compile("\\b[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}\\b");
    private static final Pattern SENSITIVE_KV = Pattern.compile(
            "(?i)\\b(ssid|bssid|deviceName|btName|title|artist|album)\\s*[:=]\\s*[^,}\\n\\r]+");

    private ReportCollector() {}

    public static JSONObject build(Context context,
                                   String type,
                                   String note,
                                   JSONObject extra,
                                   String preCapturedThreadDump,
                                   boolean includeSystemLogs,
                                   byte[] screenshotJpeg) {
        try {
            JSONObject report = new JSONObject();
            report.put("schema", 1);
            report.put("reportId", UUID.randomUUID().toString());
            report.put("deviceId", getDeviceId(context));
            report.put("type", type == null ? "manual" : type);
            report.put("createdAt", iso8601());
            report.put("note", sanitize(note, DiagnosticsConfig.MAX_NOTE_CHARS));

            report.put("app", buildApp(context));
            report.put("device", buildDevice(context));
            report.put("resources", buildResources(context));
            report.put("state", buildAppState(context));

            JSONArray events = new JSONArray();
            for (String line : DiagnosticsLog.snapshot()) {
                events.put(sanitize(line, DiagnosticsConfig.MAX_EVENT_LINE));
            }
            report.put("events", events);

            String dump = preCapturedThreadDump;
            if (dump == null || dump.isEmpty()) dump = captureThreadDump();
            report.put("threadDump", sanitize(dump, DiagnosticsConfig.MAX_THREAD_DUMP_CHARS));

            if (includeSystemLogs) {
                String logcat = readLogcat(context);
                if (logcat != null && !logcat.isEmpty()) {
                    report.put("logcat", sanitize(logcat, DiagnosticsConfig.MAX_LOGCAT_CHARS));
                }
                String systemLogs = readDropBox(context);
                if (systemLogs != null && !systemLogs.isEmpty()) {
                    report.put("systemLogs", sanitize(systemLogs, DiagnosticsConfig.MAX_SYSTEM_LOG_CHARS));
                }
            }

            if (extra != null) {
                report.put("event", extra);
            }

            addScreenshot(report, screenshotJpeg);
            return report;
        } catch (Throwable t) {
            Log.e(TAG, "Failed to build report: " + t.getMessage(), t);
            try {
                JSONObject fallback = new JSONObject();
                fallback.put("schema", 1);
                fallback.put("reportId", UUID.randomUUID().toString());
                fallback.put("type", type == null ? "manual" : type);
                fallback.put("createdAt", iso8601());
                fallback.put("note", sanitize(note, DiagnosticsConfig.MAX_NOTE_CHARS));
                fallback.put("buildError", String.valueOf(t.getMessage()));
                fallback.put("events", new JSONArray(DiagnosticsLog.snapshot()));
                addScreenshot(fallback, screenshotJpeg);
                return fallback;
            } catch (Throwable ignored) {
                return new JSONObject();
            }
        }
    }

    private static JSONObject buildApp(Context context) throws Exception {
        JSONObject app = new JSONObject();
        PackageInfo pi = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
        app.put("package", context.getPackageName());
        app.put("versionName", pi.versionName == null ? "" : pi.versionName);
        app.put("versionCode", pi.versionCode);
        return app;
    }

    private static JSONObject buildDevice(Context context) throws Exception {
        JSONObject device = new JSONObject();
        device.put("manufacturer", Build.MANUFACTURER == null ? "" : Build.MANUFACTURER);
        device.put("model", Build.MODEL == null ? "" : Build.MODEL);
        device.put("device", Build.DEVICE == null ? "" : Build.DEVICE);
        device.put("product", Build.PRODUCT == null ? "" : Build.PRODUCT);
        device.put("android", Build.VERSION.RELEASE == null ? "" : Build.VERSION.RELEASE);
        device.put("sdk", Build.VERSION.SDK_INT);
        JSONArray abis = new JSONArray();
        if (Build.SUPPORTED_ABIS != null) {
            for (String abi : Build.SUPPORTED_ABIS) abis.put(abi);
        }
        device.put("abis", abis);
        device.put("fingerprint", Build.FINGERPRINT == null ? "" : Build.FINGERPRINT);
        device.put("buildId", Build.ID == null ? "" : Build.ID);
        device.put("type", Build.TYPE == null ? "" : Build.TYPE);
        device.put("tags", Build.TAGS == null ? "" : Build.TAGS);
        device.put("locale", Locale.getDefault().toString());
        device.put("timezone", TimeZone.getDefault().getID());
        device.put("uptimeMs", SystemClock.elapsedRealtime());

        try {
            android.util.DisplayMetrics dm = context.getResources().getDisplayMetrics();
            device.put("screen", dm.widthPixels + "x" + dm.heightPixels + "@" + dm.densityDpi);
        } catch (Throwable ignored) {}
        return device;
    }

    private static JSONObject buildResources(Context context) throws Exception {
        JSONObject res = new JSONObject();

        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                res.put("memAvailMB", mi.availMem / (1024L * 1024L));
                res.put("memTotalMB", mi.totalMem / (1024L * 1024L));
                res.put("memThresholdMB", mi.threshold / (1024L * 1024L));
                res.put("lowMemory", mi.lowMemory);
            }
        } catch (Throwable ignored) {}

        try {
            StatFs stat = new StatFs(context.getFilesDir().getAbsolutePath());
            res.put("storageFreeMB", (stat.getAvailableBlocksLong() * stat.getBlockSizeLong()) / (1024L * 1024L));
            res.put("storageTotalMB", (stat.getBlockCountLong() * stat.getBlockSizeLong()) / (1024L * 1024L));
        } catch (Throwable ignored) {}

        try {
            Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (battery != null) {
                int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                if (level >= 0 && scale > 0) {
                    res.put("batteryPct", (level * 100) / scale);
                }
                res.put("batteryStatus", battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1));
                res.put("batteryPlugged", battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1));
            }
        } catch (Throwable ignored) {}

        try {
            android.net.ConnectivityManager cm =
                    (android.net.ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            android.net.NetworkInfo ni = cm != null ? cm.getActiveNetworkInfo() : null;
            res.put("network", ni != null && ni.isConnected() ? String.valueOf(ni.getTypeName()) : "none");
            res.put("networkMetered", cm != null && cm.isActiveNetworkMetered());
        } catch (Throwable ignored) {}

        return res;
    }

    private static JSONObject buildAppState(Context context) throws Exception {
        JSONObject state = new JSONObject();
        SharedPreferences prefs = context.getSharedPreferences(PREF_SHINE_WAVE, Context.MODE_PRIVATE);
        state.put("source", prefs.getString("selected_source", "UNKNOWN"));
        state.put("radioType", prefs.getString("radio_type", "FM"));
        state.put("radioTunerBand", prefs.getInt("radio_tuner_band_v2", -1));
        state.put("radioFmFreqKhz", prefs.getInt("radio_fm_freq_khz", -1));
        state.put("radioLastFmFreqKhz", prefs.getInt("radio_last_fm_freq_khz", -1));
        state.put("radioLastAmFreqKhz", prefs.getInt("radio_last_am_freq_khz", -1));

        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            state.put("bluetoothEnabled", adapter != null && adapter.isEnabled());
            boolean connected = false;
            if (adapter != null) {
                connected = adapter.getProfileConnectionState(BluetoothProfile.A2DP)
                        == BluetoothProfile.STATE_CONNECTED;
            }
            state.put("bluetoothAudioConnected", connected);
        } catch (Throwable ignored) {}

        state.put("foreground", isLauncherForeground());
        return state;
    }

    private static boolean isLauncherForeground() {
        try {
            Class<?> main = Class.forName("com.dongfeng.shinecockpit.MainActivity");
            java.lang.reflect.Method m = main.getMethod("isUiForeground");
            Object value = m.invoke(null);
            return value instanceof Boolean && (Boolean) value;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Full Java thread dump of this process. Safe to call from a background thread. */
    public static String captureThreadDump() {
        StringBuilder sb = new StringBuilder(64 * 1024);
        try {
            Map<Thread, StackTraceElement[]> traces = Thread.getAllStackTraces();
            List<Thread> threads = new ArrayList<>(traces.keySet());
            Collections.sort(threads, new Comparator<Thread>() {
                @Override
                public int compare(Thread a, Thread b) {
                    String na = a != null ? a.getName() : "";
                    String nb = b != null ? b.getName() : "";
                    return na.compareTo(nb);
                }
            });
            for (Thread thread : threads) {
                if (thread == null) continue;
                sb.append('"').append(thread.getName()).append('"')
                        .append(" id=").append(thread.getId())
                        .append(" state=").append(thread.getState());
                if (thread.isDaemon()) sb.append(" daemon");
                sb.append('\n');
                StackTraceElement[] stack = traces.get(thread);
                if (stack != null) {
                    for (StackTraceElement element : stack) {
                        sb.append("    at ").append(element).append('\n');
                    }
                }
                sb.append('\n');
                if (sb.length() >= DiagnosticsConfig.MAX_THREAD_DUMP_CHARS) {
                    sb.append("...<thread dump truncated>\n");
                    break;
                }
            }
        } catch (Throwable t) {
            sb.append("thread dump failed: ").append(t).append('\n');
        }
        return sb.toString();
    }

    /** Short fingerprint of the main thread stack, used to avoid duplicate reports. */
    public static String mainThreadSignature() {
        try {
            for (Map.Entry<Thread, StackTraceElement[]> entry : Thread.getAllStackTraces().entrySet()) {
                Thread thread = entry.getKey();
                if (thread == null || !"main".equals(thread.getName())) continue;
                StringBuilder sb = new StringBuilder();
                StackTraceElement[] stack = entry.getValue();
                int limit = stack == null ? 0 : Math.min(stack.length, 14);
                for (int i = 0; i < limit; i++) {
                    sb.append(stack[i]).append('\n');
                }
                return md5(sb.toString());
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private static String readLogcat(Context context) {
        if (!hasReadLogs(context)) return "";
        java.lang.Process process = null;
        BufferedReader reader = null;
        try {
            process = Runtime.getRuntime().exec(new String[]{
                    "logcat", "-d", "-t", "800", "-v", "threadtime"});
            reader = new BufferedReader(new InputStreamReader(process.getInputStream(), "UTF-8"));
            String pkg = context.getPackageName();
            StringBuilder sb = new StringBuilder(32 * 1024);
            String line;
            int kept = 0;
            int scanned = 0;
            while ((line = reader.readLine()) != null && scanned < 4000) {
                scanned++;
                if (!isRelevantLogLine(line, pkg)) continue;
                sb.append(line).append('\n');
                kept++;
                if (kept >= DiagnosticsConfig.MAX_LOGCAT_LINES
                        || sb.length() >= DiagnosticsConfig.MAX_LOGCAT_CHARS) {
                    break;
                }
            }
            return sb.toString();
        } catch (Throwable t) {
            Log.w(TAG, "logcat read failed: " + t.getMessage());
            return "";
        } finally {
            try {
                if (reader != null) reader.close();
            } catch (Throwable ignored) {}
            if (process != null) {
                try {
                    process.destroy();
                } catch (Throwable ignored) {}
            }
        }
    }

    private static boolean isRelevantLogLine(String line, String pkg) {
        if (line == null || line.isEmpty()) return false;
        if (line.contains("metachanged") || line.contains("TRACK_EVENT")) return false;
        if (line.contains(pkg)) return true;
        if (line.contains("QGAudioPolicyBridge")) return true;
        if (line.contains("TitanWatchdog")) return true;
        if (line.contains("DongfengCockpit")) return true;
        if (line.contains("TitanDiag")) return true;
        if (line.contains("ShineWave")) return true;
        if (line.contains("ANR in")) return true;
        if (line.contains("FATAL EXCEPTION")) return true;
        if (line.contains("am_anr")) return true;
        if (line.contains("am_crash")) return true;
        return false;
    }

    private static String readDropBox(Context context) {
        if (!hasReadLogs(context)) return "";
        try {
            DropBoxManager dbm = (DropBoxManager) context.getSystemService(Context.DROPBOX_SERVICE);
            if (dbm == null) return "";
            String pkg = context.getPackageName();
            String[] tags = new String[]{
                    "data_app_anr", "data_app_crash",
                    "system_app_anr", "system_app_crash"
            };
            long since = System.currentTimeMillis() - 24L * 60L * 60L * 1000L;
            StringBuilder sb = new StringBuilder();
            for (String tag : tags) {
                if (sb.length() >= DiagnosticsConfig.MAX_SYSTEM_LOG_CHARS) break;
                int found = 0;
                DropBoxManager.Entry entry = null;
                try {
                    entry = dbm.getNextEntry(tag, since);
                    int guard = 0;
                    while (entry != null && found < 3 && guard < 60
                            && sb.length() < DiagnosticsConfig.MAX_SYSTEM_LOG_CHARS) {
                        guard++;
                        long time = entry.getTimeMillis();
                        String text = entry.getText(40000);
                        if (text != null && text.contains(pkg)) {
                            sb.append("===== ").append(tag).append(" @ ").append(time).append(" =====\n");
                            sb.append(text).append('\n');
                            found++;
                        }
                        try {
                            entry.close();
                        } catch (Throwable ignored) {}
                        entry = null;
                        entry = dbm.getNextEntry(tag, time + 1L);
                    }
                } catch (Throwable ignored) {
                    if (entry != null) {
                        try {
                            entry.close();
                        } catch (Throwable ignoredClose) {}
                    }
                }
            }
            return sb.toString();
        } catch (Throwable t) {
            Log.w(TAG, "dropbox read failed: " + t.getMessage());
            return "";
        }
    }

    public static boolean hasReadLogs(Context context) {
        try {
            return context.checkPermission(
                    Manifest.permission.READ_LOGS, Process.myPid(), Process.myUid())
                    == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static String getDeviceId(Context context) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(
                    DiagnosticsConfig.PREFS, Context.MODE_PRIVATE);
            String id = prefs.getString(DiagnosticsConfig.PREF_DEVICE_ID, "");
            if (id == null || id.length() < 8) {
                id = UUID.randomUUID().toString();
                prefs.edit().putString(DiagnosticsConfig.PREF_DEVICE_ID, id).apply();
            }
            return id;
        } catch (Throwable t) {
            return "unknown";
        }
    }

    public static JSONObject copyForSend(JSONObject source) {
        try {
            return source == null ? new JSONObject() : new JSONObject(source.toString());
        } catch (Throwable t) {
            return new JSONObject();
        }
    }

    public static void addScreenshot(JSONObject report, byte[] screenshotJpeg) {
        if (report == null || screenshotJpeg == null || screenshotJpeg.length == 0) return;
        try {
            JSONArray shots = report.optJSONArray("screenshots");
            if (shots == null) shots = new JSONArray();
            if (shots.length() >= DiagnosticsConfig.MAX_SCREENSHOTS) return;
            JSONObject shot = new JSONObject();
            shot.put("name", "screen" + (shots.length() + 1) + ".jpg");
            shot.put("mime", "image/jpeg");
            shot.put("data", Base64.encodeToString(screenshotJpeg, Base64.NO_WRAP));
            shots.put(shot);
            report.put("screenshots", shots);
        } catch (Throwable ignored) {}
    }

    public static String captureStackTrace(Throwable throwable) {
        try {
            java.io.StringWriter sw = new java.io.StringWriter();
            java.io.PrintWriter pw = new java.io.PrintWriter(sw);
            throwable.printStackTrace(pw);
            pw.flush();
            return sw.toString();
        } catch (Throwable t) {
            return String.valueOf(throwable);
        }
    }

    public static String sanitize(String input, int maxChars) {
        if (input == null) return "";
        String out = input;
        try {
            out = PATH_STORAGE.matcher(out).replaceAll("<path>");
            out = PATH_MNT.matcher(out).replaceAll("<path>");
            out = PATH_SDCARD.matcher(out).replaceAll("<path>");
            out = URI_CONTENT.matcher(out).replaceAll("<uri>");
            out = URI_FILE.matcher(out).replaceAll("<uri>");
            out = MAC.matcher(out).replaceAll("<mac>");
            out = IPV4.matcher(out).replaceAll("<ip>");
            out = EMAIL.matcher(out).replaceAll("<email>");
            out = SENSITIVE_KV.matcher(out).replaceAll("$1=<redacted>");
        } catch (Throwable ignored) {}
        if (maxChars > 0 && out.length() > maxChars) {
            out = out.substring(0, maxChars) + "\n...<truncated>";
        }
        return out;
    }

    public static String iso8601() {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US);
        return fmt.format(new Date());
    }

    private static String md5(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            byte[] bytes = digest.digest(value.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format(Locale.US, "%02x", b));
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }
}
