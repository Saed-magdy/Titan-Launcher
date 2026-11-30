package com.dongfeng.shinecockpit;

import android.app.Activity;
import android.app.Dialog;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Owns cockpit pages and their grid contents: AppWidgets, app shortcuts and folders.
 *
 * Layout rules:
 *  - 4 x 6 grid, computed from the real page size on every size change.
 *  - The grid bottom never enters the 200px climate-bar band.
 *  - All positions are persisted in SharedPreferences "shine_widgets_v1".
 */
public class WidgetPageManager {

    private static final String TAG = "WidgetPageMgr";
    private static final String PREFS = "shine_widgets_v1";
    private static final String KEY_ITEMS = "widget_slots";
    private static final String KEY_PAGES = "page_order";
    private static final String KEY_HOME_INDEX = "home_page_index";
    private static final String KEY_HOME_ID = "home_page_id";
    private static final String KEY_NEXT_PAGE_ID = "next_page_id";
    private static final String KEY_NEXT_ITEM_ID = "next_item_id";

    private static final int HOST_ID = 0x5348;
    private static final int MAX_PAGES = 5;
    private static final int MAX_ITEMS = 60;
    private static final int COLS = 4;
    private static final int ROWS = 6;
    private static final int DEFAULT_WIDGET_COLS = 4;
    private static final int DEFAULT_WIDGET_ROWS = 2;

    public static final int REQ_BIND_WIDGET = 4401;
    public static final int REQ_CONFIGURE_WIDGET = 4402;

    public interface Listener {
        void onPagingLocked(boolean locked);

        void onRequestAddMenu(int pageIndex);

        void onRequestPageManager();
    }

    public static final class PageSpec {
        public final int id;
        public final int type;

        PageSpec(int id, int type) {
            this.id = id;
            this.type = type;
        }
    }

    private final Activity mActivity;
    private final AppWidgetManager mAwm;
    private final AppWidgetHost mHost;
    private final Handler mUi = new Handler(Looper.getMainLooper());

    private final List<PageSpec> mPages = new ArrayList<PageSpec>();
    private final List<GridItem> mItems = new ArrayList<GridItem>();
    private final Map<Integer, PageRoot> mPageViews = new HashMap<Integer, PageRoot>();

    private int mNextPageId = 1;
    private int mNextItemId = 1;
    private int mHomeIndex = 0;
    private int mHomeId = 0;

    private int mActiveIndex = 0;
    private int mActivePageId = 0;
    private int mEditItemId = 0;

    private float mScale = 1f;
    private int mLeft, mTop, mRight, mBottom, mGap, mCellW, mCellH;

    private int mPendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    private String mPendingProvider = null;

    private Listener mListener;
    private boolean mListening = false;
    private boolean mForeground = true;

    public WidgetPageManager(Activity activity) {
        mActivity = activity;
        mAwm = AppWidgetManager.getInstance(activity.getApplicationContext());
        mHost = new AppWidgetHost(activity, HOST_ID);
        load();
    }

    public void setListener(Listener l) {
        mListener = l;
    }

    // ------------------------------------------------------------------ pages

    public int getPageCount() {
        return mPages.size();
    }

    public int getPageType(int index) {
        if (index < 0 || index >= mPages.size()) return CockpitPager.TYPE_EMPTY;
        return mPages.get(index).type;
    }

    public int getPageId(int index) {
        if (index < 0 || index >= mPages.size()) return -1;
        return mPages.get(index).id;
    }

    public int getPageIndexById(int pageId) {
        for (int i = 0; i < mPages.size(); i++) {
            if (mPages.get(i).id == pageId) return i;
        }
        return -1;
    }

    public int getHomeIndex() {
        int idx = getPageIndexById(mHomeId);
        if (idx >= 0) return idx;
        if (mHomeIndex >= 0 && mHomeIndex < mPages.size()) return mHomeIndex;
        return 0;
    }

    public void setHomeIndex(int index) {
        if (index < 0 || index >= mPages.size()) return;
        mHomeIndex = index;
        mHomeId = mPages.get(index).id;
        save();
    }

    public boolean canAddPage() {
        return mPages.size() < MAX_PAGES;
    }

    public int addPage() {
        if (!canAddPage()) return -1;
        PageSpec p = new PageSpec(mNextPageId++, CockpitPager.TYPE_WIDGET);
        mPages.add(p);
        for (int i = 0; i < mPages.size(); i++) {
            PageRoot root = mPageViews.get(mPages.get(i).id);
            if (root != null) root.pageIndex = i;
        }
        save();
        return mPages.size() - 1;
    }

    public boolean removePage(int index) {
        if (index <= 0 || index >= mPages.size()) return false;
        PageSpec spec = mPages.get(index);
        if (spec.type == CockpitPager.TYPE_MAIN_3D) return false;

        // delete every widget hosted on the removed page
        for (int i = mItems.size() - 1; i >= 0; i--) {
            GridItem it = mItems.get(i);
            if (it.pageId == spec.id) {
                if (it.isWidget()) safeDeleteWidgetId(it.appWidgetId);
                mItems.remove(i);
            }
        }

        mPages.remove(index);
        mPageViews.remove(spec.id);

        // renumber the remaining pages
        for (GridItem it : mItems) {
            if (it.page > index) it.page--;
        }
        for (int i = 0; i < mPages.size(); i++) {
            PageRoot root = mPageViews.get(mPages.get(i).id);
            if (root != null) root.pageIndex = i;
        }

        if (mHomeId == spec.id) {
            mHomeIndex = 0;
            mHomeId = mPages.isEmpty() ? 0 : mPages.get(0).id;
        } else {
            int h = getPageIndexById(mHomeId);
            if (h >= 0) mHomeIndex = h;
        }

        if (mActiveIndex >= mPages.size()) mActiveIndex = mPages.size() - 1;
        save();
        relayoutActive();
        return true;
    }

    // -------------------------------------------------------------- page view

    public View createPageView(int index) {
        if (index < 0 || index >= mPages.size()) return new FrameLayout(mActivity);
        int pageId = mPages.get(index).id;
        PageRoot root = mPageViews.get(pageId);
        if (root == null) {
            root = new PageRoot(mActivity, pageId);
            root.pageIndex = index;
            mPageViews.put(pageId, root);
        }
        return root;
    }

