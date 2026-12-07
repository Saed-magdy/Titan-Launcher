package com.dongfeng.shinecockpit;

import android.content.SharedPreferences;

import org.json.JSONObject;

/**
 * Trip computer: two trips (A and B) that the driver can reset separately.
 *
 * Includes distance, driving time, fuel consumed, average consumption (after 5 km),
 * average speed, max speed, and optional automatic reset of Trip A after 2+ hours parked.
 */
final class TripComputer {

    private static final double REFUEL_LITRES = 3.0;
    private static final double FUEL_STEP_LITRES = 0.5;
    private static final long MAX_GAP_MS = 20000L;
    private static final int MIN_KM_FOR_AVERAGE = 5;
    private static final long AUTO_RESET_PARK_MS = 2L * 3600L * 1000L;

    private static final class Trip {
        int startOdoKm = -1;
        double fuelUsedL = 0;
        double lastFuelL = -1;
        long driveMs = 0;
        long startedAtWallMs = System.currentTimeMillis();
        int maxSpeedKmh = 0;
        long lastMovingWallMs = 0L;
    }

    private final SharedPreferences mPrefs;
    private final Trip[] mTrips = { new Trip(), new Trip() };
    private int mLastOdoKm = -1;
    private long mLastReadingMs = 0L;

    TripComputer(SharedPreferences prefs) {
        mPrefs = prefs;
        load(0, "trip_a");
        load(1, "trip_b");
    }

    /** Called with each reading from the car. Values that are not real readings are passed as invalid. */
    synchronized void onReading(boolean odoValid, int odoKm, boolean fuelValid, double fuelLitres,
                                int speedKmh, long nowMs, boolean autoResetTripA) {
        long gap = mLastReadingMs == 0L ? 0L : Math.min(MAX_GAP_MS, Math.max(0L, nowMs - mLastReadingMs));
        mLastReadingMs = nowMs;
        if (odoValid) mLastOdoKm = odoKm;

        long wallNow = System.currentTimeMillis();
        if (autoResetTripA && speedKmh > 0 && mTrips[0].lastMovingWallMs > 0L
                && (wallNow - mTrips[0].lastMovingWallMs) >= AUTO_RESET_PARK_MS) {
            reset(0);
        }

        for (Trip t : mTrips) {
            if (odoValid && t.startOdoKm < 0) t.startOdoKm = odoKm;
            if (fuelValid) {
                if (t.lastFuelL < 0) {
                    t.lastFuelL = fuelLitres;
                } else if (fuelLitres > t.lastFuelL + REFUEL_LITRES) {
                    t.lastFuelL = fuelLitres;
                } else if (fuelLitres <= t.lastFuelL - FUEL_STEP_LITRES) {
                    t.fuelUsedL += t.lastFuelL - fuelLitres;
                    t.lastFuelL = fuelLitres;
                }
            }
            if (speedKmh > 0) {
                t.driveMs += gap;
                t.lastMovingWallMs = wallNow;
                if (speedKmh > t.maxSpeedKmh) {
                    t.maxSpeedKmh = speedKmh;
                }
            }
        }
        save();
    }

    /** "Reset" button: index 0 = trip A, 1 = trip B. */
    synchronized void reset(int index) {
        if (index < 0 || index > 1) return;
        Trip old = mTrips[index];
        Trip t = new Trip();
        t.startOdoKm = mLastOdoKm;
        t.lastFuelL = old.lastFuelL;
        mTrips[index] = t;
        save();
    }

    /** {"a": {...}, "b": {...}} with km, minutes, fuelL, avg, avgSpeed, maxSpeed, and since. */
    synchronized String toJson() {
        JSONObject root = new JSONObject();
        try {
            root.put("a", tripJson(mTrips[0]));
            root.put("b", tripJson(mTrips[1]));
            root.put("live", mLastOdoKm >= 0);
        } catch (Exception ignored) {}
        return root.toString();
    }

    private JSONObject tripJson(Trip t) throws org.json.JSONException {
        int km = (t.startOdoKm >= 0 && mLastOdoKm >= t.startOdoKm) ? mLastOdoKm - t.startOdoKm : 0;
        JSONObject o = new JSONObject();
        o.put("km", km);
        o.put("minutes", t.driveMs / 60000L);
        o.put("fuelL", Math.round(t.fuelUsedL * 10.0) / 10.0);
        if (km >= MIN_KM_FOR_AVERAGE && t.fuelUsedL > 0) {
            o.put("avg", Math.round(t.fuelUsedL / km * 1000.0) / 10.0);
        } else {
            o.put("avg", JSONObject.NULL);
        }
        int avgSpeed = (t.driveMs >= 60_000L && km > 0)
                ? (int) Math.round((km * 3_600_000.0) / t.driveMs)
                : 0;
        o.put("avgSpeed", avgSpeed);
        o.put("maxSpeed", t.maxSpeedKmh);
        o.put("since", t.startedAtWallMs);
        return o;
    }

    private void load(int i, String key) {
        try {
            String s = mPrefs.getString(key, "");
            if (s == null || s.isEmpty()) return;
            JSONObject o = new JSONObject(s);
            Trip t = mTrips[i];
            t.startOdoKm = o.optInt("startOdoKm", -1);
            t.fuelUsedL = o.optDouble("fuelUsedL", 0);
            t.lastFuelL = o.optDouble("lastFuelL", -1);
            t.driveMs = o.optLong("driveMs", 0);
            t.startedAtWallMs = o.optLong("startedAt", System.currentTimeMillis());
            t.maxSpeedKmh = o.optInt("maxSpeedKmh", 0);
            t.lastMovingWallMs = o.optLong("lastMovingWallMs", 0L);
        } catch (Exception ignored) {}
    }

    private void save() {
        try {
            SharedPreferences.Editor e = mPrefs.edit();
            String[] keys = { "trip_a", "trip_b" };
            for (int i = 0; i < 2; i++) {
                Trip t = mTrips[i];
                JSONObject o = new JSONObject();
                o.put("startOdoKm", t.startOdoKm);
                o.put("fuelUsedL", t.fuelUsedL);
                o.put("lastFuelL", t.lastFuelL);
                o.put("driveMs", t.driveMs);
                o.put("startedAt", t.startedAtWallMs);
                o.put("maxSpeedKmh", t.maxSpeedKmh);
                o.put("lastMovingWallMs", t.lastMovingWallMs);
                e.putString(keys[i], o.toString());
            }
            e.apply();
        } catch (Exception ignored) {}
    }
}
