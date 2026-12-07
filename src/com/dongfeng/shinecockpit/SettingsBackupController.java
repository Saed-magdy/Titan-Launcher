/*
 * Titan Cockpit Launcher
 * Created by Dr. Saed
 */
package com.dongfeng.shinecockpit;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Environment;
import android.util.Log;

import com.dongfeng.shinecockpit.diagnostics.DiagnosticsManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Coordinates launcher settings backup/restore (SAF picker or Download fallback)
 * and extra persistent state (radio presets, diagnostics flags, RAM exclusions, widget pages).
 */
public final class SettingsBackupController {
    private static final String TAG = "TitanBackup";

    public static final int REQ_SETTINGS_BACKUP = 7301;
    public static final int REQ_SETTINGS_RESTORE = 7302;
    public static final int MAX_BYTES = 256 * 1024;
    private static final String FALLBACK_NAME = "titan-launcher-settings.json";

    public interface Callback {
        void onBackupResult(boolean ok, String where);
        void onRestoreFile(String text);
    }

    private String mPendingBackupJson;

    public void startBackup(final Activity activity, final String json, final Callback cb) {
        if (activity == null || json == null) return;
        mPendingBackupJson = json;
        String name = "titan-launcher-settings-"
                + new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()) + ".json";
        try {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE, name);
            if (i.resolveActivity(activity.getPackageManager()) != null) {
                activity.startActivityForResult(i, REQ_SETTINGS_BACKUP);
                return;
            }
        } catch (Exception e) {
            Log.w(TAG, "No file picker for settings backup", e);
        }

        mPendingBackupJson = null;
        AppExecutors.get().ioExecutor().execute(new Runnable() {
            @Override
            public void run() {
                File f = new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS), FALLBACK_NAME);
                boolean ok = false;
                try (OutputStream out = new FileOutputStream(f)) {
                    out.write(json.getBytes("UTF-8"));
                    ok = true;
                } catch (Exception e) {
                    Log.e(TAG, "Settings backup to Download failed", e);
                }
                if (cb != null) {
                    cb.onBackupResult(ok, ok ? "Download/" + FALLBACK_NAME : "");
                }
            }
        });
    }

    public void startRestore(final Activity activity, final Callback cb) {
        if (activity == null) return;
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            if (i.resolveActivity(activity.getPackageManager()) != null) {
                activity.startActivityForResult(i, REQ_SETTINGS_RESTORE);
                return;
            }
        } catch (Exception e) {
            Log.w(TAG, "No file picker for settings restore", e);
        }

        AppExecutors.get().ioExecutor().execute(new Runnable() {
            @Override
            public void run() {
                File f = new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS), FALLBACK_NAME);
                String text = null;
                try (InputStream in = new FileInputStream(f)) {
                    text = readLimited(in);
                } catch (Exception e) {
                    Log.e(TAG, "No settings backup found in Download", e);
                }
                if (cb != null) cb.onRestoreFile(text);
            }
        });
    }

    public boolean onActivityResult(final Activity activity, int requestCode, int resultCode,
                                    final Intent data, final Callback cb) {
        if (requestCode == REQ_SETTINGS_BACKUP) {
            final String json = mPendingBackupJson;
            mPendingBackupJson = null;
            if (activity == null || resultCode != Activity.RESULT_OK
                    || data == null || data.getData() == null || json == null) {
                if (cb != null) cb.onBackupResult(false, "cancelled");
                return true;
            }
            final Context appCtx = activity.getApplicationContext();
            final Uri uri = data.getData();
            AppExecutors.get().ioExecutor().execute(new Runnable() {
                @Override
                public void run() {
                    boolean ok = false;
                    try (OutputStream out = appCtx.getContentResolver().openOutputStream(uri, "w")) {
                        if (out != null) {
                            out.write(json.getBytes("UTF-8"));
                            ok = true;
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "Settings backup failed", e);
                    }
                    if (cb != null) cb.onBackupResult(ok, "");
                }
            });
            return true;
        }
        if (requestCode == REQ_SETTINGS_RESTORE) {
            if (activity == null || resultCode != Activity.RESULT_OK
                    || data == null || data.getData() == null) {
                return true;
            }
            final Context appCtx = activity.getApplicationContext();
            final Uri uri = data.getData();
            AppExecutors.get().ioExecutor().execute(new Runnable() {
                @Override
                public void run() {
                    String content = null;
                    try (InputStream in = appCtx.getContentResolver().openInputStream(uri)) {
                        if (in != null) content = readLimited(in);
                    } catch (Exception e) {
                        Log.e(TAG, "Could not read settings backup", e);
                    }
                    if (cb != null) cb.onRestoreFile(content);
                }
            });
            return true;
        }
        return false;
    }

    private static String readLimited(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int n;
        while ((n = in.read(chunk)) > 0) {
            buf.write(chunk, 0, n);
            if (buf.size() > MAX_BYTES) return null;
        }
        return buf.toString("UTF-8");
    }

    public static String buildExtraBackupDataJson(Context ctx, WidgetPageManager widgetMgr) {
        JSONObject root = new JSONObject();
        if (ctx == null) return root.toString();
        try {
            SharedPreferences swPrefs = ctx.getSharedPreferences(
                    "shine_wave_integrated_prefs", Context.MODE_PRIVATE);
            JSONObject radio = new JSONObject();
            radio.put("favsFm", new JSONArray(swPrefs.getString("radio_favs_fm", "[]")));
            radio.put("favsAm", new JSONArray(swPrefs.getString("radio_favs_am", "[]")));
            radio.put("unfavsFm", new JSONArray(swPrefs.getString("radio_unfavs_fm", "[]")));
            radio.put("unfavsAm", new JSONArray(swPrefs.getString("radio_unfavs_am", "[]")));
            root.put("radio", radio);

            JSONObject diag = new JSONObject();
            diag.put("autoReports", DiagnosticsManager.isAutoReportsEnabled(ctx));
            diag.put("autoScreenshots", DiagnosticsManager.isAutoScreenshotsEnabled(ctx));
            root.put("diagnostics", diag);

            root.put("ramCleanExcluded", new JSONArray(
                    SystemControlHelper.getRamCleanExcludedJson(ctx)));
            if (widgetMgr != null) {
                String wp = widgetMgr.exportBackupJson();
                if (wp != null) root.put("widgetPages", new JSONObject(wp));
            }
        } catch (Throwable t) {
            Log.w(TAG, "buildExtraBackupDataJson error: " + t.getMessage());
        }
        return root.toString();
    }

    public static void restoreExtraBackupDataJson(Context ctx, WidgetPageManager widgetMgr, String json) {
        if (ctx == null || json == null || json.isEmpty()) return;
        try {
            JSONObject root = new JSONObject(json);
            JSONObject radio = root.optJSONObject("radio");
            if (radio != null) {
                SharedPreferences.Editor ed = ctx.getSharedPreferences(
                        "shine_wave_integrated_prefs", Context.MODE_PRIVATE).edit();
                if (radio.has("favsFm")) ed.putString("radio_favs_fm", radio.getJSONArray("favsFm").toString());
                if (radio.has("favsAm")) ed.putString("radio_favs_am", radio.getJSONArray("favsAm").toString());
                if (radio.has("unfavsFm")) ed.putString("radio_unfavs_fm", radio.getJSONArray("unfavsFm").toString());
                if (radio.has("unfavsAm")) ed.putString("radio_unfavs_am", radio.getJSONArray("unfavsAm").toString());
                ed.apply();
            }
            JSONObject diag = root.optJSONObject("diagnostics");
            if (diag != null) {
                if (diag.has("autoReports")) {
                    DiagnosticsManager.setAutoReportsEnabled(ctx, diag.optBoolean("autoReports", true));
                }
                if (diag.has("autoScreenshots")) {
                    DiagnosticsManager.setAutoScreenshotsEnabled(ctx, diag.optBoolean("autoScreenshots", true));
                }
            }
            if (root.has("ramCleanExcluded")) {
                SystemControlHelper.setRamCleanExcludedJson(
                        ctx, root.getJSONArray("ramCleanExcluded").toString());
            }
            if (root.has("widgetPages") && widgetMgr != null) {
                widgetMgr.importBackupJson(root.getJSONObject("widgetPages").toString());
            }
        } catch (Throwable t) {
            Log.w(TAG, "restoreExtraBackupDataJson error: " + t.getMessage());
        }
    }
}