    public void setActivePage(int index) {
        int previousId = mActivePageId;
        mActiveIndex = index;
        mActivePageId = getPageId(index);
        mEditItemId = 0;
        if (previousId != mActivePageId) {
            PageRoot old = mPageViews.get(previousId);
            if (old != null) old.canvas.removeAllViews();
        }
        if (index < 0) return;
        PageRoot root = mPageViews.get(mActivePageId);
        if (root != null) relayoutPage(index);
        ensureListening(true);
    }

    public void onSizeChanged(int w, int h) {
        computeGeometry(w, h);
        relayoutPage(mActiveIndex);
    }

    public void onActivityResume() {
        mForeground = true;
        if (mListener != null) mListener.onPagingLocked(false);
        ensureListening(true);
    }

    public void onActivityPause() {
        mForeground = false;
        if (mListener != null) mListener.onPagingLocked(false);
        ensureListening(false);
    }

    private void ensureListening(boolean start) {
        boolean shouldListen = start && mForeground
                && getPageType(mActiveIndex) == CockpitPager.TYPE_WIDGET;
        try {
            if (shouldListen && !mListening) {
                mHost.startListening();
                mListening = true;
            } else if (!shouldListen && mListening) {
                mHost.stopListening();
                mListening = false;
            }
        } catch (Throwable e) {
            Log.w(TAG, "AppWidgetHost listening state failed", e);
        }
    }

    private void computeGeometry(int w, int h) {
        if (w <= 0 || h <= 0) return;
        mScale = Math.min(w / 960f, h / 1080f);
        if (mScale <= 0f) mScale = 1f;

        mLeft = Math.round(16f * mScale);
        mRight = w - Math.round(16f * mScale);
        mTop = Math.round(52f * mScale);
        mBottom = h - CockpitLayout.RESERVED_BOTTOM_PX - Math.round(12f * mScale)
                - Math.round(CockpitLayout.PAGE_BAR_BASE_PX * mScale);
        mGap = Math.round(12f * mScale);

        mCellW = Math.max(1, (mRight - mLeft - (COLS - 1) * mGap) / COLS);
        mCellH = Math.max(1, (mBottom - mTop - (ROWS - 1) * mGap) / ROWS);
    }

    private int colToX(int col) {
        return mLeft + col * (mCellW + mGap);
    }

    private int rowToY(int row) {
        return mTop + row * (mCellH + mGap);
    }

    private int spanToW(int colSpan) {
        return colSpan * mCellW + (colSpan - 1) * mGap;
    }

    private int spanToH(int rowSpan) {
        return rowSpan * mCellH + (rowSpan - 1) * mGap;
    }

    private int xToCol(int x, int colSpan) {
        int c = Math.round((float) (x - mLeft) / Math.max(1, mCellW + mGap));
        return clamp(c, 0, COLS - Math.max(1, colSpan));
    }

    private int yToRow(int y, int rowSpan) {
        int r = Math.round((float) (y - mTop) / Math.max(1, mCellH + mGap));
        return clamp(r, 0, ROWS - Math.max(1, rowSpan));
    }

    private int wToColSpan(int w) {
        int span = Math.round((float) (w + mGap) / Math.max(1, mCellW + mGap));
        return clamp(span, 1, COLS);
    }

    private int hToRowSpan(int h) {
        int span = Math.round((float) (h + mGap) / Math.max(1, mCellH + mGap));
        return clamp(span, 1, ROWS);
    }

    private static int clamp(int v, int min, int max) {
        if (max < min) return min;
        return Math.max(min, Math.min(max, v));
    }

    /** Minimum 48dp touch target, also comfortable on the 960px design canvas. */
    private int touchSize() {
        return Math.max(Math.round(52f * mScale), CockpitLayout.dp(mActivity, 48));
    }

    private static float clampF(float v, float min, float max) {
        if (max < min) return min;
        return Math.max(min, Math.min(max, v));
    }

    // ------------------------------------------------------------- relayout

    private void relayoutPage(int index) {
        if (index < 0 || index >= mPages.size()) return;
        PageSpec spec = mPages.get(index);
        PageRoot root = mPageViews.get(spec.id);
        if (root == null) return;

        root.pageIndex = index;
        root.canvas.removeAllViews();
        if (index != mActiveIndex) return;

        List<GridItem> snapshot = new ArrayList<GridItem>();
        for (GridItem it : mItems) {
            if (it.pageId == spec.id) snapshot.add(it);
        }

        for (GridItem it : snapshot) {
            View v = buildItemView(it, root.canvas);
            int x = colToX(it.col);
            int y = rowToY(it.row);
            int w = spanToW(it.colSpan);
            int h = spanToH(it.rowSpan);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
            lp.leftMargin = x;
            lp.topMargin = y;
            lp.gravity = Gravity.TOP | Gravity.LEFT;
            root.canvas.addView(v, lp);
        }
    }

    private void relayoutActive() {
        relayoutPage(mActiveIndex);
    }

    // -------------------------------------------------------------- items

    private GridItem findItemById(int itemId) {
        for (GridItem it : mItems) {
            if (it.itemId == itemId) return it;
        }
        return null;
    }

    private GridItem findItemAt(int pageId, int col, int row) {
        for (GridItem it : mItems) {
            if (it.pageId != pageId) continue;
            if (col >= it.col && col < it.col + it.colSpan
                    && row >= it.row && row < it.row + it.rowSpan) {
                return it;
            }
        }
        return null;
    }

    private boolean overlapsAny(int pageId, GridItem ignore, int c, int r, int cs, int rs) {
        for (GridItem it : mItems) {
            if (it == ignore || it.pageId != pageId) continue;
            if (c < it.col + it.colSpan && c + cs > it.col
                    && r < it.row + it.rowSpan && r + rs > it.row) {
                return true;
            }
        }
        return false;
    }

    private int[] findFreeCell(int pageId, int cs, int rs) {
        for (int r = 0; r <= ROWS - rs; r++) {
            for (int c = 0; c <= COLS - cs; c++) {
                if (!overlapsAny(pageId, null, c, r, cs, rs)) {
                    return new int[]{c, r, cs, rs};
                }
            }
        }
        return null;
    }

