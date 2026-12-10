package com.dongfeng.shinecockpit;

import org.json.JSONObject;

/**
 * Decides when to show the visual speed alert, continuous beep, and spoken warning.
 *
 * Stages while speed stays above the active limit:
 *  - 0.0s (immediate): visual alert shown, then re-shown every cooldown
 *    interval while still over the limit (clears when speed <= limit).
 *  - 1.5s+: short beep repeats continuously (~every 900ms) without ducking music until speed <= limit.
 *  - 4.0s+: spoken warning with music ducking, throttled by the driver-chosen cooldown (default 60s).
 *
 * Supports two modes:
 *  - "fixed": uses the driver's chosen speed limit (40..200 km/h, default 120).
 *  - "adaptive": follows active Radarbot road speed limits when available, falling back to the fixed limit.
 */
final class SpeedAlertMonitor {

    static final int DEFAULT_LIMIT = 120;
    static final int MIN_LIMIT = 40;
    static final int MAX_LIMIT = 200;
    static final int DEFAULT_COOLDOWN_SEC = 60;
    static final int MIN_COOLDOWN_SEC = 15;
    static final int MAX_COOLDOWN_SEC = 300;

    private static final long BEEP_DELAY_MS = 1500L;
    private static final long BEEP_INTERVAL_MS = 900L;
    private static final long VOICE_DELAY_MS = 4000L;
    private static final long RADAR_LIMIT_TTL_MS = 25000L;

    static final class AlertAction {
        final boolean visualActive;
        final boolean visualStateChanged;
        final boolean playBeep;
        final boolean speakVoice;
        final int activeLimit;
        final boolean isRoadLimit;

        AlertAction(boolean visualActive, boolean visualStateChanged,
                    boolean playBeep, boolean speakVoice,
                    int activeLimit, boolean isRoadLimit) {
            this.visualActive = visualActive;
            this.visualStateChanged = visualStateChanged;
            this.playBeep = playBeep;
            this.speakVoice = speakVoice;
            this.activeLimit = activeLimit;
            this.isRoadLimit = isRoadLimit;
        }
    }

    private long mOverSinceMs = 0L;
    private long mLastBeepMs = 0L;
    private long mLastVoiceMs = 0L;
    private long mLastVisualShownMs = 0L;

    private boolean mLastVisualActive = false;
    private int mLastVisualLimit = 0;
    private boolean mLastVisualRoad = false;

    private int mRadarLimit = 0;
    private long mRadarExpiresMs = 0L;

    private String mCachedJson = null;
    private boolean mEnabled = false;
    private int mLimit = DEFAULT_LIMIT;
    private boolean mVoice = true;
    private String mMode = "fixed";
    private int mCooldownSec = DEFAULT_COOLDOWN_SEC;

    /** Called when Radarbot posts a road speed limit notification. */
    synchronized void onRadarSpeedLimit(int limitKmh, long nowMs) {
        if (limitKmh >= 30 && limitKmh <= MAX_LIMIT) {
            mRadarLimit = limitKmh;
            mRadarExpiresMs = nowMs + RADAR_LIMIT_TTL_MS;
        }
    }

    /**
     * Evaluates the current car speed and returns what visual/beep/voice actions should fire now.
     */
    synchronized AlertAction evaluate(int kmh, long nowMs, String settingsJson) {
        readSettings(settingsJson);
        boolean useRoad = "adaptive".equals(mMode) && mRadarLimit > 0 && nowMs <= mRadarExpiresMs;
        int activeLimit = useRoad ? mRadarLimit : mLimit;

        if (!mEnabled || kmh <= 0 || kmh <= activeLimit) {
            mOverSinceMs = 0L;
            mLastVisualShownMs = 0L;
            boolean changed = mLastVisualActive;
            mLastVisualActive = false;
            mLastVisualLimit = 0;
            mLastVisualRoad = false;
            return new AlertAction(false, changed, false, false, activeLimit, useRoad);
        }

        if (mOverSinceMs == 0L) {
            mOverSinceMs = nowMs;
        }
        long overDuration = nowMs - mOverSinceMs;

        long repeatMs = mCooldownSec * 1000L;
        boolean repeatDue = mLastVisualShownMs == 0L || nowMs - mLastVisualShownMs >= repeatMs;
        boolean visualChanged = !mLastVisualActive || mLastVisualLimit != activeLimit
                || mLastVisualRoad != useRoad || repeatDue;
        if (visualChanged) {
            mLastVisualShownMs = nowMs;
        }
        mLastVisualActive = true;
        mLastVisualLimit = activeLimit;
        mLastVisualRoad = useRoad;

        boolean playBeep = false;
        if (overDuration >= BEEP_DELAY_MS && (mLastBeepMs == 0L || nowMs - mLastBeepMs >= BEEP_INTERVAL_MS)) {
            mLastBeepMs = nowMs;
            playBeep = true;
        }

        boolean speakVoice = false;
        long cooldownMs = mCooldownSec * 1000L;
        if (mVoice && overDuration >= VOICE_DELAY_MS && (mLastVoiceMs == 0L || nowMs - mLastVoiceMs >= cooldownMs)) {
            mLastVoiceMs = nowMs;
            speakVoice = true;
        }

        return new AlertAction(true, visualChanged, playBeep, speakVoice, activeLimit, useRoad);
    }

    /** True when the alert is switched on (so the background check knows whether to read the speed). */
    synchronized boolean isEnabled(String settingsJson) {
        readSettings(settingsJson);
        return mEnabled;
    }

    private void readSettings(String json) {
        if (json == null) json = "";
        if (json.equals(mCachedJson)) return;
        mCachedJson = json;
        mEnabled = false;
        mLimit = DEFAULT_LIMIT;
        mVoice = true;
        mMode = "fixed";
        mCooldownSec = DEFAULT_COOLDOWN_SEC;
        if (json.isEmpty()) return;
        try {
            JSONObject s = new JSONObject(json);
            mEnabled = s.optBoolean("speedAlertEnabled", false);
            int limit = s.optInt("speedAlertLimit", DEFAULT_LIMIT);
            if (limit >= MIN_LIMIT && limit <= MAX_LIMIT) mLimit = limit;
            mVoice = s.optBoolean("speedAlertVoice", true);
            String mode = s.optString("speedAlertMode", "fixed");
            mMode = "adaptive".equalsIgnoreCase(mode) ? "adaptive" : "fixed";
            int cd = s.optInt("speedAlertCooldownSec", DEFAULT_COOLDOWN_SEC);
            if (cd >= MIN_COOLDOWN_SEC && cd <= MAX_COOLDOWN_SEC) mCooldownSec = cd;
        } catch (Exception ignored) {
            mEnabled = false;
        }
    }
}
