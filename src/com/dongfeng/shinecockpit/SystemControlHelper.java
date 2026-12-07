/*
 * Titan Cockpit Launcher
 * Created by Dr. Saed
 */
package com.dongfeng.shinecockpit;

import android.app.ActivityManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Looper;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Handles system connectivity status/toggles (Wi-Fi, Bluetooth, Cellular),
 * RAM cleanup, default home selection, and notification-listener rebinding.
 */
public final class SystemControlHelper {
    private static final String TAG = "TitanSystemCtrl";
    private static final int PROFILE_A2DP_SINK = 11;
    private static final int PROFILE_HEADSET_CLIENT = 16;
    private static volatile BluetoothProfile sA2dpSinkProxy = null;
    private static volatile BluetoothProfile sHeadsetClientProxy = null;
    private static final AtomicBoolean sBtProxiesInit = new AtomicBoolean(false);
    private static final CountDownLatch sA2dpProxyLatch = new CountDownLatch(1);

    private static void ensureBtProfileProxies(Context context, BluetoothAdapter bta) {
        if (context == null || bta == null) return;
        final Context appCtx = context.getApplicationContext();
        if (sBtProxiesInit.compareAndSet(false, true)) {
            try {
                bta.getProfileProxy(appCtx, new BluetoothProfile.ServiceListener() {
                    @Override
                    public void onServiceConnected(int profile, BluetoothProfile proxy) {
                        sA2dpSinkProxy = proxy;
                        sA2dpProxyLatch.countDown();
                    }

                    @Override
                    public void onServiceDisconnected(int profile) {
                        sA2dpSinkProxy = null;
                    }
                }, PROFILE_A2DP_SINK);
            } catch (Throwable t) {
                sA2dpProxyLatch.countDown();
            }
            try {
                bta.getProfileProxy(appCtx, new BluetoothProfile.ServiceListener() {
                    @Override
                    public void onServiceConnected(int profile, BluetoothProfile proxy) {
                        sHeadsetClientProxy = proxy;
                    }

                    @Override
                    public void onServiceDisconnected(int profile) {
                        sHeadsetClientProxy = null;
                    }
                }, PROFILE_HEADSET_CLIENT);
            } catch (Throwable ignored) {}
        }
        if (sA2dpSinkProxy == null && Looper.myLooper() != Looper.getMainLooper()) {
            try {
                sA2dpProxyLatch.await(150L, TimeUnit.MILLISECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static Set<String> collectProfileAddresses(BluetoothProfile proxy) {
        Set<String> addrs = new HashSet<String>();
        if (proxy == null) return addrs;
        try {
            List<BluetoothDevice> devs = proxy.getConnectedDevices();
            if (devs != null) {
                for (BluetoothDevice d : devs) {
                    if (d != null && d.getAddress() != null && !d.getAddress().isEmpty()) {
                        addrs.add(d.getAddress());
                    }
                }
            }
        } catch (Throwable ignored) {}
        return addrs;
    }

    private SystemControlHelper() {}

    public static String getConnectivityStatusJson(Context context) {
        JSONObject res = new JSONObject();
        try {
            boolean bt = isBluetoothConnected(context);
            res.put("bluetooth", bt);

            boolean wifi = false;
            boolean cell = false;
            try {
                ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
                if (cm != null) {
                    NetworkInfo active = cm.getActiveNetworkInfo();
                    if (active != null && active.isConnected()) {
                        if (active.getType() == ConnectivityManager.TYPE_WIFI) {
                            wifi = true;
                        } else {
                            cell = true;
                        }
                    }
                }
            } catch (Throwable ignored) {}
            res.put("wifi", wifi);
            res.put("cellular", cell);
        } catch (Exception e) {
            Log.e(TAG, "Error in getConnectivityStatusJson", e);
        }
        return res.toString();
    }

    private static boolean isBluetoothConnected(Context context) {
        try {
            BluetoothAdapter bta = BluetoothAdapter.getDefaultAdapter();
            if (bta == null || !bta.isEnabled()) return false;

            try {
                java.lang.reflect.Method mConn = BluetoothAdapter.class.getMethod("getConnectionState");
                int state = (Integer) mConn.invoke(bta);
                if (state == 2) return true;
            } catch (Throwable ignored) {}

            int[] profiles = new int[] { 2, 1, 11, 16, 4, 17 };
            for (int p : profiles) {
                try {
                    if (bta.getProfileConnectionState(p) == BluetoothProfile.STATE_CONNECTED) {
                        return true;
                    }
                } catch (Throwable ignored) {}
            }

            try {
                Set<BluetoothDevice> paired = bta.getBondedDevices();
                if (paired != null && !paired.isEmpty()) {
                    java.lang.reflect.Method isConnMethod = BluetoothDevice.class.getMethod("isConnected");
                    for (BluetoothDevice dev : paired) {
                        if (Boolean.TRUE.equals(isConnMethod.invoke(dev))) {
                            return true;
                        }
                    }
                }
            } catch (Throwable ignored) {}

            try {
                SharedPreferences sp = context.getSharedPreferences("shine_wave_integrated_prefs", Context.MODE_PRIVATE);
                String src = sp.getString("selected_source", "");
                if ("BLUETOOTH".equalsIgnoreCase(src) || "BT".equalsIgnoreCase(src)) {
                    return true;
                }
            } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}
        return false;
    }

    public static String getBluetoothDetailsJson(Context context) {
        JSONObject res = new JSONObject();
        try {
            BluetoothAdapter bta = BluetoothAdapter.getDefaultAdapter();
            boolean enabled = (bta != null && bta.isEnabled());
            boolean connected = isBluetoothConnected(context);
            res.put("enabled", enabled);
            res.put("connected", connected);

            java.util.List<JSONObject> connectedList = new java.util.ArrayList<JSONObject>();
            java.util.List<JSONObject> otherList = new java.util.ArrayList<JSONObject>();
            JSONObject connectedObj = null;
            if (bta != null && enabled) {
                ensureBtProfileProxies(context, bta);
                Set<String> a2dpAddrs = collectProfileAddresses(sA2dpSinkProxy);
                Set<String> hfpAddrs = collectProfileAddresses(sHeadsetClientProxy);
                boolean hasProfileProxy = (sA2dpSinkProxy != null || sHeadsetClientProxy != null);
                Set<BluetoothDevice> paired = bta.getBondedDevices();
                if (paired != null) {
                    java.lang.reflect.Method isConnMethod = null;
                    java.lang.reflect.Method batMethod = null;
                    if (!hasProfileProxy) {
                        try { isConnMethod = BluetoothDevice.class.getMethod("isConnected"); } catch (Throwable ignored) {}
                    }
                    try { batMethod = BluetoothDevice.class.getMethod("getBatteryLevel"); } catch (Throwable ignored) {}
                    for (BluetoothDevice dev : paired) {
                        if (dev == null) continue;
                        String addr = dev.getAddress() != null ? dev.getAddress() : "";
                        boolean isA2dp = !addr.isEmpty() && a2dpAddrs.contains(addr);
                        boolean isHfp = !addr.isEmpty() && hfpAddrs.contains(addr);
                        boolean devConn = false;
                        if (hasProfileProxy) {
                            devConn = (isA2dp || isHfp);
                        } else {
                            try {
                                if (isConnMethod != null) devConn = Boolean.TRUE.equals(isConnMethod.invoke(dev));
                            } catch (Throwable ignored) {}
                        }
                        int battery = -1;
                        try {
                            if (batMethod != null) {
                                Object bVal = batMethod.invoke(dev);
                                if (bVal instanceof Integer) battery = (Integer) bVal;
                            }
                        } catch (Throwable ignored) {}
                        String devName = dev.getName();
                        if (devName == null || devName.trim().isEmpty()) devName = addr;
                        JSONObject item = new JSONObject();
                        item.put("name", devName != null ? devName : "Bluetooth Device");
                        item.put("address", addr);
                        item.put("connected", devConn);
                        item.put("battery", battery);
                        if (devConn) {
                            if (isA2dp) {
                                connectedList.add(0, item);
                                connectedObj = item;
                            } else {
                                connectedList.add(item);
                                if (connectedObj == null) connectedObj = item;
                            }
                        } else {
                            otherList.add(item);
                        }
                    }
                }
            }
            JSONArray pairedArr = new JSONArray();
            for (JSONObject item : connectedList) pairedArr.put(item);
            for (JSONObject item : otherList) pairedArr.put(item);
            if (connectedObj != null) {
                connected = true;
                res.put("connected", true);
                res.put("connectedDevice", connectedObj);
            }
            res.put("pairedDevices", pairedArr);
        } catch (Throwable e) {
            Log.e(TAG, "Error in getBluetoothDetailsJson", e);
        }
        return res.toString();
    }

    public static boolean connectBluetoothDevice(Context context, final String address) {
        try {
            final BluetoothAdapter bta = BluetoothAdapter.getDefaultAdapter();
            if (bta == null || context == null) {
                if (context != null) openConnectivitySettings(context, "bluetooth");
                return false;
            }
            if (!bta.isEnabled()) {
                try { bta.enable(); } catch (Throwable ignored) {}
            }

            BluetoothDevice matched = null;
            try {
                Set<BluetoothDevice> bonded = bta.getBondedDevices();
                if (bonded != null && address != null) {
                    for (BluetoothDevice d : bonded) {
                        if (d == null) continue;
                        if (address.equalsIgnoreCase(d.getAddress()) || address.equalsIgnoreCase(d.getName())) {
                            matched = d;
                            break;
                        }
                    }
                }
            } catch (Throwable ignored) {}
            if (matched == null && address != null && BluetoothAdapter.checkBluetoothAddress(address)) {
                try { matched = bta.getRemoteDevice(address); } catch (Throwable ignored) {}
            }
            if (matched == null) {
                openConnectivitySettings(context, "bluetooth");
                return false;
            }

            final BluetoothDevice targetDevice = matched;
            final Context appCtx = context.getApplicationContext();
            boolean anyProxy = false;
            int[] profiles = new int[] { 11, 16 }; // A2DP_SINK (11), HEADSET_CLIENT / HFP (16)
            for (final int profileId : profiles) {
                try {
                    boolean ok = bta.getProfileProxy(appCtx, new BluetoothProfile.ServiceListener() {
                        @Override
                        public void onServiceConnected(int profile, BluetoothProfile proxy) {
                            if (proxy != null) {
                                try {
                                    java.lang.reflect.Method connectMethod =
                                            proxy.getClass().getMethod("connect", BluetoothDevice.class);
                                    connectMethod.invoke(proxy, targetDevice);
                                } catch (Throwable err) {
                                    Log.w(TAG, "Profile " + profile + " connect failed: " + err.getMessage());
                                } finally {
                                    try { bta.closeProfileProxy(profile, proxy); } catch (Throwable ignored) {}
                                }
                            }
                        }

                        @Override
                        public void onServiceDisconnected(int profile) {}
                    }, profileId);
                    if (ok && profileId == 11) anyProxy = true;
                } catch (Throwable ignored) {}
            }
            if (!anyProxy) {
                try {
                    boolean okA2dp = bta.getProfileProxy(appCtx, new BluetoothProfile.ServiceListener() {
                        @Override
                        public void onServiceConnected(int profile, BluetoothProfile proxy) {
                            if (proxy != null) {
                                try {
                                    java.lang.reflect.Method connectMethod =
                                            proxy.getClass().getMethod("connect", BluetoothDevice.class);
                                    connectMethod.invoke(proxy, targetDevice);
                                } catch (Throwable err) {
                                    Log.w(TAG, "Fallback A2DP connect failed: " + err.getMessage());
                                } finally {
                                    try { bta.closeProfileProxy(profile, proxy); } catch (Throwable ignored) {}
                                }
                            }
                        }

                        @Override
                        public void onServiceDisconnected(int profile) {}
                    }, BluetoothProfile.A2DP);
                    if (okA2dp) anyProxy = true;
                } catch (Throwable ignored) {}
            }
            if (!anyProxy) {
                openConnectivitySettings(context, "bluetooth");
                return false;
            }
            return true;
        } catch (Throwable e) {
            Log.e(TAG, "Error in connectBluetoothDevice", e);
            try { openConnectivitySettings(context, "bluetooth"); } catch (Throwable ignored) {}
            return false;
        }
    }

    public static void openConnectivitySettings(Context context, String type) {
        try {
            Intent intent;
            if ("bluetooth".equalsIgnoreCase(type)) {
                intent = new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
            } else if ("wifi".equalsIgnoreCase(type)) {
                try {
                    Intent wifiIntent = new Intent();
                    wifiIntent.setComponent(new ComponentName("com.android.settings", "com.android.settings.Settings$WifiSettingsActivity"));
                    wifiIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(wifiIntent);
                    return;
                } catch (Exception ignored) {}
                intent = new Intent(Settings.ACTION_WIFI_SETTINGS);
                intent.setPackage("com.android.settings");
            } else {
                try {
                    Intent mobIntent = new Intent();
                    mobIntent.setComponent(new ComponentName("com.android.phone", "com.android.phone.MobileNetworkSettings"));
                    mobIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(mobIntent);
                    return;
                } catch (Exception ignored) {}
                intent = new Intent(Settings.ACTION_WIRELESS_SETTINGS);
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "Failed to open connectivity settings for: " + type, e);
        }
    }

    public static void setWifiEnabled(Context context, boolean enabled) {
        try {
            WifiManager wm = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) wm.setWifiEnabled(enabled);
        } catch (Exception e) {
            Log.e(TAG, "setWifiEnabled error", e);
        }
    }

    public static void setBluetoothEnabled(boolean enabled) {
        try {
            BluetoothAdapter ba = BluetoothAdapter.getDefaultAdapter();
            if (ba != null) {
                if (enabled) ba.enable();
                else ba.disable();
            }
        } catch (Exception e) {
            Log.e(TAG, "setBluetoothEnabled error", e);
        }
    }

    public static String cleanMemory(Context context) {
        JSONObject res = new JSONObject();
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo miBefore = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(miBefore);
            long availBefore = miBefore.availMem;

            PackageManager pm = context.getPackageManager();
            List<ApplicationInfo> packages = pm.getInstalledApplications(0);
            // Apps the driver may be relying on right now: never close these.
            Set<String> keep = findAppsToKeep(context, pm);
            int killedCount = 0;
            if (packages != null) {
                for (ApplicationInfo appInfo : packages) {
                    String pkg = appInfo.packageName;
                    if (pkg == null || keep.contains(pkg)) continue;
                    // Built-in system and car apps (Bluetooth phone, radio, CAN service, keyboard...)
                    // are left alone; only apps the owner installed are closed.
                    if ((appInfo.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0) continue;
                    if (pkg.startsWith("com.qinggan.")) continue;
                    try {
                        am.killBackgroundProcesses(pkg);
                        killedCount++;
                    } catch (Exception ignored) {}
                }
            }

            System.gc();

            ActivityManager.MemoryInfo miAfter = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(miAfter);
            // The REAL amount freed. It can be 0 when nothing was running; the screen then
            // says "apps closed" without a number instead of showing a made-up one.
            long diffMb = Math.max(0L, (miAfter.availMem - availBefore) / (1024L * 1024L));
            res.put("ok", true);
            res.put("freedMb", diffMb);
            res.put("availMb", miAfter.availMem / (1024L * 1024L));
            res.put("totalMb", miAfter.totalMem / (1024L * 1024L));
            res.put("killedCount", killedCount);
        } catch (Exception e) {
            Log.e(TAG, "Error in cleanMemory", e);
            try {
                res.put("ok", false);
            } catch (Exception ignored) {}
        }
        return res.toString();
    }

    /**
     * Lists the apps the memory cleanup must not close, because the driver may be using them:
     * the launcher itself, the on-screen keyboard, every music / radio / podcast app,
     * and every navigation (maps) app.
     */
    private static Set<String> findAppsToKeep(Context context, PackageManager pm) {
        Set<String> keep = new HashSet<>();
        keep.add(context.getPackageName());
        try {
            String ime = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            if (ime != null && ime.contains("/")) keep.add(ime.substring(0, ime.indexOf('/')));
        } catch (Exception ignored) {}
        try {
            // Music apps that offer their library to car screens (Spotify, Anghami, YouTube Music...).
            for (ResolveInfo ri : pm.queryIntentServices(new Intent("android.media.browse.MediaBrowserService"), 0)) {
                if (ri.serviceInfo != null) keep.add(ri.serviceInfo.packageName);
            }
            // Apps that can play an audio file.
            Intent audio = new Intent(Intent.ACTION_VIEW);
            audio.setDataAndType(Uri.parse("file:///sdcard/a.mp3"), "audio/*");
            for (ResolveInfo ri : pm.queryIntentActivities(audio, 0)) {
                if (ri.activityInfo != null) keep.add(ri.activityInfo.packageName);
            }
            // Navigation apps (Google Maps, Waze...): they open "geo:" map links.
            for (ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")), 0)) {
                if (ri.activityInfo != null) keep.add(ri.activityInfo.packageName);
            }
            // User-chosen excluded apps (e.g. Radarbot, ZLink/CarPlay).
            JSONArray userArr = new JSONArray(getRamCleanExcludedJson(context));
            for (int i = 0; i < userArr.length(); i++) {
                String pkg = userArr.optString(i, "").trim();
                if (!pkg.isEmpty()) keep.add(pkg);
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not list media/navigation apps to keep", e);
        }
        return keep;
    }

    private static final String PREF_HUB = "ShineHubPrefs";
    private static final String KEY_RAM_EXCLUDED = "ram_clean_excluded_pkgs";

    public static String getRamCleanExcludedJson(Context context) {
        try {
            SharedPreferences sp = context.getApplicationContext().getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE);
            String raw = sp.getString(KEY_RAM_EXCLUDED, "[]");
            return (raw == null || raw.isEmpty()) ? "[]" : raw;
        } catch (Throwable t) {
            return "[]";
        }
    }

    public static void setRamCleanExcludedJson(Context context, String json) {
        try {
            JSONArray in = new JSONArray(json == null ? "[]" : json);
            JSONArray clean = new JSONArray();
            for (int i = 0; i < in.length(); i++) {
                String pkg = in.optString(i, "").trim();
                if (!pkg.isEmpty()) clean.put(pkg);
            }
            context.getApplicationContext().getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE)
                    .edit().putString(KEY_RAM_EXCLUDED, clean.toString()).apply();
        } catch (Throwable t) {
            Log.w(TAG, "Failed saving RAM excluded apps: " + t.getMessage());
        }
    }

    public static void openDefaultLauncherSettings(Context context) {
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception e) {
            try {
                Intent homeIntent = new Intent(Intent.ACTION_MAIN);
                homeIntent.addCategory(Intent.CATEGORY_HOME);
                homeIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(homeIntent);
            } catch (Exception e2) {
                try {
                    Intent s = new Intent(Settings.ACTION_SETTINGS);
                    s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(s);
                } catch (Exception ignored) {}
            }
        }
    }

    public static void ensureNotificationListenerAccess(Context context) {
        try {
            String pkgName = context.getPackageName();
            String serviceName = pkgName + "/" + CockpitMediaListenerService.class.getName();
            String listeners = Settings.Secure.getString(context.getContentResolver(), "enabled_notification_listeners");
            if (listeners == null || !listeners.contains(serviceName)) {
                String newListeners = (listeners == null || listeners.trim().isEmpty()) ? serviceName : (listeners + ":" + serviceName);
                Settings.Secure.putString(context.getContentResolver(), "enabled_notification_listeners", newListeners);
                Log.i(TAG, "Auto-granted notification listener permission to " + serviceName);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    NotificationListenerService.requestRebind(new ComponentName(context, CockpitMediaListenerService.class));
                } catch (Throwable ignored) {}
            }
        } catch (Throwable t) {
            Log.w(TAG, "Could not auto-grant notification listener: " + t.getMessage());
        }
    }
}
