/*
 * Titan Cockpit Launcher
 * Created by Dr. Saed
 */
package com.dongfeng.shinecockpit;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.widget.Toast;

import com.dongfeng.shinecockpit.diagnostics.DiagnosticsManager;

import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.Locale;

/**
 * Full WebView JavaScript bridge registered as {@code window.AndroidBridge}.
 * Inherits all ShineWave media endpoints from {@link ShineWaveJsBridge} and handles
 * cockpit controls, CAN commands, connectivity, settings/backups, widgets, weather, and diagnostics.
 */
public final class CockpitJsBridge extends ShineWaveJsBridge {
    private static final String TAG = "DongfengCockpit";
    private static final String PREF_HUB = "ShineHubPrefs";
    private volatile long mLastBtPullMs = 0L;

    @JavascriptInterface
    public boolean isOverlayPermissionGranted() {
        MainActivity h = host();
        return h != null && h.mTelemetry != null && h.mTelemetry.isOverlayPermissionGranted();
    }

    @JavascriptInterface
    public void requestOverlayPermission() {
        MainActivity h = host();
        if (h == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return;
        }
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
            intent.setData(Uri.parse("package:" + h.getPackageName()));
            h.startActivity(intent);
        } catch (Exception ignored) {}
    }

    @JavascriptInterface
    public void openCamera360() {
        final MainActivity h = host();
        if (h == null) return;
        h.evalWebViewJs("if (typeof window.setCockpitPaused === 'function') { window.setCockpitPaused(true); }");
        Log.i(TAG, "openCamera360 requested from JS bridge");
        AppExecutors.get().ioExecutor().execute(new Runnable() {
            @Override
            public void run() {
                if (h.mCanBusClient != null) h.mCanBusClient.openCamera360();
            }
        });
    }

    @JavascriptInterface
    public boolean launchApp(final String keyOrPkg) {
        final MainActivity h = host();
        if (h == null) return false;
        Log.i(TAG, "launchApp requested: " + keyOrPkg);
        return h.mAppRepo.launchApp(h, keyOrPkg, new Runnable() {
            @Override
            public void run() {
                openCamera360();
            }
        });
    }

    @JavascriptInterface
    public String getInstalledAppsJson() {
        MainActivity h = host();
        if (h == null) return "[]";
        return h.mAppRepo.getInstalledAppsJson(h.getApplicationContext());
    }

    @JavascriptInterface
    public String getConnectivityStatusJson() {
        MainActivity h = host();
        if (h == null) return "{\"bluetooth\":false,\"wifi\":false,\"cellular\":false}";
        return h.mCachedConnectivityJson;
    }

    @JavascriptInterface
    public String getBluetoothDetailsJson() {
        MainActivity h = host();
        if (h == null) return "{\"enabled\":true,\"connected\":false,\"pairedDevices\":[]}";
        long now = System.currentTimeMillis();
        if ((now - mLastBtPullMs) >= 4000L) {
            mLastBtPullMs = now;
            h.refreshBluetoothDetailsAsync(true);
        }
        return h.mCachedBtDetailsJson;
    }

    @JavascriptInterface
    public boolean connectBluetoothDevice(final String address) {
        final MainActivity h = host();
        if (h == null) return false;
        boolean started = SystemControlHelper.connectBluetoothDevice(h, address);
        AppExecutors.get().postMainDelayed(new Runnable() {
            @Override
            public void run() {
                h.refreshAndPushConnectivityAsync();
                h.refreshBluetoothDetailsAsync(true);
            }
        }, 1500L);
        return started;
    }

    @JavascriptInterface
    public void openConnectivitySettings(final String type) {
        MainActivity h = host();
        if (h != null) SystemControlHelper.openConnectivitySettings(h, type);
    }

    @JavascriptInterface
    public void setWifiEnabled(final boolean enabled) {
        final MainActivity h = host();
        if (h == null) return;
        AppExecutors.get().postMain(new Runnable() {
            @Override
            public void run() {
                SystemControlHelper.setWifiEnabled(h.getApplicationContext(), enabled);
                AppExecutors.get().postMainDelayed(new Runnable() {
                    @Override public void run() { h.refreshAndPushConnectivityAsync(); }
                }, 600L);
            }
        });
    }

    @JavascriptInterface
    public void setBluetoothEnabled(final boolean enabled) {
        final MainActivity h = host();
        if (h == null) return;
        AppExecutors.get().postMain(new Runnable() {
            @Override
            public void run() {
                SystemControlHelper.setBluetoothEnabled(enabled);
                AppExecutors.get().postMainDelayed(new Runnable() {
                    @Override
                    public void run() {
                        h.refreshAndPushConnectivityAsync();
                        h.refreshBluetoothDetailsAsync(true);
                    }
                }, 600L);
            }
        });
    }

    @JavascriptInterface
    public String cleanMemory() {
        final MainActivity h = host();
        if (h == null) return "{\"ok\":false}";
        final Context appCtx = h.getApplicationContext();
        AppExecutors.get().ioExecutor().execute(new Runnable() {
            @Override
            public void run() {
                String res = SystemControlHelper.cleanMemory(appCtx);
                h.evalWebViewJs("if (typeof window.onCleanMemoryResult === 'function') { window.onCleanMemoryResult("
                        + (res != null ? res : "{\"ok\":false}") + "); }");
            }
        });
        return "{\"async\":true}";
    }

    @JavascriptInterface
    public void dispatchSystemNav(final String action) {
        if (action == null || action.isEmpty()) return;
        final MainActivity h = host();
        if (h == null) return;
        if ("recents".equalsIgnoreCase(action) || "tasks".equalsIgnoreCase(action)) {
            AppExecutors.get().ioExecutor().execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        Runtime.getRuntime().exec("input keyevent 187");
                    } catch (Exception ignored) {}
                }
            });
            return;
        }
        AppExecutors.get().postMain(new Runnable() {
            @Override
            public void run() {
                try {
                    if ("back".equalsIgnoreCase(action)) {
                        h.onBackPressed();
                    } else if ("home".equalsIgnoreCase(action)) {
                        Intent startMain = new Intent(Intent.ACTION_MAIN);
                        startMain.addCategory(Intent.CATEGORY_HOME);
                        startMain.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        h.startActivity(startMain);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "dispatchSystemNav error: " + action, e);
                }
            }
        });
    }

    @JavascriptInterface
    public void postCanCommand(final String command, final String dataJson) {
        final MainActivity h = host();
        if (h == null || h.mCanBusClient == null) return;
        Log.i(TAG, "postCanCommand: " + command + " data: " + dataJson);
        try {
            int value = 0;
            try {
                value = Integer.parseInt(dataJson.trim());
            } catch (Exception ignored) {
                try {
                    JSONObject obj = new JSONObject(dataJson);
                    if (obj.has("state")) value = obj.getInt("state");
                } catch (Exception ignored2) {}
            }

            final int fVal = value;
            AppExecutors.get().ioExecutor().execute(new Runnable() {
                @Override
                public void run() {
                    int result = h.mCanBusClient.dispatchCommand(command, fVal);
                    if ("TIRE_PRESSURE_RESET".equalsIgnoreCase(command) && h.mTelemetry != null) {
                        h.mTelemetry.resetTyreWarned();
                    }
                    final String message;
                    if (result == CanBusClient.COMMAND_REFUSED_MOVING) {
                        message = FluentTheme.t("trunk_refused_moving");
                    } else if (result == CanBusClient.COMMAND_REFUSED_SPEED_UNKNOWN) {
                        message = FluentTheme.t("trunk_refused_speed_unknown");
                    } else {
                        message = null;
                    }
                    if (message != null) {
                        AppExecutors.get().postMain(new Runnable() {
                            @Override
                            public void run() {
                                h.evalWebViewJs("if (typeof window.__onTrunkRefused === 'function') window.__onTrunkRefused();");
                                Toast.makeText(h.getApplicationContext(), message, Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Error handling CAN command", e);
        }
    }

    @JavascriptInterface
    public void saveSettings(final String settingsJson) {
        MainActivity h = host();
        if (h == null) return;
        try {
            h.getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE)
                    .edit()
                    .putString("user_settings", settingsJson)
                    .apply();
        } catch (Exception e) {
            Log.e(TAG, "Error saving settings", e);
        }
    }

    /**
     * Receives the Smart 360 tab values immediately (without waiting for the
     * debounced auto-save) and wakes the background automation service.
     */
    @JavascriptInterface
    public void setSmart360Settings(final String json) {
        MainActivity h = host();
        if (h == null || json == null) return;
        try {
            JSONObject o = new JSONObject(json);
            int openSpeed = Math.max(Smart360Service.MIN_SPEED,
                    Math.min(Smart360Service.MAX_SPEED,
                            o.optInt("openSpeed", Smart360Service.DEFAULT_OPEN_SPEED)));
            int closeSpeed = Math.max(Smart360Service.MIN_SPEED,
                    Math.min(Smart360Service.MAX_SPEED,
                            o.optInt("closeSpeed", Smart360Service.DEFAULT_CLOSE_SPEED)));
            h.getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(Smart360Service.KEY_OPEN_ENABLED, o.optBoolean("openEnabled", false))
                    .putInt(Smart360Service.KEY_OPEN_SPEED, openSpeed)
                    .putBoolean(Smart360Service.KEY_CLOSE_ENABLED, o.optBoolean("closeEnabled", false))
                    .putInt(Smart360Service.KEY_CLOSE_SPEED, closeSpeed)
                    .putBoolean(Smart360Service.KEY_KEEP_MUSIC, o.optBoolean("keepMusic", false))
                    .putBoolean(Smart360Service.KEY_STEERING_CAMERA, o.optBoolean("steeringCamera", false))
                    .apply();
            Log.i(TAG, "Smart 360 settings saved: open=" + o.optBoolean("openEnabled", false)
                    + " below=" + openSpeed + " close=" + o.optBoolean("closeEnabled", false)
                    + " above=" + closeSpeed + " keepMusic=" + o.optBoolean("keepMusic", false)
                    + " steering=" + o.optBoolean("steeringCamera", false));
            Smart360Service.start(h);
        } catch (Exception e) {
            Log.e(TAG, "Error saving Smart 360 settings", e);
        }
    }

    @JavascriptInterface
    public String getSmart360Settings() {
        MainActivity h = host();
        if (h == null) return "{}";
        try {
            android.content.SharedPreferences p =
                    h.getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE);
            JSONObject o = new JSONObject();
            o.put("openEnabled", p.getBoolean(Smart360Service.KEY_OPEN_ENABLED, false));
            o.put("openSpeed", p.getInt(Smart360Service.KEY_OPEN_SPEED, Smart360Service.DEFAULT_OPEN_SPEED));
            o.put("closeEnabled", p.getBoolean(Smart360Service.KEY_CLOSE_ENABLED, false));
            o.put("closeSpeed", p.getInt(Smart360Service.KEY_CLOSE_SPEED, Smart360Service.DEFAULT_CLOSE_SPEED));
            o.put("keepMusic", p.getBoolean(Smart360Service.KEY_KEEP_MUSIC, false));
            o.put("steeringCamera", p.getBoolean(Smart360Service.KEY_STEERING_CAMERA, false));
            return o.toString();
        } catch (Exception e) {
            Log.e(TAG, "Error reading Smart 360 settings", e);
            return "{}";
        }
    }

    @JavascriptInterface
    public void openFuelStationSearch(final String lang) {
        final MainActivity h = host();
        if (h == null || h.mTelemetry == null) return;
        final String safeLang = ("ar".equals(lang) || "ru".equals(lang)) ? lang : "en";
        AppExecutors.get().postMain(new Runnable() {
            @Override
            public void run() {
                h.mTelemetry.openFuelStationSearch(h, safeLang);
            }
        });
    }

    @JavascriptInterface
    public void muteFuelWarningForTrip() {
        MainActivity h = host();
        if (h != null && h.mTelemetry != null) h.mTelemetry.muteFuelWarningForTrip();
    }

    @JavascriptInterface
    public void previewSpeedAlert(final int limit, final boolean voice, final String lang) {
        final MainActivity h = host();
        if (h == null || h.mTelemetry == null) return;
        final int safeLimit = Math.max(SpeedAlertMonitor.MIN_LIMIT, Math.min(SpeedAlertMonitor.MAX_LIMIT, limit));
        final String safeLang = ("ar".equals(lang) || "ru".equals(lang)) ? lang : "en";
        AppExecutors.get().postMain(new Runnable() {
            @Override
            public void run() {
                h.mTelemetry.previewSpeedAlert(safeLimit, safeLang, voice, voice ? new FuelWarningVoice.ResultListener() {
                    @Override
                    public void onResult(boolean spoken) {
                        h.evalWebViewJs("if (typeof window.onFuelVoicePreviewResult === 'function') { window.onFuelVoicePreviewResult("
                                + spoken + "); }");
                    }
                } : null);
            }
        });
    }

    @JavascriptInterface
    public void dismissSpeedAlert() {
        MainActivity h = host();
        if (h != null && h.mTelemetry != null) h.mTelemetry.dismissSpeedAlert();
    }

    @JavascriptInterface
    public void previewTyreWarningVoice(final String lang) {
        final MainActivity h = host();
        if (h == null || h.mTelemetry == null) return;
        final String safeLang = ("ar".equals(lang) || "ru".equals(lang)) ? lang : "en";
        AppExecutors.get().postMain(new Runnable() {
            @Override
            public void run() {
                h.mTelemetry.previewTyreWarningVoice(TyreWarningMonitor.SYSTEM_BIT, safeLang, new FuelWarningVoice.ResultListener() {
                    @Override
                    public void onResult(boolean spoken) {
                        h.evalWebViewJs("if (typeof window.onFuelVoicePreviewResult === 'function') { window.onFuelVoicePreviewResult("
                                + spoken + "); }");
                    }
                });
            }
        });
    }

    @JavascriptInterface
    public void previewFuelWarningVoice(final boolean urgent, final int pct, final String lang) {
        final MainActivity h = host();
        if (h == null || h.mTelemetry == null) return;
        final int safePct = Math.max(0, Math.min(100, pct));
        final String safeLang = ("ar".equals(lang) || "ru".equals(lang)) ? lang : "en";
        AppExecutors.get().postMain(new Runnable() {
            @Override
            public void run() {
                h.mTelemetry.previewFuelWarningVoice(urgent, safePct, safeLang, new FuelWarningVoice.ResultListener() {
                    @Override
                    public void onResult(boolean spoken) {
                        h.evalWebViewJs("if (typeof window.onFuelVoicePreviewResult === 'function') { window.onFuelVoicePreviewResult("
                                + spoken + "); }");
                    }
                });
            }
        });
    }

    @JavascriptInterface
    public String getSettings() {
        MainActivity h = host();
        if (h == null) return "";
        try {
            return h.getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE).getString("user_settings", "");
        } catch (Exception e) {
            Log.e(TAG, "Error reading settings", e);
            return "";
        }
    }

    @JavascriptInterface
    public void setDefaultLauncher() {
        MainActivity h = host();
        if (h != null) SystemControlHelper.openDefaultLauncherSettings(h);
    }

    @JavascriptInterface
    public void backupSettings(final String backupJson) {
        if (backupJson == null || backupJson.length() > SettingsBackupController.MAX_BYTES) return;
        final MainActivity h = host();
        if (h == null) return;
        AppExecutors.get().postMain(new Runnable() {
            @Override
            public void run() {
                h.mBackupCtrl.startBackup(h, backupJson, h.mBackupCallback);
            }
        });
    }

    @JavascriptInterface
    public void restoreSettings() {
        final MainActivity h = host();
        if (h == null) return;
        AppExecutors.get().postMain(new Runnable() {
            @Override
            public void run() {
                h.mBackupCtrl.startRestore(h, h.mBackupCallback);
            }
        });
    }

    @JavascriptInterface
    public void setAutoBoot(final boolean enabled) {
        MainActivity h = host();
        if (h == null) return;
        try {
            h.getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean("auto_boot_enabled", enabled)
                    .apply();
        } catch (Exception e) {
            Log.e(TAG, "Error saving auto_boot_enabled", e);
        }
    }

    @JavascriptInterface
    public void fetchWeather(final double lat, final double lon) {
        if (!(lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180)) return;
        final MainActivity h = host();
        if (h == null) return;
        AppExecutors.get().networkExecutor().execute(new Runnable() {
            @Override
            public void run() {
                String url = String.format(Locale.US,
                        "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f"
                                + "&current=temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code,is_day"
                                + "&hourly=temperature_2m,precipitation_probability,weather_code,is_day"
                                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max"
                                + "&timezone=auto&forecast_days=5&forecast_hours=12", lat, lon);
                String body = MainActivity.weatherHttpGet(url);
                h.evalWebViewJs("if (typeof window.onWeatherData === 'function') { window.onWeatherData("
                        + (body == null ? "null" : JSONObject.quote(body)) + "); }");
            }
        });
    }

    @JavascriptInterface
    public void searchWeatherCity(final String name, final String lang) {
        if (name == null) return;
        final String q = name.trim();
        if (q.isEmpty() || q.length() > 60) return;
        final String l = ("ar".equals(lang) || "ru".equals(lang)) ? lang : "en";
        final MainActivity h = host();
        if (h == null) return;
        AppExecutors.get().networkExecutor().execute(new Runnable() {
            @Override
            public void run() {
                String body = null;
                try {
                    String url = "https://geocoding-api.open-meteo.com/v1/search?count=5&format=json&language=" + l
                            + "&name=" + URLEncoder.encode(q, "UTF-8");
                    body = MainActivity.weatherHttpGet(url);
                } catch (Exception ignored) {}
                h.evalWebViewJs("if (typeof window.onWeatherCities === 'function') { window.onWeatherCities("
                        + (body == null ? "null" : JSONObject.quote(body)) + "); }");
            }
        });
    }

    @JavascriptInterface
    public boolean isWatchdogEnabled() {
        MainActivity h = host();
        return h == null || LauncherWatchdog.isEnabled(h);
    }

    @JavascriptInterface
    public void setWatchdogEnabled(final boolean enabled) {
        MainActivity h = host();
        if (h != null) LauncherWatchdog.setEnabled(h, enabled);
    }

    @JavascriptInterface
    public String getClockSyncJson() {
        MainActivity h = host();
        return h == null ? "{}" : OfflineTimeKeeper.getClockSyncJson(h);
    }

    @JavascriptInterface
    public void setOfflineTimeGuard(final boolean enabled) {
        final MainActivity h = host();
        if (h != null) OfflineTimeKeeper.setEnabled(h, enabled, h.mClockSyncPushRunnable);
    }

    @JavascriptInterface
    public void setOfflineTimeZoneMode(final String mode) {
        final MainActivity h = host();
        if (h != null) OfflineTimeKeeper.setTimeZoneMode(h, mode, h.mClockSyncPushRunnable);
    }

    @JavascriptInterface
    public void checkForUpdates(final boolean silentIfUpToDate) {
        MainActivity h = host();
        if (h != null) GitHubUpdateChecker.checkForUpdates(h, silentIfUpToDate);
    }

    @JavascriptInterface
    public String getAppVersionName() {
        MainActivity h = host();
        if (h == null) return "";
        try {
            return h.getPackageManager().getPackageInfo(h.getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "";
        }
    }

    @JavascriptInterface
    public String getRamCleanExcludedApps() {
        MainActivity h = host();
        return h == null ? "[]" : SystemControlHelper.getRamCleanExcludedJson(h);
    }

    @JavascriptInterface
    public void setRamCleanExcludedApps(final String json) {
        MainActivity h = host();
        if (h != null) SystemControlHelper.setRamCleanExcludedJson(h, json);
    }

    @JavascriptInterface
    public String getExtraBackupDataJson() {
        MainActivity h = host();
        if (h == null) return "{}";
        return SettingsBackupController.buildExtraBackupDataJson(h.getApplicationContext(), h.mWidgetMgr);
    }

    @JavascriptInterface
    public void restoreExtraBackupDataJson(final String json) {
        if (json == null || json.isEmpty()) return;
        MainActivity h = host();
        if (h == null) return;
        SettingsBackupController.restoreExtraBackupDataJson(h.getApplicationContext(), h.mWidgetMgr, json);
    }

    @JavascriptInterface
    public void set3DHitRect(final float left, final float top, final float right, final float bottom) {
        MainActivity h = host();
        if (h != null && h.mPager != null) h.mPager.set3DHitRect(left, top, right, bottom);
    }

    @JavascriptInterface
    public void setPagerModalBlocking(final boolean blocking) {
        final MainActivity h = host();
        if (h == null) return;
        AppExecutors.get().postMain(new Runnable() {
            @Override public void run() {
                if (h.mPager != null) h.mPager.setModalBlocking(blocking);
            }
        });
    }

    @JavascriptInterface
    public void setUiTheme(final String mode, final String accentId, final String lang) {
        final MainActivity h = host();
        if (h == null) return;
        FluentTheme.update(h, mode, accentId, lang);
        AppExecutors.get().postMain(new Runnable() {
            @Override public void run() {
                h.pushHeadlightsStateToWebView(FluentTheme.isHeadlightsOn());
                if (h.mWidgetMgr != null) h.mWidgetMgr.refreshTitanWidgetsTheme(h.mTitanSnapshot);
                if (h.mPager != null) h.mPager.invalidate();
            }
        });
    }

    @JavascriptInterface
    public void setBackdropConfig(final String bg3dMode, final String bg3dTint,
                                  final String wpMode, final String wpTint) {
        final MainActivity h = host();
        if (h == null) return;
        FluentTheme.updateBackdrop(h, bg3dMode, bg3dTint, wpMode, wpTint);
        AppExecutors.get().postMain(new Runnable() {
            @Override public void run() {
                if (h.mWidgetMgr != null) h.mWidgetMgr.refreshBackdrops();
                if (h.mPager != null) h.mPager.invalidate();
            }
        });
    }

    @JavascriptInterface
    public boolean hasWidgetWallpaper() {
        MainActivity h = host();
        return h != null && CockpitBackdrop.hasWallpaper(h);
    }

    @JavascriptInterface
    public void pickWidgetWallpaper() {
        final MainActivity h = host();
        if (h == null) return;
        AppExecutors.get().postMain(new Runnable() {
            @Override public void run() { h.startWidgetWallpaperPicker(); }
        });
    }

    @JavascriptInterface
    public void clearWidgetWallpaper() {
        final MainActivity h = host();
        if (h == null) return;
        CockpitBackdrop.clearWallpaper(h);
        FluentTheme.updateBackdrop(h, FluentTheme.getBg3dMode(), FluentTheme.getBg3dTint(),
                "same", FluentTheme.getBgWpTint());
        AppExecutors.get().postMain(new Runnable() {
            @Override public void run() {
                if (h.mWidgetMgr != null) h.mWidgetMgr.refreshBackdrops();
                if (h.mPager != null) h.mPager.invalidate();
                h.evalWebViewJs("if (typeof window.onWidgetWallpaperUpdated === 'function') window.onWidgetWallpaperUpdated(false, '');");
            }
        });
    }

    @JavascriptInterface
    public void setWidgetLayoutLocked(final boolean locked) {
        final MainActivity h = host();
        if (h == null) return;
        AppExecutors.get().postMain(new Runnable() {
            @Override public void run() {
                if (h.mWidgetMgr != null) h.mWidgetMgr.setLayoutLocked(locked);
            }
        });
    }

    @JavascriptInterface
    public String getWidgetPagesStateJson() {
        MainActivity h = host();
        if (h == null) return "{\"count\":1,\"homeIndex\":0,\"current\":0,\"layoutLocked\":false}";
        JSONObject o = new JSONObject();
        try {
            o.put("count", h.mWidgetMgr != null ? h.mWidgetMgr.getPageCount() : 1);
            o.put("homeIndex", h.mWidgetMgr != null ? h.mWidgetMgr.getHomeIndex() : 0);
            o.put("current", h.mPager != null ? h.mPager.getCurrentItem() : 0);
            o.put("layoutLocked", h.mWidgetMgr != null && h.mWidgetMgr.isLayoutLocked());
        } catch (Throwable ignored) {}
        return o.toString();
    }

    @JavascriptInterface
    public void setWidgetDefaultPage(final int index) {
        final MainActivity h = host();
        if (h == null) return;
        AppExecutors.get().postMain(new Runnable() {
            @Override public void run() {
                if (h.mWidgetMgr == null || h.mPager == null) return;
                if (index >= 0 && index < h.mWidgetMgr.getPageCount()) {
                    h.mWidgetMgr.setHomeIndex(index);
                    h.mPager.setHomeIndex(index);
                    h.mPager.invalidate();
                }
            }
        });
    }

    @JavascriptInterface
    public void updateWidgetWeatherSnapshot(final String icon, final String temp, final String hiLo, final String rain) {
        final MainActivity h = host();
        if (h == null) return;
        h.mTitanSnapshot.weatherIcon = icon == null ? "\u2600" : icon;
        h.mTitanSnapshot.weatherTemp = temp == null ? "--" : temp;
        h.mTitanSnapshot.weatherHiLo = hiLo == null ? "" : hiLo;
        h.mTitanSnapshot.weatherRain = rain == null ? "" : rain;
        AppExecutors.get().postMain(new Runnable() {
            @Override public void run() {
                if (h.mWidgetMgr != null) h.mWidgetMgr.updateTitanWidgets(h.mTitanSnapshot);
            }
        });
    }

    @JavascriptInterface
    public String getTripData() {
        MainActivity h = host();
        return (h == null || h.mTelemetry == null) ? "{}" : h.mTelemetry.getTripJson();
    }

    @JavascriptInterface
    public void resetTrip(final String which) {
        MainActivity h = host();
        if (h != null && h.mTelemetry != null) h.mTelemetry.resetTrip(which);
    }

    @JavascriptInterface
    public String getDiagnosticsInfo() {
        MainActivity h = host();
        return h == null ? "{}" : DiagnosticsManager.getInfoJson(h).toString();
    }

    @JavascriptInterface
    public boolean setDiagnosticsAutoReports(final boolean enabled) {
        MainActivity h = host();
        return h != null && DiagnosticsManager.setAutoReportsEnabled(h, enabled);
    }

    @JavascriptInterface
    public boolean setDiagnosticsAutoScreenshots(final boolean enabled) {
        MainActivity h = host();
        return h != null && DiagnosticsManager.setAutoScreenshotsEnabled(h, enabled);
    }

    @JavascriptInterface
    public String previewDiagnosticsReport(final String note) {
        MainActivity h = host();
        return h == null ? "{}" : DiagnosticsManager.preview(h, note).toString();
    }

    @JavascriptInterface
    public void requestDiagnosticsPreview(final String note) {
        MainActivity h = host();
        if (h != null) DiagnosticsManager.previewAsync(h, note == null ? "" : note);
    }

    @JavascriptInterface
    public void sendDiagnosticsReport(final String note, final boolean includeScreenshot) {
        MainActivity h = host();
        if (h != null) DiagnosticsManager.sendAsync(h, note == null ? "" : note, includeScreenshot);
    }

    @JavascriptInterface
    public void markDiagnosticsNoticeSeen() {
        MainActivity h = host();
        if (h != null) DiagnosticsManager.markNoticeSeen(h);
    }
}
