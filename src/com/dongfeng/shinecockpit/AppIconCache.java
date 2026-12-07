package com.dongfeng.shinecockpit;

import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.Base64;
import android.util.LruCache;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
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

    private static final LruCache<String, String> BASE64_ICONS =
            new LruCache<String, String>(MAX_ICONS) {
                @Override
                protected int sizeOf(String key, String value) {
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
        public final boolean isSystem;

        public AppEntry(String packageName, String activityName, String label) {
            this(packageName, activityName, label, false);
        }

        public AppEntry(String packageName, String activityName, String label, boolean isSystem) {
            this.packageName = packageName;
            this.activityName = activityName;
            this.label = label;
            this.isSystem = isSystem;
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

    public static synchronized String getIconBase64(Context context, String pkg, String act) {
        if (context == null || pkg == null || pkg.isEmpty()) return null;
        String k = key(pkg, act);
        String cached = BASE64_ICONS.get(k);
        if (cached != null) return cached;
        Drawable d = getIcon(context, pkg, act);
        String b64 = drawableToBase64(d);
        if (b64 != null) {
            BASE64_ICONS.put(k, b64);
        }
        return b64;
    }

    private static String drawableToBase64(Drawable drawable) {
        if (drawable == null) return null;
        try {
            int w = drawable.getIntrinsicWidth() > 0 ? drawable.getIntrinsicWidth() : 72;
            int h = drawable.getIntrinsicHeight() > 0 ? drawable.getIntrinsicHeight() : 72;
            Bitmap bitmap;
            if (drawable instanceof BitmapDrawable) {
                bitmap = ((BitmapDrawable) drawable).getBitmap();
            } else {
                bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bitmap);
                drawable.setBounds(0, 0, canvas.getWidth(), canvas.getHeight());
                drawable.draw(canvas);
            }
            if (bitmap != null) {
                Bitmap scaled = Bitmap.createScaledBitmap(bitmap, 72, 72, true);
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                scaled.compress(Bitmap.CompressFormat.PNG, 85, baos);
                if (scaled != bitmap && !scaled.isRecycled()) {
                    scaled.recycle();
                }
                return "data:image/png;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
            }
        } catch (Throwable ignored) {}
        return null;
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
                    boolean isSystem = false;
                    if (ri.activityInfo.applicationInfo != null) {
                        int flags = ri.activityInfo.applicationInfo.flags;
                        isSystem = ((flags & ApplicationInfo.FLAG_SYSTEM) != 0)
                                || ((flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0);
                    }
                    out.add(new AppEntry(pkg, act, label, isSystem));
                    LABELS.put(k, label);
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
            BASE64_ICONS.evictAll();
            LABELS.clear();
            ACTIVITIES.clear();
            sInstalled = null;
            return;
        }
        String prefix = pkg + "/";
        for (String k : ICONS.snapshot().keySet()) {
            if (k.startsWith(prefix)) ICONS.remove(k);
        }
        for (String k : BASE64_ICONS.snapshot().keySet()) {
            if (k.startsWith(prefix)) BASE64_ICONS.remove(k);
        }
        Iterator<Map.Entry<String, String>> it = LABELS.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getKey().startsWith(prefix)) it.remove();
        }
        ACTIVITIES.remove(pkg);
        sInstalled = null;
    }

    public static synchronized void trimMemory(int level) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
                || level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            invalidate(null);
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE
                || level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            ICONS.evictAll();
            BASE64_ICONS.evictAll();
        }
    }
}
