package com.dongfeng.shinecockpit;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.util.LruCache;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Small in-memory cache for launcher icons and labels.
 * Keeps the widget/app grid scrolling free of repeated PackageManager calls
 * on the 3 GB head unit.
 */
public final class AppIconCache {

    private static final int MAX_ICONS = 96;

    private static final LruCache<String, Drawable> ICONS =
            new LruCache<String, Drawable>(MAX_ICONS) {
                @Override
                protected int sizeOf(String key, Drawable value) {
                    return 1;
                }
            };

    private static final Map<String, String> LABELS = new HashMap<String, String>();
    private static final Map<String, String> ACTIVITIES = new HashMap<String, String>();
    private static List<AppEntry> sInstalled;

    private AppIconCache() {
    }

    public static final class AppEntry {
        public final String packageName;
        public final String activityName;
        public final String label;

        public AppEntry(String packageName, String activityName, String label) {
            this.packageName = packageName;
            this.activityName = activityName;
            this.label = label;
        }
    }

    private static String key(String pkg, String act) {
        return (pkg == null ? "" : pkg) + "/" + (act == null ? "" : act);
    }

    public static synchronized Drawable getIcon(Context context, String pkg, String act) {
        if (context == null || pkg == null || pkg.isEmpty()) return null;
        String k = key(pkg, act);
        Drawable cached = ICONS.get(k);
        if (cached != null) return cached;

        Drawable d = null;
        PackageManager pm = context.getPackageManager();
        try {
            if (act != null && !act.isEmpty()) {
                d = pm.getActivityIcon(new android.content.ComponentName(pkg, act));
            }
        } catch (Throwable ignored) {
        }
        if (d == null) {
            try {
                d = pm.getApplicationIcon(pkg);
            } catch (Throwable ignored) {
            }
        }
        if (d != null) ICONS.put(k, d);
        return d;
    }

    public static synchronized String getLabel(Context context, String pkg, String act) {
        if (context == null || pkg == null || pkg.isEmpty()) return "";
        String k = key(pkg, act);
        String cached = LABELS.get(k);
        if (cached != null) return cached;

        String label = pkg;
        PackageManager pm = context.getPackageManager();
        try {
            if (act != null && !act.isEmpty()) {
                CharSequence cs = pm.getActivityInfo(new android.content.ComponentName(pkg, act), 0).loadLabel(pm);
                if (cs != null && cs.length() > 0) label = cs.toString();
            } else {
                CharSequence cs = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
                if (cs != null && cs.length() > 0) label = cs.toString();
            }
        } catch (Throwable ignored) {
        }
        LABELS.put(k, label);
        return label;
    }

    /** All launchable activities, sorted by label. Cached for the session. */
    public static synchronized List<AppEntry> getInstalledApps(Context context) {
        if (sInstalled != null) return sInstalled;
        List<AppEntry> out = new ArrayList<AppEntry>();
        if (context == null) return out;

        PackageManager pm = context.getPackageManager();
        try {
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_MAIN);
            intent.addCategory(android.content.Intent.CATEGORY_LAUNCHER);
            List<android.content.pm.ResolveInfo> list =
                    pm.queryIntentActivities(intent, 0);
            if (list != null) {
                java.util.HashSet<String> seen = new java.util.HashSet<String>();
                for (android.content.pm.ResolveInfo ri : list) {
                    if (ri == null || ri.activityInfo == null) continue;
                    String pkg = ri.activityInfo.packageName;
                    String act = ri.activityInfo.name;
                    if (pkg == null || act == null) continue;
                    String k = key(pkg, act);
                    if (seen.contains(k)) continue;
                    seen.add(k);
                    CharSequence cs = ri.loadLabel(pm);
                    String label = cs != null ? cs.toString() : pkg;
                    out.add(new AppEntry(pkg, act, label));
                    ACTIVITIES.put(pkg, act);
                }
            }
        } catch (Throwable ignored) {
        }

        Collections.sort(out, new Comparator<AppEntry>() {
            @Override
            public int compare(AppEntry a, AppEntry b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        sInstalled = out;
        return out;
    }

    public static synchronized String getDefaultActivity(String pkg) {
        return ACTIVITIES.get(pkg);
    }

    public static synchronized void invalidate(String pkg) {
        if (pkg == null) {
            ICONS.evictAll();
            LABELS.clear();
            ACTIVITIES.clear();
            sInstalled = null;
            return;
        }
        ICONS.evictAll();
        LABELS.remove(pkg);
        ACTIVITIES.remove(pkg);
        sInstalled = null;
    }
}
