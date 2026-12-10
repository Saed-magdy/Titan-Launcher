/*
 * Titan Cockpit Launcher
 * Created by Dr. Saed
 * For more info contact: saedmagdysms@gmail.com
 */
package com.dongfeng.shinecockpit;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.ConsoleMessage;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import com.dongfeng.shinecockpit.diagnostics.DiagnosticsManager;
import com.dongfeng.shinecockpit.shinewave.core.ShineWaveEngine;

import org.json.JSONObject;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Main cockpit launcher Activity hosting the hardware-accelerated WebView UI,
 * multi-page widget container, and lifecycle coordination. Telemetry, safety alerts,
 * JS bridges, settings backups, and executors live in dedicated collaborators.
 */
public class MainActivity extends Activity implements CockpitMediaListenerService.MediaEventListener {
    private static final String TAG = "DongfengCockpit";
    static final String PREF_HUB = "ShineHubPrefs";
    private static final int REQ_PICK_WIDGET_WALLPAPER = 7303;

    private static android.content.MutableContextWrapper sWebViewContext;
    private static WebView sSharedWebView;
    private static final CockpitWebChromeClient sWebChromeClient = new CockpitWebChromeClient();
    private static final CockpitWebViewClient sWebViewClient = new CockpitWebViewClient();
    private static final CockpitJsBridge sBridge = new CockpitJsBridge();
    public static volatile MainActivity sActiveInstance;
    public static volatile boolean sRestoreScheduled = false;

    /** Public accessor for background helper threads (diagnostics watchdog). */
    public static MainActivity getActiveInstance() {
        return sActiveInstance;
    }

    /** True while the launcher activity is on screen. */
    public static boolean isUiForeground() {
        MainActivity act = sActiveInstance;
        return act != null && act.mIsForeground;
    }

    private long mStartupStartMs;
    private boolean mFinishedWhileForeground = false;
    private WebView mWebView;
    CockpitPager mPager;
    WidgetPageManager mWidgetMgr;
    private View mAddFab;
    private int mLastPageType = CockpitPager.TYPE_MAIN_3D;
    final TitanBuiltInWidgetView.LiveSnapshot mTitanSnapshot = new TitanBuiltInWidgetView.LiveSnapshot();

    CanBusClient mCanBusClient;
    ShineWaveEngine mShineWave;
    TelemetryCoordinator mTelemetry;
    private SteeringWheelKeyHandler mSwcHandler;

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    final AudioSpectrumAnalyzer mAudioAnalyzer = new AudioSpectrumAnalyzer();
    final AppRepository mAppRepo = new AppRepository();
    final SettingsBackupController mBackupCtrl = new SettingsBackupController();

    volatile boolean mIsForeground = true;
    volatile String mCachedConnectivityJson = "{\"bluetooth\":false,\"wifi\":false,\"cellular\":false}";
    volatile String mCachedBtDetailsJson = "{\"enabled\":true,\"connected\":false,\"pairedDevices\":[]}";

    final SettingsBackupController.Callback mBackupCallback = new SettingsBackupController.Callback() {
        @Override
        public void onBackupResult(boolean ok, String where) {
            evalWebViewJs("if (typeof window.onSettingsBackupResult === 'function') { window.onSettingsBackupResult("
                    + ok + ", " + JSONObject.quote(where == null ? "" : where) + "); }");
        }

        @Override
        public void onRestoreFile(String text) {
            evalWebViewJs("if (typeof window.onSettingsRestoreFile === 'function') { window.onSettingsRestoreFile("
                    + (text == null ? "null" : JSONObject.quote(text)) + "); }");
        }
    };

