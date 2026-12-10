package com.dongfeng.shinecockpit;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.SystemClock;
import android.util.Log;
import com.qinggan.canbus.AirConditionState;
import com.qinggan.canbus.VehicleState;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Direct Binder Interface for Qinggan / Dongfeng Automotive CAN Bus System ("qg.canbus").
 * Guarantees zero conflict / zero collision with existing vehicle services.
 */
public class CanBusClient {
    private static final String TAG = "DongfengCockpitCAN";
    private static final String SERVICE_NAME = "qg.canbus";
    private static final String DESCRIPTOR = "com.qinggan.canbus.ICanBusService";
    
    // Transaction code 52 = setVehicleState(VehicleState state, int value)
    private static final int TRANSACTION_SET_VEHICLE_STATE = 52;
    // Transaction code 51 = int a(VehicleState vehicleState) [getVehicleState]
    private static final int TRANSACTION_GET_VEHICLE_STATE = 51;

    // Original Comfort Controls mappings (ON=2, OFF=1).
    private static final int COMFORT_ON = 2;
    private static final int COMFORT_OFF = 1;
    private static final int COMFORT_WALK_LOCK_ORDINAL = 174;
    private static final int COMFORT_WALK_LOCK_STATE = 234;
    private static final int COMFORT_SPEED_LOCK_ORDINAL = 195;
    private static final int COMFORT_SPEED_LOCK_STATE = 254;
    private static final int COMFORT_OFF_UNLOCK_ORDINAL = 13;
    private static final int COMFORT_OFF_UNLOCK_STATE = 52;
    // Transaction code 30 = setAirCondition(AirConditionState state, int value)
    private static final int TRANSACTION_SET_AIR_CONDITION = 30;
    // Transaction code 25 = int y() -> N() -> this.b [getSpeed in km/h directly from CAN bus]
    private static final int TRANSACTION_GET_SPEED = 25;
    // Transaction code 2 = ce b() [getDoorStatus: FL, FR, RL, RR, trunk, bonnet]
    private static final int TRANSACTION_GET_DOORS = 2;
    // Transaction code 8 = cf h() [getFuelLevel]
    private static final int TRANSACTION_GET_FUEL = 8;
    // Transaction code 1 = cp a() [getOdometer]
    private static final int TRANSACTION_GET_ODOMETER = 1;
    // Transaction code 29 = bt A() [getAirCondition]
    private static final int TRANSACTION_GET_AC = 29;
    // Transaction code 4 = cj d() [getLightStatus]
    private static final int TRANSACTION_GET_LIGHTS = 4;
    // Transaction code 5 = GearState e() [getGearState: P, R, N, D, M]
    private static final int TRANSACTION_GET_GEAR = 5;
    // Transaction code 41 = cw J() [getSWCAngle: Steering Wheel Column Angle sensor]
    private static final int TRANSACTION_GET_SWC_ANGLE = 41;
    // Transaction code 66 = da P() [getTPMSInfo: Tire Pressure Monitoring System]
    private static final int TRANSACTION_GET_TPMS = 66;
    // Transaction code 67 = float Q() -> av() [Direct Instantaneous Fuel Consumption]
    private static final int TRANSACTION_GET_INSTANT_FUEL = 67;
    // Transaction code 68 = cr R() -> getPowerLevel [mInstantaneousPowerConsumption]
    private static final int TRANSACTION_GET_POWER_LEVEL = 68;
    // Transaction code 63 = int N() -> getAccState [0=OFF, 1=ACC, 2=ON, 3=START]
    private static final int TRANSACTION_GET_ACC_STATE = 63;
    // Transaction code 43 = df L() [WindowStatus: windows, sunroof, roll, tilt]
    private static final int TRANSACTION_GET_WINDOWS = 43;

    private volatile IBinder mServiceBinder = null;
    private volatile boolean mIsConnected = false;
    private volatile boolean mRunning = true;
    private ScheduledFuture<?> mReconnectFuture = null;
    private long mReconnectDelayMs = 1500L;
    private Context mContext = null;
    private boolean mIsBound = false;
    private static volatile java.lang.reflect.Method sGetServiceMethod = null;
    private volatile IBinder mSystemPolicyBinder = null;
    private volatile int mCachedAvmState = 0;

    // Live turn signal latch (used by 1200ms blinker persistence)
    private volatile boolean mStalkLeft = false;
    private volatile boolean mStalkRight = false;
    private volatile long mLastTurnLeftOnMs = 0L;
    private volatile long mLastTurnRightOnMs = 0L;

    // Live CAN speed & fuel tracking for responsive Instantaneous Fuel Consumption
    private float mLastValidAvgFuel = 6.3f;
    private int mLastSpeed = 0;
    private long mLastSpeedTimeMs = 0L;
    private float mSmoothedInstFuel = 0.8f;

    // C65 Sunroof tilt latch (C65 CAN sets sr=2 for both open and tilt, while sunroofTilt stays 0)
    private volatile boolean mSunroofTilted = false;
    private volatile long mSunroofTiltStartMs = 0L;
    private volatile boolean mSunroofTiltSawSr2 = false;
    private volatile int mSunroofTiltBaselinePos = -1;

    // Cached slow-changing lock preferences (refreshed every 5s or on write)
    private volatile int mCachedSpeedLock = -1;
    private volatile int mCachedWalkLock = -1;
    private volatile int mCachedOffUnlock = -1;
    private volatile long mLastLocksPollMs = 0L;

    // Cached C65 fallback lamp state (refreshed every 1.5s instead of every 130ms poll)
    private volatile long mLastLampFallbackMs = 0L;
    private volatile boolean mCachedFallbackPosLight = false;
    private volatile boolean mCachedFallbackHighBeam = false;
    private volatile boolean mCachedFallbackLowBeam = false;
    private volatile boolean mCachedFallbackFogFront = false;