    private int[] findFreeSpanAndPos(int pageId, int prefCs, int prefRs) {
        int[][] candidates = new int[][]{
                {prefCs, prefRs}, {4, 2}, {4, 1}, {3, 2}, {2, 2}, {3, 1}, {2, 1}, {1, 1}
        };
        for (int[] cand : candidates) {
            int cs = clamp(cand[0], 1, COLS);
            int rs = clamp(cand[1], 1, ROWS);
            int[] spot = findFreeCell(pageId, cs, rs);
            if (spot != null) return spot;
        }
        return null;
    }

    // --------------------------------------------------------- add operations

    public void addApp(String pkg, String act, String label) {
        if (pkg == null || pkg.isEmpty()) return;
        int pageId = getPageId(mActiveIndex);
        int[] spot = findFreeCell(pageId, 1, 1);
        if (spot == null) return;

        GridItem it = new GridItem();
        it.type = GridItem.TYPE_APP;
        it.itemId = mNextItemId++;
        it.page = mActiveIndex;
        it.pageId = pageId;
        it.col = spot[0];
        it.row = spot[1];
        it.colSpan = 1;
        it.rowSpan = 1;
        it.packageName = pkg;
        it.activityName = act == null ? "" : act;
        it.label = label == null ? AppIconCache.getLabel(mActivity, pkg, act) : label;
        mItems.add(it);
        save();
        relayoutActive();
    }

    public void createFolder(String name, List<GridItem.FolderApp> apps) {
        if (apps == null || apps.size() < 2) return;
        int pageId = getPageId(mActiveIndex);
        int[] spot = findFreeCell(pageId, 1, 1);
        if (spot == null) return;

        GridItem it = new GridItem();
        it.type = GridItem.TYPE_FOLDER;
        it.itemId = mNextItemId++;
        it.page = mActiveIndex;
        it.pageId = pageId;
        it.col = spot[0];
        it.row = spot[1];
        it.colSpan = 1;
        it.rowSpan = 1;
        it.folderName = name == null || name.trim().isEmpty() ? "Folder" : name.trim();
        it.apps.addAll(apps);
        mItems.add(it);
        save();
        relayoutActive();
    }

