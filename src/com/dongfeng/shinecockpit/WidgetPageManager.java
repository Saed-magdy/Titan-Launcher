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
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.SparseArray;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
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
 *  - 60 x 72 fine grid units (grid v3), computed from the real page size on
 *    every size change. App/folder tiles use the same fixed span as the five
 *    quick-app tiles on the 3D page (10 x 9 units).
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
    private static final String KEY_GRID_VERSION = "grid_version";

    private static final int HOST_ID = 0x5348;
    private static final int MAX_PAGES = 3; // Page 0 (3D) + max 2 extra Widget pages
    private static final int MAX_ITEMS = 60;
    private static final int GRID_VERSION = 3;
    private static final int COLS = 60;
    private static final int ROWS = 72;
    private static final int APP_COL_SPAN = 10;
    private static final int APP_ROW_SPAN = 9;
    private static final int DEFAULT_WIDGET_COLS = 60;
    private static final int DEFAULT_WIDGET_ROWS = 24;
    private static final int MIN_WIDGET_COLS = 9;
    private static final int MIN_WIDGET_ROWS = 6;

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
    private android.graphics.Rect mAddMenuAnchor = null;

    private float mScale = 1f;
    private int mLeft, mTop, mRight, mBottom, mGap, mCellW, mCellH;
    private int mLastW = 0, mLastH = 0;

    private int mPendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    private String mPendingProvider = null;

    private Listener mListener;
    private TitanBuiltInWidgetView.ActionHost mTitanHost;
    private TitanBuiltInWidgetView.LiveSnapshot mLastSnapshot;
    private final SparseArray<List<TitanBuiltInWidgetView>> mPageTitanViews = new SparseArray<List<TitanBuiltInWidgetView>>();
    private static final DecelerateInterpolator SMOOTH_EASE = new DecelerateInterpolator(2.0f);
    private boolean mLayoutLocked = false;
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

    public void setTitanActionHost(TitanBuiltInWidgetView.ActionHost host) {
        mTitanHost = host;
    }

    /** Returns the currently active widget-page index (0 = 3D page, 1+ = widget pages). */
    public int getActiveIndex() {
        return mActiveIndex;
    }

    public void setLayoutLocked(boolean locked) {
        mLayoutLocked = locked;
        if (locked && mEditItemId != 0) {
            exitEditMode();
        }
    }

    public boolean isLayoutLocked() {
        return mLayoutLocked;
    }

    public boolean isEditing() {
        return mEditItemId != 0;
    }

    public void exitEditMode() {
        if (mEditItemId != 0) {
            mEditItemId = 0;
            lockPager(false);
            relayoutActive();
        }
    }

    public void onActivityDestroy() {
        try {
            if (mListening) {
                mHost.stopListening();
                mListening = false;
            }
        } catch (Throwable ignored) {
        }
        mPageTitanViews.clear();
    }

    public void updateTitanWidgets(TitanBuiltInWidgetView.LiveSnapshot snap) {
        mLastSnapshot = snap;
        if (getPageType(mActiveIndex) != CockpitPager.TYPE_WIDGET) return;
        List<TitanBuiltInWidgetView> list = mPageTitanViews.get(mActivePageId);
        if (list == null) return;
        for (int i = 0; i < list.size(); i++) {
            TitanBuiltInWidgetView v = list.get(i);
            if (v != null) v.update(snap);
        }
    }

    public void refreshTitanWidgetsTheme(TitanBuiltInWidgetView.LiveSnapshot snap) {
        mLastSnapshot = snap;
        for (int p = 0; p < mPageTitanViews.size(); p++) {
            List<TitanBuiltInWidgetView> list = mPageTitanViews.valueAt(p);
            if (list == null) continue;
            for (int i = 0; i < list.size(); i++) {
                TitanBuiltInWidgetView v = list.get(i);
                if (v != null) v.rebuildThemeAndData(snap);
            }
        }
        if (mEditItemId != 0) relayoutActive();
    }

    public void refreshBackdrops() {
        for (PageRoot root : mPageViews.values()) {
            if (root != null && root.backdrop != null) {
                root.backdrop.refreshTheme();
            }
        }
    }

    public void refreshActivePage() {
        relayoutActive();
    }

    public void addTitanWidget(String widgetType, int colSpan, int rowSpan) {
        if (mLayoutLocked) {
            android.widget.Toast.makeText(mActivity, FluentTheme.t("layout_locked"), android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        int pageId = getPageId(mActiveIndex);
        int[] spot = findFreeSpanAndPos(pageId, colSpan, rowSpan);
        if (spot == null) { showNoSpaceToast(); return; }
        GridItem it = new GridItem();
        it.type = GridItem.TYPE_TITAN_WIDGET;
        it.itemId = mNextItemId++;
        it.page = mActiveIndex;
        it.pageId = pageId;
        it.col = spot[0];
        it.row = spot[1];
        it.colSpan = spot[2];
        it.rowSpan = spot[3];
        it.titanWidgetType = widgetType;
        mItems.add(it);
        save();
        relayoutActive();
    }

    public String exportBackupJson() {
        try {
            android.content.SharedPreferences p = mActivity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            org.json.JSONObject out = new org.json.JSONObject();
            out.put(KEY_PAGES, p.getString(KEY_PAGES, "[]"));
            out.put(KEY_ITEMS, p.getString(KEY_ITEMS, "[]"));
            out.put(KEY_HOME_INDEX, p.getInt(KEY_HOME_INDEX, 0));
            out.put(KEY_HOME_ID, p.getInt(KEY_HOME_ID, 0));
            out.put(KEY_NEXT_PAGE_ID, p.getInt(KEY_NEXT_PAGE_ID, 0));
            out.put(KEY_NEXT_ITEM_ID, p.getInt(KEY_NEXT_ITEM_ID, 0));
            out.put(KEY_GRID_VERSION, p.getInt(KEY_GRID_VERSION, GRID_VERSION));
            return out.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    public void importBackupJson(String json) {
        if (json == null || json.isEmpty()) return;
        try {
            org.json.JSONObject obj = new org.json.JSONObject(json);
            android.content.SharedPreferences.Editor ed = mActivity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
            if (obj.has(KEY_PAGES)) ed.putString(KEY_PAGES, obj.getString(KEY_PAGES));
            if (obj.has(KEY_ITEMS)) ed.putString(KEY_ITEMS, obj.getString(KEY_ITEMS));
            if (obj.has(KEY_HOME_INDEX)) ed.putInt(KEY_HOME_INDEX, obj.getInt(KEY_HOME_INDEX));
            if (obj.has(KEY_HOME_ID)) ed.putInt(KEY_HOME_ID, obj.getInt(KEY_HOME_ID));
            if (obj.has(KEY_NEXT_PAGE_ID)) ed.putInt(KEY_NEXT_PAGE_ID, obj.getInt(KEY_NEXT_PAGE_ID));
            if (obj.has(KEY_NEXT_ITEM_ID)) ed.putInt(KEY_NEXT_ITEM_ID, obj.getInt(KEY_NEXT_ITEM_ID));
            ed.putInt(KEY_GRID_VERSION, obj.optInt(KEY_GRID_VERSION, 1));
            ed.apply();
        } catch (Throwable ignored) {
        }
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
        boolean wasEditing = (mEditItemId != 0);
        mActiveIndex = index;
        mActivePageId = getPageId(index);
        mEditItemId = 0;
        lockPager(false);
        if (wasEditing && previousId != mActivePageId) {
            final int prevIdx = getPageIndexById(previousId);
            if (prevIdx >= 0) {
                mUi.post(new Runnable() {
                    @Override public void run() { relayoutPage(prevIdx); }
                });
            }
        }
        if (index < 0) {
            ensureListening(false);
            return;
        }
        PageRoot root = mPageViews.get(mActivePageId);
        if (root != null && getPageType(index) == CockpitPager.TYPE_WIDGET) {
            // Always rebuild the active widget page canvas when the page becomes selected so
            // added/removed items are rendered even if the canvas was left in a stale state.
            relayoutActive();
        }
        ensureListening(true);
    }

    public void onSizeChanged(int w, int h) {
        if (w <= 0 || h <= 0) return;
        boolean changed = (w != mLastW || h != mLastH);
        mLastW = w;
        mLastH = h;
        computeGeometry(w, h);
        if (changed) {
            for (PageSpec spec : mPages) {
                if (spec.id != mActivePageId && spec.type == CockpitPager.TYPE_WIDGET) {
                    relayoutPage(getPageIndexById(spec.id));
                }
            }
            relayoutActive();
        }
    }

    public void onActivityResume() {
        mForeground = true;
        if (mListener != null) mListener.onPagingLocked(false);
        ensureListening(true);
        // Defensive: always rebuild the active widget page canvas on resume so a stale/blank
        // canvas cannot persist after coming back to foreground (content used to stay hidden).
        relayoutActive();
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

        int baseLeft = Math.round(16f * mScale);
        mRight = w - Math.round(16f * mScale);
        mTop = Math.round(52f * mScale);
        mBottom = CockpitLayout.contentBottom(h) - Math.round(8f * mScale)
                - Math.round(CockpitLayout.PAGE_BAR_BASE_PX * mScale);
        mGap = Math.max(2, Math.round(4f * mScale));

        int usableW = Math.max(COLS, mRight - baseLeft);
        int usableH = Math.max(ROWS, mBottom - mTop);
        mCellW = Math.max(1, (usableW - (COLS - 1) * mGap) / COLS);
        mCellH = Math.max(1, (usableH - (ROWS - 1) * mGap) / ROWS);
        int totalGridW = COLS * mCellW + (COLS - 1) * mGap;
        mLeft = baseLeft + Math.max(0, (usableW - totalGridW) / 2);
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
        if (Looper.myLooper() != Looper.getMainLooper()) {
            relayoutActive();
            return;
        }
        if (index < 0 || index >= mPages.size()) return;
        PageSpec spec = mPages.get(index);
        if (spec.type != CockpitPager.TYPE_WIDGET) return;
        PageRoot root = mPageViews.get(spec.id);
        if (root == null) return;

        if (index == mActiveIndex) {
            lockPager(mEditItemId != 0);
        }
        root.pageIndex = index;
        List<TitanBuiltInWidgetView> titanList = mPageTitanViews.get(spec.id);
        if (titanList == null) {
            titanList = new ArrayList<TitanBuiltInWidgetView>();
            mPageTitanViews.put(spec.id, titanList);
        } else {
            titanList.clear();
        }

        List<GridItem> snapshot = new ArrayList<GridItem>();
        for (GridItem it : mItems) {
            if (it.pageId == spec.id) snapshot.add(it);
        }

        // Incremental relayout: existing widget frames (native AppWidgetHostView
        // and Titan built-ins with unchanged style) are reused IN PLACE - no
        // detach/reattach, no recreation - so adding, removing, moving or
        // resizing one item never reloads the other widgets. Only the
        // affected item gets rebuilt / resized.
        Map<Integer, View> existing = new HashMap<Integer, View>();
        List<View> staleBars = new ArrayList<View>();
        for (int i = 0; i < root.canvas.getChildCount(); i++) {
            View child = root.canvas.getChildAt(i);
            Object tag = child.getTag();
            if (tag instanceof Integer) {
                existing.put((Integer) tag, child);
            } else if (tag instanceof String && ((String) tag).startsWith("edit_bar_")) {
                staleBars.add(child);
            }
        }
        for (View bar : staleBars) {
            root.canvas.removeView(bar);
        }

        for (GridItem it : snapshot) {
            int x = colToX(it.col);
            int y = rowToY(it.row);
            int w = spanToW(it.colSpan);
            int h = spanToH(it.rowSpan);
            View v = existing.remove(it.itemId);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
            lp.leftMargin = x;
            lp.topMargin = y;
            lp.gravity = Gravity.TOP | Gravity.LEFT;

            View content0 = (v instanceof FrameLayout && ((FrameLayout) v).getChildCount() > 0)
                    ? ((FrameLayout) v).getChildAt(0) : null;
            boolean reusableNative = it.isWidget() && content0 instanceof AppWidgetHostView;
            boolean reusableTitan = it.isTitanWidget() && content0 instanceof TitanBuiltInWidgetView
                    && GridItem.normBgMode(it.titanBgMode).equals(
                            ((TitanBuiltInWidgetView) content0).getBgMode())
                    && GridItem.clampAlpha(it.titanBgAlpha)
                            == ((TitanBuiltInWidgetView) content0).getBgAlpha()
                    && (it.titanWidgetType == null ? "" : it.titanWidgetType).equals(
                            ((TitanBuiltInWidgetView) content0).getWidgetType());
            if (reusableNative || reusableTitan) {
                FrameLayout frame = (FrameLayout) v;
                int oldW = w, oldH = h;
                ViewGroup.LayoutParams oldLp = frame.getLayoutParams();
                if (oldLp != null) {
                    oldW = oldLp.width;
                    oldH = oldLp.height;
                }
                // Strip any edit controls from a previous edit session; the
                // widget content (child 0) stays attached and untouched.
                while (frame.getChildCount() > 1) {
                    frame.removeViewAt(1);
                }
                frame.setBackground(null);
                frame.setTranslationX(0f);
                frame.setTranslationY(0f);
                if (reusableNative) {
                    if (oldW != w || oldH != h) {
                        updateWidgetSizeForItem(it, (AppWidgetHostView) content0);
                    }
                } else {
                    TitanBuiltInWidgetView tv = (TitanBuiltInWidgetView) content0;
                    titanList.add(tv);
                    if (mLastSnapshot != null) tv.update(mLastSnapshot);
                }
                // Move/resize in place: never detach or reattach the frame.
                FrameLayout.LayoutParams curLp = (FrameLayout.LayoutParams) frame.getLayoutParams();
                if (curLp == null) {
                    root.canvas.addView(v, lp);
                } else {
                    curLp.width = w;
                    curLp.height = h;
                    curLp.leftMargin = x;
                    curLp.topMargin = y;
                    curLp.gravity = Gravity.TOP | Gravity.LEFT;
                    frame.setLayoutParams(curLp);
                }
            } else {
                if (v != null && v.getParent() == root.canvas) {
                    root.canvas.removeView(v);
                }
                v = buildItemView(it, root.canvas, titanList);
                root.canvas.addView(v, lp);
            }
            if (it.itemId == mEditItemId && (it.isWidget() || it.isTitanWidget()) && v instanceof FrameLayout) {
                attachWidgetEditControls(it, (FrameLayout) v, root.canvas);
            }
        }
        // Items deleted since the last layout: drop their leftover frames.
        for (View leftover : existing.values()) {
            if (leftover.getParent() == root.canvas) {
                root.canvas.removeView(leftover);
            }
        }
    }

    private final Runnable mRelayoutRunnable = new Runnable() {
        @Override
        public void run() {
            relayoutPage(mActiveIndex);
        }
    };

    private void relayoutActive() {
        mUi.removeCallbacks(mRelayoutRunnable);
        mUi.post(mRelayoutRunnable);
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
                {prefCs, prefRs}, {60, 24}, {60, 12}, {45, 24}, {30, 24}, {45, 12}, {30, 12}, {15, 12}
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
        int[] spot = findFreeCell(pageId, APP_COL_SPAN, APP_ROW_SPAN);
        if (spot == null) { showNoSpaceToast(); return; }

        GridItem it = new GridItem();
        it.type = GridItem.TYPE_APP;
        it.itemId = mNextItemId++;
        it.page = mActiveIndex;
        it.pageId = pageId;
        it.col = spot[0];
        it.row = spot[1];
        it.colSpan = APP_COL_SPAN;
        it.rowSpan = APP_ROW_SPAN;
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
        int[] spot = findFreeCell(pageId, APP_COL_SPAN, APP_ROW_SPAN);
        if (spot == null) { showNoSpaceToast(); return; }

        GridItem it = new GridItem();
        it.type = GridItem.TYPE_FOLDER;
        it.itemId = mNextItemId++;
        it.page = mActiveIndex;
        it.pageId = pageId;
        it.col = spot[0];
        it.row = spot[1];
        it.colSpan = APP_COL_SPAN;
        it.rowSpan = APP_ROW_SPAN;
        it.folderName = name == null || name.trim().isEmpty() ? "" : name.trim();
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
            showNoSpaceToast();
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

    private View buildItemView(final GridItem item, ViewGroup parent, List<TitanBuiltInWidgetView> titanList) {
        FrameLayout frame;
        if (item.isWidget()) {
            frame = new WidgetCardFrame(mActivity, item.itemId);
            buildWidgetContent(item, frame);
        } else if (item.isTitanWidget()) {
            frame = new WidgetCardFrame(mActivity, item.itemId);
            TitanBuiltInWidgetView tv = new TitanBuiltInWidgetView(
                    mActivity, item.titanWidgetType, mTitanHost, item.titanBgMode, item.titanBgAlpha);
            if (titanList != null) titanList.add(tv);
            if (mLastSnapshot != null) tv.update(mLastSnapshot);
            // Design reference = this type's default span size (fine units);
            // the card then fit-scales its content to the actual bounds.
            {
                int defC = 60, defR = 24;
                String tt = item.titanWidgetType == null ? "" : item.titanWidgetType;
                if ("fuel".equals(tt)) defC = 30;
                else if ("controls".equals(tt)) defR = 12;
                tv.setDesignSize(spanToW(defC), spanToH(defR));
            }
            // Clock & Weather + Vehicle Health cards render their content at double size (user request).
            if ("clock_weather".equals(item.titanWidgetType) || "health".equals(item.titanWidgetType)) {
                tv.setContentScale(2f);
            }
            frame.addView(tv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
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
        return frame;
    }

    private void buildWidgetContent(final GridItem item, FrameLayout frame) {
        // Keep native Android AppWidgets raw/borderless without outer frame or color overrides.
        frame.setBackground(null);

        AppWidgetProviderInfo info = mAwm.getAppWidgetInfo(item.appWidgetId);
        if (info == null) {
            TextView tv = new TextView(mActivity);
            tv.setText(FluentTheme.t("widget_unavailable"));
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

    /** Same size math as widget creation: span size minus the provider's default padding. */
    private void updateWidgetSizeForItem(GridItem item, AppWidgetHostView host) {
        int w = spanToW(item.colSpan);
        int h = spanToH(item.rowSpan);
        try {
            ComponentName cn = ComponentName.unflattenFromString(item.provider);
            Rect pad = AppWidgetHostView.getDefaultPaddingForWidget(mActivity, cn, null);
            if (pad != null) {
                w = Math.max(40, w - pad.left - pad.right);
                h = Math.max(40, h - pad.top - pad.bottom);
            }
        } catch (Throwable ignored) {
        }
        updateWidgetSizeOptions(item.appWidgetId, host, w, h);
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

    private void attachWidgetEditControls(final GridItem item, final FrameLayout frame, final FrameLayout pageCanvas) {
        lockPager(true);
        GradientDrawable editBg = new GradientDrawable();
        editBg.setColor(Color.TRANSPARENT);
        editBg.setCornerRadius(16f * mScale);
        editBg.setStroke(Math.max(1, Math.round(1.5f * mScale)), FluentTheme.accent());
        frame.setBackground(editBg);

        final View move = new View(mActivity);
        move.setBackgroundColor(Color.TRANSPARENT);
        move.setClickable(true);
        frame.addView(move, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Floating Windows 11 action bar placed ABOVE the widget (or below if at very top edge)
        final LinearLayout editBar = new LinearLayout(mActivity);
        editBar.setTag("edit_bar_" + item.itemId);
        editBar.setOrientation(LinearLayout.HORIZONTAL);
        editBar.setGravity(Gravity.CENTER_VERTICAL);
        FluentTheme.applyDirection(editBar);
        editBar.setBackground(DarkPanel.rounded(mActivity, FluentTheme.flyout(),
                FluentTheme.RADIUS_DIALOG, FluentTheme.border()));
        editBar.setElevation(10f * mScale);
        int barPadH = Math.round(8f * mScale);
        int barPadV = Math.round(6f * mScale);
        editBar.setPadding(barPadH, barPadV, barPadH, barPadV);

        int btnPadH = Math.round(16f * mScale);
        int btnPadV = Math.round(7f * mScale);

        TextView del = new TextView(mActivity);
        del.setText("\u2715  " + FluentTheme.t("remove"));
        del.setTextColor(Color.WHITE);
        del.setTextSize(15f);
        del.setTypeface(FluentTheme.typeface(mActivity, true));
        del.setGravity(Gravity.CENTER);
        del.setPadding(btnPadH, btnPadV, btnPadH, btnPadV);
        del.setBackground(DarkPanel.rounded(mActivity, FluentTheme.danger(),
                FluentTheme.RADIUS_CONTROL, 0));
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                lockPager(false);
                removeItem(item);
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.setMarginEnd(Math.round(8f * mScale));
        editBar.addView(del, dlp);

        if (item.isTitanWidget()) {
            TextView styleBtn = new TextView(mActivity);
            styleBtn.setText("\u2699  " + FluentTheme.t("style"));
            styleBtn.setTextColor(FluentTheme.text());
            styleBtn.setTextSize(15f);
            styleBtn.setTypeface(FluentTheme.typeface(mActivity, true));
            styleBtn.setGravity(Gravity.CENTER);
            styleBtn.setPadding(btnPadH, btnPadV, btnPadH, btnPadV);
            styleBtn.setBackground(DarkPanel.rounded(mActivity, FluentTheme.bgRow(),
                    FluentTheme.RADIUS_CONTROL, FluentTheme.border()));
            styleBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showTitanWidgetStyleDialog(item, frame);
                }
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.setMarginEnd(Math.round(8f * mScale));
            editBar.addView(styleBtn, slp);
        }

        TextView done = new TextView(mActivity);
        done.setText("\u2713  " + FluentTheme.t("ok"));
        done.setTextColor(FluentTheme.accentText());
        done.setTextSize(15f);
        done.setTypeface(FluentTheme.typeface(mActivity, true));
        done.setGravity(Gravity.CENTER);
        done.setPadding(btnPadH, btnPadV, btnPadH, btnPadV);
        done.setBackground(DarkPanel.rounded(mActivity, FluentTheme.accent(),
                FluentTheme.RADIUS_CONTROL, 0));
        done.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mEditItemId = 0;
                lockPager(false);
                relayoutActive();
            }
        });
        editBar.addView(done, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        editBar.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        final int barW = Math.max(editBar.getMeasuredWidth(), Math.round(160f * mScale));
        final int barH = Math.max(editBar.getMeasuredHeight(), Math.round(40f * mScale));
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.gravity = Gravity.TOP | Gravity.LEFT;
        pageCanvas.addView(editBar, barLp);
        positionEditBar(editBar, item, barW, barH);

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
                    frame.animate().cancel();
                    editBar.animate().cancel();
                    return true;
                } else if (action == MotionEvent.ACTION_MOVE) {
                    float dx = ev.getRawX() - downX;
                    float dy = ev.getRawY() - downY;
                    int newCol = clamp(startCol + Math.round(dx / Math.max(1f, mCellW + mGap)),
                            0, COLS - item.colSpan);
                    int newRow = clamp(startRow + Math.round(dy / Math.max(1f, mCellH + mGap)),
                            0, ROWS - item.rowSpan);
                    if ((newCol != item.col || newRow != item.row)
                            && !overlapsAny(item.pageId, item, newCol, newRow, item.colSpan, item.rowSpan)) {
                        item.col = newCol;
                        item.row = newRow;
                        applyLivePositions();
                    }
                    float cellDx = (item.col - startCol) * (mCellW + mGap);
                    float cellDy = (item.row - startRow) * (mCellH + mGap);
                    float remX = clampF(dx - cellDx, -mCellW * 0.25f, mCellW * 0.25f);
                    float remY = clampF(dy - cellDy, -mCellH * 0.25f, mCellH * 0.25f);
                    frame.setTranslationX(remX);
                    frame.setTranslationY(remY);
                    editBar.setTranslationX(remX);
                    editBar.setTranslationY(remY);
                    return true;
                } else if (action == MotionEvent.ACTION_UP
                        || action == MotionEvent.ACTION_CANCEL) {
                    if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                    commitLayout();
                    return true;
                }
                return false;
            }
        };
        move.setOnTouchListener(drag);

        // Classic minimal resize grips: four small corner squares only.
        addHandle(frame, item, Gravity.BOTTOM | Gravity.RIGHT, 1, 1);
        addHandle(frame, item, Gravity.TOP | Gravity.LEFT, -1, -1);
        addHandle(frame, item, Gravity.BOTTOM | Gravity.LEFT, -1, 1);
        addHandle(frame, item, Gravity.TOP | Gravity.RIGHT, 1, -1);
    }

    private void positionEditBar(View bar, GridItem it, int barW, int barH) {
        if (bar == null || it == null) return;
        int fx = colToX(it.col);
        int fy = rowToY(it.row);
        int fw = spanToW(it.colSpan);
        int fh = spanToH(it.rowSpan);
        int gapY = Math.round(6f * mScale);
        int targetLeft = clamp(fx + (fw - barW) / 2, mLeft, Math.max(mLeft, mRight - barW));
        int aboveTop = fy - barH - gapY;
        int targetTop = (aboveTop >= Math.round(2f * mScale))
                ? aboveTop
                : Math.min(mBottom - barH, fy + fh + gapY);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) bar.getLayoutParams();
        lp.leftMargin = targetLeft;
        lp.topMargin = Math.max(Math.round(2f * mScale), targetTop);
        bar.setLayoutParams(lp);
    }

    private void showNoSpaceToast() {
        try {
            android.widget.Toast.makeText(mActivity, FluentTheme.t("grid_no_space"),
                    android.widget.Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    /** Per-type minimum spans (fine units) so Titan content stays readable. */
    private int minSpanColsFor(GridItem it) {
        if (it != null && it.isTitanWidget()) {
            String t = it.titanWidgetType == null ? "" : it.titanWidgetType;
            if ("fuel".equals(t)) return 24;
            return 30;
        }
        return MIN_WIDGET_COLS;
    }

    private int minSpanRowsFor(GridItem it) {
        if (it != null && it.isTitanWidget()) {
            String t = it.titanWidgetType == null ? "" : it.titanWidgetType;
            if ("controls".equals(t)) return 9;
            return 12;
        }
        return MIN_WIDGET_ROWS;
    }

    private void addHandle(final FrameLayout frame, final GridItem item,
                           int gravity, final int hx, final int hy) {
        // Small classic corner grip: square hitbox housing a minimal square visual.
        FrameLayout hitbox = new FrameLayout(mActivity);
        hitbox.setBackgroundColor(Color.TRANSPARENT);
        int hitSize = Math.max(CockpitLayout.dp(mActivity, 32), Math.round(32f * mScale));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(hitSize, hitSize);
        lp.gravity = gravity;

        View visual = new View(mActivity);
        FrameLayout.LayoutParams vlp;
        if (hx != 0 && hy != 0) {
            int dot = CockpitLayout.dp(mActivity, 14);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.RECTANGLE);
            dotBg.setCornerRadius(CockpitLayout.dp(mActivity, 3));
            dotBg.setColor(FluentTheme.bgPanel());
            dotBg.setStroke(Math.max(1, CockpitLayout.dp(mActivity, 1.5f)), FluentTheme.accent());
            visual.setBackground(dotBg);
            vlp = new FrameLayout.LayoutParams(dot, dot, Gravity.CENTER);
        } else if (hx == 0) {
            int pw = CockpitLayout.dp(mActivity, 28);
            int ph = CockpitLayout.dp(mActivity, 5);
            visual.setBackground(DarkPanel.rounded(mActivity, FluentTheme.accent(),
                    FluentTheme.RADIUS_CARD, 0));
            vlp = new FrameLayout.LayoutParams(pw, ph, Gravity.CENTER);
        } else {
            int pw = CockpitLayout.dp(mActivity, 5);
            int ph = CockpitLayout.dp(mActivity, 28);
            visual.setBackground(DarkPanel.rounded(mActivity, FluentTheme.accent(),
                    FluentTheme.RADIUS_CARD, 0));
            vlp = new FrameLayout.LayoutParams(pw, ph, Gravity.CENTER);
        }
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            visual.setElevation(CockpitLayout.dp(mActivity, 4));
        }
        hitbox.addView(visual, vlp);
        frame.addView(hitbox, lp);

        hitbox.setOnTouchListener(new View.OnTouchListener() {
            private float downX, downY;
            private int startCol, startRow, startCs, startRs;
            private int minCs, minRs;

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
                    minCs = minSpanColsFor(item);
                    minRs = minSpanRowsFor(item);
                    return true;
                } else if (action == MotionEvent.ACTION_MOVE) {
                    float dx = ev.getRawX() - downX;
                    float dy = ev.getRawY() - downY;
                    int dcs = Math.round(dx / Math.max(1f, mCellW + mGap));
                    int drs = Math.round(dy / Math.max(1f, mCellH + mGap));

                    int newCol = startCol;
                    int newRow = startRow;
                    int newCs = startCs;
                    int newRs = startRs;

                    if (hx > 0) {
                        newCs = clamp(startCs + dcs, minCs, COLS - startCol);
                    } else if (hx < 0) {
                        newCol = clamp(startCol + dcs, 0, startCol + startCs - minCs);
                        newCs = startCol + startCs - newCol;
                    }
                    if (hy > 0) {
                        newRs = clamp(startRs + drs, minRs, ROWS - startRow);
                    } else if (hy < 0) {
                        newRow = clamp(startRow + drs, 0, startRow + startRs - minRs);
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
                    if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                    if (item.isWidget() && (startCs != item.colSpan || startRs != item.rowSpan)
                            && frame.getChildCount() > 0 && frame.getChildAt(0) instanceof AppWidgetHostView) {
                        updateWidgetSizeForItem(item, (AppWidgetHostView) frame.getChildAt(0));
                    }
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
            if (tag instanceof Integer) {
                GridItem it = findItemById((Integer) tag);
                if (it == null) continue;
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) child.getLayoutParams();
                int newLeft = colToX(it.col);
                int newTop = rowToY(it.row);
                int newW = spanToW(it.colSpan);
                int newH = spanToH(it.rowSpan);
                int dLeft = lp.leftMargin - newLeft;
                int dTop = lp.topMargin - newTop;
                lp.leftMargin = newLeft;
                lp.topMargin = newTop;
                lp.width = newW;
                lp.height = newH;
                child.setLayoutParams(lp);
                if (dLeft != 0 || dTop != 0) {
                    child.setTranslationX(child.getTranslationX() + dLeft);
                    child.setTranslationY(child.getTranslationY() + dTop);
                    child.animate().translationX(0f).translationY(0f)
                            .setDuration(130).setInterpolator(SMOOTH_EASE).start();
                }
            } else if (tag instanceof String && ((String) tag).startsWith("edit_bar_")) {
                try {
                    int itemId = Integer.parseInt(((String) tag).substring("edit_bar_".length()));
                    GridItem it = findItemById(itemId);
                    if (it != null) {
                        int bw = Math.max(child.getWidth(), child.getMeasuredWidth());
                        int bh = Math.max(child.getHeight(), child.getMeasuredHeight());
                        positionEditBar(child, it, bw, bh);
                    }
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void commitLayout() {
        save();
        PageRoot root = mPageViews.get(mActivePageId);
        if (root != null) {
            for (int i = 0; i < root.canvas.getChildCount(); i++) {
                View child = root.canvas.getChildAt(i);
                if (child.getTranslationX() != 0f || child.getTranslationY() != 0f) {
                    child.animate().translationX(0f).translationY(0f)
                            .setDuration(140).setInterpolator(SMOOTH_EASE).start();
                }
            }
        }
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
                            if (item.isApp()) {
                                // Anchor at the finger itself so the menu pops
                                // right beside the press point, within easy reach.
                                int touchX = Math.round(ev.getRawX());
                                int touchY = Math.round(ev.getRawY());
                                showAppMenu(item, new android.graphics.Rect(
                                        touchX - 1, touchY - 1, touchX + 1, touchY + 1));
                            } else {
                                confirmRemove(item, frame);
                            }
                            return true;
                        }
                        finishDrop(item, frame);
                        dragging = false;
                        lockPager(false);
                        return true;
                    }
                    if (!longFired && action == MotionEvent.ACTION_UP) {
                        if (item.isFolder()) openFolder(item, frame);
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
        int centerCol = clamp(xToCol(x, 1), 0, COLS - 1);
        int centerRow = clamp(yToRow(y, 1), 0, ROWS - 1);

        GridItem hit = findItemAt(mActivePageId, centerCol, centerRow);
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
            // widget or folder on folder -> place at the nearest free spot
            // aligned with the item it landed on, instead of snapping back.
            int[] aligned = findNearestAlignedSpot(dragged, centerCol, centerRow, hit);
            if (aligned != null) {
                dragged.col = aligned[0];
                dragged.row = aligned[1];
                save();
                relayoutActive();
            }
            return;
        }

        int destCol = xToCol(Math.round(frame.getLeft() + tx), dragged.colSpan);
        int destRow = yToRow(Math.round(frame.getTop() + ty), dragged.rowSpan);
        if (!overlapsAny(mActivePageId, dragged, destCol, destRow, dragged.colSpan, dragged.rowSpan)) {
            dragged.col = destCol;
            dragged.row = destRow;
            save();
        } else {
            // Partial overlap: settle at the nearest free spot aligned with
            // the app it collided with, rather than returning to the origin.
            GridItem conflict = findOverlappingItem(mActivePageId, dragged, destCol, destRow,
                    dragged.colSpan, dragged.rowSpan);
            int[] aligned = findNearestAlignedSpot(dragged, destCol, destRow, conflict);
            if (aligned != null) {
                dragged.col = aligned[0];
                dragged.row = aligned[1];
                save();
            }
        }
        relayoutActive();
    }

    private GridItem findOverlappingItem(int pageId, GridItem ignore, int c, int r, int cs, int rs) {
        for (GridItem it : mItems) {
            if (it == ignore || it.pageId != pageId) continue;
            if (c < it.col + it.colSpan && c + cs > it.col
                    && r < it.row + it.rowSpan && r + rs > it.row) {
                return it;
            }
        }
        return null;
    }

    /**
     * Nearest free placement aligned edge-to-edge with {@code ref} (its four
     * sides first, then its four corners), scored by distance to the drop intent.
     */
    private int[] findNearestAlignedSpot(GridItem dragged, int intentCol, int intentRow, GridItem ref) {
        if (dragged == null || ref == null) return null;
        int[][] cand = new int[][]{
                {ref.col + ref.colSpan, ref.row},
                {ref.col - dragged.colSpan, ref.row},
                {ref.col, ref.row + ref.rowSpan},
                {ref.col, ref.row - dragged.rowSpan},
                {ref.col + ref.colSpan, ref.row + ref.rowSpan},
                {ref.col - dragged.colSpan, ref.row + ref.rowSpan},
                {ref.col + ref.colSpan, ref.row - dragged.rowSpan},
                {ref.col - dragged.colSpan, ref.row - dragged.rowSpan},
        };
        int[] best = null;
        int bestDist = Integer.MAX_VALUE;
        for (int[] p : cand) {
            int c = p[0], r = p[1];
            if (c < 0 || r < 0 || c + dragged.colSpan > COLS || r + dragged.rowSpan > ROWS) continue;
            if (overlapsAny(dragged.pageId, dragged, c, r, dragged.colSpan, dragged.rowSpan)) continue;
            int d = Math.abs(c - intentCol) + Math.abs(r - intentRow);
            if (d < bestDist) {
                bestDist = d;
                best = new int[]{c, r};
            }
        }
        return best;
    }

    private void mergeIntoFolder(GridItem source, GridItem target) {
        GridItem folder = new GridItem();
        folder.type = GridItem.TYPE_FOLDER;
        folder.itemId = mNextItemId++;
        folder.page = target.page;
        folder.pageId = target.pageId;
        folder.col = target.col;
        folder.row = target.row;
        folder.colSpan = APP_COL_SPAN;
        folder.rowSpan = APP_ROW_SPAN;
        folder.folderName = "";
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

    /** Takes (and clears) the anchor point of the last empty-page long-press. */
    public android.graphics.Rect consumeAddMenuAnchor() {
        android.graphics.Rect r = mAddMenuAnchor;
        mAddMenuAnchor = null;
        return r;
    }

    /** Screen rect of a page item view, for anchoring its popup/menu. */
    private static android.graphics.Rect screenRectOf(View v) {
        if (v == null) return null;
        try {
            int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            return new android.graphics.Rect(loc[0], loc[1],
                    loc[0] + v.getWidth(), loc[1] + v.getHeight());
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Turns a folder that is down to its last app into that app, in place. */
    private void dissolveFolderInPlace(GridItem f) {
        if (f == null || !f.isFolder() || f.apps.size() != 1) return;
        GridItem.FolderApp only = f.apps.get(0);
        f.type = GridItem.TYPE_APP;
        f.packageName = only.packageName;
        f.activityName = only.activityName;
        f.label = only.label == null ? "" : only.label;
        f.folderName = "";
        f.apps.clear();
        f.colSpan = APP_COL_SPAN;
        f.rowSpan = APP_ROW_SPAN;
    }

    private void openFolder(final GridItem folder, View anchorView) {
        FolderPopup popup = new FolderPopup(mActivity, folder, !mLayoutLocked, new FolderPopup.Listener() {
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
                } else if (folder.apps.size() == 1) {
                    dissolveFolderInPlace(folder);
                }
                save();
                relayoutActive();
            }

            @Override
            public void onRenameApp(GridItem.FolderApp app) {
                save();
                relayoutActive();
            }
        }, screenRectOf(anchorView));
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
        if (mEditItemId == item.itemId) {
            mEditItemId = 0;
            lockPager(false);
        }
        save();
        relayoutActive();
    }

    private void showTitanWidgetStyleDialog(final GridItem item, final FrameLayout frame) {
        if (item == null || !item.isTitanWidget()) return;
        final Dialog[] holder = new Dialog[1];
        final LinearLayout panel = DarkPanel.panel(mActivity);
        panel.addView(DarkPanel.header(mActivity, FluentTheme.t("widget_style"), new Runnable() {
            @Override
            public void run() {
                if (holder[0] != null) holder[0].dismiss();
            }
        }));

        TextView modeLbl = new TextView(mActivity);
        modeLbl.setText(FluentTheme.t("bg_mode"));
        modeLbl.setTextColor(FluentTheme.textDim());
        modeLbl.setTextSize(16f);
        modeLbl.setTypeface(FluentTheme.typeface(mActivity, true));
        LinearLayout.LayoutParams mlLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlLp.bottomMargin = CockpitLayout.dp(mActivity, 10);
        panel.addView(modeLbl, mlLp);

        LinearLayout modesRow = new LinearLayout(mActivity);
        modesRow.setOrientation(LinearLayout.HORIZONTAL);
        FluentTheme.applyDirection(modesRow);
        LinearLayout.LayoutParams mrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mrLp.bottomMargin = CockpitLayout.dp(mActivity, 18);
        panel.addView(modesRow, mrLp);

        final String[] modeKeys = new String[]{"auto", "light", "dark", "transparent"};
        final String[] modeLabels = new String[]{
                FluentTheme.t("bg_auto"), FluentTheme.t("bg_light"),
                FluentTheme.t("bg_dark"), FluentTheme.t("bg_transparent")
        };
        final TextView[] modeBtns = new TextView[modeKeys.length];

        LinearLayout alphaHdr = new LinearLayout(mActivity);
        alphaHdr.setOrientation(LinearLayout.HORIZONTAL);
        alphaHdr.setGravity(Gravity.CENTER_VERTICAL);
        FluentTheme.applyDirection(alphaHdr);
        TextView alphaLbl = new TextView(mActivity);
        alphaLbl.setText(FluentTheme.t("bg_opacity"));
        alphaLbl.setTextColor(FluentTheme.textDim());
        alphaLbl.setTextSize(16f);
        alphaLbl.setTypeface(FluentTheme.typeface(mActivity, true));
        alphaHdr.addView(alphaLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView alphaVal = new TextView(mActivity);
        alphaVal.setText(item.titanBgAlpha + "%");
        alphaVal.setTextColor(FluentTheme.accent());
        alphaVal.setTextSize(20f);
        alphaVal.setTypeface(FluentTheme.typefaceLatin(mActivity, true));
        alphaHdr.addView(alphaVal);
        LinearLayout.LayoutParams ahLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ahLp.bottomMargin = CockpitLayout.dp(mActivity, 8);
        panel.addView(alphaHdr, ahLp);

        final SeekBar seek = new SeekBar(mActivity);
        seek.setMax(100);
        seek.setProgress(item.titanBgAlpha);
        FluentTheme.styleSeekBar(mActivity, seek);
        LinearLayout.LayoutParams skLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        skLp.bottomMargin = CockpitLayout.dp(mActivity, 18);
        panel.addView(seek, skLp);

        final Runnable refreshUi = new Runnable() {
            @Override
            public void run() {
                for (int i = 0; i < modeKeys.length; i++) {
                    boolean active = modeKeys[i].equals(item.titanBgMode);
                    modeBtns[i].setBackground(DarkPanel.rounded(mActivity,
                            active ? FluentTheme.accent() : FluentTheme.bgRow(),
                            FluentTheme.RADIUS_CONTROL, 0));
                    modeBtns[i].setTextColor(active ? FluentTheme.accentText() : FluentTheme.text());
                }
                alphaVal.setText(item.titanBgAlpha + "%");
                if (seek.getProgress() != item.titanBgAlpha) {
                    seek.setProgress(item.titanBgAlpha);
                }
                if (frame != null) {
                    for (int i = 0; i < frame.getChildCount(); i++) {
                        View c = frame.getChildAt(i);
                        if (c instanceof TitanBuiltInWidgetView) {
                            ((TitanBuiltInWidgetView) c).applyStyle(
                                    item.titanBgMode, item.titanBgAlpha, mLastSnapshot);
                        }
                    }
                }
                save();
            }
        };

        for (int i = 0; i < modeKeys.length; i++) {
            final String mKey = modeKeys[i];
            TextView b = new TextView(mActivity);
            b.setText(modeLabels[i]);
            b.setTextSize(15f);
            b.setTypeface(FluentTheme.typeface(mActivity, true));
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    item.titanBgMode = mKey;
                    if ("transparent".equals(mKey)) {
                        item.titanBgAlpha = 0;
                    } else if (item.titanBgAlpha <= 0) {
                        item.titanBgAlpha = 100;
                    }
                    refreshUi.run();
                }
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    0, CockpitLayout.dp(mActivity, 50), 1f);
            if (i < modeKeys.length - 1) blp.setMarginEnd(CockpitLayout.dp(mActivity, 8));
            modesRow.addView(b, blp);
            modeBtns[i] = b;
        }
        refreshUi.run();

        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                item.titanBgAlpha = GridItem.clampAlpha(progress);
                if (progress > 0 && "transparent".equals(item.titanBgMode)) {
                    item.titanBgMode = "auto";
                }
                refreshUi.run();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                save();
            }
        });

        TextView okBtn = new TextView(mActivity);
        okBtn.setText("\u2713  " + FluentTheme.t("ok"));
        okBtn.setTextColor(FluentTheme.accentText());
        okBtn.setTextSize(18f);
        okBtn.setTypeface(FluentTheme.typeface(mActivity, true));
        okBtn.setGravity(Gravity.CENTER);
        okBtn.setBackground(FluentTheme.interactiveSurface(mActivity, FluentTheme.accent(),
                FluentTheme.RADIUS_CONTROL, 0));
        okBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
            }
        });
        panel.addView(okBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, CockpitLayout.dp(mActivity, 54)));

        holder[0] = DarkPanel.showAnchored(mActivity, panel, DarkPanel.menuWidth(mActivity, 420, 0.55f),
                ViewGroup.LayoutParams.WRAP_CONTENT, screenRectOf(frame),
                CockpitLayout.dp(mActivity, 320));
    }

    /** Windows 11-style context menu for app shortcuts on the widget page. */
    private void showAppMenu(final GridItem item, android.graphics.Rect anchor) {
        if (item == null || !item.isApp()) return;
        String label = (item.label == null || item.label.trim().isEmpty())
                ? AppIconCache.getLabel(mActivity, item.packageName, item.activityName)
                : item.label;
        AppContextMenu.show(mActivity, item.packageName, item.activityName, label,
                FluentTheme.t("remove_from_page"), !mLayoutLocked,
                new AppContextMenu.Callbacks() {
                    @Override
                    public void onRenamed(String newLabel) {
                        if (mLayoutLocked) {
                            android.widget.Toast.makeText(mActivity, FluentTheme.t("layout_locked"),
                                    android.widget.Toast.LENGTH_SHORT).show();
                            return;
                        }
                        item.label = newLabel == null ? "" : newLabel;
                        save();
                        relayoutActive();
                    }

                    @Override
                    public void onRemoved() {
                        if (mLayoutLocked) {
                            android.widget.Toast.makeText(mActivity, FluentTheme.t("layout_locked"),
                                    android.widget.Toast.LENGTH_SHORT).show();
                            return;
                        }
                        removeItem(item);
                    }
                }, anchor);
    }

    /** Small confirmation shown after a long-press that did not turn into a drag. */
    private void confirmRemove(final GridItem item, View anchorView) {
        if (mLayoutLocked) {
            android.widget.Toast.makeText(mActivity, FluentTheme.t("layout_locked"), android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        final LinearLayout panel = DarkPanel.panel(mActivity);
        panel.addView(DarkPanel.title(mActivity, FluentTheme.t("remove") + "?"));

        TextView name = new TextView(mActivity);
        String label = item.isFolder()
                ? (item.folderName == null || item.folderName.isEmpty() ? FluentTheme.t("folder") : item.folderName)
                : (item.isTitanWidget() ? item.titanWidgetType : (item.label == null || item.label.isEmpty()
                    ? AppIconCache.getLabel(mActivity, item.packageName, item.activityName)
                    : item.label));
        name.setText(label);
        name.setTextColor(FluentTheme.text());
        name.setTextSize(20f);
        name.setTypeface(FluentTheme.typeface(mActivity, false));
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        int pad = CockpitLayout.dp(mActivity, 12);
        name.setPadding(pad, pad, pad, pad);
        panel.addView(name, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, CockpitLayout.dp(mActivity, 60)));

        LinearLayout row = new LinearLayout(mActivity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        FluentTheme.applyDirection(row);
        row.setPadding(0, CockpitLayout.dp(mActivity, 8), 0, 0);

        final Dialog[] holder = new Dialog[1];

        TextView cancel = new TextView(mActivity);
        cancel.setText(FluentTheme.t("cancel"));
        cancel.setTextColor(FluentTheme.text());
        cancel.setTextSize(18f);
        cancel.setTypeface(FluentTheme.typeface(mActivity, true));
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(FluentTheme.interactiveSurface(mActivity, FluentTheme.bgRow(),
                FluentTheme.RADIUS_CONTROL, FluentTheme.border()));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                CockpitLayout.dp(mActivity, 140), CockpitLayout.dp(mActivity, 56));
        clp.setMarginEnd(CockpitLayout.dp(mActivity, 10));
        row.addView(cancel, clp);

        TextView del = new TextView(mActivity);
        del.setText(FluentTheme.t("remove"));
        del.setTextColor(Color.WHITE);
        del.setTextSize(18f);
        del.setTypeface(FluentTheme.typeface(mActivity, true));
        del.setGravity(Gravity.CENTER);
        del.setBackground(FluentTheme.interactiveSurface(mActivity, FluentTheme.danger(),
                FluentTheme.RADIUS_CONTROL, 0));
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
                removeItem(item);
            }
        });
        row.addView(del, new LinearLayout.LayoutParams(
                CockpitLayout.dp(mActivity, 156), CockpitLayout.dp(mActivity, 56)));

        panel.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        android.graphics.Rect anchorRect = screenRectOf(anchorView);
        if (anchorRect != null) {
            holder[0] = DarkPanel.showAnchored(mActivity, panel, DarkPanel.menuWidth(mActivity, 440, 0.58f),
                    ViewGroup.LayoutParams.WRAP_CONTENT, anchorRect,
                    CockpitLayout.dp(mActivity, 190));
        } else {
            holder[0] = DarkPanel.show(mActivity, panel, true);
        }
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
                if (mLayoutLocked) {
                    android.widget.Toast.makeText(mActivity, FluentTheme.t("layout_locked"), android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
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
        final CockpitBackdrop backdrop;
        final FrameLayout canvas;
        final View halo;
        int pageIndex;

        private float downX, downY;
        private final Runnable emptyLongPress = new Runnable() {
            @Override
            public void run() {
                if (mLayoutLocked) {
                    android.widget.Toast.makeText(mActivity, FluentTheme.t("layout_locked"), android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                mAddMenuAnchor = new android.graphics.Rect(
                        Math.round(downX) - 1, Math.round(downY) - 1,
                        Math.round(downX) + 1, Math.round(downY) + 1);
                if (mListener != null) mListener.onRequestAddMenu(pageIndex);
            }
        };

        PageRoot(Context ctx, int pageId) {
            super(ctx);
            this.pageId = pageId;
            setClickable(true);
            // Same cockpit ambient backdrop (Dark/Light/Auto tint or compressed wallpaper).
            setBackgroundColor(Color.parseColor("#000000"));
            backdrop = new CockpitBackdrop(ctx);
            addView(backdrop, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            canvas = new FrameLayout(ctx);
            canvas.setBackgroundColor(Color.TRANSPARENT);
            canvas.setClipChildren(false);
            canvas.setClipToPadding(false);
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
            if (w <= 0 || h <= 0) return;
            computeGeometry(w, h);
            if (w != oldw || h != oldh || canvas.getChildCount() == 0) {
                relayoutPage(pageIndex);
            }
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
                        lockPager(false);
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
                    .putInt(KEY_GRID_VERSION, GRID_VERSION)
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

        final int savedGridVer = sp.getInt(KEY_GRID_VERSION, 1);
        final boolean migV1toV2 = savedGridVer < 2;
        final boolean needsMigration = savedGridVer < GRID_VERSION;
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
                if (it.isApp() || it.isFolder()) {
                    // Positions scale into fine units; the tile itself takes the
                    // fixed quick-app span (smaller than the pre-v3 tile).
                    if (migV1toV2) { it.col *= 15; it.row *= 12; }
                    else if (needsMigration) { it.col *= 3; it.row *= 3; }
                    if (needsMigration) { it.colSpan = APP_COL_SPAN; it.rowSpan = APP_ROW_SPAN; }
                } else {
                    if (migV1toV2) { it.col *= 5; it.colSpan *= 5; it.row *= 4; it.rowSpan *= 4; }
                    if (needsMigration) { it.col *= 3; it.colSpan *= 3; it.row *= 3; it.rowSpan *= 3; }
                }
                int minCols = (it.isApp() || it.isFolder()) ? APP_COL_SPAN : MIN_WIDGET_COLS;
                int minRows = (it.isApp() || it.isFolder()) ? APP_ROW_SPAN : MIN_WIDGET_ROWS;
                it.colSpan = clamp(it.colSpan, minCols, COLS);
                it.rowSpan = clamp(it.rowSpan, minRows, ROWS);
                it.col = clamp(it.col, 0, COLS - it.colSpan);
                it.row = clamp(it.row, 0, ROWS - it.rowSpan);
                // A folder holding a single app dissolves into that app (same cell).
                if (it.isFolder() && it.apps.size() == 1) {
                    dissolveFolderInPlace(it);
                }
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
        if (firstRun || needsMigration) save();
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