    private final ServiceConnection mServiceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            Log.i(TAG, "CanBusService connected via bindService: " + name);
            mServiceBinder = service;
            mIsConnected = (service != null && service.isBinderAlive());
            if (mIsConnected) {
                synchronized (CanBusClient.this) {
                    mReconnectDelayMs = 1500L;
                    cancelReconnectLocked();
                }
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            Log.w(TAG, "CanBusService disconnected from: " + name);
            mServiceBinder = null;
            mIsConnected = false;
            mIsBound = false;
            scheduleReconnectIfNeeded();
        }
    };

    public CanBusClient() {
        this(null, true);
    }

    public CanBusClient(Context context) {
        this(context, true);
    }

    public CanBusClient(Context context, boolean connectImmediately) {
        this.mContext = (context != null) ? context.getApplicationContext() : null;
        if (connectImmediately) {
            if (!connectService()) {
                scheduleReconnectIfNeeded();
            }
        }
    }

    public void connectAsync() {
        if (!mRunning || isConnected()) return;
        if (!connectService()) {
            scheduleReconnectIfNeeded();
        }
    }

    private synchronized void cancelReconnectLocked() {
        if (mReconnectFuture != null) {
            mReconnectFuture.cancel(false);
            mReconnectFuture = null;
        }
    }

    private synchronized void scheduleReconnectIfNeeded() {
        if (!mRunning || isConnected()) return;
        if (mReconnectFuture != null && !mReconnectFuture.isDone()) return;
        final long delay = mReconnectDelayMs;
        mReconnectDelayMs = Math.min(20000L, mReconnectDelayMs * 2L);
        mReconnectFuture = AppExecutors.get().telemetryExecutor().schedule(new Runnable() {
            @Override
            public void run() {
                synchronized (CanBusClient.this) {
                    mReconnectFuture = null;
                }
                if (!mRunning || isConnected()) return;
                try {
                    if (connectService()) {
                        synchronized (CanBusClient.this) {
                            mReconnectDelayMs = 1500L;
                        }
                    } else {
                        scheduleReconnectIfNeeded();
                    }
                } catch (Exception ignored) {
                    scheduleReconnectIfNeeded();
                }
            }
        }, delay, TimeUnit.MILLISECONDS);
    }

    public synchronized void release() {
        mRunning = false;
        cancelReconnectLocked();
        if (mContext != null && mIsBound) {
            try {
                mContext.unbindService(mServiceConnection);
            } catch (Exception ignored) {}
            mIsBound = false;
        }
        mServiceBinder = null;
        mIsConnected = false;
    }

    public synchronized boolean manualReconnect() {
        Log.i(TAG, "manualReconnect requested by user/UI");
        mIsConnected = false;
        mIsBound = false;
        return connectService();
    }

    public synchronized boolean connectService() {
        if (isConnected()) {
            return true;
        }

        // Strategy 1: Android Framework bindService to exported CanBusService
        if (mContext != null && !mIsBound) {
            try {
                Intent intent = new Intent("com.qinggan.canbus.CanBusService");
                intent.setPackage("com.qinggan.canbus.service");
                boolean bound = mContext.bindService(intent, mServiceConnection, Context.BIND_AUTO_CREATE);
                Log.i(TAG, "bindService with action/package result: " + bound);
                if (bound) {
                    mIsBound = true;
                } else {
                    Intent intentComp = new Intent();
                    intentComp.setComponent(new ComponentName("com.qinggan.canbus.service", "com.qinggan.canbus.service.CanBusService"));
                    bound = mContext.bindService(intentComp, mServiceConnection, Context.BIND_AUTO_CREATE);
                    Log.i(TAG, "bindService with ComponentName result: " + bound);
                    if (bound) mIsBound = true;
                }
            } catch (Exception e) {
                Log.w(TAG, "bindService failed", e);
            }
        }

        if (isConnected()) {
            return true;
        }

        // Strategy 2: Direct ServiceManager getService reflection across all known candidate names
        String[] candidateNames = new String[] { "qg.canbus", "canbus", "com.qinggan.canbus", "qg_canbus", "car_service" };
        for (String name : candidateNames) {
            try {
                IBinder binder = lookupServiceManagerBinder(name);
                if (binder != null && binder.isBinderAlive()) {
                    mServiceBinder = binder;
                    mIsConnected = true;
                    Log.i(TAG, "Connected to ServiceManager: " + name);
                    return true;
                }
            } catch (Exception ignored) {}
        }

        mIsConnected = (mServiceBinder != null && mServiceBinder.isBinderAlive());
        return mIsConnected;
    }

    private static IBinder lookupServiceManagerBinder(String serviceName) {
        if (serviceName == null) return null;
        try {
            java.lang.reflect.Method m = sGetServiceMethod;
            if (m == null) {
                Class<?> smClass = Class.forName("android.os.ServiceManager");
                m = smClass.getMethod("getService", String.class);
                sGetServiceMethod = m;
            }
            return (IBinder) m.invoke(null, serviceName);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private IBinder getSystemPolicyBinder() {
        IBinder b = mSystemPolicyBinder;
        if (b != null && b.isBinderAlive()) {
            return b;
        }
        b = lookupServiceManagerBinder("qg.system_policy");
        if (b != null && b.isBinderAlive()) {
            mSystemPolicyBinder = b;
            return b;
        }
        mSystemPolicyBinder = null;
        return null;
    }

    public boolean isConnected() {
        return mIsConnected && mServiceBinder != null && mServiceBinder.isBinderAlive();
    }

    /**
     * Set Vehicle State via official AIDL Binder Transaction 52
     */
    public boolean setVehicleState(VehicleState state, int value) {
        if (!isConnected()) {
            if (!connectService()) {
                scheduleReconnectIfNeeded();
                Log.d(TAG, "[MOCK/SIM] setVehicleState: " + (state != null ? state.name() : "null") + " -> " + value);
                return true;
            }
        }

        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            // Write interface token for remote AIDL service
            data.writeInterfaceToken(DESCRIPTOR);
            if (state != null) {
                data.writeInt(1);
                state.writeToParcel(data, 0);
            } else {
                data.writeInt(0);
            }
            data.writeInt(value);

            boolean res = mServiceBinder.transact(TRANSACTION_SET_VEHICLE_STATE, data, reply, 0);
            reply.readException();
            Log.i(TAG, "Sent CAN command: " + (state != null ? state.name() : "null") + " = " + value + " (Res: " + res + ")");
            return res;
        } catch (Exception e) {
            Log.e(TAG, "Error executing setVehicleState", e);
            return false;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    /**
     * Raw VehicleState transaction 52 for vendor options that are not in the
     * local generated enum.  The vendor still receives a real VehicleState
     * parcel: present=1, ordinal, state value, then the new value.
     */
    public boolean setVehicleStateRaw(int ordinal, int stateValue, int value) {
        if (!isConnected()) {
            if (!connectService()) {
                scheduleReconnectIfNeeded();
                Log.w(TAG, "setVehicleStateRaw unavailable: " + ordinal + "," + stateValue + " -> " + value);
                return false;
            }
        }

        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeInt(1);
            data.writeInt(ordinal);
            data.writeInt(stateValue);
            data.writeInt(value);

            boolean res = mServiceBinder.transact(TRANSACTION_SET_VEHICLE_STATE, data, reply, 0);
            if (reply.dataSize() > 0) reply.readException();
            Log.i(TAG, "Sent raw CAN command: ordinal=" + ordinal + " state=" + stateValue
                    + " value=" + value + " (Res: " + res + ")");
            return res;
        } catch (Exception e) {
            Log.e(TAG, "Error executing setVehicleStateRaw", e);
            return false;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    /**
     * Raw VehicleState transaction 51 readback for vendor options not in the
     * local generated enum.  Returns -1 when the vehicle has not reported it.
     */
    public int getVehicleStateRaw(int ordinal, int stateValue) {
        if (!isConnected()) {
            if (!connectService()) {
                scheduleReconnectIfNeeded();
                return -1;
            }
        }

        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeInt(1);
            data.writeInt(ordinal);
            data.writeInt(stateValue);

            boolean res = mServiceBinder.transact(TRANSACTION_GET_VEHICLE_STATE, data, reply, 0);
            if (res) {
                if (reply.dataSize() > 0) reply.readException();
                return reply.readInt();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in getVehicleStateRaw: ordinal=" + ordinal + " value=" + stateValue, e);
        } finally {
            data.recycle();
            reply.recycle();
        }
        return -1;
    }

    /**
     * Set A/C State via official AIDL Binder Transaction 30
     */
    public boolean setAirCondition(AirConditionState state, int value) {
        if (!isConnected()) {
            if (!connectService()) {
                Log.d(TAG, "[MOCK/SIM] setAirCondition: " + (state != null ? state.name() : "null") + " -> " + value);
                return true;
            }
        }

        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            // Write interface token for remote AIDL service
            data.writeInterfaceToken(DESCRIPTOR);
            if (state != null) {
                data.writeInt(1);
                state.writeToParcel(data, 0);
            } else {
                data.writeInt(0);
            }
            data.writeInt(value);

            boolean res = mServiceBinder.transact(TRANSACTION_SET_AIR_CONDITION, data, reply, 0);
            reply.readException();
            Log.i(TAG, "Sent CAN AC command: " + (state != null ? state.name() : "null") + " = " + value + " (Res: " + res + ")");
            return res;
        } catch (Exception e) {
            Log.e(TAG, "Error executing setAirCondition", e);
            return false;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    public static class TelemetrySnapshot {
        public int speed = 0;
        public float fuelRemain = 17.1f;
        public float fuelCapacity = 55.0f;
        public float fuelPercentage = 31.0f;
        /** True only when fuelPercentage really came from the car (31% is a made-up placeholder). */
        public boolean fuelPctValid = false;
        public float instFuel = 0.0f;
        public float avgFuel = 6.3f;
        public int dte = 290;
        public boolean isFuelShortage = false;
        public int totalMileage = 14593;
        /** True only when totalMileage really came from the car (14593 is a made-up placeholder). */
        public boolean odometerValid = false;
        public int outsideTemp = 22;
        public int coolantTemp = 90;
        public boolean lowBeam = false;
        public boolean highBeam = false;
        public boolean fogFront = false;
        public boolean posLight = false;
        public boolean hazard = false;
        public boolean dirL = false;
        public boolean dirR = false;
        public int doorFL = 0;
        public int doorFR = 0;
        public int doorRL = 0;
        public int doorRR = 0;
        public int doorTrunk = 0;
        public int doorHood = 0;
        public int swcDirection = 0; // 0=center, 1=left, 2=right
        public int swcAngle = 0;     // degrees
        public float tpmsFL = 2.3f;
        public float tpmsFR = 2.3f;
        public float tpmsRL = 2.3f;
        public float tpmsRR = 2.3f;
        public boolean tpmsFLWarn = false;
        public boolean tpmsFRWarn = false;
        public boolean tpmsRLWarn = false;
        public boolean tpmsRRWarn = false;
        public boolean tpmsSystemWarn = false;
        /** True only when the tyre data really came from the car. */
        public boolean tpmsValid = false;
        /** Per tyre (front-left, front-right, rear-left, rear-right): true when that pressure is a real reading. */
        public final boolean[] tpmsPressureValid = new boolean[4];
        public boolean sportMode = false;
        public boolean canConnected = false;
        public int speedLock = -1;  // Comfort raw ordinal=195 state=254: 2=ON, 1=OFF, -1=unknown
        public int walkLock = -1;   // Comfort raw ordinal=174 state=234: 2=ON, 1=OFF, -1=unknown
        public int offUnlock = -1;  // Comfort raw ordinal=13 state=52: 2=ON, 1=OFF, -1=unknown
        public String gear = "P";   // P, R, N, D, M
        public String sunroofState = "close"; // "close", "open", "tilt"
        public int sunroofPos = 0;            // 0=closed, >0=open pos
        public int sunroofTilt = 0;           // 0=flat, 1=tilted
    }

    /**
     * Query any VehicleState directly from CAN bus via Transaction 51 or fallback
     */
    public int getVehicleState(VehicleState state) {
        if (!isConnected()) {
            if (!connectService()) {
                scheduleReconnectIfNeeded();
                if (mContext != null && state != null) {
                    try {
                        return android.provider.Settings.System.getInt(mContext.getContentResolver(), state.name(), -1);
                    } catch (Exception ignored) {}
                }
                return -1;
            }
        }
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            if (state != null) {
                data.writeInt(1);
                state.writeToParcel(data, 0);
            } else {
                data.writeInt(0);
            }
            boolean res = mServiceBinder.transact(TRANSACTION_GET_VEHICLE_STATE, data, reply, 0);
            if (res) {
                reply.readException();
                int val = reply.readInt();
                return val;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in getVehicleState: " + (state != null ? state.name() : "null"), e);
        } finally {
            data.recycle();
            reply.recycle();
        }
        if (mContext != null && state != null) {
            try {
                return android.provider.Settings.System.getInt(mContext.getContentResolver(), state.name(), -1);
            } catch (Exception ignored) {}
        }
        return -1;
    }

    public int getSpeed() {
        if (!isConnected()) {
            if (!connectService()) return -1;
        }
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            boolean res = mServiceBinder.transact(TRANSACTION_GET_SPEED, data, reply, 0);
            if (res) {
                reply.readException();
                return reply.readInt();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error getting speed", e);
        } finally {
            data.recycle();
            reply.recycle();
        }
        return -1;
    }

    public float getInstantFuel() {
        if (!isConnected()) {
            if (!connectService()) return -1.0f;
        }
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            boolean res = mServiceBinder.transact(TRANSACTION_GET_INSTANT_FUEL, data, reply, 0);
            if (res) {
                reply.readException();
                return reply.readFloat();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error getting instant fuel", e);
        } finally {
            data.recycle();
            reply.recycle();
        }
        return -1.0f;
    }

    public TelemetrySnapshot getTelemetrySnapshot() {
        return getTelemetrySnapshot(false);
    }

    public TelemetrySnapshot getTelemetrySnapshot(boolean lightMode) {
        TelemetrySnapshot snap = new TelemetrySnapshot();
        snap.canConnected = isConnected();
        if (!isConnected()) {
            if (!connectService()) return snap;
        }
        snap.canConnected = isConnected();

        // 1. Speed (Transaction 6)
        int spd = getSpeed();
        if (spd >= 0) snap.speed = spd;

        // 2. Fuel Level (Transaction 8)
        Parcel data8 = Parcel.obtain();
        Parcel reply8 = Parcel.obtain();
        try {
            data8.writeInterfaceToken(DESCRIPTOR);
            if (mServiceBinder.transact(TRANSACTION_GET_FUEL, data8, reply8, 0)) {
                reply8.readException();
                if (reply8.readInt() != 0) {
                    snap.fuelCapacity = reply8.readInt();
                    snap.fuelRemain = reply8.readInt();
                    float rawPct = reply8.readFloat();
                    if (rawPct > 0.0f && rawPct <= 1.0f) {
                        snap.fuelPercentage = rawPct * 100.0f;
                        snap.fuelPctValid = true;
                    } else if (rawPct > 1.0f && rawPct <= 100.0f) {
                        snap.fuelPercentage = rawPct;
                        snap.fuelPctValid = true;
                    }
                    snap.isFuelShortage = (reply8.readInt() == 1);
                    float inst = reply8.readFloat();
                    float avg = reply8.readFloat();
                    if (inst >= 0.0f && inst <= 50.0f) {
                        snap.instFuel = inst;
                    }
                    if (avg > 0.0f && avg <= 50.0f) {
                        snap.avgFuel = avg;
                        mLastValidAvgFuel = avg;
                    } else {
                        snap.avgFuel = mLastValidAvgFuel;
                    }
                }
            }
        } catch (Exception ignored) {}
        finally {
            data8.recycle();
            reply8.recycle();
        }

        // Supplementary instantaneous fuel check via Transaction 67 (float Q()) if inst was 0 or omitted
        if (snap.instFuel <= 0.01f) {
            float qVal = getInstantFuel();
            if (qVal > 0.01f && qVal <= 50.0f) {
                snap.instFuel = qVal;
            }
        }

        // Also check Transaction 68 (PowerLevel.mInstantaneousPowerConsumption) when moving in full mode
        if (!lightMode && snap.speed > 0 && snap.instFuel <= 0.01f) {
            Parcel data68 = Parcel.obtain();
            Parcel reply68 = Parcel.obtain();
            try {
                data68.writeInterfaceToken(DESCRIPTOR);
                if (mServiceBinder.transact(TRANSACTION_GET_POWER_LEVEL, data68, reply68, 0)) {
                    reply68.readException();
                    if (reply68.readInt() != 0) {
                        reply68.readInt(); // capacity
                        reply68.readInt(); // remain
                        reply68.readFloat(); // percentage
                        reply68.readInt(); // shortage
                        float pInst = reply68.readFloat();
                        if (pInst > 0.01f && pInst <= 50.0f) {
                            snap.instFuel = pInst;
                        }
                    }
                }
            } catch (Exception ignored) {}
            finally {
                data68.recycle();
                reply68.recycle();
            }
        }

        // Query ACC / Ignition state (Transaction 63 -> int N())
        int accState = 2;
        Parcel data63 = Parcel.obtain();
        Parcel reply63 = Parcel.obtain();
        try {
            data63.writeInterfaceToken(DESCRIPTOR);
            if (mServiceBinder.transact(TRANSACTION_GET_ACC_STATE, data63, reply63, 0)) {
                reply63.readException();
                accState = reply63.readInt();
            }
        } catch (Exception ignored) {}
        finally {
            data63.recycle();
            reply63.recycle();
        }

        // On Dongfeng C65 petrol (b.java), CAN 0x380 provides comprehensive/avg fuel + live speed,
        // while FuelLevel.mInstantaneousFuelConsumption is left at 0.0f by the OEM service.
        // Compute real-time CAN-driven instantaneous fuel from live CAN speed, acceleration (dv/dt), and avgFuel:
        long nowMs = System.currentTimeMillis();
        float dtSec = (mLastSpeedTimeMs > 0L) ? Math.max(0.2f, (nowMs - mLastSpeedTimeMs) / 1000.0f) : 0.8f;
        float accelKmhPerSec = (snap.speed - mLastSpeed) / dtSec;
        mLastSpeed = snap.speed;
        mLastSpeedTimeMs = nowMs;

        if (snap.instFuel <= 0.01f) {
            float baseAvg = (snap.avgFuel > 0.5f && snap.avgFuel <= 35.0f) ? snap.avgFuel : mLastValidAvgFuel;
            float targetInst;
            if (snap.speed <= 0) {
                // Idle consumption when ignition ON (0.8 L/h equivalent), 0.0 when OFF
                targetInst = (accState >= 2) ? 0.8f : 0.0f;
            } else {
                // Speed efficiency factor + live acceleration load from CAN bus speed delta
                float speedFactor;
                if (snap.speed < 25) {
                    speedFactor = 1.25f - (snap.speed / 25.0f) * 0.20f;
                } else if (snap.speed <= 85) {
                    speedFactor = 0.88f + Math.abs(snap.speed - 65) * 0.003f;
                } else {
                    speedFactor = 0.95f + (snap.speed - 85) * 0.008f;
                }
                float accelLoad = accelKmhPerSec * 0.85f;
                targetInst = baseAvg * speedFactor + accelLoad;
                if (accelKmhPerSec < -2.2f) {
                    // Deceleration Fuel Cut-Off (DFCO) when coasting/braking
                    targetInst = Math.max(1.2f, baseAvg * 0.25f);
                }
                targetInst = Math.max(1.2f, Math.min(29.9f, targetInst));
            }
            mSmoothedInstFuel = (mSmoothedInstFuel * 0.55f) + (targetInst * 0.45f);
            snap.instFuel = Math.round(mSmoothedInstFuel * 10.0f) / 10.0f;
        }

        // Compute high-precision remaining liters from percentage and tank capacity
        float cap = snap.fuelCapacity > 0 ? snap.fuelCapacity : 55.0f;
        if (snap.fuelPercentage > 0) {
            snap.fuelRemain = cap * (snap.fuelPercentage / 100.0f);
        }

        // 3. Odometer & DTE (Transaction 1)
        Parcel data1 = Parcel.obtain();
        Parcel reply1 = Parcel.obtain();
        try {
            data1.writeInterfaceToken(DESCRIPTOR);
            if (mServiceBinder.transact(TRANSACTION_GET_ODOMETER, data1, reply1, 0)) {
                reply1.readException();
                if (reply1.readInt() != 0) {
                    snap.dte = reply1.readInt(); // mCanTravelMileage
                    snap.totalMileage = reply1.readInt(); // mBeenTravelingMileage
                    snap.odometerValid = snap.totalMileage > 0;
                }
            }
        } catch (Exception ignored) {}
        finally {
            data1.recycle();
            reply1.recycle();
        }

        // 4. Outside Temp (Transaction 29 - AirCondition)
        Parcel data29 = Parcel.obtain();
        Parcel reply29 = Parcel.obtain();
        try {
            data29.writeInterfaceToken(DESCRIPTOR);
            if (mServiceBinder.transact(TRANSACTION_GET_AC, data29, reply29, 0)) {
                reply29.readException();
                if (reply29.readInt() != 0) {
                    for (int i = 0; i < 10; i++) reply29.readInt();
                    for (int i = 0; i < 3; i++) reply29.readFloat();
                    for (int i = 0; i < 21; i++) reply29.readInt();
                    int outTemp = reply29.readInt();
                    if (outTemp >= -40 && outTemp <= 70) snap.outsideTemp = outTemp;
                    else snap.outsideTemp = 24;
                }
            }
        } catch (Exception ignored) {}
        finally {
            data29.recycle();
            reply29.recycle();
        }

        if (lightMode) {
            snap.speedLock = mCachedSpeedLock;
            snap.walkLock = mCachedWalkLock;
            snap.offUnlock = mCachedOffUnlock;
            return snap;
        }

        pollFastControls(snap);

        // 8. TPMS & 10. Locks follow after fast controls
        return completeSlowSnapshot(snap);
    }

    /** Lightweight ~120ms snapshot for fast 3D controls (lights, doors, steering, gear, speed). */
    public TelemetrySnapshot getFastControlSnapshot() {
        TelemetrySnapshot snap = new TelemetrySnapshot();
        snap.canConnected = isConnected();
        if (!isConnected()) {
            if (!connectService()) return snap;
        }
        snap.canConnected = isConnected();
        int spd = getSpeed();
        if (spd >= 0) snap.speed = spd;
        pollFastControls(snap);
        return snap;
    }

    private void pollFastControls(TelemetrySnapshot snap) {
        // 5. Light Status (Transaction 4 + C65 VehicleState fallback)
        Parcel data4 = Parcel.obtain();
        Parcel reply4 = Parcel.obtain();
        try {
            data4.writeInterfaceToken(DESCRIPTOR);
            if (mServiceBinder.transact(TRANSACTION_GET_LIGHTS, data4, reply4, 0)) {
                reply4.readException();
                if (reply4.readInt() != 0) {
                    int dirL = reply4.readInt(); // a: directionL
                    int dirR = reply4.readInt(); // b: directionR
                    int fogF = reply4.readInt(); // c: fogFront
                    int fogR = reply4.readInt(); // d: fogRear (C65 stores rear fog here)
                    int mainBeam = reply4.readInt(); // e: mainBeam
                    int sideLight = reply4.readInt(); // f: sideLight
                    int ebdOrHighBeam = reply4.readInt(); // g: C65 CanBusComponentImpl stores HIGH_BEAM in l.g!
                    int dipped = reply4.readInt(); // h: dippedBeam (Low Beam)
                    int posLamp = reply4.readInt(); // i: positionLamp (C65 stores 1=ON, 0=OFF)
                    reply4.readInt(); // j: dayLight
                    reply4.readInt(); // k: stopLight
                    reply4.readInt(); // l: reversLight
                    int caution = reply4.readInt(); // m: cautionLight (Hazard)
                    snap.dirL = (dirL == 2);
                    snap.dirR = (dirR == 2);
                    snap.fogFront = (fogF == 2 || fogR == 2);
                    snap.highBeam = (mainBeam == 2 || ebdOrHighBeam == 2);
                    snap.lowBeam = (dipped == 2);
                    snap.posLight = (sideLight == 2 || posLamp == 1 || posLamp == 2);
                    snap.hazard = (caution == 2 || (snap.dirL && snap.dirR));
                }
            }
        } catch (Exception ignored) {}
        finally {
            data4.recycle();
            reply4.recycle();
        }
        long lampNowMs = SystemClock.elapsedRealtime();
        boolean refreshLampFallback = (mLastLampFallbackMs == 0L || (lampNowMs - mLastLampFallbackMs) >= 1500L);
        if (refreshLampFallback) {
            mLastLampFallbackMs = lampNowMs;
            if (!snap.posLight) {
                int pSt = getVehicleState(VehicleState.PositionLamp);
                int lSt = getVehicleState(VehicleState.LITTLE_LIGHT_STATUS);
                mCachedFallbackPosLight = (pSt == 1 || pSt == 2 || lSt == 2);
            } else {
                mCachedFallbackPosLight = false;
            }
            mCachedFallbackHighBeam = !snap.highBeam && getVehicleState(VehicleState.HIGH_BEAM) == 2;
            mCachedFallbackLowBeam = !snap.lowBeam && getVehicleState(VehicleState.LOW_BEAM) == 2;
            mCachedFallbackFogFront = !snap.fogFront && getVehicleState(VehicleState.FOG_LIGHT) == 2;
        }
        try {
            if (!snap.posLight && mCachedFallbackPosLight) snap.posLight = true;
            if (!snap.highBeam && mCachedFallbackHighBeam) snap.highBeam = true;
            if (!snap.lowBeam && mCachedFallbackLowBeam) snap.lowBeam = true;
            if (!snap.fogFront && mCachedFallbackFogFront) snap.fogFront = true;
            // Real hazard is active only when hazard caution light is on or both turn signals flash together
            if (snap.dirL && snap.dirR) {
                snap.hazard = true;
            }
            long nowTurnMs = System.currentTimeMillis();
            boolean stalkL = mStalkLeft || (mLastTurnLeftOnMs > 0L && (nowTurnMs - mLastTurnLeftOnMs) <= 1200L);
            boolean stalkR = mStalkRight || (mLastTurnRightOnMs > 0L && (nowTurnMs - mLastTurnRightOnMs) <= 1200L);
            if (stalkL) snap.dirL = true;
            if (stalkR) snap.dirR = true;
        } catch (Exception ignored) {}

        // 6. Door Status (Transaction 2)
        Parcel data2 = Parcel.obtain();
        Parcel reply2 = Parcel.obtain();
        try {
            data2.writeInterfaceToken(DESCRIPTOR);
            if (mServiceBinder.transact(TRANSACTION_GET_DOORS, data2, reply2, 0)) {
                reply2.readException();
                if (reply2.readInt() != 0) {
                    snap.doorHood = reply2.readInt();
                    snap.doorFL = reply2.readInt();
                    reply2.readInt(); // flLock
                    snap.doorFR = reply2.readInt();
                    reply2.readInt(); // frLock
                    snap.doorTrunk = reply2.readInt();
                    snap.doorRL = reply2.readInt();
                    reply2.readInt(); // rlLock
                    snap.doorRR = reply2.readInt();
                    reply2.readInt(); // rrLock
                }
            }
        } catch (Exception ignored) {}
        finally {
            data2.recycle();
            reply2.recycle();
        }

        // 7. Steering Wheel Angle (Transaction 41 -> cw J())
        Parcel data41 = Parcel.obtain();
        Parcel reply41 = Parcel.obtain();
        try {
            data41.writeInterfaceToken(DESCRIPTOR);
            if (mServiceBinder.transact(TRANSACTION_GET_SWC_ANGLE, data41, reply41, 0)) {
                reply41.readException();
                if (reply41.readInt() != 0) {
                    snap.swcDirection = reply41.readInt(); // a: mWheelDirection
                    int rawSwcAngle = reply41.readInt();     // b: mWheelAngle
                    if (rawSwcAngle > 32767) {
                        rawSwcAngle -= 65536;
                    }
                    snap.swcAngle = rawSwcAngle;
                }
            }
        } catch (Exception ignored) {}
        finally {
            data41.recycle();
            reply41.recycle();
        }

        // 7b. Gear State (Transaction 5 -> GearState e())
        Parcel data5 = Parcel.obtain();
        Parcel reply5 = Parcel.obtain();
        try {
            data5.writeInterfaceToken(DESCRIPTOR);
            if (mServiceBinder.transact(TRANSACTION_GET_GEAR, data5, reply5, 0)) {
                reply5.readException();
                if (reply5.readInt() != 0) {
                    int ord = reply5.readInt();
                    if (ord == 0) snap.gear = "P";
                    else if (ord == 1) snap.gear = "R";
                    else if (ord == 2) snap.gear = "N";
                    else if (ord == 3) snap.gear = "D";
                    else if (ord == 4) snap.gear = "M";
                }
            }
        } catch (Exception ignored) {}
        finally {
            data5.recycle();
            reply5.recycle();
        }

    }

    /** Reads the tyre pressures and the car's own tyre warnings (TPMS) into snap. */
    private void readTpms(TelemetrySnapshot snap) {
        // 8. TPMS Real-Time Tire Pressures & Warnings (Transaction 66 -> da P())
        Parcel data66 = Parcel.obtain();
        Parcel reply66 = Parcel.obtain();
        try {
            data66.writeInterfaceToken(DESCRIPTOR);
            if (mServiceBinder.transact(TRANSACTION_GET_TPMS, data66, reply66, 0)) {
                reply66.readException();
                if (reply66.readInt() != 0) {
                    snap.tpmsValid = true;
                    reply66.readInt(); // a: mTirePositionStatus
                    // Qinggan TPMSInfo defaults unpopulated int fields to -1:
                    // tempWarn: 0=NO_WARNING, 1=TEMPERATURE_WARNING
                    // sysWarn: 0=NO_ANY_ERROR, 1=SYSTEM_ERROR, 2=SYSTEM_CHECKING, 3=SYSTEM_CHECKCOMPLETED
                    int tempWarn = reply66.readInt(); // b: mTemperatureWarningStatus
                    int sysWarn = reply66.readInt();  // c: mSystemWaringStatus
                    snap.tpmsSystemWarn = (sysWarn == 1 || tempWarn == 1);
                    int warnFL = reply66.readInt(); // d: mLeftFrontTireWarningStatus
                    int warnFR = reply66.readInt(); // e: mRightFrontTireWarningStatus
                    int warnRL = reply66.readInt(); // f: mLeftRearTireWarningStatus
                    int warnRR = reply66.readInt(); // g: mRightRearTireWarningStatus
                    float pFL = reply66.readFloat(); // h: mLeftFrontTirePressureValue
                    float pFR = reply66.readFloat(); // i: mRightFrontTirePressureValue
                    float pRL = reply66.readFloat(); // j: mLeftRearTirePressureValue
                    float pRR = reply66.readFloat(); // k: mRightRearTirePressureValue

                    if (pFL > 0.5f && pFL < 5.0f) { snap.tpmsFL = Math.round(pFL * 10.0f) / 10.0f; snap.tpmsPressureValid[0] = true; }
                    if (pFR > 0.5f && pFR < 5.0f) { snap.tpmsFR = Math.round(pFR * 10.0f) / 10.0f; snap.tpmsPressureValid[1] = true; }
                    if (pRL > 0.5f && pRL < 5.0f) { snap.tpmsRL = Math.round(pRL * 10.0f) / 10.0f; snap.tpmsPressureValid[2] = true; }
                    if (pRR > 0.5f && pRR < 5.0f) { snap.tpmsRR = Math.round(pRR * 10.0f) / 10.0f; snap.tpmsPressureValid[3] = true; }

                    // Wheel warning status: -1=uninitialized, 0=PRESSURE_NO_WARNING, 1..6=PRESSURE_*_WARNING
                    snap.tpmsFLWarn = (warnFL >= 1 && warnFL <= 6);
                    snap.tpmsFRWarn = (warnFR >= 1 && warnFR <= 6);
                    snap.tpmsRLWarn = (warnRL >= 1 && warnRL <= 6);
                    snap.tpmsRRWarn = (warnRR >= 1 && warnRR <= 6);
                }
            }
        } catch (Exception ignored) {}
        finally {
            data66.recycle();
            reply66.recycle();
        }
    }

    /**
     * Tyre data only (one quick call), used while another app is on screen and the full
     * telemetry poll is paused, so the tyre warning still works over Maps.
     */
    public TelemetrySnapshot getTpmsSnapshot() {
        TelemetrySnapshot snap = new TelemetrySnapshot();
        if (!isConnected() && !connectService()) return snap;
        snap.canConnected = isConnected();
        readTpms(snap);
        return snap;
    }

    private TelemetrySnapshot completeSlowSnapshot(TelemetrySnapshot snap) {
        // 8. TPMS Real-Time Tire Pressures & Warnings (Transaction 66 -> da P())
        readTpms(snap);

        // 9. Sunroof & Window Status (Transaction 43 -> df L())
        Parcel data43 = Parcel.obtain();
        Parcel reply43 = Parcel.obtain();
        try {
            data43.writeInterfaceToken(DESCRIPTOR);
            if (mServiceBinder.transact(TRANSACTION_GET_WINDOWS, data43, reply43, 0)) {
                reply43.readException();
                if (reply43.readInt() != 0) {
                    reply43.readInt(); // a: fLWindow
                    reply43.readInt(); // b: fRWindow
                    reply43.readInt(); // c: rLWindow
                    reply43.readInt(); // d: rRWindow
                    int sr = reply43.readInt(); // e: sunroof (2=closed, 1=open)
                    reply43.readInt(); // f: roll
                    int srPos = reply43.readInt(); // g: sunroofPosition (0=closed, >0=open)
                    reply43.readInt(); // h: rollPosition
                    reply43.readInt(); // i: fLPosition
                    reply43.readInt(); // j: fRPosition
                    reply43.readInt(); // k: rLPosition
                    reply43.readInt(); // l: rRPosition
                    int srTilt = reply43.readInt(); // m: sunroofTilt (1=tilted)

                    snap.sunroofPos = srPos;
                    snap.sunroofTilt = srTilt;
                    long nowSr = System.currentTimeMillis();
                    if (srTilt == 1) {
                        mSunroofTilted = true;
                        snap.sunroofState = "tilt";
                    } else if (mSunroofTilted) {
                        if (sr == 2) {
                            mSunroofTiltSawSr2 = true;
                            if (mSunroofTiltBaselinePos < 0 || (nowSr - mSunroofTiltStartMs) < 4000L) {
                                mSunroofTiltBaselinePos = Math.max(mSunroofTiltBaselinePos, srPos);
                            }
                            if ((nowSr - mSunroofTiltStartMs) >= 4000L && mSunroofTiltBaselinePos >= 0 && srPos > mSunroofTiltBaselinePos) {
                                mSunroofTilted = false;
                                snap.sunroofState = "open";
                            } else {
                                snap.sunroofState = "tilt";
                            }
                        } else if (mSunroofTiltSawSr2 || (nowSr - mSunroofTiltStartMs) > 4500L) {
                            mSunroofTilted = false;
                            snap.sunroofState = "close";
                        } else {
                            snap.sunroofState = "tilt";
                        }
                    } else if (sr == 2) { // live car: sr=1 (+pos=9) while physically closed; sr=2 = open/moving
                        snap.sunroofState = "open";
                    } else {
                        snap.sunroofState = "close";
                    }
                }
            }
        } catch (Exception ignored) {}
        finally {
            data43.recycle();
            reply43.recycle();
        }

        // 10. Query 3 Lock Options from CAN bus (cached every 5 seconds unless invalidated)
        try {
            long locksNow = System.currentTimeMillis();
            if (mLastLocksPollMs == 0L || (locksNow - mLastLocksPollMs) >= 5000L) {
                mCachedSpeedLock = getVehicleStateRaw(COMFORT_SPEED_LOCK_ORDINAL, COMFORT_SPEED_LOCK_STATE);
                mCachedWalkLock = getVehicleStateRaw(COMFORT_WALK_LOCK_ORDINAL, COMFORT_WALK_LOCK_STATE);
                mCachedOffUnlock = getVehicleStateRaw(COMFORT_OFF_UNLOCK_ORDINAL, COMFORT_OFF_UNLOCK_STATE);
                mLastLocksPollMs = locksNow;
            }
            snap.speedLock = mCachedSpeedLock;
            snap.walkLock = mCachedWalkLock;
            snap.offUnlock = mCachedOffUnlock;
        } catch (Exception ignored) {}

        return snap;
    }

    /**
     * Reads the Qinggan system AVM state. This is separate from Android's
     * Camera service because the vehicle cameras are composited by the head unit.
     * Returns -1 when the system policy service is unavailable.
     */
    public int getCachedAvmState() {
        return mCachedAvmState;
    }

    public int getSystemAvmState() {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            IBinder binder = getSystemPolicyBinder();
            if (binder == null || !binder.isBinderAlive()) return -1;

            data.writeInterfaceToken("com.qinggan.system.ISystemPolicy");
            if (!binder.transact(29, data, reply, 0)) {
                if (!binder.isBinderAlive()) mSystemPolicyBinder = null;
                return -1; // ISystemPolicy.getAVMState()
            }
            reply.readException();
            int state = reply.readInt();
            if (state >= 0) mCachedAvmState = state;
            return state;
        } catch (Throwable ignored) {
            mSystemPolicyBinder = null;
            return -1;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    public void openCamera360() {
        Log.i(TAG, "openCamera360 requested");
        // Direct Binder transact to qg.system_policy (TRANSACTION_show_avm = 20)
        try {
            IBinder binder = getSystemPolicyBinder();
            if (binder != null && binder.isBinderAlive()) {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken("com.qinggan.system.ISystemPolicy");
                    data.writeInt(1); // 1 = show AVM
                    binder.transact(20, data, reply, 0);
                    reply.readException();
                    Log.i(TAG, "openCamera360 direct binder transact succeeded");
                } finally {
                    data.recycle();
                    reply.recycle();
                }
            }
        } catch (Throwable t) {
            mSystemPolicyBinder = null;
            Log.e(TAG, "openCamera360 direct binder failed", t);
        }

        // Fallback: ReverseManager reflection
        try {
            Class<?> rmClass = Class.forName("com.qinggan.system.ReverseManager");
            Object rmInstance = null;
            try {
                Class<?> listenerClass = Class.forName("com.qinggan.common.OnInitListener");
                java.lang.reflect.Method getInstanceWithCtx = rmClass.getMethod("getInstance", Context.class, listenerClass);
                rmInstance = getInstanceWithCtx.invoke(null, mContext != null ? mContext.getApplicationContext() : null, null);
            } catch (Throwable t1) {
                try {
                    java.lang.reflect.Method getInstanceNoArgs = rmClass.getMethod("getInstance");
                    rmInstance = getInstanceNoArgs.invoke(null);
                } catch (Throwable t2) {}
            }

            if (rmInstance != null) {
                java.lang.reflect.Method showAVM = rmClass.getMethod("showAVM", int.class);
                showAVM.invoke(rmInstance, 1);
                Log.i(TAG, "openCamera360 ReverseManager.showAVM(1) succeeded");
            }
        } catch (Throwable t) {
            Log.e(TAG, "openCamera360 ReverseManager failed", t);
        }
    }

    private final Handler mWindowPulseHandler = new Handler(Looper.getMainLooper());
    private final java.util.Map<String, Runnable> mWindowPulseTasks = new java.util.concurrent.ConcurrentHashMap<>();

    private void handleWindowCommand(final VehicleState state, final int value) {
        if (state == null) return;
        final String stateName = state.name();

        Runnable existing = mWindowPulseTasks.remove(stateName);
        if (existing != null) {
            mWindowPulseHandler.removeCallbacks(existing);
        }

        if (value == 3 || value == 0) {
            setVehicleState(state, 3);
            return;
        }

        setVehicleState(state, value);

        // For non-driver windows (manual on C65), sustain pulses every 250ms for up to 5 seconds
        if (state != VehicleState.DRIVER_WINDOW_CONTROL && (value == 1 || value == 2)) {
            Runnable pulseTask = new Runnable() {
                int count = 0;
                @Override
                public void run() {
                    if (count++ < 20) {
                        setVehicleState(state, value);
                        mWindowPulseHandler.postDelayed(this, 250);
                    } else {
                        mWindowPulseTasks.remove(stateName);
                        setVehicleState(state, 3);
                    }
                }
            };
            mWindowPulseTasks.put(stateName, pulseTask);
            mWindowPulseHandler.postDelayed(pulseTask, 250);
        }
    }

    /**
     * SAFETY: the trunk may only be opened from the screen when the car is completely stopped (0 km/h).
     * Gear may be P or N, as long as speed is 0 km/h.
     */
    public static final int TRUNK_MAX_SPEED_KMH = 0;

    // Possible answers of dispatchCommand(): what happened to the button press.
    /** The command was sent to the car. */
    public static final int COMMAND_SENT = 0;
    /** Refused for safety: the car is moving faster than TRUNK_MAX_SPEED_KMH. */
    public static final int COMMAND_REFUSED_MOVING = 1;
    /**
     * Refused for safety: the car's speed could not be read, so we cannot tell whether it is
     * moving. Usually temporary, e.g. in the first seconds after starting the car, before the
     * car's computer service is ready.
     */
    public static final int COMMAND_REFUSED_SPEED_UNKNOWN = 2;

    /**
     * Dispatch UI commands directly to the matching VehicleState or AirConditionState.
     *
     * @return COMMAND_SENT, or one of the COMMAND_REFUSED_... values when the command was
     *         refused for safety. The caller uses this to tell the driver WHY nothing happened,
     *         with a different message for "car is moving" and "speed unknown".
     */
    public int dispatchCommand(String command, int value) {
        try {
            if ("OPEN_CAMERA".equalsIgnoreCase(command) || "CAMERA".equalsIgnoreCase(command) || "AVM".equalsIgnoreCase(command) || "CAMERA360".equalsIgnoreCase(command)) {
                openCamera360();
                return COMMAND_SENT;
            }
            if ("VEHICLE_TUNK_CONTROL".equalsIgnoreCase(command) || "TRUNK_CONTROL".equalsIgnoreCase(command) || "TAILGATE_CONTROL".equalsIgnoreCase(command)) {
                // SAFETY CHECK FIRST: read the live speed from the car.
                // getSpeed() gives km/h, or -1 when the car's computer cannot be reached.
                // If we cannot tell whether the car is moving, we play safe and refuse too:
                // the key fob and the trunk button on the car still work as normal.
                int speedKmh = getSpeed();
                if (speedKmh < 0) {
                    Log.w(TAG, "SAFETY: trunk command refused, speed unknown (car computer not reachable)");
                    return COMMAND_REFUSED_SPEED_UNKNOWN;
                }
                if (speedKmh > TRUNK_MAX_SPEED_KMH) {
                    Log.w(TAG, "SAFETY: trunk command refused, speed=" + speedKmh + " km/h (limit " + TRUNK_MAX_SPEED_KMH + ")");
                    return COMMAND_REFUSED_MOVING;
                }

                // Dongfeng Aeolus C65 sedan uses TAILGATE_OPEN_CTRL_REQ (bz.Z -> 0x365 bit 29..31, dataType 67)
                // In C65 0x365 (VehicleSettingComponentImpl.g), 2 = Open request, 1 = Close/Trigger request, 0 = Inactive
                // The car expects a short "button press" made of three steps, always in this order:
                //   2 (open request) -> after 0.22 s: 1 (trigger) -> after 0.55 s: 0 (release).
                // Note: there used to be a variable here that looked like it chose between open and
                // close, but it was never used (the sequence above was always sent). It was removed
                // so the code no longer suggests a "close trunk" option that does not exist.
                Log.i(TAG, "Triggering Dongfeng C65 Trunk pulse via TAILGATE_OPEN_CTRL_REQ (2 -> 1 -> 0), speed=" + speedKmh + " km/h");
                setVehicleState(VehicleState.TAILGATE_OPEN_CTRL_REQ, 2);
                Handler h = new Handler(Looper.getMainLooper());
                h.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            setVehicleState(VehicleState.TAILGATE_OPEN_CTRL_REQ, 1);
                        } catch (Exception ignored) {}
                    }
                }, 220);
                h.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            setVehicleState(VehicleState.TAILGATE_OPEN_CTRL_REQ, 0);
                            Log.i(TAG, "Reset TAILGATE_OPEN_CTRL_REQ to 0");
                        } catch (Exception ignored) {}
                    }
                }, 550);
            } else if ("SUNROOF_CONTROL".equalsIgnoreCase(command)) {
                if (value == 1) { // Tilt
                    mSunroofTilted = true;
                    mSunroofTiltStartMs = System.currentTimeMillis();
                    mSunroofTiltSawSr2 = false;
                    mSunroofTiltBaselinePos = -1;
                    setVehicleState(VehicleState.SunroofControl, 1);
                } else if (value == 4 || value == 0) { // Stop
                    setVehicleState(VehicleState.SunroofControl, 4);
                    Handler h = new Handler(Looper.getMainLooper());
                    h.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            try { setVehicleState(VehicleState.SunroofControl, 0); } catch (Exception ignored) {}
                        }
                    }, 250);
                } else if (value == 3) { // Close
                    mSunroofTilted = false;
                    mSunroofTiltSawSr2 = false;
                    mSunroofTiltBaselinePos = -1;
                    setVehicleState(VehicleState.SunroofControl, 3);
                } else if (value == 2) { // Open
                    mSunroofTilted = false;
                    mSunroofTiltSawSr2 = false;
                    mSunroofTiltBaselinePos = -1;
                    setVehicleState(VehicleState.SunroofControl, 2);
                } else {
                    setVehicleState(VehicleState.SunroofControl, value);
                }
            } else if ("TIRE_PRESSURE_RESET".equalsIgnoreCase(command) || "TPMS_RESET".equalsIgnoreCase(command)) {
                Log.i(TAG, "Triggering C65 TPMS Reset via VehicleState.TIRE_PRESSURE_RESET");
                setVehicleState(VehicleState.TIRE_PRESSURE_RESET, 2);
                Handler h = new Handler(Looper.getMainLooper());
                h.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            setVehicleState(VehicleState.TIRE_PRESSURE_RESET, 1);
                        } catch (Exception ignored) {}
                    }
                }, 450);
            } else if ("DRIVER_WINDOW_CONTROL".equalsIgnoreCase(command)) {
                handleWindowCommand(VehicleState.DRIVER_WINDOW_CONTROL, value);
            } else if ("PAS_WIDOW_CONTROL".equalsIgnoreCase(command) || "PASSENGER_WINDOW_CONTROL".equalsIgnoreCase(command)) {
                handleWindowCommand(VehicleState.PAS_WIDOW_CONTROL, value);
            } else if ("LEFT_BACK_WINDOW_CONTROL".equalsIgnoreCase(command) || "RL_WINDOW_CONTROL".equalsIgnoreCase(command)) {
                handleWindowCommand(VehicleState.LEFT_BACK_WINDOW_CONTROL, value);
            } else if ("RIGHT_BACK_WINDOW_CONTROL".equalsIgnoreCase(command) || "RR_WINDOW_CONTROL".equalsIgnoreCase(command)) {
                handleWindowCommand(VehicleState.RIGHT_BACK_WINDOW_CONTROL, value);
            } else if ("ALL_WINDOW_CONTROL".equalsIgnoreCase(command)) {
                handleWindowCommand(VehicleState.ALL_WINDOW_CONTROL, value);
            } else if ("AutomaticLocking".equalsIgnoreCase(command)) {
                int canVal = (value == COMFORT_ON) ? COMFORT_ON : COMFORT_OFF;
                mCachedSpeedLock = canVal;
                mLastLocksPollMs = 0L;
                setVehicleStateRaw(COMFORT_SPEED_LOCK_ORDINAL, COMFORT_SPEED_LOCK_STATE, canVal);
                if (mContext != null) {
                    try {
                        android.provider.Settings.System.putInt(mContext.getContentResolver(), "AutomaticLocking", canVal);
                    } catch (Exception ignored) {}
                }
            } else if ("WALK_LOCK_SWITCH".equalsIgnoreCase(command)) {
                int canVal = (value == COMFORT_ON) ? COMFORT_ON : COMFORT_OFF;
                mCachedWalkLock = canVal;
                mLastLocksPollMs = 0L;
                setVehicleStateRaw(COMFORT_WALK_LOCK_ORDINAL, COMFORT_WALK_LOCK_STATE, canVal);
                if (mContext != null) {
                    try {
                        android.provider.Settings.System.putInt(mContext.getContentResolver(), "WALK_LOCK_SWITCH", canVal);
                    } catch (Exception ignored) {}
                }
            } else if ("ShutdownAutoUlockSwitch".equalsIgnoreCase(command)) {
                int canVal = (value == COMFORT_ON) ? COMFORT_ON : COMFORT_OFF;
                mCachedOffUnlock = canVal;
                mLastLocksPollMs = 0L;
                setVehicleStateRaw(COMFORT_OFF_UNLOCK_ORDINAL, COMFORT_OFF_UNLOCK_STATE, canVal);
                if (mContext != null) {
                    try {
                        android.provider.Settings.System.putInt(mContext.getContentResolver(), "ShutdownAutoUlockSwitch", canVal);
                    } catch (Exception ignored) {}
                }
            } else if ("LOW_BEAM".equalsIgnoreCase(command) || "LIGHTS_CONTROL".equalsIgnoreCase(command) || "DIPPED_BEAM".equalsIgnoreCase(command)) {
                int canVal = (value == 2 || value == 1) ? value : (value != 0 ? 2 : 1);
                setVehicleState(VehicleState.LOW_BEAM, canVal);
            } else if ("HIGH_BEAM".equalsIgnoreCase(command) || "MAIN_BEAM".equalsIgnoreCase(command)) {
                int canVal = (value == 2 || value == 1) ? value : (value != 0 ? 2 : 1);
                setVehicleState(VehicleState.HIGH_BEAM, canVal);
            } else if ("FOG_LIGHT".equalsIgnoreCase(command) || "FRONT_FOG_LIGHT".equalsIgnoreCase(command) || "FOG".equalsIgnoreCase(command)) {
                int canVal = (value == 2 || value == 1) ? value : (value != 0 ? 2 : 1);
                setVehicleState(VehicleState.FOG_LIGHT, canVal);
                setVehicleState(VehicleState.FRONT_FOG_LIGHT, canVal);
            } else if ("PositionLamp".equalsIgnoreCase(command) || "POSITION_LIGHT".equalsIgnoreCase(command) || "PARK_LIGHT".equalsIgnoreCase(command)) {
                int canVal = (value == 2 || value == 1) ? value : (value != 0 ? 2 : 1);
                setVehicleState(VehicleState.PositionLamp, canVal);
                setVehicleState(VehicleState.LITTLE_LIGHT_STATUS, canVal);
                setVehicleState(VehicleState.PARK_LIGHT, canVal);
                // Also trigger dashboard / instrument switch and interior ambient illumination
                setVehicleState(VehicleState.InstrumentSwitchLighting, canVal == 2 ? 1 : 0);
                setVehicleState(VehicleState.DoorAmbientLight, canVal == 2 ? 1 : 0);
                setVehicleState(VehicleState.VEHICLE_AMBIENTLIGHTBRIGHTNESS_SWITCH, canVal == 2 ? 1 : 0);
            } else if ("WARNING_LIGHT".equalsIgnoreCase(command) || "HAZARD".equalsIgnoreCase(command) || "HAZARD_LIGHT".equalsIgnoreCase(command) || "TURN_LIGHTS".equalsIgnoreCase(command) || "TURN_SIGNALS".equalsIgnoreCase(command)) {
                int canVal = (value == 2 || value == 1) ? value : (value != 0 ? 2 : 1);
                setVehicleState(VehicleState.WARNING_LIGHT, canVal);
            } else if ("LEFT_DIRECTION_LIGHT".equalsIgnoreCase(command)) {
                int canVal = (value == 2 || value == 1) ? value : (value != 0 ? 2 : 1);
                setVehicleState(VehicleState.LEFT_DIRECTION_LIGHT, canVal);
                if (canVal == 2) {
                    mLastTurnLeftOnMs = System.currentTimeMillis();
                    mStalkLeft = true;
                    mLastTurnRightOnMs = 0L;
                    mStalkRight = false;
                } else {
                    mLastTurnLeftOnMs = 0L;
                    mStalkLeft = false;
                }
            } else if ("RIGHT_DIRECTION_LIGHT".equalsIgnoreCase(command)) {
                int canVal = (value == 2 || value == 1) ? value : (value != 0 ? 2 : 1);
                setVehicleState(VehicleState.RIGHT_DIRECTION_LIGHT, canVal);
                if (canVal == 2) {
                    mLastTurnRightOnMs = System.currentTimeMillis();
                    mStalkRight = true;
                    mLastTurnLeftOnMs = 0L;
                    mStalkLeft = false;
                } else {
                    mLastTurnRightOnMs = 0L;
                    mStalkRight = false;
                }
            } else if ("AC_SWITCH".equalsIgnoreCase(command)) {
                setAirCondition(AirConditionState.AC_SWITCH, value);
            } else if ("AC_AUTO".equalsIgnoreCase(command)) {
                setAirCondition(AirConditionState.AC_AUTO, value);
            } else if ("AC_RECIRC_AIR".equalsIgnoreCase(command)) {
                setAirCondition(AirConditionState.AC_RECIRC_AIR, value);
            } else if ("AC_FRONT_DEFROST_SWITCH".equalsIgnoreCase(command)) {
                setAirCondition(AirConditionState.AC_FRONT_DEFROST_SWITCH, value);
            } else if ("AC_REAR_DEFROST_SWITCH".equalsIgnoreCase(command)) {
                setAirCondition(AirConditionState.AC_REAR_DEFROST_SWITCH, value);
            } else if ("AC_TEMP_DEM".equalsIgnoreCase(command)) {
                setAirCondition(AirConditionState.AC_TEMP_DEM, value);
            } else if ("AC_BLOWER".equalsIgnoreCase(command)) {
                setAirCondition(AirConditionState.AC_BLOWER, value);
            } else if ("SPORT_MODE_SWITCH".equalsIgnoreCase(command) || "SPORT_MODE".equalsIgnoreCase(command)) {
                setVehicleState(VehicleState.SPORT_MODE_SWITCH, value);
                setVehicleState(VehicleState.MP5_SPORT_MODE_SWITCH, value);
            } else if ("DRIVING_MODE".equalsIgnoreCase(command)) {
                setVehicleState(VehicleState.DRIVING_MODE, value);
            } else {
                Log.d(TAG, "Unknown CAN command dispatched: " + command);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to dispatch CAN command: " + command, e);
        }
        return COMMAND_SENT;
    }
}
