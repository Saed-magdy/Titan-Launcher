/*
 * Titan Cockpit Launcher
 * Created by Dr. Saed
 */
package com.dongfeng.shinecockpit;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Coordinates CAN bus polling, trip computer updates, 360 AVM state detection,
 * and driver safety warnings (low fuel, indirect TPMS, speed limit alerts).
 */
public final class TelemetryCoordinator {
    private static final String TAG = "TitanTelemetry";
    private static final String PREF_HUB = "ShineHubPrefs";
    private static final long FUEL_POPUP_AUTO_CLOSE_MS = 20000L;
    private static final long SPEED_POPUP_AUTO_CLOSE_MS = 10000L;
    private static final long BACKGROUND_FUEL_CHECK_MS = 15000L;
    private static final String[] TYRE_KEYS = { "fl", "fr", "rl", "rr" };

    private final Context mAppCtx;
    private final CanBusClient mCanBusClient;
    private final Runnable mClockSyncPushRunnable;
    private final TripComputer mTrip;
    private final FuelWarningMonitor mFuelWarning;
    private final TyreWarningMonitor mTyreWarning;
    private final SpeedAlertMonitor mSpeedAlert = new SpeedAlertMonitor();

    private ScheduledFuture<?> mTripFuture;
    private ScheduledFuture<?> mTelemetryFuture;

    private volatile boolean mAvmActive = false;
    private volatile int mLastAvmState = -1;
    private volatile long mLastTimeGuardCheckMs = 0L;
    private long mLastFullTelemetryMs = 0L;
    private long mLastBackgroundSpeedCheckMs = 0L;
    private long mLastBackgroundFuelCheckMs = 0L;
    private double mLastSentFuelRemain = -1.0;
    private int mLastSentFuelPct = -1;
    private String mLastFastSig = "";
    private int mSimSpeed = 0;
    private boolean mSpeedIncreasing = true;

    private Dialog mFuelWarningDialog;
    private SafetyOverlayView mSafetyOverlay;
    private FuelWarningVoice mFuelVoice;
    // Set when the speed visual was dismissed (auto-dismiss, outside press or user
    // action) so the next audio alert can bring the visual back.
    private volatile boolean mSpeedAlertDismissed = false;

