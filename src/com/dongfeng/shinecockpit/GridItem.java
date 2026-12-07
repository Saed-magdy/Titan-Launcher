package com.dongfeng.shinecockpit;

import android.appwidget.AppWidgetManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * One cell occupant on a cockpit page: an AppWidget, an app shortcut, or a folder.
 * Grid geometry (col/row/span) is stored, pixel bounds are computed by
 * {@link WidgetPageManager} because the grid is resolution dependent.
 */
public class GridItem {

    public static final int TYPE_WIDGET = 0;
    public static final int TYPE_APP = 1;
    public static final int TYPE_FOLDER = 2;
    public static final int TYPE_TITAN_WIDGET = 3;

    public int type = TYPE_WIDGET;
    public int itemId = 0;
    public int page = 0;
    public int pageId = 0;
    public int col = 0;
    public int row = 0;
    public int colSpan = 1;
    public int rowSpan = 1;

    // Widget
    public int appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    public String provider = "";

    // Titan Built-in Widget ("fuel" | "trip" | "health" | "controls" | "clock_weather" | "media")
    public String titanWidgetType = "";
    public String titanBgMode = "auto"; // "auto" | "light" | "dark" | "transparent"
    public int titanBgAlpha = 100;      // 0..100 (%)

    // App shortcut
    public String packageName = "";
    public String activityName = "";
    public String label = "";

    // Folder
    public String folderName = "";
    public final List<FolderApp> apps = new ArrayList<FolderApp>();

    public static class FolderApp {
        public String packageName = "";
        public String activityName = "";
        public String label = "";

        public FolderApp() {
        }

        public FolderApp(String packageName, String activityName, String label) {
            this.packageName = packageName == null ? "" : packageName;
            this.activityName = activityName == null ? "" : activityName;
            this.label = label == null ? "" : label;
        }

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("packageName", packageName);
                o.put("activityName", activityName);
                o.put("label", label);
            } catch (Throwable ignored) {
            }
            return o;
        }

        public static FolderApp fromJson(JSONObject o) {
            if (o == null) return null;
            FolderApp a = new FolderApp();
            a.packageName = o.optString("packageName", "");
            a.activityName = o.optString("activityName", "");
            a.label = o.optString("label", "");
            if (a.packageName.isEmpty()) return null;
            return a;
        }
    }

    public boolean isWidget() {
        return type == TYPE_WIDGET;
    }

    public boolean isApp() {
        return type == TYPE_APP;
    }

    public boolean isFolder() {
        return type == TYPE_FOLDER;
    }

    public boolean isTitanWidget() {
        return type == TYPE_TITAN_WIDGET;
    }

    public boolean isSpanning() {
        return colSpan > 1 || rowSpan > 1;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("type", type);
            o.put("itemId", itemId);
            o.put("page", page);
            o.put("pageId", pageId);
            o.put("col", col);
            o.put("row", row);
            o.put("colSpan", colSpan);
            o.put("rowSpan", rowSpan);
            if (type == TYPE_WIDGET) {
                o.put("appWidgetId", appWidgetId);
                o.put("provider", provider == null ? "" : provider);
            } else if (type == TYPE_APP) {
                o.put("packageName", packageName);
                o.put("activityName", activityName);
                o.put("label", label);
            } else if (type == TYPE_FOLDER) {
                o.put("folderName", folderName);
                JSONArray arr = new JSONArray();
                for (int i = 0; i < apps.size(); i++) {
                    arr.put(apps.get(i).toJson());
                }
                o.put("apps", arr);
            } else if (type == TYPE_TITAN_WIDGET) {
                o.put("titanWidgetType", titanWidgetType == null ? "" : titanWidgetType);
                o.put("titanBgMode", normBgMode(titanBgMode));
                o.put("titanBgAlpha", clampAlpha(titanBgAlpha));
            }
        } catch (Throwable ignored) {
        }
        return o;
    }

    public static GridItem fromJson(JSONObject o) {
        if (o == null) return null;
        GridItem it = new GridItem();
        it.type = o.optInt("type", TYPE_WIDGET);
        it.itemId = o.optInt("itemId", 0);
        it.page = o.optInt("page", 0);
        it.pageId = o.optInt("pageId", 0);
        it.col = o.optInt("col", 0);
        it.row = o.optInt("row", 0);
        it.colSpan = Math.max(1, o.optInt("colSpan", 1));
        it.rowSpan = Math.max(1, o.optInt("rowSpan", 1));

        if (it.type == TYPE_WIDGET) {
            // Backward compatibility: old records had no "type" and used "id".
            it.appWidgetId = o.optInt("appWidgetId", o.optInt("id", AppWidgetManager.INVALID_APPWIDGET_ID));
            it.provider = o.optString("provider", "");
            if (it.appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return null;
        } else if (it.type == TYPE_APP) {
            it.packageName = o.optString("packageName", "");
            it.activityName = o.optString("activityName", "");
            it.label = o.optString("label", "");
            if (it.packageName.isEmpty()) return null;
        } else if (it.type == TYPE_FOLDER) {
            it.folderName = o.optString("folderName", "Folder");
            JSONArray arr = o.optJSONArray("apps");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    FolderApp a = FolderApp.fromJson(arr.optJSONObject(i));
                    if (a != null) it.apps.add(a);
                }
            }
            if (it.apps.isEmpty()) return null;
        } else if (it.type == TYPE_TITAN_WIDGET) {
            it.titanWidgetType = o.optString("titanWidgetType", "");
            if (it.titanWidgetType.isEmpty()) return null;
            it.titanBgMode = normBgMode(o.optString("titanBgMode", "auto"));
            it.titanBgAlpha = clampAlpha(o.optInt("titanBgAlpha", 100));
        } else {
            return null;
        }
        return it;
    }

    public static String normBgMode(String mode) {
        if ("light".equals(mode) || "dark".equals(mode) || "transparent".equals(mode)) {
            return mode;
        }
        return "auto";
    }

    public static int clampAlpha(int alpha) {
        return Math.max(0, Math.min(100, alpha));
    }
}