    private final BroadcastReceiver mCar3DFreezeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || mWebView == null) return;
            String action = intent.getAction();
            if ("com.dongfeng.shinecockpit.ACTION_CAR_3D_FREEZE".equals(action)) {
                final boolean freeze = intent.getBooleanExtra("freeze", false);
                Log.d(TAG, "Received ACTION_CAR_3D_FREEZE: " + freeze);
                evalWebViewJs("if (typeof window.setCar3DFrozen === 'function') { window.setCar3DFrozen(" + freeze + "); }");
            } else if ("com.dongfeng.shinecockpit.ACTION_EVAL_JS".equals(action)) {
                final String js = intent.getStringExtra("js");
                if (js != null) evalWebViewJs(js);
            }
        }
    };

    final Runnable mClockSyncPushRunnable = new Runnable() {
        @Override
        public void run() {
            evalWebViewJs("if (typeof window.onNativeClockSync === 'function') { window.onNativeClockSync("
                    + OfflineTimeKeeper.getClockSyncJson(MainActivity.this) + "); }");
        }
    };

    private final BroadcastReceiver mConnectivityReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            final String action = (intent != null) ? intent.getAction() : null;
            final Context appCtx = getApplicationContext();
            refreshAndPushConnectivityAsync();
            if (action != null && action.startsWith("android.bluetooth.")) {
                refreshBluetoothDetailsAsync(true);
            }
            AppExecutors.get().ioExecutor().execute(new Runnable() {
                @Override
                public void run() {
                    OfflineTimeKeeper.enforceTimeZoneAndClock(appCtx, "connectivity", mClockSyncPushRunnable);
                    com.dongfeng.shinecockpit.diagnostics.DiagnosticsManager.onNetworkAvailable(appCtx);
                }
            });
        }
    };

    private final BroadcastReceiver mTimeGuardReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String act = intent != null ? intent.getAction() : "";
            OfflineTimeKeeper.onSystemBroadcast(MainActivity.this, act, mClockSyncPushRunnable);
        }
    };

    private final BroadcastReceiver mMediaBroadcastReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent != null && mShineWave != null) {
                mShineWave.onSystemMediaSessionUpdated();
            }
        }
    };

    private final Runnable mPackageRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            final Context appCtx = getApplicationContext();
            AppExecutors.get().ioExecutor().execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        mAppRepo.getInstalledAppsJson(appCtx);
                    } catch (Exception ignored) {}
                    evalWebViewJs("if (typeof window.onInstalledAppsChanged === 'function') { window.onInstalledAppsChanged(); }");
                }
            });
            if (mWidgetMgr != null) {
                mWidgetMgr.refreshActivePage();
            }
        }
    };

    private final BroadcastReceiver mPackageReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String pkg = (intent.getData() != null) ? intent.getData().getSchemeSpecificPart() : null;
            AppIconCache.invalidate(pkg);
            mAppRepo.clearCache();
            mHandler.removeCallbacks(mPackageRefreshRunnable);
            mHandler.postDelayed(mPackageRefreshRunnable, 350L);
        }
    };

    private final ShineWaveEngine.Listener mShineWaveListener = new ShineWaveEngine.Listener() {
        @Override
        public void onStateChanged(final JSONObject stateJson) {
            if (mWebView != null && stateJson != null) {
                evalWebViewJs("if (typeof window.onShineWaveState === 'function') { window.onShineWaveState(" + stateJson.toString() + "); }");
            }
        }

        @Override
        public void onRadioDataChanged(final JSONObject radioJson) {
            if (mWebView != null && radioJson != null) {
                evalSwJsCallback("onShineWaveRadioData", radioJson.toString());
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sActiveInstance = this;
        sRestoreScheduled = false;
        mFinishedWhileForeground = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            try {
                android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null && am.getAppTasks() != null) {
                    for (android.app.ActivityManager.AppTask task : am.getAppTasks()) {
                        task.setExcludeFromRecents(true);
                    }
                }
            } catch (Throwable ignored) {}
        }
        mStartupStartMs = SystemClock.elapsedRealtime();
        Log.i(TAG, "Startup: onCreate started");

        LauncherWatchdog.install(this, AppExecutors.get().mainHandler());
        FluentTheme.init(this);

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout root = new FrameLayout(this);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        final Context appCtx = getApplicationContext();
        mCanBusClient = new CanBusClient(appCtx, false);
        mTelemetry = new TelemetryCoordinator(appCtx, mCanBusClient, mClockSyncPushRunnable);
        Smart360Service.start(appCtx);

        mSwcHandler = new SteeringWheelKeyHandler(appCtx, new SteeringWheelKeyHandler.HostCallback() {
            @Override
            public ShineWaveEngine getShineWaveEngine() {
                MainActivity act = MainActivity.getActiveInstance();
                return act != null ? act.mShineWave : null;
            }

            @Override
            public void evaluateJs(String script) {
                MainActivity act = MainActivity.getActiveInstance();
                if (act != null) act.evalWebViewJs(script);
            }

            @Override
            public boolean isAvmOverlayActive() {
                MainActivity act = MainActivity.getActiveInstance();
                if (act != null && act.isAvmActive()) return true;
                CanBusClient can = (act != null) ? act.mCanBusClient : mCanBusClient;
                return can != null && can.getCachedAvmState() > 0;
            }
        });

        sBridge.setHost(this);
        sWebViewClient.setHost(this);

        if (sSharedWebView != null) {
            if (sWebViewContext != null) {
                sWebViewContext.setBaseContext(this);
            }
            ViewGroup prevParent = (sSharedWebView.getParent() instanceof ViewGroup)
                    ? (ViewGroup) sSharedWebView.getParent() : null;
            if (prevParent != null) {
                prevParent.removeView(sSharedWebView);
            }
            mWebView = sSharedWebView;
            buildCockpitPager(root);
            setContentView(root);
            mPager.setCurrentItem(mWidgetMgr.getHomeIndex(), false);
            hideSystemUI();
            Log.i(TAG, "Startup: Reattached warm sSharedWebView in 0ms (3D WebGL context preserved)");
            evalWebViewJs("window.__cockpitPaused = false; if (typeof window.setCockpitPaused === 'function') { window.setCockpitPaused(" + (!is3DPageActive()) + "); } if (typeof window.forceWakeAndRender3D === 'function') { window.forceWakeAndRender3D(); }");
        } else {
            sWebViewContext = new android.content.MutableContextWrapper(appCtx);
            sWebViewContext.setBaseContext(this);
            sSharedWebView = new WebView(sWebViewContext);
            mWebView = sSharedWebView;
            buildCockpitPager(root);
            setContentView(root);
            mPager.setCurrentItem(mWidgetMgr.getHomeIndex(), false);
            hideSystemUI();
            setupWebView();
        }

        registerReceivers();
        CockpitMediaListenerService.setListener(this);
        mTelemetry.start();
        checkAndRequestAppPermissions();

        mHandler.post(new Runnable() {
            @Override
            public void run() {
                if (isFinishing()) return;
                startShineWaveEngine();
                pushShineWaveState();
                if (mSwcHandler != null) mSwcHandler.registerQingganKeys();
            }
        });

        mHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                GitHubUpdateChecker.checkForUpdates(appCtx, true);
            }
        }, 10000L);

        AppExecutors.get().ioExecutor().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    DiagnosticsManager.init(appCtx);
                } catch (Throwable t) {
                    Log.w(TAG, "DiagnosticsManager init failed: " + t.getMessage());
                }
                if (mCanBusClient != null) mCanBusClient.connectAsync();
                OfflineTimeKeeper.enforceTimeZoneAndClock(appCtx, "onCreate", mClockSyncPushRunnable);
                SystemControlHelper.ensureNotificationListenerAccess(appCtx);
                try {
                    mAppRepo.getInstalledAppsJson(appCtx);
                } catch (Exception ignored) {}
                refreshConnectivityCacheSync(true);
                refreshBluetoothCacheSync(false);
            }
        });
    }

    boolean is3DPageActive() {
        return mPager == null || mPager.getPageType(mPager.getCurrentItem()) == CockpitPager.TYPE_MAIN_3D;
    }

    boolean isAvmActive() {
        return mTelemetry != null && mTelemetry.isAvmActive();
    }

    boolean hasWebView() {
        return mWebView != null;
    }

    private final TitanBuiltInWidgetView.ActionHost mTitanActionHost = new TitanBuiltInWidgetView.ActionHost() {
        @Override public void onWidgetOpenTrunk() {
            if (mCanBusClient != null) mCanBusClient.dispatchCommand("TRUNK", 1);
        }
        @Override public void onWidgetOpenSunroof() {
            if (mPager != null) mPager.smoothScrollTo(0);
            evalWebViewJs("if (typeof openSunroofModal === 'function') openSunroofModal();");
        }
        @Override public void onWidgetOpenTpms() {
            if (mPager != null) mPager.smoothScrollTo(0);
            evalWebViewJs("if (typeof openTpmsModal === 'function') openTpmsModal();");
        }
        @Override public void onWidgetCleanRam() {
            String res = SystemControlHelper.cleanMemory(MainActivity.this);
            try {
                JSONObject obj = new JSONObject(res);
                long avail = obj.optLong("availMb", 0);
                long total = obj.optLong("totalMb", 0);
                long freed = obj.optLong("freedMb", 0);
                if (total > 0) {
                    mTitanSnapshot.ramSummary = String.format(java.util.Locale.US, "%.1f / %.1f GB", avail / 1024f, total / 1024f);
                    if (mWidgetMgr != null) mWidgetMgr.updateTitanWidgets(mTitanSnapshot);
                }
                String msg = FluentTheme.isRtl()
                        ? ("\u2713 تم تنظيف " + freed + " ميجا • المتاح " + mTitanSnapshot.ramSummary)
                        : ("\u2713 Cleaned " + freed + " MB • Free " + mTitanSnapshot.ramSummary);
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {}
        }
        @Override public void onWidgetMediaCommand(String cmd) {
            if (mShineWave != null) mShineWave.handleCommand(cmd);
        }
        @Override public void onWidgetOpenTrip() {
            if (mPager != null) mPager.smoothScrollTo(0);
            evalWebViewJs("if (typeof window.openTripModal === 'function') window.openTripModal();");
        }
        @Override public void onWidgetOpenWeather() {
            if (mPager != null) mPager.smoothScrollTo(0);
            evalWebViewJs("if (typeof window.openWeatherForecastModal === 'function') window.openWeatherForecastModal();");
        }
    };

    private void buildCockpitPager(FrameLayout root) {
        mWidgetMgr = new WidgetPageManager(this);
        mWidgetMgr.setTitanActionHost(mTitanActionHost);
        mWidgetMgr.setListener(new WidgetPageManager.Listener() {
            @Override public void onPagingLocked(boolean locked) { if (mPager != null) mPager.setPagingEnabled(!locked); }
            @Override public void onRequestAddMenu(int pageIndex) { if (mPager != null && mPager.getCurrentItem() == pageIndex) showAddMenu(mWidgetMgr != null ? mWidgetMgr.consumeAddMenuAnchor() : null); }
            @Override public void onRequestPageManager() { showPageManager(); }
        });
        mPager = new CockpitPager(this);
        mPager.addPage(mWebView, CockpitPager.TYPE_MAIN_3D, 0);
        for (int i = 1; i < mWidgetMgr.getPageCount(); i++) {
            View pv = mWidgetMgr.createPageView(i);
            mPager.addPage(pv, CockpitPager.TYPE_WIDGET, mWidgetMgr.getPageId(i));
        }
        mPager.setHomeIndex(mWidgetMgr.getHomeIndex());
        mPager.setCurrentItem(mWidgetMgr.getActiveIndex(), false);
        mPager.setOnPageChangeListener(new CockpitPager.OnPageChangeListener() {
            @Override public void onPageSelected(int index, int type) { onCockpitPageSelected(index, type); }
        });
        mPager.setOnPageBarActionListener(new CockpitPager.OnPageBarActionListener() {
            @Override public void onSetHome() { setCurrentPageAsDefault(); }
            @Override public void onAddPage() { addNewWidgetPage(); }
            @Override public void onDeletePage() {
                if (mPager != null) confirmDeletePage(mPager.getCurrentItem());
            }
        });
        mPager.setOnPageManagerClick(new Runnable() {
            @Override public void run() { showPageManager(); }
        });
        root.addView(mPager, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        android.widget.TextView fab = new android.widget.TextView(this);
        fab.setText("+");
        fab.setTextColor(android.graphics.Color.WHITE);
        fab.setTextSize(26f);
        fab.setGravity(android.view.Gravity.CENTER);
        fab.setBackground(DarkPanel.rounded(this, android.graphics.Color.parseColor("#B0102026"), 26, android.graphics.Color.parseColor("#66FFFFFF")));
        fab.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int[] loc = new int[2];
                v.getLocationOnScreen(loc);
                showAddMenu(new android.graphics.Rect(loc[0], loc[1],
                        loc[0] + v.getWidth(), loc[1] + v.getHeight()));
            }
        });
        int fabSz = CockpitLayout.dp(this, 52);
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(fabSz, fabSz);
        flp.gravity = android.view.Gravity.BOTTOM | android.view.Gravity.END;
        flp.rightMargin = CockpitLayout.dp(this, 18);
        flp.bottomMargin = CockpitLayout.effectiveBottomInset(this) + CockpitLayout.dp(this, 62);
        fab.setVisibility(View.GONE);
        root.addView(fab, flp);
        mAddFab = fab;
    }

    private void onCockpitPageSelected(int index, int type) {
        mLastPageType = type;
        if (mWidgetMgr != null) mWidgetMgr.setActivePage(index);
        boolean is3d = (type == CockpitPager.TYPE_MAIN_3D);
        if (mAddFab != null) mAddFab.setVisibility(View.GONE);
        evalWebViewJs("if (typeof window.setCockpitPaused === 'function') { window.setCockpitPaused(" + (!is3d || !mIsForeground) + "); }");
        if (!is3d && mWidgetMgr != null) {
            if (mTelemetry != null) mTitanSnapshot.tripJson = mTelemetry.getTripJson();
            mWidgetMgr.updateTitanWidgets(mTitanSnapshot);
        }
    }

    private void setCurrentPageAsDefault() {
        if (mPager == null || mWidgetMgr == null) return;
        int cur = mPager.getCurrentItem();
        mWidgetMgr.setHomeIndex(cur);
        mPager.setHomeIndex(cur);
        mPager.invalidate();
        Toast.makeText(this, FluentTheme.t("default_updated"), Toast.LENGTH_SHORT).show();
        evalWebViewJs("if (typeof window.refreshWidgetPagesUi === 'function') window.refreshWidgetPagesUi();");
    }

    private void addNewWidgetPage() {
        if (mPager == null || mWidgetMgr == null) return;
        if (!mWidgetMgr.canAddPage()) {
            Toast.makeText(this, FluentTheme.t("max_pages"), Toast.LENGTH_SHORT).show();
            return;
        }
        int newIdx = mWidgetMgr.addPage();
        if (newIdx <= 0) return;
        View pv = mWidgetMgr.createPageView(newIdx);
        mPager.addPage(pv, CockpitPager.TYPE_WIDGET, mWidgetMgr.getPageId(newIdx));
        mPager.smoothScrollTo(newIdx);
        mPager.invalidate();
        evalWebViewJs("if (typeof window.refreshWidgetPagesUi === 'function') window.refreshWidgetPagesUi();");
    }

    private void showPageManager() {
        if (mPager == null || mWidgetMgr == null) return;
        final int cur = mPager.getCurrentItem();
        boolean is3d = (cur == 0);
        String title = is3d ? FluentTheme.t("page_3d_title") : (FluentTheme.t("page_widget_n") + cur);
        PageManagerBar.show(this, title, mWidgetMgr.canAddPage(), cur == mWidgetMgr.getHomeIndex(), !is3d,
                new PageManagerBar.Listener() {
                    @Override public void onAddPage() { addNewWidgetPage(); }
                    @Override public void onSetHome() { setCurrentPageAsDefault(); }
                    @Override public void onDeletePage() { confirmDeletePage(cur); }
                });
    }

    private void showAddMenu(android.graphics.Rect anchor) {
        if (mWidgetMgr == null) return;
        if (mWidgetMgr.isLayoutLocked()) {
            Toast.makeText(this, FluentTheme.t("layout_locked"), Toast.LENGTH_SHORT).show();
            return;
        }
        AddMenuDialog.show(this, new AddMenuDialog.Listener() {
            @Override public void onAddTitanWidget() {
                TitanWidgetPickerDialog.show(MainActivity.this, new TitanWidgetPickerDialog.Listener() {
                    @Override public void onPicked(String widgetType, int colSpan, int rowSpan) {
                        if (mWidgetMgr != null) {
                            if (mTelemetry != null) mTitanSnapshot.tripJson = mTelemetry.getTripJson();
                            mWidgetMgr.addTitanWidget(widgetType, colSpan, rowSpan);
                            mWidgetMgr.updateTitanWidgets(mTitanSnapshot);
                        }
                    }
                });
            }
            @Override public void onAddWidget() {
                WidgetPickerDialog.show(MainActivity.this,
                        android.appwidget.AppWidgetManager.getInstance(getApplicationContext()),
                        new WidgetPickerDialog.Listener() {
                            @Override public void onPicked(String provider) {
                                if (mWidgetMgr != null && provider != null && !provider.isEmpty()) {
                                    mWidgetMgr.addWidget(provider);
                                }
                            }
                        });
            }
            @Override public void onAddApp() {
                AppPickerDialog.show(MainActivity.this, true, null, new AppPickerDialog.Listener() {
                    @Override public void onPicked(java.util.ArrayList<GridItem.FolderApp> entries) {
                        if (mWidgetMgr == null || entries == null) return;
                        for (int i = 0; i < entries.size(); i++) {
                            GridItem.FolderApp e = entries.get(i);
                            mWidgetMgr.addApp(e.packageName, e.activityName, e.label);
                        }
                    }
                });
            }
            @Override public void onNewFolder() {
                AppPickerDialog.show(MainActivity.this, true, null, new AppPickerDialog.Listener() {
                    @Override public void onPicked(java.util.ArrayList<GridItem.FolderApp> entries) {
                        if (mWidgetMgr == null || entries == null || entries.isEmpty()) return;
                        mWidgetMgr.createFolder("", entries);
                    }
                });
            }
        }, anchor);
    }

    private void confirmDeletePage(final int index) {
        if (index <= 0 || mPager == null || index >= mPager.getPageCount()) return;
        final android.app.Dialog[] holder = new android.app.Dialog[1];
        android.widget.LinearLayout panel = DarkPanel.panel(this);
        panel.addView(DarkPanel.title(this, FluentTheme.t("delete_page_title")));

        android.widget.TextView msg = new android.widget.TextView(this);
        msg.setText(FluentTheme.t("delete_page_msg"));
        msg.setTextColor(FluentTheme.textDim());
        msg.setTextSize(14f);
        msg.setPadding(CockpitLayout.dp(this, 4), 0, CockpitLayout.dp(this, 4), CockpitLayout.dp(this, 14));
        panel.addView(msg);

        android.widget.LinearLayout row = new android.widget.LinearLayout(this);
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        FluentTheme.applyDirection(row);

        android.widget.TextView cancel = new android.widget.TextView(this);
        cancel.setText(FluentTheme.t("cancel"));
        cancel.setTextColor(FluentTheme.text());
        cancel.setTextSize(15f);
        cancel.setGravity(android.view.Gravity.CENTER);
        cancel.setBackground(FluentTheme.interactiveSurface(this, FluentTheme.bgRow(),
                FluentTheme.RADIUS_CONTROL, FluentTheme.border()));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (holder[0] != null) holder[0].dismiss(); }
        });
        android.widget.LinearLayout.LayoutParams clp = new android.widget.LinearLayout.LayoutParams(
                0, CockpitLayout.dp(this, 50), 1f);
        clp.setMarginEnd(CockpitLayout.dp(this, 10));
        row.addView(cancel, clp);

        android.widget.TextView del = new android.widget.TextView(this);
        del.setText(FluentTheme.t("delete"));
        del.setTextColor(android.graphics.Color.WHITE);
        del.setTextSize(15f);
        del.setGravity(android.view.Gravity.CENTER);
        del.setBackground(FluentTheme.interactiveSurface(this, FluentTheme.danger(),
                FluentTheme.RADIUS_CONTROL, 0));
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
                deletePageAt(index);
            }
        });
        row.addView(del, new android.widget.LinearLayout.LayoutParams(
                0, CockpitLayout.dp(this, 50), 1f));

        panel.addView(row, new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        holder[0] = DarkPanel.show(this, panel, true);
    }

    private void deletePageAt(int index) {
        if (mPager == null || mWidgetMgr == null) return;
        if (index <= 0 || index >= mPager.getPageCount()) return;
        if (!mWidgetMgr.removePage(index)) return;
        mPager.removePageAt(index);
        mPager.setHomeIndex(mWidgetMgr.getHomeIndex());
        if (mPager.getCurrentItem() >= mPager.getPageCount()) {
            mPager.setCurrentItem(mPager.getPageCount() - 1, false);
        }
        mWidgetMgr.setActivePage(mPager.getCurrentItem());
        mPager.invalidate();
        Toast.makeText(this, FluentTheme.t("page_deleted"), Toast.LENGTH_SHORT).show();
        evalWebViewJs("if (typeof window.refreshWidgetPagesUi === 'function') window.refreshWidgetPagesUi();");
    }

    private void startShineWaveEngine() {
        try {
            mShineWave = ShineWaveEngine.getInstance(this);
            mShineWave.addListener(mShineWaveListener);
        } catch (Throwable t) {
            Log.e(TAG, "Failed to initialize ShineWaveEngine: " + t.getMessage(), t);
        }
    }

    private void stopShineWaveEngine() {
        try {
            if (mShineWave != null) {
                mShineWave.removeListener(mShineWaveListener);
            }
        } catch (Throwable ignored) {}
    }

    private void registerReceivers() {
        try {
            IntentFilter freezeFilter = new IntentFilter("com.dongfeng.shinecockpit.ACTION_CAR_3D_FREEZE");
            freezeFilter.addAction("com.dongfeng.shinecockpit.ACTION_EVAL_JS");
            registerReceiver(mCar3DFreezeReceiver, freezeFilter);
        } catch (Throwable ignored) {}

        try {
            IntentFilter connFilter = new IntentFilter();
            connFilter.addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);
            connFilter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
            connFilter.addAction("android.bluetooth.device.action.ACL_CONNECTED");
            connFilter.addAction("android.bluetooth.device.action.ACL_DISCONNECTED");
            connFilter.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
            registerReceiver(mConnectivityReceiver, connFilter);
        } catch (Throwable ignored) {}

        try {
            IntentFilter timeFilter = new IntentFilter();
            timeFilter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            timeFilter.addAction(Intent.ACTION_TIME_CHANGED);
            registerReceiver(mTimeGuardReceiver, timeFilter);
        } catch (Throwable ignored) {}

        try {
            IntentFilter mediaFilter = new IntentFilter();
            mediaFilter.addAction("android.bluetooth.avrcp-controller.profile.action.TRACK_EVENT");
            mediaFilter.addAction("android.bluetooth.avrcp-controller.profile.action.CONNECTION_STATE_CHANGED");
            mediaFilter.addAction("android.bluetooth.a2dp-sink.profile.action.CONNECTION_STATE_CHANGED");
            mediaFilter.addAction("com.android.music.metachanged");
            mediaFilter.addAction("com.android.music.playstatechanged");
            mediaFilter.addAction("com.spotify.music.playbackstatechanged");
            mediaFilter.addAction("com.spotify.music.metadatachanged");
            registerReceiver(mMediaBroadcastReceiver, mediaFilter);
        } catch (Throwable t) {
            Log.w(TAG, "registerMediaReceivers failed: " + t.getMessage());
        }

        try {
            IntentFilter pkgFilter = new IntentFilter();
            pkgFilter.addAction(Intent.ACTION_PACKAGE_ADDED);
            pkgFilter.addAction(Intent.ACTION_PACKAGE_REMOVED);
            pkgFilter.addAction(Intent.ACTION_PACKAGE_CHANGED);
            pkgFilter.addDataScheme("package");
            registerReceiver(mPackageReceiver, pkgFilter);
        } catch (Throwable ignored) {}
    }

    private void unregisterReceiverSafe(BroadcastReceiver receiver) {
        try {
            unregisterReceiver(receiver);
        } catch (Exception ignored) {}
    }

    static String weatherHttpGet(String url) {
        java.net.HttpURLConnection c = null;
        try {
            c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Accept", "application/json");
            if (c.getResponseCode() != 200) return null;
            try (java.io.InputStream in = c.getInputStream()) {
                java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int n;
                while ((n = in.read(chunk)) > 0) {
                    buf.write(chunk, 0, n);
                    if (buf.size() > 65536) return null;
                }
                return buf.toString("UTF-8");
            }
        } catch (Exception e) {
            Log.w(TAG, "Weather request failed (no internet?)", e);
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    public void evalWebViewJs(final String script) {
        if (mWebView == null || script == null) return;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            mWebView.evaluateJavascript(script, null);
        } else {
            mHandler.post(new Runnable() {
                @Override
                public void run() {
                    if (mWebView != null) {
                        mWebView.evaluateJavascript(script, null);
                    }
                }
            });
        }
    }

    void pushShineWaveState() {
        if (mShineWave == null || mWebView == null) return;
        final JSONObject json = mShineWave.getCurrentStateJson();
        try {
            mTitanSnapshot.mediaTitle = json.optString("title", "Shine Wave");
            mTitanSnapshot.mediaSource = json.optString("sourceLabel", json.optString("source", "SHINE WAVE"));
            mTitanSnapshot.mediaPlaying = json.optBoolean("isPlaying", false);
            if (mWidgetMgr != null) {
                mHandler.post(new Runnable() {
                    @Override public void run() {
                        if (mWidgetMgr != null) mWidgetMgr.updateTitanWidgets(mTitanSnapshot);
                    }
                });
            }
        } catch (Throwable ignored) {}
        evalWebViewJs("if (typeof window.onShineWaveState === 'function') { window.onShineWaveState(" + json.toString() + "); }");
    }

    void evalSwJsCallback(final String fnName, final String jsonPayload) {
        if (mWebView == null || jsonPayload == null) return;
        evalWebViewJs("if (typeof window." + fnName + " === 'function') { window." + fnName + "(" + jsonPayload + "); }");
    }

    void pushHeadlightsStateToWebView(boolean on) {
        evalWebViewJs("if (typeof window.onAutoHeadlightTheme === 'function') window.onAutoHeadlightTheme(" + on + ");");
    }

    void onTelemetryFrame(final String teleStr, final String tripJson) {
        evalWebViewJs("if (typeof window.onCanTelemetry === 'function') window.onCanTelemetry(" + teleStr + ");");
        try {
            JSONObject d = new JSONObject(teleStr);
            if (d.has("fuelPct")) mTitanSnapshot.fuelPct = d.optInt("fuelPct", mTitanSnapshot.fuelPct);
            if (d.has("fuelRemain")) mTitanSnapshot.fuelLiters = (float) d.optDouble("fuelRemain", mTitanSnapshot.fuelLiters);
            if (d.has("range")) mTitanSnapshot.rangeKm = d.optInt("range", mTitanSnapshot.rangeKm);
            if (d.has("instFuel")) mTitanSnapshot.instFuel = (float) d.optDouble("instFuel", mTitanSnapshot.instFuel);
            if (d.has("avgFuel")) mTitanSnapshot.avgFuel = (float) d.optDouble("avgFuel", mTitanSnapshot.avgFuel);
            if (d.has("coolant")) mTitanSnapshot.coolantC = d.optInt("coolant", mTitanSnapshot.coolantC);
            if (d.has("gear")) mTitanSnapshot.gear = d.optString("gear", mTitanSnapshot.gear);
            JSONObject tpms = d.optJSONObject("tpms");
            if (tpms != null) {
                mTitanSnapshot.tpmsWarn = tpms.optBoolean("systemWarn", false)
                        || tpms.optBoolean("fl", false) || tpms.optBoolean("fr", false)
                        || tpms.optBoolean("rl", false) || tpms.optBoolean("rr", false);
            }
            JSONObject doors = d.optJSONObject("doors");
            if (doors != null) {
                mTitanSnapshot.anyDoorOpen = doors.optBoolean("fl", false) || doors.optBoolean("fr", false)
                        || doors.optBoolean("rl", false) || doors.optBoolean("rr", false)
                        || doors.optBoolean("trunk", false);
            }
            JSONObject lights = d.optJSONObject("lights");
            if (lights != null) {
                boolean hl = lights.optBoolean("lowBeam", false)
                        || lights.optBoolean("posLight", false)
                        || lights.optBoolean("position", false)
                        || lights.optBoolean("highBeam", false)
                        || lights.optBoolean("main", false);
                boolean prevHl = FluentTheme.isHeadlightsOn();
                final boolean hlChanged = (hl != prevHl);
                final boolean themeFlipped = FluentTheme.setHeadlightsOn(hl);
                if (hlChanged) {
                    Log.i(TAG, "Lights changed: lowBeam=" + lights.optBoolean("lowBeam", false)
                            + " posLight=" + lights.optBoolean("posLight", false)
                            + " position=" + lights.optBoolean("position", false)
                            + " highBeam=" + lights.optBoolean("highBeam", false)
                            + " main=" + lights.optBoolean("main", false)
                            + " -> darkInAuto=" + hl);
                }
                if (hlChanged || themeFlipped) {
                    pushHeadlightsStateToWebView(hl);
                    mHandler.post(new Runnable() {
                        @Override public void run() {
                            if (mWidgetMgr != null) {
                                mWidgetMgr.refreshBackdrops();
                                if (themeFlipped) mWidgetMgr.refreshTitanWidgetsTheme(mTitanSnapshot);
                            }
                            if (mPager != null) mPager.invalidate();
                        }
                    });
                }
            }
            if (tripJson != null) mTitanSnapshot.tripJson = tripJson;
            if (mWidgetMgr != null && !is3DPageActive()) {
                mHandler.post(new Runnable() {
                    @Override public void run() {
                        if (mWidgetMgr != null) mWidgetMgr.updateTitanWidgets(mTitanSnapshot);
                    }
                });
            }
        } catch (Throwable ignored) {}
    }

    void applyAvmOverlayStateToWebView(final boolean active) {
        mHandler.post(new Runnable() {
            @Override
            public void run() {
                final boolean curActive = isAvmActive();
                String js = "window.__avmOverlayActive = " + curActive + "; "
                        + "if (typeof window.setCameraOverlayActive === 'function') { window.setCameraOverlayActive(" + curActive + "); } "
                        + "if (!" + curActive + " && " + mIsForeground + " && typeof window.setCockpitPaused === 'function') { window.setCockpitPaused(" + (!is3DPageActive()) + "); }";
                if (curActive) {
                    mAudioAnalyzer.release();
                    if (mWidgetMgr != null) mWidgetMgr.onActivityPause();
                    if (mWebView != null) {
                        mWebView.evaluateJavascript(js, new ValueCallback<String>() {
                            @Override
                            public void onReceiveValue(String value) {
                                if (isAvmActive() && mWebView != null) {
                                    mWebView.onPause();
                                }
                            }
                        });
                    }
                } else {
                    if (mIsForeground && mWebView != null) {
                        mWebView.onResume();
                    }
                    if (mIsForeground && mWidgetMgr != null) {
                        mWidgetMgr.onActivityResume();
                    }
                    if (mWebView != null) {
                        mWebView.evaluateJavascript(js, null);
                    }
                }
            }
        });
    }

    private void hideSystemUI() {
        View decorView = getWindow().getDecorView();
        decorView.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_FULLSCREEN);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.hasCategory(Intent.CATEGORY_HOME)) {
            try {
                if (mWidgetMgr != null) mWidgetMgr.exitEditMode();
                if (mPager != null && mWidgetMgr != null) {
                    int home = mWidgetMgr.getHomeIndex();
                    mPager.smoothScrollTo(home);
                    if (home == 0) {
                        evalWebViewJs("if (typeof window.onLauncherHomeIntent === 'function') { window.onLauncherHomeIntent(); }");
                    }
                }
            } catch (Throwable ignored) {}
        }
    }

    private void refreshConnectivityCacheSync(boolean pushToJs) {
        try {
            String json = SystemControlHelper.getConnectivityStatusJson(getApplicationContext());
            if (json != null && !json.isEmpty()) {
                mCachedConnectivityJson = json;
                if (pushToJs) {
                    evalWebViewJs("if (typeof window.__onNativeConnectivityPush === 'function') { window.__onNativeConnectivityPush(" + json + "); }");
                }
            }
        } catch (Throwable ignored) {}
    }

    void refreshAndPushConnectivityAsync() {
        AppExecutors.get().ioExecutor().execute(new Runnable() {
            @Override
            public void run() {
                refreshConnectivityCacheSync(true);
            }
        });
    }

    private void refreshBluetoothCacheSync(boolean pushToJs) {
        try {
            String json = SystemControlHelper.getBluetoothDetailsJson(getApplicationContext());
            if (json != null && !json.isEmpty()) {
                String prev = mCachedBtDetailsJson;
                mCachedBtDetailsJson = json;
                if (pushToJs && !json.equals(prev)) {
                    evalWebViewJs("if (typeof window.onBluetoothDetailsPush === 'function') { window.onBluetoothDetailsPush(" + json + "); }");
                }
            }
        } catch (Throwable ignored) {}
    }

    void refreshBluetoothDetailsAsync(final boolean pushToJs) {
        AppExecutors.get().ioExecutor().execute(new Runnable() {
            @Override
            public void run() {
                refreshBluetoothCacheSync(pushToJs);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        mIsForeground = true;
        hideSystemUI();
        boolean avm = isAvmActive();
        if (mWebView != null && !avm) {
            mWebView.onResume();
        }
        if (mWidgetMgr != null && !avm) mWidgetMgr.onActivityResume();
        evalWebViewJs("window.__cockpitPaused = false; if (typeof window.setCockpitPaused === 'function') { window.setCockpitPaused(" + (!is3DPageActive() || avm) + "); } if (typeof window.forceWakeAndRender3D === 'function') { window.forceWakeAndRender3D(); }");
        if (mTelemetry != null && mTelemetry.getLastAvmState() >= 0) {
            applyAvmOverlayStateToWebView(mTelemetry.getLastAvmState() != 0);
        }
        pushShineWaveState();
        refreshAndPushConnectivityAsync();
        mClockSyncPushRunnable.run();

        try {
            pushHeadlightsStateToWebView(FluentTheme.isHeadlightsOn());
            mHandler.post(new Runnable() {
                @Override public void run() {
                    if (mWidgetMgr != null) {
                        mWidgetMgr.refreshBackdrops();
                        mWidgetMgr.refreshTitanWidgetsTheme(mTitanSnapshot);
                    }
                    if (mPager != null) mPager.invalidate();
                }
            });
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onPause() {
        super.onPause();
        boolean wasFg = mIsForeground;
        mIsForeground = false;
        if (mWidgetMgr != null) mWidgetMgr.onActivityPause();
        if (wasFg && isFinishing()) {
            mFinishedWhileForeground = true;
            Log.i(TAG, "Detected task clear while launcher in foreground; scheduling instant warm restore");
        }
        mAudioAnalyzer.release();
        if (!mFinishedWhileForeground) {
            evalWebViewJs("if (typeof window.setCockpitPaused === 'function') { window.setCockpitPaused(true); }");
        }
        if (mWebView != null) {
            mWebView.onPause();
        }
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        AppIconCache.trimMemory(level);
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
                || level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            mAppRepo.clearCache();
            if (mShineWave != null) mShineWave.onTrimMemory(level);
        }
        if (((level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL && level < ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
                || level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
                && !mIsForeground && mWebView != null) {
            try {
                mWebView.clearCache(false);
            } catch (Throwable ignored) {}
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemUI();
            evalWebViewJs("window.__cockpitPaused = false; if (typeof window.setCockpitPaused === 'function') { window.setCockpitPaused(" + (!is3DPageActive() || isAvmActive()) + "); } if (typeof window.forceWakeAndRender3D === 'function') { window.forceWakeAndRender3D(); }");
        }
    }

    @Override
    public void onBackPressed() {
        if (mWidgetMgr != null && mWidgetMgr.isEditing()) {
            mWidgetMgr.exitEditMode();
            return;
        }
        if (mPager != null && mWidgetMgr != null && mPager.getCurrentItem() != mWidgetMgr.getHomeIndex()) {
            mPager.smoothScrollTo(mWidgetMgr.getHomeIndex());
            return;
        }
        evalWebViewJs("if (typeof window.onLauncherBackPressed === 'function') { window.onLauncherBackPressed(); }");
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (mSwcHandler != null && mSwcHandler.handleDispatchKeyEvent(event)) {
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onMediaUpdated(final JSONObject mediaJson) {
        if (mShineWave != null) {
            mShineWave.onSystemMediaSessionUpdated();
        }
    }

    @Override
    public void onGoogleMapsNav(final String instruction, final String distance, final String turnIcon) {
        try {
            JSONObject json = new JSONObject();
            json.put("instruction", instruction);
            json.put("distance", distance);
            json.put("turnIcon", turnIcon);
            evalWebViewJs("if (typeof window.onNavigationUpdate === 'function') { window.onNavigationUpdate(" + json.toString() + "); }");
        } catch (Exception ignored) {}
    }

    @Override
    public void onRadarbotAlert(final String alertType, final int speedLimit, final int distanceMeters) {
        if (mTelemetry != null && speedLimit > 0) {
            mTelemetry.onRadarSpeedLimit(speedLimit, SystemClock.elapsedRealtime());
        }
        try {
            JSONObject json = new JSONObject();
            json.put("alert", alertType);
            json.put("speed", speedLimit);
            json.put("distance", distanceMeters);
            evalWebViewJs("if (typeof window.onRadarUpdate === 'function') { window.onRadarUpdate(" + json.toString() + "); }");
        } catch (Exception ignored) {}
    }

    private static boolean isLauncherOwnPage(String url) {
        if (url == null) return false;
        if (url.startsWith("file:///android_asset/") && !url.contains("..")) {
            return true;
        }
        Log.w(TAG, "Blocked an attempt to open an external page inside the launcher screen: " + url);
        return false;
    }

    private static final class CockpitWebChromeClient extends WebChromeClient {
        @Override
        public boolean onConsoleMessage(ConsoleMessage cm) {
            if (cm == null) return true;
            String msg = cm.message() + " -- line " + cm.lineNumber() + " of " + cm.sourceId();
            ConsoleMessage.MessageLevel level = cm.messageLevel();
            if (level == ConsoleMessage.MessageLevel.ERROR) {
                Log.e("WebConsole", msg);
            } else if (level == ConsoleMessage.MessageLevel.WARNING) {
                Log.w("WebConsole", msg);
            } else {
                Log.d("WebConsole", msg);
            }
            return true;
        }
    }

    private static final class CockpitWebViewClient extends WebViewClient {
        private volatile WeakReference<MainActivity> mHostRef = new WeakReference<MainActivity>(null);

        void setHost(MainActivity act) {
            mHostRef = new WeakReference<MainActivity>(act);
        }

        private MainActivity resolveHost() {
            MainActivity act = sActiveInstance;
            return act != null ? act : mHostRef.get();
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return !isLauncherOwnPage(url);
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return !isLauncherOwnPage(request != null && request.getUrl() != null ? request.getUrl().toString() : null);
        }

        @Override
        public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            boolean didCrash = (detail != null && detail.didCrash());
            Log.e(TAG, "WebViewClient.onRenderProcessGone: didCrash=" + didCrash);
            sSharedWebView = null;
            sWebViewContext = null;
            MainActivity act = resolveHost();
            Context recoveryCtx = (act != null) ? act : view.getContext().getApplicationContext();
            LauncherWatchdog.handleFatalCrashAndRecovery(recoveryCtx, "RenderProcessGone (didCrash=" + didCrash + ")");
            return true;
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            super.onPageFinished(view, url);
            final MainActivity act = resolveHost();
            if (act == null || act.isFinishing()) return;
            Log.i(TAG, "Startup: WebView page finished at " + (SystemClock.elapsedRealtime() - act.mStartupStartMs) + "ms");
            boolean paused = !act.mIsForeground || act.isAvmActive();
            view.evaluateJavascript("window.__cockpitPaused = " + paused + "; if (typeof window.setCockpitPaused === 'function') { window.setCockpitPaused(" + (paused || !act.is3DPageActive()) + "); }", null);
            try {
                float scale = act.getResources().getDisplayMetrics().widthPixels / 960f;
                int cssPx = Math.round(CockpitLayout.RESERVED_BOTTOM_PX / Math.max(0.1f, scale));
                view.evaluateJavascript("if (typeof window.setReservedBottomCss === 'function') { window.setReservedBottomCss(" + cssPx + "); }", null);
            } catch (Throwable ignored) {}
            if (act.mTelemetry != null && act.mTelemetry.getLastAvmState() >= 0) {
                act.applyAvmOverlayStateToWebView(act.mTelemetry.getLastAvmState() != 0);
            }
            act.pushShineWaveState();
            act.mHandler.postDelayed(new Runnable() {
                @Override public void run() {
                    if (!act.isFinishing()) act.pushShineWaveState();
                }
            }, 800L);
            act.mHandler.postDelayed(new Runnable() {
                @Override public void run() {
                    if (!act.isFinishing()) act.pushShineWaveState();
                }
            }, 2500L);
            act.mClockSyncPushRunnable.run();
            act.refreshAndPushConnectivityAsync();
            try {
                String s = act.getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE).getString("user_settings", "");
                if (s != null && !s.isEmpty()) {
                    String escaped = JSONObject.quote(s);
                    view.evaluateJavascript("if (typeof applySavedSettingsJson === 'function') { applySavedSettingsJson(" + escaped + "); }", null);
                }
            } catch (Exception e) {
                Log.e(TAG, "Error restoring settings in onPageFinished", e);
            }
        }
    }

    private void setupWebView() {
        mWebView.setBackgroundColor(0xFF061014);
        WebSettings settings = mWebView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        // Keep WebView text at its exact CSS size. Some head units expose a
        // system font-size setting that otherwise inflates labels while fixed
        // paddings/gaps stay the same, making the dashboard look cramped.
        settings.setTextZoom(100);

        mWebView.setWebChromeClient(sWebChromeClient);
        mWebView.setWebViewClient(sWebViewClient);

        sBridge.setHost(this);
        mWebView.addJavascriptInterface(sBridge, "AndroidBridge");

        mWebView.loadUrl("file:///android_asset/app.html");
        Log.i(TAG, "Startup: WebView load requested at " + (SystemClock.elapsedRealtime() - mStartupStartMs) + "ms");
    }

    private void checkAndRequestAppPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            List<String> needed = new ArrayList<>();
            if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
            }
            if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.READ_EXTERNAL_STORAGE);
            }
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.RECORD_AUDIO);
            }
            if (!needed.isEmpty()) {
                try {
                    requestPermissions(needed.toArray(new String[0]), 101);
                } catch (Throwable t) {
                    Log.w(TAG, "Permission request note: " + t.getMessage());
                }
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 101 && permissions != null && grantResults != null) {
            for (int i = 0; i < permissions.length; i++) {
                if (Manifest.permission.RECORD_AUDIO.equals(permissions[i]) && grantResults[i] == PackageManager.PERMISSION_GRANTED) {
                    mAudioAnalyzer.ensureInitialized(mIsForeground);
                }
            }
        }
    }

    void startWidgetWallpaperPicker() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            if (i.resolveActivity(getPackageManager()) != null) {
                startActivityForResult(i, REQ_PICK_WIDGET_WALLPAPER);
                return;
            }
        } catch (Throwable ignored) {}
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            if (i.resolveActivity(getPackageManager()) != null) {
                startActivityForResult(i, REQ_PICK_WIDGET_WALLPAPER);
                return;
            }
        } catch (Throwable ignored) {}
        showNativeWallpaperFileBrowser();
    }

    private void showNativeWallpaperFileBrowser() {
        AppExecutors.get().ioExecutor().execute(new Runnable() {
            @Override
            public void run() {
                final java.util.List<java.io.File> found = new java.util.ArrayList<java.io.File>();
                final java.util.Set<String> seen = new java.util.HashSet<String>();
                java.io.File ext = android.os.Environment.getExternalStorageDirectory();
                if (ext != null) {
                    scanImagesDir(new java.io.File(ext, "Pictures"), found, seen, 0);
                    scanImagesDir(new java.io.File(ext, "Download"), found, seen, 0);
                    scanImagesDir(new java.io.File(ext, "DCIM"), found, seen, 0);
                    scanImagesDir(ext, found, seen, 1);
                }
                java.io.File storageRoot = new java.io.File("/storage");
                java.io.File[] mounts = storageRoot.listFiles();
                if (mounts != null) {
                    for (java.io.File m : mounts) {
                        if (m == null || !m.isDirectory()) continue;
                        String n = m.getName();
                        if ("emulated".equals(n) || "self".equals(n)) continue;
                        scanImagesDir(m, found, seen, 0);
                    }
                }

                mHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && isDestroyed())) {
                            return;
                        }
                        showNativeWallpaperDialog(found);
                    }
                });
            }
        });
    }

    private void showNativeWallpaperDialog(final java.util.List<java.io.File> found) {
        final android.app.Dialog[] holder = new android.app.Dialog[1];
        android.widget.LinearLayout panel = DarkPanel.panel(this);
        panel.addView(DarkPanel.header(this, FluentTheme.t("choose_wallpaper"), new Runnable() {
            @Override public void run() { if (holder[0] != null) holder[0].dismiss(); }
        }));

        if (found.isEmpty()) {
            android.widget.TextView empty = new android.widget.TextView(this);
            empty.setText(FluentTheme.t("no_images_found"));
            empty.setTextColor(FluentTheme.textDim());
            empty.setTextSize(17f);
            empty.setTypeface(FluentTheme.typeface(this, false));
            empty.setGravity(android.view.Gravity.CENTER);
            empty.setPadding(0, CockpitLayout.dp(this, 24), 0, CockpitLayout.dp(this, 24));
            panel.addView(empty);
            holder[0] = DarkPanel.show(this, panel, true);
            return;
        }

        android.widget.ListView list = new android.widget.ListView(this);
        list.setDivider(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        list.setDividerHeight(CockpitLayout.dp(this, 8));
        list.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        panel.addView(list, new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final android.widget.BaseAdapter adapter = new android.widget.BaseAdapter() {
            @Override public int getCount() { return found.size(); }
            @Override public Object getItem(int pos) { return found.get(pos); }
            @Override public long getItemId(int pos) { return pos; }
            @Override public View getView(int pos, View cv, ViewGroup parent) {
                android.widget.TextView row = (cv instanceof android.widget.TextView)
                        ? (android.widget.TextView) cv : new android.widget.TextView(MainActivity.this);
                java.io.File f = found.get(pos);
                row.setText(f.getName());
                row.setTextColor(FluentTheme.text());
                row.setTextSize(17f);
                row.setTypeface(FluentTheme.typeface(MainActivity.this, true));
                row.setSingleLine(true);
                row.setEllipsize(android.text.TextUtils.TruncateAt.END);
                row.setBackground(DarkPanel.rounded(MainActivity.this, FluentTheme.bgRow(),
                        FluentTheme.RADIUS_CARD, 0));
                int p = CockpitLayout.dp(MainActivity.this, 14);
                row.setPadding(p, p, p, p);
                return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> p, View v, int pos, long id) {
                if (pos < 0 || pos >= found.size()) return;
                java.io.File picked = found.get(pos);
                if (holder[0] != null) holder[0].dismiss();
                compressAndSaveWidgetWallpaper(null, picked, picked.getName());
            }
        });
        int maxH = CockpitLayout.dialogMaxHeight(this, getResources().getDisplayMetrics().heightPixels);
        holder[0] = DarkPanel.show(this, panel, true, Math.max(CockpitLayout.dp(this, 260), maxH));
    }

    private static void scanImagesDir(java.io.File dir, java.util.List<java.io.File> out,
                                     java.util.Set<String> seen, int depth) {
        if (dir == null || !dir.isDirectory() || depth > 2 || out.size() >= 60) return;
        java.io.File[] files = dir.listFiles();
        if (files == null) return;
        for (java.io.File f : files) {
            if (out.size() >= 60) break;
            if (f.isDirectory()) {
                if (!f.getName().startsWith(".")) scanImagesDir(f, out, seen, depth + 1);
            } else {
                String n = f.getName().toLowerCase(java.util.Locale.US);
                if (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp")) {
                    String path = f.getAbsolutePath();
                    if (seen.add(path)) out.add(f);
                }
            }
        }
    }

    private void compressAndSaveWidgetWallpaper(final android.net.Uri uri,
                                                final java.io.File directFile,
                                                final String displayName) {
        AppExecutors.get().ioExecutor().execute(new Runnable() {
            @Override
            public void run() {
                boolean saved = false;
                try {
                    android.graphics.BitmapFactory.Options bounds = new android.graphics.BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;
                    if (directFile != null) {
                        android.graphics.BitmapFactory.decodeFile(directFile.getAbsolutePath(), bounds);
                    } else if (uri != null) {
                        try (java.io.InputStream is = getContentResolver().openInputStream(uri)) {
                            if (is != null) android.graphics.BitmapFactory.decodeStream(is, null, bounds);
                        }
                    }
                    int srcW = bounds.outWidth;
                    int srcH = bounds.outHeight;
                    if (srcW > 0 && srcH > 0) {
                        int inSample = 1;
                        while ((srcW / (inSample * 2)) >= 960 && (srcH / (inSample * 2)) >= 1080) {
                            inSample *= 2;
                        }
                        android.graphics.BitmapFactory.Options decOpts = new android.graphics.BitmapFactory.Options();
                        decOpts.inSampleSize = inSample;
                        decOpts.inPreferredConfig = android.graphics.Bitmap.Config.RGB_565;

                        android.graphics.Bitmap bmp = null;
                        if (directFile != null) {
                            bmp = android.graphics.BitmapFactory.decodeFile(directFile.getAbsolutePath(), decOpts);
                        } else if (uri != null) {
                            try (java.io.InputStream is = getContentResolver().openInputStream(uri)) {
                                if (is != null) bmp = android.graphics.BitmapFactory.decodeStream(is, null, decOpts);
                            }
                        }

                        if (bmp != null) {
                            int bw = bmp.getWidth();
                            int bh = bmp.getHeight();
                            float scale = Math.max(960f / Math.max(1, bw), 1080f / Math.max(1, bh));
                            android.graphics.Bitmap output = bmp;
                            if (scale < 1f || bw > 1080 || bh > 1200) {
                                float fit = Math.min(960f / Math.max(1, bw), 1080f / Math.max(1, bh));
                                if (fit < 1f) {
                                    int nw = Math.max(1, Math.round(bw * fit));
                                    int nh = Math.max(1, Math.round(bh * fit));
                                    output = android.graphics.Bitmap.createScaledBitmap(bmp, nw, nh, true);
                                    if (output != bmp) bmp.recycle();
                                }
                            }
                            java.io.File outFile = new java.io.File(getFilesDir(), CockpitBackdrop.WALLPAPER_FILE);
                            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(outFile)) {
                                saved = output.compress(android.graphics.Bitmap.CompressFormat.JPEG, 86, fos);
                            }
                            if (!output.isRecycled()) output.recycle();
                        }
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "Wallpaper compression failed", t);
                }

                if (saved) {
                    CockpitBackdrop.reloadWallpaper(MainActivity.this);
                    FluentTheme.updateBackdrop(MainActivity.this,
                            FluentTheme.getBg3dMode(), FluentTheme.getBg3dTint(),
                            "image", FluentTheme.getBgWpTint());
                }
                final boolean ok = saved;
                final String name = displayName == null ? "" : displayName;
                mHandler.post(new Runnable() {
                    @Override public void run() {
                        if (ok) {
                            if (mWidgetMgr != null) mWidgetMgr.refreshBackdrops();
                            if (mPager != null) mPager.invalidate();
                        }
                        evalWebViewJs("if (typeof window.onWidgetWallpaperUpdated === 'function') window.onWidgetWallpaperUpdated("
                                + ok + ", " + JSONObject.quote(name) + ");");
                    }
                });
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (mWidgetMgr != null && mWidgetMgr.onActivityResult(requestCode, resultCode, data)) {
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
        if (mBackupCtrl.onActivityResult(this, requestCode, resultCode, data, mBackupCallback)) {
            return;
        }
        if (requestCode == REQ_PICK_WIDGET_WALLPAPER) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                android.net.Uri uri = data.getData();
                String label = uri.getLastPathSegment();
                compressAndSaveWidgetWallpaper(uri, null, label != null ? label : "image");
            }
        }
    }

    @Override
    protected void onDestroy() {
        if (mWidgetMgr != null) mWidgetMgr.onActivityDestroy();
        stopShineWaveEngine();
        mAudioAnalyzer.release();
        if (mSwcHandler != null) mSwcHandler.release();
        if (mTelemetry != null) mTelemetry.stop();
        if (mCanBusClient != null) mCanBusClient.release();
        mHandler.removeCallbacksAndMessages(null);
        unregisterReceiverSafe(mCar3DFreezeReceiver);
        unregisterReceiverSafe(mConnectivityReceiver);
        unregisterReceiverSafe(mTimeGuardReceiver);
        unregisterReceiverSafe(mMediaBroadcastReceiver);
        unregisterReceiverSafe(mPackageReceiver);

        if (mWebView != null) {
            ViewGroup parent = (mWebView.getParent() instanceof ViewGroup)
                    ? (ViewGroup) mWebView.getParent() : null;
            if (parent != null) {
                parent.removeView(mWebView);
            }
            mWebView = null;
        }
        if (sActiveInstance == this) {
            CockpitMediaListenerService.setListener(null);
            sBridge.setHost(null);
            sWebViewClient.setHost(null);
            sActiveInstance = null;
        }
        if (sWebViewContext != null) {
            sWebViewContext.setBaseContext(getApplicationContext());
        }

        final Context appCtx = getApplicationContext();
        if (mFinishedWhileForeground && !sRestoreScheduled) {
            sRestoreScheduled = true;
            AppExecutors.get().postMainDelayed(new Runnable() {
                @Override
                public void run() {
                    sRestoreScheduled = false;
                    try {
                        Intent restore = new Intent(appCtx, MainActivity.class);
                        restore.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_SINGLE_TOP
                                | Intent.FLAG_ACTIVITY_NO_ANIMATION
                                | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
                        appCtx.startActivity(restore);
                    } catch (Throwable t) {
                        Log.e(TAG, "Warm restore failed", t);
                    }
                }
            }, 40L);
        }
        super.onDestroy();
    }
}