    public TelemetryCoordinator(Context context, CanBusClient canBusClient, Runnable clockSyncPushRunnable) {
        this.mAppCtx = context.getApplicationContext();
        this.mCanBusClient = canBusClient;
        this.mClockSyncPushRunnable = clockSyncPushRunnable;
        this.mTrip = new TripComputer(mAppCtx.getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE));
        this.mFuelWarning = new FuelWarningMonitor(mAppCtx.getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE));
        this.mTyreWarning = new TyreWarningMonitor(mAppCtx.getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE));
    }

    public synchronized void start() {
        if (mTripFuture == null || mTripFuture.isCancelled()) {
            mTripFuture = AppExecutors.get().telemetryExecutor().scheduleWithFixedDelay(new Runnable() {
                @Override
                public void run() {
                    runTripTick();
                }
            }, 5, 10, TimeUnit.SECONDS);
        }
        if (mTelemetryFuture == null || mTelemetryFuture.isCancelled()) {
            mTelemetryFuture = AppExecutors.get().telemetryExecutor().scheduleWithFixedDelay(new Runnable() {
                @Override
                public void run() {
                    runTelemetryTick();
                }
            }, 1500, 120, TimeUnit.MILLISECONDS);
        }
    }

    public synchronized void stop() {
        if (mTripFuture != null) {
            mTripFuture.cancel(false);
            mTripFuture = null;
        }
        if (mTelemetryFuture != null) {
            mTelemetryFuture.cancel(false);
            mTelemetryFuture = null;
        }
        AppExecutors.get().postMain(new Runnable() {
            @Override
            public void run() {
                dismissSafetyOverlay();
                dismissFuelWarningDialog();
                if (mFuelVoice != null) {
                    mFuelVoice.shutdown();
                    mFuelVoice = null;
                }
            }
        });
    }

    public boolean isAvmActive() {
        return mAvmActive || (mCanBusClient != null && mCanBusClient.getCachedAvmState() > 0);
    }

    public int getLastAvmState() {
        return mLastAvmState;
    }

    public String getTripJson() {
        return mTrip == null ? "{}" : mTrip.toJson();
    }

    public void resetTrip(String which) {
        if (mTrip != null) mTrip.reset("b".equals(which) ? 1 : 0);
    }

    public void resetTyreWarned() {
        if (mTyreWarning != null) mTyreWarning.resetWarned();
    }

    public void muteFuelWarningForTrip() {
        if (mFuelWarning != null) mFuelWarning.muteForTrip();
    }

    public void onRadarSpeedLimit(int speedLimit, long elapsedMs) {
        if (speedLimit > 0) {
            mSpeedAlert.onRadarSpeedLimit(speedLimit, elapsedMs);
        }
    }

    public boolean isOverlayPermissionGranted() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true;
        try {
            return Settings.canDrawOverlays(mAppCtx);
        } catch (Exception e) {
            return false;
        }
    }

    public void openFuelStationSearch(Context launcherCtx, String lang) {
        String query = "ar".equals(lang) ? "محطة وقود" : "ru".equals(lang) ? "АЗС" : "petrol station";
        Context ctx = launcherCtx != null ? launcherCtx : mAppCtx;
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(query)));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (i.resolveActivity(ctx.getPackageManager()) != null) {
                ctx.startActivity(i);
                return;
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not open maps for petrol stations", e);
        }
        String msg = "ar".equals(lang) ? "لا يوجد تطبيق خرائط على الشاشة"
                : "ru".equals(lang) ? "Нет приложения карт" : "No maps app found on this head unit";
        try {
            Toast.makeText(mAppCtx, msg, Toast.LENGTH_LONG).show();
        } catch (Exception ignored) {}
    }

    public void previewSpeedAlert(int limit, String lang, boolean voice, FuelWarningVoice.ResultListener listener) {
        playSpeedAlertSound(limit, lang, voice, listener);
    }

    public void previewTyreWarningVoice(int mask, String lang, FuelWarningVoice.ResultListener listener) {
        speakTyreWarning(mask, lang, listener);
    }

    public void previewFuelWarningVoice(boolean urgent, int pct, String lang, FuelWarningVoice.ResultListener listener) {
        speakFuelWarning(urgent, pct, lang, listener);
    }

    private void runTripTick() {
        try {
            if (mCanBusClient == null) return;
            CanBusClient.TelemetrySnapshot s = mCanBusClient.getTelemetrySnapshot(true);
            if (!s.canConnected) return;
            float cap = s.fuelCapacity > 0 ? s.fuelCapacity : 55.0f;
            double litres = cap * (s.fuelPercentage / 100.0);
            String settings = mAppCtx.getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE).getString("user_settings", "");
            boolean autoResetA = readSettingBoolean(settings, "tripAAutoReset", false);
            mTrip.onReading(s.odometerValid, s.totalMileage, s.fuelPctValid, litres,
                    s.speed, SystemClock.elapsedRealtime(), autoResetA);
        } catch (Exception e) {
            Log.e(TAG, "Trip computer update failed", e);
        }
    }

    private void runTelemetryTick() {
        try {
            final long nowElapsed = SystemClock.elapsedRealtime();
            if (mLastTimeGuardCheckMs == 0L || (nowElapsed - mLastTimeGuardCheckMs) >= 60000L) {
                mLastTimeGuardCheckMs = nowElapsed;
                OfflineTimeKeeper.enforceTimeZoneAndClock(mAppCtx, "periodic", mClockSyncPushRunnable);
            }
            if (!MainActivity.isUiForeground()) {
                backgroundFuelCheck();
                backgroundSpeedCheck();
                return;
            }
            refreshAvmOverlayState();
            if (mAvmActive) {
                return;
            }
            final boolean needFullPoll = (mLastFullTelemetryMs == 0L) || ((nowElapsed - mLastFullTelemetryMs) >= 1000L);
            final JSONObject tele = new JSONObject();

            if (mCanBusClient != null && mCanBusClient.isConnected()) {
                if (!needFullPoll) {
                    CanBusClient.TelemetrySnapshot fastSnap = mCanBusClient.getFastControlSnapshot();
                    checkSpeedAlert(fastSnap.speed);
                    String fastSig = buildFastControlSig(fastSnap);
                    if (!fastSig.equals(mLastFastSig)) {
                        mLastFastSig = fastSig;
                        appendFastControlFields(tele, fastSnap);
                        dispatchTelemetry(tele.toString());
                    }
                    return;
                }
                mLastFullTelemetryMs = nowElapsed;
                CanBusClient.TelemetrySnapshot snap = mCanBusClient.getTelemetrySnapshot(false);
                if (snap.fuelPctValid) checkFuelWarning(snap.fuelPercentage);
                if (snap.tpmsValid) checkTyreWarning(snap);
                checkSpeedAlert(snap.speed);
                mLastFastSig = buildFastControlSig(snap);
                appendFastControlFields(tele, snap);
                tele.put("coolant", snap.coolantTemp > 0 ? snap.coolantTemp : 90);
                tele.put("ambient", snap.outsideTemp > -40 ? snap.outsideTemp : 27);

                float avgVal = (snap.avgFuel > 0.1f && snap.avgFuel <= 50.0f) ? snap.avgFuel : 6.3f;
                float pctVal = (snap.fuelPercentage > 0.0f && snap.fuelPercentage <= 100.0f) ? snap.fuelPercentage : 31.0f;
                float capVal = snap.fuelCapacity > 0 ? snap.fuelCapacity : 55.0f;
                float remainLiters = snap.fuelRemain > 0 ? snap.fuelRemain : (capVal * (pctVal / 100.0f));
                int dteVal = (snap.dte > 0 && snap.dte < 2000) ? snap.dte : 290;

                tele.put("instFuel", Math.round(snap.instFuel * 10.0) / 10.0);
                tele.put("avgFuel", Math.round(avgVal * 10.0) / 10.0);
                tele.put("fuelRemain", Math.round(remainLiters * 10.0) / 10.0);
                tele.put("fuelCapacity", Math.round(capVal));
                tele.put("fuelPct", Math.round(pctVal));
                tele.put("range", dteVal);
                tele.put("fuelShortage", snap.isFuelShortage);
                tele.put("sportMode", snap.sportMode);

                JSONObject tpms = new JSONObject();
                JSONObject fl = new JSONObject(); fl.put("pressure", snap.tpmsFL); fl.put("warn", snap.tpmsFLWarn);
                JSONObject fr = new JSONObject(); fr.put("pressure", snap.tpmsFR); fr.put("warn", snap.tpmsFRWarn);
                JSONObject rl = new JSONObject(); rl.put("pressure", snap.tpmsRL); rl.put("warn", snap.tpmsRLWarn);
                JSONObject rr = new JSONObject(); rr.put("pressure", snap.tpmsRR); rr.put("warn", snap.tpmsRRWarn);
                tpms.put("fl", fl); tpms.put("fr", fr); tpms.put("rl", rl); tpms.put("rr", rr);
                tpms.put("sysWarn", snap.tpmsSystemWarn);
                tele.put("tpms", tpms);
                tele.put("sunroof", snap.sunroofState);
                tele.put("sunroofPos", snap.sunroofPos);
                tele.put("sunroofTilt", snap.sunroofTilt);

                JSONObject locks = new JSONObject();
                locks.put("speedLock", snap.speedLock);
                locks.put("walkLock", snap.walkLock);
                locks.put("offUnlock", snap.offUnlock);
                tele.put("locks", locks);
            } else {
                if (!needFullPoll) return;
                mLastFullTelemetryMs = nowElapsed;
                buildSimulatedTelemetry(tele);
            }

            final double curFuelRemain = tele.optDouble("fuelRemain", 17.1);
            final int curFuelPct = tele.optInt("fuelPct", 31);
            if (Math.abs(curFuelRemain - mLastSentFuelRemain) > 0.05 || curFuelPct != mLastSentFuelPct) {
                mLastSentFuelRemain = curFuelRemain;
                mLastSentFuelPct = curFuelPct;
                try {
                    mAppCtx.getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE)
                            .edit()
                            .putFloat("last_fuel_remain", (float) curFuelRemain)
                            .putInt("last_fuel_pct", curFuelPct)
                            .apply();
                    Intent fuelIntent = new Intent("com.titan.pip.ACTION_FUEL_UPDATE");
                    fuelIntent.putExtra("fuelRemain", curFuelRemain);
                    fuelIntent.putExtra("fuelPct", curFuelPct);
                    mAppCtx.sendBroadcast(fuelIntent);
                } catch (Throwable ignored) {}
            }

            dispatchTelemetry(tele.toString());
        } catch (Exception e) {
            Log.e(TAG, "Telemetry loop error", e);
        }
    }

    private void dispatchTelemetry(String teleJson) {
        MainActivity act = MainActivity.getActiveInstance();
        if (act != null) {
            act.onTelemetryFrame(teleJson, getTripJson());
        }
    }

    private void refreshAvmOverlayState() {
        if (mCanBusClient == null) return;
        int avmState = mCanBusClient.getSystemAvmState();
        if (avmState < 0 || avmState == mLastAvmState) return;
        mLastAvmState = avmState;
        final boolean active = avmState != 0;
        mAvmActive = active;
        Log.i(TAG, "AVM overlay state changed: " + avmState + "; pausing 3D=" + active);
        MainActivity act = MainActivity.getActiveInstance();
        if (act != null) {
            act.applyAvmOverlayStateToWebView(active);
        }
    }

    private static String buildFastControlSig(CanBusClient.TelemetrySnapshot s) {
        return s.speed + "|" + s.gear + "|" + s.swcAngle + "|" + s.swcDirection
                + "|" + (s.lowBeam ? 1 : 0) + (s.highBeam ? 1 : 0) + (s.hazard ? 1 : 0)
                + (s.fogFront ? 1 : 0) + (s.posLight ? 1 : 0) + (s.dirL ? 1 : 0) + (s.dirR ? 1 : 0)
                + "|" + s.doorFL + s.doorFR + s.doorRL + s.doorRR + s.doorTrunk + s.doorHood;
    }

    private static void appendFastControlFields(JSONObject tele, CanBusClient.TelemetrySnapshot s) throws JSONException {
        tele.put("speed", s.speed);
        tele.put("canConnected", s.canConnected);
        JSONObject lights = new JSONObject();
        lights.put("lowBeam", s.lowBeam);
        lights.put("highBeam", s.highBeam);
        lights.put("hazard", s.hazard);
        lights.put("fogFront", s.fogFront);
        lights.put("posLight", s.posLight);
        lights.put("dirL", s.dirL);
        lights.put("dirR", s.dirR);
        tele.put("lights", lights);
        JSONObject doors = new JSONObject();
        doors.put("fl", s.doorFL);
        doors.put("fr", s.doorFR);
        doors.put("rl", s.doorRL);
        doors.put("rr", s.doorRR);
        doors.put("trunk", s.doorTrunk);
        doors.put("hood", s.doorHood);
        tele.put("doors", doors);
        tele.put("swcDirection", s.swcDirection);
        tele.put("swcAngle", s.swcAngle);
        tele.put("gear", s.gear);
    }

    private void buildSimulatedTelemetry(JSONObject tele) throws JSONException {
        tele.put("canConnected", false);
        tele.put("sunroof", "close");
        tele.put("sunroofPos", 0);
        tele.put("sunroofTilt", 0);
        JSONObject locks = new JSONObject();
        locks.put("speedLock", -1);
        locks.put("walkLock", -1);
        locks.put("offUnlock", -1);
        tele.put("locks", locks);
        if (mSpeedIncreasing) {
            mSimSpeed += 2;
            if (mSimSpeed >= 65) mSpeedIncreasing = false;
        } else {
            mSimSpeed -= 2;
            if (mSimSpeed <= 0) {
                mSimSpeed = 0;
                mSpeedIncreasing = true;
            }
        }
        tele.put("speed", mSimSpeed);
        tele.put("coolant", 90);
        tele.put("ambient", 24);
        float simInst = mSimSpeed > 0 ? (float) (5.2 + (mSimSpeed / 65.0) * 2.8 + Math.sin(System.currentTimeMillis() / 2500.0) * 0.9) : 0.8f;
        tele.put("instFuel", Math.round(simInst * 10.0) / 10.0);
        tele.put("avgFuel", 6.3);
        tele.put("fuelRemain", 17.1);
        tele.put("fuelCapacity", 55);
        tele.put("fuelPct", 31);
        tele.put("range", 290);
        tele.put("fuelShortage", false);

        JSONObject lights = new JSONObject();
        lights.put("lowBeam", false);
        lights.put("highBeam", false);
        lights.put("hazard", false);
        lights.put("fogFront", false);
        lights.put("posLight", false);
        lights.put("dirL", false);
        lights.put("dirR", false);
        tele.put("lights", lights);

        JSONObject doors = new JSONObject();
        doors.put("fl", 0); doors.put("fr", 0); doors.put("rl", 0); doors.put("rr", 0);
        doors.put("trunk", 0); doors.put("hood", 0);
        tele.put("doors", doors);

        tele.put("swcDirection", 0);
        tele.put("swcAngle", 0);
        tele.put("sportMode", false);

        JSONObject tpms = new JSONObject();
        JSONObject fl = new JSONObject(); fl.put("pressure", 2.3); fl.put("warn", false);
        JSONObject fr = new JSONObject(); fr.put("pressure", 2.3); fr.put("warn", false);
        JSONObject rl = new JSONObject(); rl.put("pressure", 2.3); rl.put("warn", false);
        JSONObject rr = new JSONObject(); rr.put("pressure", 2.3); rr.put("warn", false);
        tpms.put("fl", fl); tpms.put("fr", fr); tpms.put("rl", rl); tpms.put("rr", rr);
        tele.put("tpms", tpms);
    }

    private void backgroundFuelCheck() {
        long now = SystemClock.elapsedRealtime();
        if (now - mLastBackgroundFuelCheckMs < BACKGROUND_FUEL_CHECK_MS) return;
        mLastBackgroundFuelCheckMs = now;
        if (mCanBusClient == null) return;
        try {
            CanBusClient.TelemetrySnapshot snap = mCanBusClient.getTelemetrySnapshot(true);
            if (snap.canConnected && snap.fuelPctValid) checkFuelWarning(snap.fuelPercentage);
            CanBusClient.TelemetrySnapshot tyres = mCanBusClient.getTpmsSnapshot();
            if (tyres.canConnected && tyres.tpmsValid) checkTyreWarning(tyres);
        } catch (Exception e) {
            Log.e(TAG, "Background fuel/tyre check failed", e);
        }
    }

    private void checkFuelWarning(final float pct) {
        if (mFuelWarning == null) return;
        String settings = "";
        try {
            settings = mAppCtx.getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE).getString("user_settings", "");
        } catch (Exception ignored) {}
        final int level = mFuelWarning.onReading(pct, SystemClock.elapsedRealtime(), settings);
        if (level <= 0) return;
        final int shownPct = Math.max(0, Math.min(100, Math.round(pct)));
        final String lang = readSettingString(settings, "lang", "en");
        final boolean eastern = "eastern".equals(readSettingString(settings, "numFormat", "western"));
        final boolean urgent = mFuelWarning.isLowestLevel(level);
        final boolean voice = readSettingBoolean(settings, "fuelWarnVoice", true);
        Log.i(TAG, "Low fuel warning: tank " + shownPct + "% reached level " + level + "%");
        AppExecutors.get().postMain(new Runnable() {
            @Override
            public void run() {
                if (voice) speakFuelWarning(urgent, shownPct, lang, null);
                MainActivity act = MainActivity.getActiveInstance();
                if (act != null && MainActivity.isUiForeground() && act.hasWebView()) {
                    act.evalWebViewJs("if (typeof window.showFuelWarning === 'function') { window.showFuelWarning("
                            + level + ", " + shownPct + "); }");
                } else {
                    showFuelWarningOverOtherApps(urgent, shownPct, lang, eastern);
                }
            }
        });
    }

    private void checkTyreWarning(CanBusClient.TelemetrySnapshot snap) {
        if (mTyreWarning == null) return;
        String settings = "";
        try {
            settings = mAppCtx.getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE).getString("user_settings", "");
        } catch (Exception ignored) {}
        final boolean[] flags = { snap.tpmsFLWarn, snap.tpmsFRWarn, snap.tpmsRLWarn, snap.tpmsRRWarn };
        boolean enabled = readSettingBoolean(settings, "tyreWarnEnabled", true);
        final int mask = mTyreWarning.onReading(flags, snap.tpmsSystemWarn, enabled, SystemClock.elapsedRealtime());
        if (mask == 0) return;
        final String lang = readSettingString(settings, "lang", "en");
        final boolean voice = readSettingBoolean(settings, "tyreWarnVoice", true);
        Log.i(TAG, "Tyre pressure warning triggered (mask=" + mask + ")");
        final StringBuilder json = new StringBuilder("[");
        if ((mask & 0x0F) != 0) {
            for (int i = 0; i < TyreWarningMonitor.TYRES; i++) {
                if ((mask & (1 << i)) == 0) continue;
                if (json.length() > 1) json.append(',');
                json.append('"').append(TYRE_KEYS[i]).append('"');
            }
        } else {
            json.append("\"general\"");
        }
        json.append(']');
        AppExecutors.get().postMain(new Runnable() {
            @Override
            public void run() {
                if (voice) speakTyreWarning(mask, lang, null);
                MainActivity act = MainActivity.getActiveInstance();
                if (act != null && MainActivity.isUiForeground() && act.hasWebView()) {
                    act.evalWebViewJs("if (typeof window.showTyreWarning === 'function') { window.showTyreWarning("
                            + json + "); }");
                } else {
                    String[] t = tyreWarningTexts(mask, lang, false);
                    Runnable openTpmsAction = new Runnable() {
                        @Override
                        public void run() {
                            try {
                                Intent i = new Intent(mAppCtx, MainActivity.class);
                                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                                mAppCtx.startActivity(i);
                                AppExecutors.get().postMainDelayed(new Runnable() {
                                    @Override
                                    public void run() {
                                        MainActivity fg = MainActivity.getActiveInstance();
                                        if (fg != null) {
                                            fg.evalWebViewJs("if (typeof openTpmsModal === 'function') openTpmsModal();");
                                        }
                                    }
                                }, 350L);
                            } catch (Exception ignored) {}
                        }
                    };
                    SafetyOverlayView.SafetyAction tyreOkAction = new SafetyOverlayView.SafetyAction(t[2], new Runnable() {
                        @Override
                        public void run() {
                            dismissSafetyOverlay();
                        }
                    }, true);
                    SafetyOverlayView.SafetyAction tyreOpenAction = new SafetyOverlayView.SafetyAction(openTpmsScreenLabel(lang), openTpmsAction, false);
                    if (showSafetyAlertOverOtherApps(t[0], t[1], tyreOkAction, tyreOpenAction, null, FUEL_POPUP_AUTO_CLOSE_MS)) {
                        return;
                    }
                    showAlertOverOtherApps(t[0], t[1], t[2], openTpmsScreenLabel(lang), openTpmsAction, null, null);
                }
            }
        });
    }

    private void backgroundSpeedCheck() {
        if (mCanBusClient == null) return;
        long now = SystemClock.elapsedRealtime();
        if (now - mLastBackgroundSpeedCheckMs < 1000L) return;
        mLastBackgroundSpeedCheckMs = now;
        try {
            String settings = mAppCtx.getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE).getString("user_settings", "");
            if (!mSpeedAlert.isEnabled(settings)) return;
            int kmh = mCanBusClient.getSpeed();
            if (kmh >= 0) checkSpeedAlert(kmh);
        } catch (Exception e) {
            Log.e(TAG, "Background speed check failed", e);
        }
    }

    private void checkSpeedAlert(int kmh) {
        String settings = "";
        try {
            settings = mAppCtx.getSharedPreferences(PREF_HUB, Context.MODE_PRIVATE).getString("user_settings", "");
        } catch (Exception ignored) {}
        final SpeedAlertMonitor.AlertAction action = mSpeedAlert.evaluate(
                kmh, SystemClock.elapsedRealtime(), settings);
        if (!action.visualStateChanged && !action.playBeep && !action.speakVoice) return;

        final String lang = readSettingString(settings, "lang", "en");
        final boolean eastern = "eastern".equals(readSettingString(settings, "numFormat", "western"));
        AppExecutors.get().postMain(new Runnable() {
            @Override
            public void run() {
                if (action.playBeep) {
                    if (mFuelVoice == null) mFuelVoice = new FuelWarningVoice(mAppCtx);
                    mFuelVoice.playBeep();
                }
                if (action.speakVoice) {
                    Log.i(TAG, "Speed alert voice: over " + action.activeLimit + " km/h (road=" + action.isRoadLimit + ")");
                    playSpeedAlertSound(action.activeLimit, lang, true, null);
                }
                final boolean showSpeedVisual = action.visualStateChanged
                        || action.speakVoice
                        || (action.speakVoice && mSpeedAlertDismissed);
                if (showSpeedVisual) {
                    // A previous native overlay may have auto-dismissed without
                    // clearing the reference; drop the stale handle so the
                    // popup can be shown again (repeat every cooldown).
                    if (mSafetyOverlay != null && !mSafetyOverlay.isShowing()) {
                        mSafetyOverlay = null;
                    }
                    MainActivity act = MainActivity.getActiveInstance();
                    if (action.visualActive) {
                        if (mSafetyOverlay == null && act != null && MainActivity.isUiForeground() && act.hasWebView()) {
                            act.evalWebViewJs(
                                    "if (typeof window.showSpeedAlert === 'function') { window.showSpeedAlert("
                                            + action.activeLimit + ", " + action.isRoadLimit + "); }");
                        } else if (mSafetyOverlay == null) {
                            final String speedText = speedAlertText(action.activeLimit, lang, eastern, false);
                            final SafetyOverlayView.SafetyAction speedAction = new SafetyOverlayView.SafetyAction(
                                    speedOverlayOkLabel(lang),
                                    new Runnable() {
                                        @Override
                                        public void run() {
                                            dismissSafetyOverlay();
                                        }
                                    },
                                    true);
                            SafetyOverlayView overlay = null;
                            if (isOverlayPermissionGranted()) {
                                overlay = SafetyOverlayView.show(mAppCtx, speedAlertTitle(lang), speedText,
                                        speedAction, null, null, SPEED_POPUP_AUTO_CLOSE_MS);
                            }
                            if (overlay != null) {
                                mSafetyOverlay = overlay;
                                // Same lifecycle as the fuel/tyre overlay: clear the
                                // reference when it auto-dismisses or is tapped away,
                                // otherwise no popup would ever show again.
                                overlay.setOnAutoDismiss(new Runnable() {
                                    @Override
                                    public void run() {
                                        dismissSafetyOverlay();
                                    }
                                });
                                overlay.setOnUserDismiss(new Runnable() {
                                    @Override
                                    public void run() {
                                        dismissSafetyOverlay();
                                    }
                                });
                            } else {
                                try {
                                    Toast.makeText(mAppCtx, speedText, Toast.LENGTH_SHORT).show();
                                } catch (Exception ignored) {}
                            }
                        }
                    } else if (act != null && act.hasWebView()) {
                        act.evalWebViewJs(
                                "if (typeof window.hideSpeedAlert === 'function') { window.hideSpeedAlert(); }");
                    }
                    mSpeedAlertDismissed = false;
                }
            }
        });
    }

    private void speakFuelWarning(boolean urgent, int pct, String lang, FuelWarningVoice.ResultListener listener) {
        if (mFuelVoice == null) mFuelVoice = new FuelWarningVoice(mAppCtx);
        String[] t = fuelWarningTexts(urgent, pct, lang, false, true);
        mFuelVoice.speak(t[0] + ". " + t[1].replace('\n', ' '), lang, listener);
    }

    private void speakTyreWarning(int mask, String lang, FuelWarningVoice.ResultListener listener) {
        if (mFuelVoice == null) mFuelVoice = new FuelWarningVoice(mAppCtx);
        String[] t = tyreWarningTexts(mask, lang, true);
        mFuelVoice.speak(t[0] + ". " + t[1], lang, listener);
    }

    private void playSpeedAlertSound(int limit, String lang, boolean voice, FuelWarningVoice.ResultListener listener) {
        if (mFuelVoice == null) mFuelVoice = new FuelWarningVoice(mAppCtx);
        if (voice) {
            mFuelVoice.speak(speedAlertText(limit, lang, false, true) + ".", lang, listener);
        } else {
            mFuelVoice.chimeOnly();
        }
    }

    private void dismissSafetyOverlay() {
        mSpeedAlertDismissed = true;
        if (mSafetyOverlay != null) {
            mSafetyOverlay.dismiss();
            mSafetyOverlay = null;
        }
    }

    /** Called by the WebView bridge when the driver dismisses the speed popup. */
    public void dismissSpeedAlert() {
        mSpeedAlertDismissed = true;
        dismissSafetyOverlay();
    }

    private void dismissFuelWarningDialog() {
        try {
            if (mFuelWarningDialog != null && mFuelWarningDialog.isShowing()) mFuelWarningDialog.dismiss();
        } catch (Exception ignored) {}
        mFuelWarningDialog = null;
    }

    private boolean showSafetyAlertOverOtherApps(String title, String body,
                                                 SafetyOverlayView.SafetyAction ok,
                                                 SafetyOverlayView.SafetyAction extra,
                                                 SafetyOverlayView.SafetyAction third,
                                                 long durationMs) {
        dismissSafetyOverlay();
        dismissFuelWarningDialog();
        if (isOverlayPermissionGranted()) {
            SafetyOverlayView overlay = SafetyOverlayView.show(mAppCtx, title, body, ok, extra, third, durationMs);
            if (overlay != null) {
                mSafetyOverlay = overlay;
                overlay.setOnAutoDismiss(new Runnable() {
                    @Override
                    public void run() {
                        dismissSafetyOverlay();
                    }
                });
                overlay.setOnUserDismiss(new Runnable() {
                    @Override
                    public void run() {
                        dismissSafetyOverlay();
                    }
                });
                return true;
            }
        }
        return false;
    }

    private void showFuelWarningOverOtherApps(boolean urgent, int pct, final String lang, boolean eastern) {
        String[] t = fuelWarningTexts(urgent, pct, lang, eastern, false);
        Runnable findStation = urgent ? new Runnable() {
            @Override
            public void run() {
                openFuelStationSearch(mAppCtx, lang);
            }
        } : null;
        Runnable muteTrip = new Runnable() {
            @Override
            public void run() {
                muteFuelWarningForTrip();
            }
        };
        final boolean canFindStation = urgent && findStation != null;
        SafetyOverlayView.SafetyAction okAction = new SafetyOverlayView.SafetyAction(t[2], new Runnable() {
            @Override
            public void run() {
                dismissSafetyOverlay();
            }
        }, !canFindStation);
        SafetyOverlayView.SafetyAction findStationAction = canFindStation
                ? new SafetyOverlayView.SafetyAction(findStationLabel(lang), findStation, true) : null;
        SafetyOverlayView.SafetyAction muteTripAction = new SafetyOverlayView.SafetyAction(muteFuelTripLabel(lang), muteTrip, false);
        if (showSafetyAlertOverOtherApps(t[0], t[1], okAction, findStationAction, muteTripAction, FUEL_POPUP_AUTO_CLOSE_MS)) {
            return;
        }
        showAlertOverOtherApps(t[0], t[1], t[2], urgent ? findStationLabel(lang) : null, findStation,
                muteFuelTripLabel(lang), muteTrip);
    }

    private void showAlertOverOtherApps(String title, String body, String ok,
                                        String extraLabel, final Runnable extraAction,
                                        String thirdLabel, final Runnable thirdAction) {
        try {
            dismissFuelWarningDialog();
            @SuppressWarnings("deprecation")
            AlertDialog.Builder builder = new AlertDialog.Builder(mAppCtx, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                    .setTitle(title)
                    .setMessage(body)
                    .setPositiveButton(ok, null);
            if (extraLabel != null && extraAction != null) {
                builder.setNegativeButton(extraLabel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        extraAction.run();
                    }
                });
            }
            if (thirdLabel != null && thirdAction != null) {
                builder.setNeutralButton(thirdLabel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        thirdAction.run();
                    }
                });
            }
            AlertDialog dialog = builder.create();
            Window w = dialog.getWindow();
            if (w != null) {
                if (Build.VERSION.SDK_INT >= 26) {
                    w.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
                } else {
                    @SuppressWarnings("deprecation")
                    int phoneType = WindowManager.LayoutParams.TYPE_PHONE;
                    w.setType(phoneType);
                }
            }
            dialog.show();
            if (w != null) {
                DisplayMetrics dm = mAppCtx.getResources().getDisplayMetrics();
                w.setLayout((int) (dm.widthPixels * 0.65f), ViewGroup.LayoutParams.WRAP_CONTENT);
                w.getDecorView().setMinimumHeight((int) (dm.heightPixels * 0.25f));
            }
            mFuelWarningDialog = dialog;
            final Dialog shown = dialog;
            AppExecutors.get().postMainDelayed(new Runnable() {
                @Override
                public void run() {
                    if (mFuelWarningDialog == shown) dismissFuelWarningDialog();
                }
            }, FUEL_POPUP_AUTO_CLOSE_MS);
        } catch (Exception e) {
            Log.w(TAG, "Popup over other apps not allowed; showing a toast instead", e);
            try {
                Toast.makeText(mAppCtx, title + "\n" + body, Toast.LENGTH_LONG).show();
            } catch (Exception ignored) {}
        }
    }

    private static boolean readSettingBoolean(String json, String key, boolean fallback) {
        try {
            if (json != null && !json.isEmpty()) return new JSONObject(json).optBoolean(key, fallback);
        } catch (Exception ignored) {}
        return fallback;
    }

    private static String readSettingString(String json, String key, String fallback) {
        try {
            if (json != null && !json.isEmpty()) return new JSONObject(json).optString(key, fallback);
        } catch (Exception ignored) {}
        return fallback;
    }

    private static String digits(int value, boolean eastern) {
        String s = String.valueOf(value);
        if (!eastern) return s;
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) b.append(c >= '0' && c <= '9' ? (char) ('٠' + (c - '0')) : c);
        return b.toString();
    }

    private static String[] fuelWarningTexts(boolean urgent, int pct, String lang, boolean eastern, boolean forSpeech) {
        String p = digits(pct, eastern && !forSpeech);
        String pump = forSpeech ? "" : "⛽ ";
        if ("ar".equals(lang)) {
            return new String[] {
                    pump + "وقود منخفض",
                    "الوقود في الخزان " + p + (forSpeech ? " بالمئة" : "٪") + ".\n"
                            + (urgent ? "تزوّد بالوقود قريباً." : "خطط للتوقف في محطة وقود."),
                    "حسناً" };
        } else if ("ru".equals(lang)) {
            return new String[] {
                    pump + "Мало топлива",
                    "В баке " + p + (forSpeech ? " процентов" : "%") + ".\n"
                            + (urgent ? "Заправьтесь как можно скорее." : "Запланируйте заправку."),
                    "ОК" };
        }
        return new String[] {
                pump + "Low fuel",
                "Fuel tank is at " + p + (forSpeech ? " percent" : "%") + ".\n"
                        + (urgent ? "Refuel soon." : "Plan a stop at a petrol station."),
                "OK" };
    }

    private static String findStationLabel(String lang) {
        if ("ar".equals(lang)) return "ابحث عن محطة وقود";
        if ("ru".equals(lang)) return "Найти АЗС";
        return "Find a petrol station";
    }

    private static String muteFuelTripLabel(String lang) {
        if ("ar".equals(lang)) return "تذكير لاحقاً (كتم للرحلة)";
        if ("ru".equals(lang)) return "Отложить на поездку";
        return "Mute for trip";
    }

    private static String openTpmsScreenLabel(String lang) {
        if ("ar".equals(lang)) return "شاشة ضبط الإطارات";
        if ("ru".equals(lang)) return "Экран TPMS";
        return "TPMS Screen";
    }

    private static String[] tyreWarningTexts(int mask, String lang, boolean forSpeech) {
        String[] names;
        if ("ar".equals(lang)) {
            names = new String[] { "الأمامي الأيسر", "الأمامي الأيمن", "الخلفي الأيسر", "الخلفي الأيمن" };
        } else if ("ru".equals(lang)) {
            names = new String[] { "переднее левое", "переднее правое", "заднее левое", "заднее правое" };
        } else {
            names = new String[] { "front-left", "front-right", "rear-left", "rear-right" };
        }
        StringBuilder list = new StringBuilder();
        for (int i = 0; i < TyreWarningMonitor.TYRES; i++) {
            if ((mask & (1 << i)) == 0) continue;
            if (list.length() > 0) list.append("ar".equals(lang) ? "، " : ", ");
            list.append(names[i]);
        }
        boolean hasWheel = list.length() > 0;
        String sign = forSpeech ? "" : "⚠ ";
        String sep = forSpeech ? " " : "\n";
        if ("ar".equals(lang)) {
            String body = hasWheel
                    ? ("يوجد خلل في ضغط الإطار: " + list + "." + sep + "يرجى فحص الإطارات وإعادة الضبط.")
                    : ("تم رصد انخفاض في ضغط أحد الإطارات." + sep + "يرجى فحص جميع الإطارات وإعادة الضبط.");
            return new String[] { sign + "تحذير ضغط الإطارات", body, "حسناً" };
        } else if ("ru".equals(lang)) {
            String body = hasWheel
                    ? ("Проблема с шиной: " + list + "." + sep + "Проверьте шины и выполните сброс TPMS.")
                    : ("Обнаружено падение давления в шинах." + sep + "Проверьте все шины и выполните сброс TPMS.");
            return new String[] { sign + "Давление в шинах", body, "ОК" };
        }
        String body = hasWheel
                ? ("Abnormal tyre status: " + list + "." + sep + "Please check the tyres and reset TPMS.")
                : ("Low tyre pressure warning from vehicle." + sep + "Please check all tyres and reset TPMS.");
        return new String[] { sign + "Tyre Pressure Warning", body, "OK" };
    }

    private static String speedOverlayOkLabel(String lang) {
        if ("ar".equals(lang)) return "حسناً";
        if ("ru".equals(lang)) return "ОК";
        return "OK";
    }

    private static String speedAlertTitle(String lang) {
        if ("ar".equals(lang)) return "تنبيه السرعة";
        if ("ru".equals(lang)) return "Превышение скорости";
        return "Speed Alert";
    }

    private static String speedAlertText(int limit, String lang, boolean eastern, boolean forSpeech) {
        String n = digits(limit, eastern && !forSpeech);
        String sign = forSpeech ? "" : "⚠ ";
        if ("ar".equals(lang)) return sign + "السرعة فوق " + n + (forSpeech ? "" : " كم/س");
        if ("ru".equals(lang)) return sign + "Скорость выше " + n + (forSpeech ? "" : " км/ч");
        return sign + "Speed over " + n + (forSpeech ? "" : " km/h");
    }
}