    public void addWidget(final String providerStr) {
        if (providerStr == null || providerStr.trim().isEmpty()) return;
        final ComponentName cn = ComponentName.unflattenFromString(providerStr.trim());
        if (cn == null) return;

        AppWidgetProviderInfo info = findProviderInfo(cn);
        if (info == null) return;

        final int widgetId;
        try {
            widgetId = mHost.allocateAppWidgetId();
        } catch (Throwable e) {
            Log.e(TAG, "allocateAppWidgetId failed", e);
            return;
        }

        boolean bound = false;
        try {
            bound = mAwm.bindAppWidgetIdIfAllowed(widgetId, cn);
        } catch (Throwable e) {
            Log.w(TAG, "bindAppWidgetIdIfAllowed threw", e);
        }

        if (!bound) {
            mPendingWidgetId = widgetId;
            mPendingProvider = providerStr.trim();
            mUi.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent bind = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);
                        bind.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
                        bind.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, cn);
                        mActivity.startActivityForResult(bind, REQ_BIND_WIDGET);
                    } catch (Throwable err) {
                        Log.e(TAG, "ACTION_APPWIDGET_BIND failed", err);
                        safeDeleteWidgetId(widgetId);
                    }
                }
            });
            return;
        }

        handleBoundWidget(widgetId, providerStr.trim(), info);
    }

    private void handleBoundWidget(final int widgetId, final String providerStr,
                                   final AppWidgetProviderInfo info) {
        if (info != null && info.configure != null) {
            mPendingWidgetId = widgetId;
            mPendingProvider = providerStr;
            mUi.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        mHost.startAppWidgetConfigureActivityForResult(
                                mActivity, widgetId, 0, REQ_CONFIGURE_WIDGET, null);
                    } catch (Throwable err) {
                        Log.w(TAG, "Configure activity skipped", err);
                        finishAddWidget(widgetId, providerStr);
                    }
                }
            });
            return;
        }
        mUi.post(new Runnable() {
            @Override
            public void run() {
                finishAddWidget(widgetId, providerStr);
            }
        });
    }

    public boolean onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQ_BIND_WIDGET && requestCode != REQ_CONFIGURE_WIDGET) {
            return false;
        }

        int id = mPendingWidgetId;
        String prov = mPendingProvider;
        if (data != null) {
            int extra = data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
            if (extra != AppWidgetManager.INVALID_APPWIDGET_ID) id = extra;
        }
        mPendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
        mPendingProvider = null;

        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return true;

        if (resultCode != Activity.RESULT_OK) {
            safeDeleteWidgetId(id);
            return true;
        }

        AppWidgetProviderInfo info = mAwm.getAppWidgetInfo(id);
        if (info == null && prov != null) {
            ComponentName cn = ComponentName.unflattenFromString(prov);
            if (cn != null) info = findProviderInfo(cn);
        }

        if (requestCode == REQ_BIND_WIDGET && info != null && info.configure != null) {
            handleBoundWidget(id, prov != null ? prov : info.provider.flattenToString(), info);
        } else {
            finishAddWidget(id, prov != null ? prov : (info != null
                    ? info.provider.flattenToString() : ""));
        }
        return true;
    }

    private void finishAddWidget(int widgetId, String providerStr) {
        int pageId = getPageId(mActiveIndex);
        int[] spot = findFreeSpanAndPos(pageId, DEFAULT_WIDGET_COLS, DEFAULT_WIDGET_ROWS);
        if (spot == null) {
            safeDeleteWidgetId(widgetId);
            return;
        }
        GridItem it = new GridItem();
        it.type = GridItem.TYPE_WIDGET;
        it.itemId = mNextItemId++;
        it.page = mActiveIndex;
        it.pageId = pageId;
        it.col = spot[0];
        it.row = spot[1];
        it.colSpan = spot[2];
        it.rowSpan = spot[3];
        it.appWidgetId = widgetId;
        it.provider = providerStr == null ? "" : providerStr;
        mItems.add(it);
        save();
        relayoutActive();
    }

    private AppWidgetProviderInfo findProviderInfo(ComponentName cn) {
        try {
            List<AppWidgetProviderInfo> list = mAwm.getInstalledProviders();
            if (list != null) {
                for (AppWidgetProviderInfo p : list) {
                    if (p != null && cn.equals(p.provider)) return p;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void safeDeleteWidgetId(int id) {
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return;
        try {
            mHost.deleteAppWidgetId(id);
        } catch (Throwable ignored) {
        }
    }

    // -------------------------------------------------------------- view build

    private View buildItemView(final GridItem item, ViewGroup parent) {
        FrameLayout frame;
        if (item.isWidget()) {
            frame = new WidgetCardFrame(mActivity, item.itemId);
            buildWidgetContent(item, frame);
        } else {
            frame = new FrameLayout(mActivity);
            View content = GridItemView.build(mActivity, item, mScale);
            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            int pad = Math.round(6f * mScale);
            clp.leftMargin = pad;
            clp.rightMargin = pad;
            frame.addView(content, clp);
            attachAppTouch(item, frame);
        }
        frame.setTag(item.itemId);

        if (item.itemId == mEditItemId && item.isWidget()) {
            attachWidgetEditControls(item, frame);
        }
        return frame;
    }

    private void buildWidgetContent(final GridItem item, FrameLayout frame) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.TRANSPARENT);
        bg.setCornerRadius(18f * mScale);
        bg.setStroke(Math.max(1, Math.round(mScale)), Color.parseColor("#2A2A2A"));
        frame.setBackground(bg);

        AppWidgetProviderInfo info = mAwm.getAppWidgetInfo(item.appWidgetId);
        if (info == null) {
            TextView tv = new TextView(mActivity);
            tv.setText("Widget unavailable");
            tv.setTextColor(Color.parseColor("#9E9E9E"));
            tv.setTextSize(12f);
            tv.setGravity(Gravity.CENTER);
            frame.addView(tv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            return;
        }

        try {
            AppWidgetHostView host = mHost.createView(mActivity, item.appWidgetId, info);
            host.setAppWidget(item.appWidgetId, info);

            int w = spanToW(item.colSpan);
            int h = spanToH(item.rowSpan);
            Rect pad = AppWidgetHostView.getDefaultPaddingForWidget(
                    mActivity, info.provider, null);
            if (pad == null) pad = new Rect();
            int innerW = Math.max(40, w - pad.left - pad.right);
            int innerH = Math.max(40, h - pad.top - pad.bottom);
            updateWidgetSizeOptions(item.appWidgetId, host, innerW, innerH);

            frame.addView(host, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
        } catch (Throwable e) {
            Log.w(TAG, "createView failed for widget " + item.appWidgetId, e);
        }
    }

    private void updateWidgetSizeOptions(int appWidgetId, AppWidgetHostView host,
                                         int wPx, int hPx) {
        float density = mActivity.getResources().getDisplayMetrics().density;
        if (density <= 0f) density = 1f;
        int wDp = Math.max(40, Math.round(wPx / density));
        int hDp = Math.max(40, Math.round(hPx / density));
        Bundle options = new Bundle();
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wDp);
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, hDp);
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, wDp);
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, hDp);
        try {
            mAwm.updateAppWidgetOptions(appWidgetId, options);
        } catch (Throwable ignored) {
        }
        if (host != null) {
            try {
                host.updateAppWidgetSize(options, wDp, hDp, wDp, hDp);
            } catch (Throwable ignored) {
            }
        }
    }

    // ------------------------------------------------------- widget gestures

    private void attachWidgetLongPress(final GridItem item, final FrameLayout frame) {
        frame.setOnTouchListener(new View.OnTouchListener() {
            private float downX, downY;
            private boolean fired = false;
            private final Runnable longPress = new Runnable() {
                @Override
                public void run() {
                    if (mEditItemId == item.itemId) return;
                    fired = true;
                    try {
                        frame.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    } catch (Throwable ignored) {
                    }
                    mEditItemId = item.itemId;
                    relayoutActive();
                }
            };

            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                int action = ev.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    downX = ev.getRawX();
                    downY = ev.getRawY();
                    fired = false;
                    mUi.removeCallbacks(longPress);
                    mUi.postDelayed(longPress, 600L);
                } else if (action == MotionEvent.ACTION_MOVE) {
                    if (Math.abs(ev.getRawX() - downX) > 24f
                            || Math.abs(ev.getRawY() - downY) > 24f) {
                        mUi.removeCallbacks(longPress);
                    }
                } else if (action == MotionEvent.ACTION_UP
                        || action == MotionEvent.ACTION_CANCEL) {
                    mUi.removeCallbacks(longPress);
                    if (fired) {
                        fired = false;
                        return true;
                    }
                }
                return false;
            }
        });
    }

    private void attachWidgetEditControls(final GridItem item, final FrameLayout frame) {
        GradientDrawable editBg = new GradientDrawable();
        editBg.setColor(Color.parseColor("#1A4DB6AC"));
        editBg.setCornerRadius(18f * mScale);
        editBg.setStroke(Math.max(2, Math.round(2f * mScale)), DarkPanel.ACCENT);
        frame.setBackground(editBg);

        final View move = new View(mActivity);
        move.setBackgroundColor(Color.TRANSPARENT);
        frame.addView(move, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        View.OnTouchListener drag = new View.OnTouchListener() {
            private float downX, downY;
            private int startCol, startRow;

            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                ViewParent parent = frame.getParent();
                int action = ev.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    lockPager(true);
                    if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                    downX = ev.getRawX();
                    downY = ev.getRawY();
                    startCol = item.col;
                    startRow = item.row;
                    return true;
                } else if (action == MotionEvent.ACTION_MOVE) {
                    int dx = Math.round((ev.getRawX() - downX) / mScale);
                    int dy = Math.round((ev.getRawY() - downY) / mScale);
                    int newCol = clamp(startCol + Math.round(dx / Math.max(1, mCellW + mGap)),
                            0, COLS - item.colSpan);
                    int newRow = clamp(startRow + Math.round(dy / Math.max(1, mCellH + mGap)),
                            0, ROWS - item.rowSpan);
                    if (!overlapsAny(item.pageId, item, newCol, newRow,
                            item.colSpan, item.rowSpan)) {
                        item.col = newCol;
                        item.row = newRow;
                        applyLivePositions();
                    }
                    return true;
                } else if (action == MotionEvent.ACTION_UP
                        || action == MotionEvent.ACTION_CANCEL) {
                    lockPager(false);
                    if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                    commitLayout();
                    return true;
                }
                return false;
            }
        };
        move.setOnTouchListener(drag);

        addHandle(frame, item, "\u25E2", Gravity.BOTTOM | Gravity.RIGHT, 1, 1, drag);
        addHandle(frame, item, "\u25E4", Gravity.TOP | Gravity.LEFT, -1, -1, drag);
        addHandle(frame, item, "\u25E3", Gravity.BOTTOM | Gravity.LEFT, -1, 1, drag);
        addHandle(frame, item, "\u25E5", Gravity.TOP | Gravity.RIGHT, 1, -1, drag);

        TextView del = new TextView(mActivity);
        del.setText("\u2715");
        del.setTextColor(DarkPanel.DANGER);
        del.setTextSize(18f);
        del.setGravity(Gravity.CENTER);
        del.setBackground(DarkPanel.rounded(mActivity, Color.parseColor("#2A1515"), 12,
                Color.parseColor("#8A3B3B")));
        int dsz = touchSize();
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(dsz, dsz);
        dlp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        dlp.topMargin = Math.round(6f * mScale);
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                removeItem(item);
            }
        });
        frame.addView(del, dlp);

        TextView done = new TextView(mActivity);
        done.setText("\u2713");
        done.setTextColor(Color.parseColor("#0A0A0A"));
        done.setTextSize(18f);
        done.setGravity(Gravity.CENTER);
        done.setBackground(DarkPanel.rounded(mActivity, DarkPanel.ACCENT, 12, 0));
        FrameLayout.LayoutParams dlp2 = new FrameLayout.LayoutParams(dsz, dsz);
        dlp2.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        dlp2.bottomMargin = Math.round(6f * mScale);
        done.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mEditItemId = 0;
                relayoutActive();
            }
        });
        frame.addView(done, dlp2);
    }

    private void addHandle(final FrameLayout frame, final GridItem item, String glyph,
                           int gravity, final int hx, final int hy,
                           final View.OnTouchListener fallback) {
        TextView handle = new TextView(mActivity);
        handle.setText(glyph);
        handle.setTextColor(DarkPanel.ACCENT);
        handle.setTextSize(20f);
        handle.setGravity(Gravity.CENTER);
        int size = touchSize();
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size);
        lp.gravity = gravity;
        frame.addView(handle, lp);

        handle.setOnTouchListener(new View.OnTouchListener() {
            private float downX, downY;
            private int startCol, startRow, startCs, startRs;

            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                ViewParent parent = frame.getParent();
                int action = ev.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    lockPager(true);
                    if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                    downX = ev.getRawX();
                    downY = ev.getRawY();
                    startCol = item.col;
                    startRow = item.row;
                    startCs = item.colSpan;
                    startRs = item.rowSpan;
                    return true;
                } else if (action == MotionEvent.ACTION_MOVE) {
                    int dx = Math.round((ev.getRawX() - downX) / mScale);
                    int dy = Math.round((ev.getRawY() - downY) / mScale);
                    int dcs = Math.round((float) dx / Math.max(1, mCellW + mGap));
                    int drs = Math.round((float) dy / Math.max(1, mCellH + mGap));

                    int newCol = item.col;
                    int newRow = item.row;
                    int newCs = item.colSpan;
                    int newRs = item.rowSpan;

                    if (hx > 0) {
                        newCs = clamp(startCs + dcs, 1, COLS - startCol);
                    } else {
                        newCol = clamp(startCol + dcs, 0, startCol + startCs - 1);
                        newCs = startCol + startCs - newCol;
                    }
                    if (hy > 0) {
                        newRs = clamp(startRs + drs, 1, ROWS - startRow);
                    } else {
                        newRow = clamp(startRow + drs, 0, startRow + startRs - 1);
                        newRs = startRow + startRs - newRow;
                    }

                    if (!overlapsAny(item.pageId, item, newCol, newRow, newCs, newRs)) {
                        item.col = newCol;
                        item.row = newRow;
                        item.colSpan = newCs;
                        item.rowSpan = newRs;
                        applyLivePositions();
                    }
                    return true;
                } else if (action == MotionEvent.ACTION_UP
                        || action == MotionEvent.ACTION_CANCEL) {
                    lockPager(false);
                    if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                    commitLayout();
                    return true;
                }
                return false;
            }
        });
    }

    private void applyLivePositions() {
        PageRoot root = mPageViews.get(mActivePageId);
        if (root == null) return;
        for (int i = 0; i < root.canvas.getChildCount(); i++) {
            View child = root.canvas.getChildAt(i);
            Object tag = child.getTag();
            if (!(tag instanceof Integer)) continue;
            GridItem it = findItemById((Integer) tag);
            if (it == null) continue;
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) child.getLayoutParams();
            lp.leftMargin = colToX(it.col);
            lp.topMargin = rowToY(it.row);
            lp.width = spanToW(it.colSpan);
            lp.height = spanToH(it.rowSpan);
            child.setLayoutParams(lp);
        }
    }

    private void commitLayout() {
        save();
        relayoutActive();
    }

    // ------------------------------------------------------- app/folder gestures

    private void attachAppTouch(final GridItem item, final FrameLayout frame) {
        frame.setOnTouchListener(new View.OnTouchListener() {
            private float downX, downY;
            private boolean dragging = false;
            private boolean longFired = false;
            private boolean moved = false;
            private GridItem target;

            private final Runnable longPress = new Runnable() {
                @Override
                public void run() {
                    if (dragging) return;
                    longFired = true;
                    dragging = true;
                    try {
                        frame.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    } catch (Throwable ignored) {
                    }
                    frame.setScaleX(1.08f);
                    frame.setScaleY(1.08f);
                    frame.setAlpha(0.9f);
                    frame.setElevation(12f);
                    lockPager(true);
                    ViewParent p = frame.getParent();
                    if (p != null) p.requestDisallowInterceptTouchEvent(true);
                }
            };

            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                int action = ev.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    downX = ev.getRawX();
                    downY = ev.getRawY();
                    dragging = false;
                    longFired = false;
                    moved = false;
                    target = null;
                    mUi.removeCallbacks(longPress);
                    mUi.postDelayed(longPress, 520L);
                } else if (action == MotionEvent.ACTION_MOVE) {
                    if (!dragging) {
                        if (Math.abs(ev.getRawX() - downX) > 24f
                                || Math.abs(ev.getRawY() - downY) > 24f) {
                            mUi.removeCallbacks(longPress);
                        }
                    } else {
                        float tx = ev.getRawX() - downX;
                        float ty = ev.getRawY() - downY;
                        if (Math.abs(tx) > 12f || Math.abs(ty) > 12f) moved = true;
                        tx = clampF(tx, mLeft - frame.getLeft(), mRight - frame.getRight());
                        ty = clampF(ty, mTop - frame.getTop(), mBottom - frame.getBottom());
                        frame.setTranslationX(tx);
                        frame.setTranslationY(ty);
                        updateDropTarget(item, frame, ev.getRawX(), ev.getRawY());
                    }
                } else if (action == MotionEvent.ACTION_UP
                        || action == MotionEvent.ACTION_CANCEL) {
                    mUi.removeCallbacks(longPress);
                    if (dragging) {
                        if (!moved && action == MotionEvent.ACTION_UP) {
                            // Long-press without dragging: offer removal.
                            frame.setTranslationX(0f);
                            frame.setTranslationY(0f);
                            frame.setScaleX(1f);
                            frame.setScaleY(1f);
                            frame.setAlpha(1f);
                            frame.setElevation(0f);
                            PageRoot root = mPageViews.get(mActivePageId);
                            if (root != null) root.hideHalo();
                            dragging = false;
                            lockPager(false);
                            confirmRemove(item);
                            return true;
                        }
                        finishDrop(item, frame);
                        dragging = false;
                        lockPager(false);
                        return true;
                    }
                    if (!longFired && action == MotionEvent.ACTION_UP) {
                        if (item.isFolder()) openFolder(item);
                        else launchApp(item.packageName, item.activityName);
                        return true;
                    }
                }
                return true;
            }
        });
    }

    private void updateDropTarget(GridItem dragged, FrameLayout frame, float rawX, float rawY) {
        ViewParent parent = frame.getParent();
        if (!(parent instanceof View)) return;
        View canvas = (View) parent;
        int[] loc = new int[2];
        canvas.getLocationOnScreen(loc);
        int x = Math.round(rawX - loc[0]);
        int y = Math.round(rawY - loc[1]);
        int col = clamp(xToCol(x, 1), 0, COLS - 1);
        int row = clamp(yToRow(y, 1), 0, ROWS - 1);
        GridItem hit = findItemAt(mActivePageId, col, row);
        if (hit == dragged) hit = null;
        if (hit != null && hit.isWidget()) hit = null;
        PageRoot root = mPageViews.get(mActivePageId);
        if (root != null) {
            if (hit != null) root.showHalo(hit);
            else root.hideHalo();
        }
        if (hit != null) {
            frame.setAlpha(0.75f);
        } else {
            frame.setAlpha(0.9f);
        }
    }

    private void finishDrop(GridItem dragged, FrameLayout frame) {
        PageRoot root = mPageViews.get(mActivePageId);
        if (root != null) root.hideHalo();

        float tx = frame.getTranslationX();
        float ty = frame.getTranslationY();
        frame.setTranslationX(0f);
        frame.setTranslationY(0f);
        frame.setScaleX(1f);
        frame.setScaleY(1f);
        frame.setAlpha(1f);
        frame.setElevation(0f);

        int x = Math.round(frame.getLeft() + tx + frame.getWidth() / 2f);
        int y = Math.round(frame.getTop() + ty + frame.getHeight() / 2f);
        int col = clamp(xToCol(x, 1), 0, COLS - 1);
        int row = clamp(yToRow(y, 1), 0, ROWS - 1);

        GridItem hit = findItemAt(mActivePageId, col, row);
        if (hit != null && hit != dragged) {
            if (dragged.isApp() && hit.isApp()) {
                mergeIntoFolder(dragged, hit);
                return;
            }
            if (dragged.isApp() && hit.isFolder()) {
                addAppToFolder(dragged, hit);
                return;
            }
            if (dragged.isFolder() && hit.isApp()) {
                // folder dropped on an app: absorb the app
                if (!folderContains(dragged, hit.packageName, hit.activityName)) {
                    dragged.apps.add(new GridItem.FolderApp(
                            hit.packageName, hit.activityName, hit.label));
                }
                mItems.remove(hit);
                dragged.col = hit.col;
                dragged.row = hit.row;
                save();
                relayoutActive();
                return;
            }
            // widget or folder on folder -> reject
            return;
        }

        dragged.col = col;
        dragged.row = row;
        save();
        relayoutActive();
    }

    private void mergeIntoFolder(GridItem source, GridItem target) {
        GridItem folder = new GridItem();
        folder.type = GridItem.TYPE_FOLDER;
        folder.itemId = mNextItemId++;
        folder.page = target.page;
        folder.pageId = target.pageId;
        folder.col = target.col;
        folder.row = target.row;
        folder.colSpan = 1;
        folder.rowSpan = 1;
        folder.folderName = "Folder";
        folder.apps.add(new GridItem.FolderApp(
                target.packageName, target.activityName, target.label));
        folder.apps.add(new GridItem.FolderApp(
                source.packageName, source.activityName, source.label));
        mItems.remove(target);
        mItems.remove(source);
        mItems.add(folder);
        save();
        relayoutActive();
    }

    private void addAppToFolder(GridItem app, GridItem folder) {
        if (!folderContains(folder, app.packageName, app.activityName)) {
            folder.apps.add(new GridItem.FolderApp(
                    app.packageName, app.activityName, app.label));
        }
        mItems.remove(app);
        save();
        relayoutActive();
    }

    private boolean folderContains(GridItem folder, String pkg, String act) {
        if (folder == null) return false;
        for (GridItem.FolderApp a : folder.apps) {
            if (a.packageName.equals(pkg)
                    && (act == null || act.isEmpty() || a.activityName.equals(act))) {
                return true;
            }
        }
        return false;
    }

    private void openFolder(final GridItem folder) {
        FolderPopup popup = new FolderPopup(mActivity, folder, new FolderPopup.Listener() {
            @Override
            public void onRename(String newName) {
                save();
                relayoutActive();
            }

            @Override
            public void onAddApps(ArrayList<GridItem.FolderApp> apps) {
                save();
                relayoutActive();
            }

            @Override
            public void onRemoveApp(GridItem.FolderApp app) {
                if (folder.apps.isEmpty()) {
                    mItems.remove(folder);
                }
                save();
                relayoutActive();
            }
        });
        popup.show();
    }

    private void launchApp(String pkg, String act) {
        if (pkg == null || pkg.isEmpty()) return;
        Intent intent = null;
        try {
            intent = mActivity.getPackageManager().getLaunchIntentForPackage(pkg);
        } catch (Throwable ignored) {
        }
        if (intent == null && act != null && !act.isEmpty()) {
            intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            intent.setComponent(new ComponentName(pkg, act));
        }
        if (intent == null) return;
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            mActivity.startActivity(intent);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------- removal

    private void removeItem(GridItem item) {
        if (item == null) return;
        if (item.isWidget()) safeDeleteWidgetId(item.appWidgetId);
        mItems.remove(item);
        if (mEditItemId == item.itemId) mEditItemId = 0;
        save();
        relayoutActive();
    }

    /** Small confirmation shown after a long-press that did not turn into a drag. */
    private void confirmRemove(final GridItem item) {
        final LinearLayout panel = DarkPanel.panel(mActivity);
        panel.addView(DarkPanel.title(mActivity, "Remove from page?"));

        TextView name = new TextView(mActivity);
        String label = item.isFolder()
                ? (item.folderName == null || item.folderName.isEmpty() ? "Folder" : item.folderName)
                : (item.label == null || item.label.isEmpty()
                    ? AppIconCache.getLabel(mActivity, item.packageName, item.activityName)
                    : item.label);
        name.setText(label);
        name.setTextColor(DarkPanel.TEXT);
        name.setTextSize(15f);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        int pad = CockpitLayout.dp(mActivity, 10);
        name.setPadding(pad, pad, pad, pad);
        panel.addView(name, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, CockpitLayout.dp(mActivity, 48)));

        LinearLayout row = new LinearLayout(mActivity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        row.setPadding(0, CockpitLayout.dp(mActivity, 8), 0, 0);

        final Dialog[] holder = new Dialog[1];

        TextView cancel = new TextView(mActivity);
        cancel.setText("Cancel");
        cancel.setTextColor(DarkPanel.TEXT);
        cancel.setTextSize(14f);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(DarkPanel.rounded(mActivity, DarkPanel.BG_ROW, 12, DarkPanel.BORDER));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                CockpitLayout.dp(mActivity, 110), CockpitLayout.dp(mActivity, 52));
        clp.rightMargin = CockpitLayout.dp(mActivity, 10);
        row.addView(cancel, clp);

        TextView del = new TextView(mActivity);
        del.setText("Remove");
        del.setTextColor(Color.parseColor("#0A0A0A"));
        del.setTextSize(14f);
        del.setGravity(Gravity.CENTER);
        del.setBackground(DarkPanel.rounded(mActivity, DarkPanel.DANGER, 12, 0));
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
                removeItem(item);
            }
        });
        row.addView(del, new LinearLayout.LayoutParams(
                CockpitLayout.dp(mActivity, 130), CockpitLayout.dp(mActivity, 52)));

        panel.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        holder[0] = DarkPanel.show(mActivity, panel, true);
    }

    // ------------------------------------------------------------- pager lock

    private void lockPager(boolean locked) {
        if (mListener != null) mListener.onPagingLocked(locked);
    }

    // ------------------------------------------------------------- page root

    /**
     * Widget container that detects a 600ms long-press without stealing the
     * inner RemoteViews touches (play buttons, toggles...).
     */
    private final class WidgetCardFrame extends FrameLayout {
        private final int itemId;
        private float downX, downY;
        private boolean fired;

        private final Runnable longPress = new Runnable() {
            @Override
            public void run() {
                if (mEditItemId == itemId) return;
                fired = true;
                try {
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                } catch (Throwable ignored) {
                }
                long now = android.os.SystemClock.uptimeMillis();
                MotionEvent cancel = MotionEvent.obtain(now, now,
                        MotionEvent.ACTION_CANCEL, 0f, 0f, 0);
                for (int i = 0; i < getChildCount(); i++) {
                    getChildAt(i).dispatchTouchEvent(cancel);
                }
                cancel.recycle();
                mEditItemId = itemId;
                relayoutActive();
            }
        };

        WidgetCardFrame(Context ctx, int itemId) {
            super(ctx);
            this.itemId = itemId;
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent ev) {
            if (mEditItemId == itemId) {
                return super.dispatchTouchEvent(ev);
            }
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downX = ev.getRawX();
                downY = ev.getRawY();
                fired = false;
                mUi.removeCallbacks(longPress);
                mUi.postDelayed(longPress, 600L);
            } else if (action == MotionEvent.ACTION_MOVE) {
                if (Math.abs(ev.getRawX() - downX) > 24f
                        || Math.abs(ev.getRawY() - downY) > 24f) {
                    mUi.removeCallbacks(longPress);
                }
            } else if (action == MotionEvent.ACTION_UP
                    || action == MotionEvent.ACTION_CANCEL) {
                mUi.removeCallbacks(longPress);
                if (fired) {
                    fired = false;
                    return true;
                }
            }
            return super.dispatchTouchEvent(ev);
        }
    }

    private final class PageRoot extends FrameLayout {
        final int pageId;
        final FrameLayout canvas;
        final View halo;
        int pageIndex;

        private float downX, downY;
        private final Runnable emptyLongPress = new Runnable() {
            @Override
            public void run() {
                if (mListener != null) mListener.onRequestAddMenu(pageIndex);
            }
        };

        PageRoot(Context ctx, int pageId) {
            super(ctx);
            this.pageId = pageId;
            setClickable(true);
            // Same petrol-green ambient backdrop as the 3D car page.
            setBackgroundColor(Color.parseColor("#000000"));
            CockpitBackdrop backdrop = new CockpitBackdrop(ctx);
            addView(backdrop, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            canvas = new FrameLayout(ctx);
            canvas.setBackgroundColor(Color.TRANSPARENT);
            addView(canvas, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));

            halo = new View(ctx);
            GradientDrawable haloBg = new GradientDrawable();
            haloBg.setColor(Color.TRANSPARENT);
            haloBg.setCornerRadius(18f * mScale);
            haloBg.setStroke(Math.max(2, Math.round(3f * mScale)), DarkPanel.ACCENT);
            halo.setBackground(haloBg);
            halo.setVisibility(View.GONE);
            FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(0, 0);
            hlp.gravity = Gravity.TOP | Gravity.LEFT;
            addView(halo, hlp);
        }

        void showHalo(GridItem target) {
            if (target == null) {
                hideHalo();
                return;
            }
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) halo.getLayoutParams();
            lp.leftMargin = colToX(target.col);
            lp.topMargin = rowToY(target.row);
            lp.width = spanToW(target.colSpan);
            lp.height = spanToH(target.rowSpan);
            halo.setLayoutParams(lp);
            halo.setVisibility(View.VISIBLE);
            halo.bringToFront();
        }

        void hideHalo() {
            halo.setVisibility(View.GONE);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            computeGeometry(w, h);
            relayoutPage(pageIndex);
        }

        private boolean hitsItem(float x, float y) {
            for (int i = 0; i < canvas.getChildCount(); i++) {
                View c = canvas.getChildAt(i);
                if (x >= c.getLeft() && x <= c.getRight()
                        && y >= c.getTop() && y <= c.getBottom()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent ev) {
            int action = ev.getActionMasked();
            float x = ev.getX();
            float y = ev.getY();

            if (action == MotionEvent.ACTION_DOWN) {
                downX = x;
                downY = y;
                mUi.removeCallbacks(emptyLongPress);
                if (!hitsItem(x, y)) {
                    if (mEditItemId != 0) {
                        mEditItemId = 0;
                        relayoutActive();
                    }
                    mUi.postDelayed(emptyLongPress, 620L);
                }
            } else if (action == MotionEvent.ACTION_MOVE) {
                if (Math.abs(x - downX) > 20f || Math.abs(y - downY) > 20f) {
                    mUi.removeCallbacks(emptyLongPress);
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                mUi.removeCallbacks(emptyLongPress);
            }
            return super.dispatchTouchEvent(ev);
        }
    }

    // ------------------------------------------------------------- persistence

    private void save() {
        try {
            JSONArray pages = new JSONArray();
            for (PageSpec p : mPages) {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("type", p.type);
                pages.put(o);
            }
            JSONArray items = new JSONArray();
            for (GridItem it : mItems) {
                items.put(it.toJson());
            }
            SharedPreferences sp = mActivity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            sp.edit()
                    .putString(KEY_PAGES, pages.toString())
                    .putString(KEY_ITEMS, items.toString())
                    .putInt(KEY_HOME_INDEX, mHomeIndex)
                    .putInt(KEY_HOME_ID, mHomeId)
                    .putInt(KEY_NEXT_PAGE_ID, mNextPageId)
                    .putInt(KEY_NEXT_ITEM_ID, mNextItemId)
                    .apply();
        } catch (Throwable e) {
            Log.w(TAG, "save failed", e);
        }
    }

    private void load() {
        SharedPreferences sp = mActivity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean firstRun = sp.getString(KEY_PAGES, null) == null;
        mPages.clear();
        mItems.clear();

        try {
            String rawPages = sp.getString(KEY_PAGES, null);
            if (rawPages != null) {
                JSONArray arr = new JSONArray(rawPages);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    int id = o.optInt("id", -1);
                    int type = o.optInt("type", CockpitPager.TYPE_WIDGET);
                    if (id < 0) continue;
                    mPages.add(new PageSpec(id, type));
                }
            }
        } catch (Throwable e) {
            Log.w(TAG, "load pages failed", e);
        }

        if (mPages.isEmpty()) {
            mPages.add(new PageSpec(mNextPageId++, CockpitPager.TYPE_MAIN_3D));
        }
        if (mPages.get(0).type != CockpitPager.TYPE_MAIN_3D) {
            mPages.add(0, new PageSpec(mNextPageId++, CockpitPager.TYPE_MAIN_3D));
        }

        // First launch: add one empty widget page. Without it the launcher has a
        // single page and a horizontal swipe looks broken because there is
        // nowhere to go.
        if (firstRun && mPages.size() == 1) {
            mPages.add(new PageSpec(mNextPageId++, CockpitPager.TYPE_WIDGET));
        }

        try {
            String rawItems = sp.getString(KEY_ITEMS, "[]");
            JSONArray arr = new JSONArray(rawItems);
            for (int i = 0; i < arr.length() && mItems.size() < MAX_ITEMS; i++) {
                GridItem it = GridItem.fromJson(arr.optJSONObject(i));
                if (it == null) continue;
                int idx = getPageIndexById(it.pageId);
                if (idx < 0) {
                    if (it.isWidget()) safeDeleteWidgetId(it.appWidgetId);
                    continue;
                }
                it.page = idx;
                it.colSpan = clamp(it.colSpan, 1, COLS);
                it.rowSpan = clamp(it.rowSpan, 1, ROWS);
                it.col = clamp(it.col, 0, COLS - it.colSpan);
                it.row = clamp(it.row, 0, ROWS - it.rowSpan);
                mItems.add(it);
            }
        } catch (Throwable e) {
            Log.w(TAG, "load items failed", e);
        }

        mNextPageId = Math.max(mNextPageId, sp.getInt(KEY_NEXT_PAGE_ID, mNextPageId));
        mNextItemId = Math.max(mNextItemId, sp.getInt(KEY_NEXT_ITEM_ID, mNextItemId));
        if (mNextItemId <= 0) mNextItemId = 1;

        mHomeId = sp.getInt(KEY_HOME_ID, mPages.get(0).id);
        int homeIdx = getPageIndexById(mHomeId);
        if (homeIdx < 0) {
            mHomeIndex = clamp(sp.getInt(KEY_HOME_INDEX, 0), 0, mPages.size() - 1);
            mHomeId = mPages.get(mHomeIndex).id;
        } else {
            mHomeIndex = homeIdx;
        }

        mActiveIndex = 0;
        mActivePageId = mPages.get(0).id;
        if (firstRun) save();
    }

    // ------------------------------------------------------------- widget list

    public String getInstalledWidgetsJson() {
        JSONArray arr = new JSONArray();
        try {
            android.content.pm.PackageManager pm = mActivity.getPackageManager();
            List<AppWidgetProviderInfo> providers = mAwm.getInstalledProviders();
            if (providers == null) return "[]";
            for (AppWidgetProviderInfo info : providers) {
                if (info == null || info.provider == null) continue;
                try {
                    JSONObject o = new JSONObject();
                    o.put("provider", info.provider.flattenToString());
                    o.put("pkg", info.provider.getPackageName());
                    CharSequence lbl = info.loadLabel(pm);
                    o.put("label", lbl != null ? lbl.toString() : info.provider.getPackageName());
                    arr.put(o);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return arr.toString();
    }
}
