/*
 * Titan Cockpit Launcher
 * Created by Dr. Saed
 */
package com.dongfeng.shinecockpit;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

/**
 * Smart 360 automation, copied behaviour-for-behaviour from the original
 * Shine Smart 360 app (com.dongfeng.auto360):
 *
 *  - opens the 360 camera below the configured speed (gear D/M/N),
 *  - closes it above the configured speed,
 *  - keeps media playing while reversing,
 *  - toggles the 360 camera from the steering-wheel SET- button (CAN key 28).
 *
 * It runs independently of the WebView and of TelemetryCoordinator, exactly
 * like the original app's foreground service.  The car is the source of truth
 * for speed, gear and AVM state.
 */
public final class Smart360Service extends Service {
    private static final String TAG = "TitanSmart360";

    public static final String PREFS = "ShineHubPrefs";
    public static final String KEY_OPEN_ENABLED = "sc360_open_enabled";
    public static final String KEY_OPEN_SPEED = "sc360_open_speed";
    public static final String KEY_CLOSE_ENABLED = "sc360_close_enabled";
    public static final String KEY_CLOSE_SPEED = "sc360_close_speed";
    public static final String KEY_KEEP_MUSIC = "sc360_keep_music";
    public static final String KEY_STEERING_CAMERA = "sc360_steering_camera";

    public static final int DEFAULT_OPEN_SPEED = 5;
    public static final int DEFAULT_CLOSE_SPEED = 15;
    public static final int MIN_SPEED = 1;
    public static final int MAX_SPEED = 40;

    private static final String CHANNEL_ID = "titan_smart360";
    private static final int NOTIFICATION_ID = 3601;

    private static final String CAN_SERVICE = "qg.canbus";
    private static final String CAN_DESCRIPTOR = "com.qinggan.canbus.ICanBusService";
    private static final String CAN_CALLBACK_DESCRIPTOR = "com.qinggan.canbus.ICanBusServiceCallback";
    private static final int TRANSACTION_ADD_CALLBACK = 27;
    private static final int TRANSACTION_GET_GEAR = 5;
    private static final int TRANSACTION_GET_SPEED = 25;

    private static final String SYSTEM_POLICY_SERVICE = "qg.system_policy";
    private static final String SYSTEM_POLICY_DESCRIPTOR = "com.qinggan.system.ISystemPolicy";
    private static final int TRANSACTION_SHOW_AVM = 20;
    private static final int TRANSACTION_GET_AVM_STATE = 29;

    private static final String AUDIO_POLICY_SERVICE = "qg.audio_policy";
    private static final String AUDIO_POLICY_DESCRIPTOR = "com.qinggan.audiopolicy.IAudioPolicyService";
    private static final int TRANSACTION_ABANDON_AUDIO_POLICY = 2;
    private static final int TRANSACTION_SET_REVERSE_POLICY = 39;

    private static final int CAMERA_TOGGLE_KEY = 28;
    private static final int CAMERA_TOGGLE_MAX_SPEED = 40;
    private static final long STEERING_KEY_DEBOUNCE_MS = 450L;
    private static final long TICK_INTERVAL_MS = 250L;

    private volatile boolean mRunning = false;
    private Thread mWorkerThread = null;

    private volatile boolean mOpenEnabled = false;
    private volatile boolean mCloseEnabled = false;
    private volatile int mOpenSpeed = DEFAULT_OPEN_SPEED;
    private volatile int mCloseSpeed = DEFAULT_CLOSE_SPEED;
    private volatile boolean mKeepMusic = false;
    private volatile boolean mSteeringCamera = false;

    private boolean mArmOpenTrigger = false;
    private int mLastAvmState = 0;
    private int mLastSpeed = -1;
    private volatile boolean mManualOpenAboveClose = false;
    private int mLastLoggedSpeed = Integer.MIN_VALUE;
    private String mLastLoggedGear = "";
    private long mLastKeyTriggerTimeMs = 0L;

    private volatile IBinder mCanBinder = null;
    private volatile boolean mCallbackRegistered = false;
    private volatile IBinder mSystemPolicyBinder = null;
    private volatile IBinder mAudioPolicyBinder = null;
    private boolean mBound = false;
    private boolean mBinding = false;
    private volatile int mSavedMusicVolume = 15;

    private final Object mCanLock = new Object();

    private static volatile java.lang.reflect.Method sGetServiceMethod = null;

    private final IBinder.DeathRecipient mCanDeathRecipient = new IBinder.DeathRecipient() {
        @Override
        public void binderDied() {
            Log.w(TAG, "CAN binder died");
            mCanBinder = null;
            mCallbackRegistered = false;
        }
    };

    private final Binder mCanCallback = new Binder() {
        @Override
        public String getInterfaceDescriptor() {
            return CAN_CALLBACK_DESCRIPTOR;
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            // The Qinggan callback uses transaction 27 for onCarKeyChanged.
            if (code != TRANSACTION_ADD_CALLBACK) {
                return super.onTransact(code, data, reply, flags);
            }
            try {
                data.enforceInterface(CAN_CALLBACK_DESCRIPTOR);
            } catch (Throwable ignored) {}
            int keyCode = data.readInt();
            int keyStatus = data.readInt();
            Log.i(TAG, "CAN key received: code=" + keyCode + " status=" + keyStatus);
            handleCarKey(keyCode, keyStatus);
            if (reply != null) {
                reply.writeNoException();
            }
            return true;
        }
    };

    private final ServiceConnection mServiceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            Log.i(TAG, "CanBusService connected via bind: " + name);
            mCanBinder = service;
            mBinding = false;
            if (service != null && service.isBinderAlive()) {
                try {
                    service.linkToDeath(mCanDeathRecipient, 0);
                } catch (Throwable ignored) {}
                registerCallbackInternal();
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            Log.w(TAG, "CanBusService disconnected: " + name);
            mCanBinder = null;
            mCallbackRegistered = false;
            mBound = false;
            mBinding = false;
        }
    };

    public static void start(Context context) {
        if (context == null) return;
        Intent intent = new Intent(context, Smart360Service.class);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Throwable t) {
            Log.w(TAG, "startForegroundService failed, trying startService: " + t.getMessage());
            try {
                context.startService(intent);
            } catch (Throwable ignored) {}
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Log.i(TAG, "Service onCreate");
        mCanCallback.attachInterface(null, CAN_CALLBACK_DESCRIPTOR);
        startForegroundNotification();
        reloadConfig();
        startMonitoringLoop();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        reloadConfig();
        startMonitoringLoop();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        Log.i(TAG, "Service onDestroy");
        mRunning = false;
        if (mWorkerThread != null) {
            mWorkerThread.interrupt();
            mWorkerThread = null;
        }
        synchronized (mCanLock) {
            if (mCanBinder != null) {
                try {
                    mCanBinder.unlinkToDeath(mCanDeathRecipient, 0);
                } catch (Throwable ignored) {}
            }
            mCanBinder = null;
        }
        if (mBound) {
            try {
                unbindService(mServiceConnection);
            } catch (Throwable ignored) {}
            mBound = false;
        }
        mCallbackRegistered = false;
        mSystemPolicyBinder = null;
        mAudioPolicyBinder = null;
        super.onDestroy();
    }

    private void startForegroundNotification() {
        try {
            String title = "Titan Smart 360";
            String text = "Camera and reverse-audio automation is active";
            Notification notification;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nm != null) {
                    NotificationChannel channel = new NotificationChannel(
                            CHANNEL_ID, title, NotificationManager.IMPORTANCE_LOW);
                    channel.setDescription("Smart 360 camera and reverse audio");
                    channel.setShowBadge(false);
                    channel.setSound(null, null);
                    nm.createNotificationChannel(channel);
                }
                notification = new Notification.Builder(this, CHANNEL_ID)
                        .setContentTitle(title)
                        .setContentText(text)
                        .setSmallIcon(R.drawable.ic_launcher)
                        .setOngoing(true)
                        .build();
            } else {
                notification = new Notification.Builder(this)
                        .setContentTitle(title)
                        .setContentText(text)
                        .setSmallIcon(R.drawable.ic_launcher)
                        .setOngoing(true)
                        .build();
            }
            startForeground(NOTIFICATION_ID, notification);
        } catch (Throwable t) {
            Log.w(TAG, "startForeground failed: " + t.getMessage());
        }
    }

    private void reloadConfig() {
        try {
            SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
            mOpenEnabled = p.getBoolean(KEY_OPEN_ENABLED, false);
            mCloseEnabled = p.getBoolean(KEY_CLOSE_ENABLED, false);
            mOpenSpeed = clampSpeed(p.getInt(KEY_OPEN_SPEED, DEFAULT_OPEN_SPEED));
            mCloseSpeed = clampSpeed(p.getInt(KEY_CLOSE_SPEED, DEFAULT_CLOSE_SPEED));
            mKeepMusic = p.getBoolean(KEY_KEEP_MUSIC, false);
            mSteeringCamera = p.getBoolean(KEY_STEERING_CAMERA, false);
            Log.i(TAG, "Config: open=" + mOpenEnabled + " below=" + mOpenSpeed
                    + " close=" + mCloseEnabled + " above=" + mCloseSpeed
                    + " keepMusic=" + mKeepMusic + " steering=" + mSteeringCamera);
            applyReverseVolumePolicy(mKeepMusic);
        } catch (Throwable t) {
            Log.w(TAG, "reloadConfig failed: " + t.getMessage());
        }
    }

    private static int clampSpeed(int v) {
        return Math.max(MIN_SPEED, Math.min(MAX_SPEED, v));
    }

    private void startMonitoringLoop() {
        if (mRunning && mWorkerThread != null && mWorkerThread.isAlive()) return;
        mRunning = true;
        mWorkerThread = new Thread(new Runnable() {
            @Override
            public void run() {
                Log.i(TAG, "Monitoring loop started");
                while (mRunning) {
                    try {
                        tick();
                    } catch (Throwable t) {
                        Log.e(TAG, "Tick error", t);
                    }
                    try {
                        Thread.sleep(TICK_INTERVAL_MS);
                    } catch (InterruptedException e) {
                        break;
                    }
                }
                Log.i(TAG, "Monitoring loop exited");
            }
        }, "TitanSmart360Monitor");
        mWorkerThread.setDaemon(true);
        mWorkerThread.start();
    }

    private void tick() {
        int speed = readSpeed();
        String gear = readGear();
        int avmState = readAvmState();

        int previousSpeed = mLastSpeed;
        boolean speedFalling = speed >= 0 && previousSpeed >= 0 && speed < previousSpeed;

        handleAudioTick(gear, mKeepMusic);

        if (speed != mLastLoggedSpeed || !gear.equals(mLastLoggedGear)) {
            Log.i(TAG, "CAN state: speed=" + speed + " km/h gear=" + gear + " avm=" + avmState);
            mLastLoggedSpeed = speed;
            mLastLoggedGear = gear;
        }

        if (speed >= 0) {
            if (speed >= mCloseSpeed) {
                mArmOpenTrigger = true;
                if (mCloseEnabled && avmState == 1) {
                    boolean forceCloseAt40 = speed > CAMERA_TOGGLE_MAX_SPEED;
                    if (mManualOpenAboveClose) {
                        if (forceCloseAt40) {
                            Log.i(TAG, "Speed " + speed + " > " + CAMERA_TOGGLE_MAX_SPEED
                                    + " -> closing 360 camera (manual-open override ended)");
                            setAvmVisibility(false);
                            mManualOpenAboveClose = false;
                        }
                        // Manual open above close speed: hold until manual close or speed > 40.
                    } else {
                        Log.i(TAG, "Speed " + speed + " >= close " + mCloseSpeed + " -> closing 360 camera");
                        setAvmVisibility(false);
                        mManualOpenAboveClose = false;
                    }
                }
            } else if (mOpenEnabled
                    && speed <= mOpenSpeed
                    && speedFalling
                    && mArmOpenTrigger) {
                if ("D".equals(gear) || "M".equals(gear) || "N".equals(gear)) {
                    if (avmState == 0 || avmState == -1) {
                        Log.i(TAG, "Speed " + speed + " <= open " + mOpenSpeed
                                + " in gear " + gear + " -> opening 360 camera (speed falling)");
                        setAvmVisibility(true);
                        mManualOpenAboveClose = false;
                    }
                    mArmOpenTrigger = false;
                }
            } else if (speed > mOpenSpeed + 7) {
                mArmOpenTrigger = true;
            }
        }

        mLastSpeed = speed;
        mLastAvmState = avmState;
    }

    private void handleCarKey(int keyCode, int keyStatus) {
        if (keyCode != CAMERA_TOGGLE_KEY || keyStatus != 1) return;

        int speed = readSpeed();
        if (speed > CAMERA_TOGGLE_MAX_SPEED) {
            Log.i(TAG, "SET- key ignored at speed=" + speed + " km/h (> "
                    + CAMERA_TOGGLE_MAX_SPEED + "), reserved for cruise control");
            return;
        }
        if (!mSteeringCamera) {
            Log.i(TAG, "SET- camera toggle ignored (disabled in settings)");
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - mLastKeyTriggerTimeMs < STEERING_KEY_DEBOUNCE_MS) {
            Log.i(TAG, "SET- key debounced");
            return;
        }
        mLastKeyTriggerTimeMs = now;

        int avmState = readAvmState();
        if (avmState == -1) avmState = mLastAvmState;
        Log.i(TAG, "SET- key pressed at speed=" + speed + " km/h, avm=" + avmState);
        if (avmState == 1) {
            Log.i(TAG, "Closing 360 camera via SET- key");
            if (setAvmVisibility(false)) {
                mArmOpenTrigger = false;
                mLastAvmState = 0;
                mManualOpenAboveClose = false;
            }
        } else {
            Log.i(TAG, "Opening 360 camera via SET- key");
            if (setAvmVisibility(true)) {
                mLastAvmState = 1;
                mManualOpenAboveClose = speed > mCloseSpeed;
                if (mManualOpenAboveClose) {
                    Log.i(TAG, "Manual open above close speed; holding until speed > "
                            + CAMERA_TOGGLE_MAX_SPEED + " or manual close");
                }
            }
        }
    }

    private IBinder getServiceBinder(String name) {
        try {
            java.lang.reflect.Method method = sGetServiceMethod;
            if (method == null) {
                Class<?> smClass = Class.forName("android.os.ServiceManager");
                method = smClass.getMethod("getService", String.class);
                sGetServiceMethod = method;
            }
            return (IBinder) method.invoke(null, name);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private boolean ensureCanConnection() {
        IBinder binder = mCanBinder;
        if (binder != null && binder.isBinderAlive()) return true;

        synchronized (mCanLock) {
            binder = mCanBinder;
            if (binder != null && binder.isBinderAlive()) return true;

            binder = getServiceBinder(CAN_SERVICE);
            if (binder == null || !binder.isBinderAlive()) {
                binder = getServiceBinder("canbus");
            }
            if (binder != null && binder.isBinderAlive()) {
                mCanBinder = binder;
                try {
                    binder.linkToDeath(mCanDeathRecipient, 0);
                } catch (Throwable ignored) {}
                registerCallbackInternal();
                return true;
            }
            bindCanServiceIfNeeded();
            return false;
        }
    }

    private void bindCanServiceIfNeeded() {
        if (mBound || mBinding) return;
        mBinding = true;
        try {
            Intent intent = new Intent("com.qinggan.canbus.CanBusService");
            intent.setPackage("com.qinggan.canbus.service");
            mBound = bindService(intent, mServiceConnection, Context.BIND_AUTO_CREATE);
            if (!mBound) {
                Intent component = new Intent();
                component.setComponent(new ComponentName(
                        "com.qinggan.canbus.service",
                        "com.qinggan.canbus.service.CanBusService"));
                mBound = bindService(component, mServiceConnection, Context.BIND_AUTO_CREATE);
            }
        } catch (Throwable t) {
            Log.w(TAG, "bindService failed: " + t.getMessage());
            mBinding = false;
        }
    }

    private void registerCallbackInternal() {
        IBinder binder = mCanBinder;
        if (binder == null || !binder.isBinderAlive() || mCallbackRegistered) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(CAN_DESCRIPTOR);
            data.writeStrongBinder(mCanCallback);
            if (binder.transact(TRANSACTION_ADD_CALLBACK, data, reply, 0)) {
                reply.readException();
                mCallbackRegistered = reply.dataAvail() > 0 ? (reply.readInt() != 0) : true;
                Log.i(TAG, "CAN callback registered: " + mCallbackRegistered);
            } else {
                Log.w(TAG, "CAN callback registration transact returned false");
            }
        } catch (Throwable t) {
            mCallbackRegistered = false;
            Log.w(TAG, "CAN callback registration failed: " + t.getMessage());
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private int readSpeed() {
        if (!ensureCanConnection()) return -1;
        IBinder binder = mCanBinder;
        if (binder == null) return -1;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(CAN_DESCRIPTOR);
            if (binder.transact(TRANSACTION_GET_SPEED, data, reply, 0)) {
                reply.readException();
                return reply.readInt();
            }
        } catch (Throwable t) {
            resetCanBinder();
        } finally {
            data.recycle();
            reply.recycle();
        }
        return -1;
    }

    private String readGear() {
        if (!ensureCanConnection()) return "P";
        IBinder binder = mCanBinder;
        if (binder == null) return "P";
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(CAN_DESCRIPTOR);
            if (binder.transact(TRANSACTION_GET_GEAR, data, reply, 0)) {
                reply.readException();
                if (reply.readInt() != 0) {
                    int ord = reply.readInt();
                    if (ord == 0) return "P";
                    if (ord == 1) return "R";
                    if (ord == 2) return "N";
                    if (ord == 3) return "D";
                    if (ord == 4) return "M";
                }
            }
        } catch (Throwable t) {
            resetCanBinder();
        } finally {
            data.recycle();
            reply.recycle();
        }
        return "P";
    }

    private void resetCanBinder() {
        mCanBinder = null;
        mCallbackRegistered = false;
    }

    private IBinder getSystemPolicyBinder() {
        IBinder binder = mSystemPolicyBinder;
        if (binder != null && binder.isBinderAlive()) return binder;
        binder = getServiceBinder(SYSTEM_POLICY_SERVICE);
        if (binder != null && binder.isBinderAlive()) {
            mSystemPolicyBinder = binder;
            return binder;
        }
        mSystemPolicyBinder = null;
        return null;
    }

    private int readAvmState() {
        IBinder binder = getSystemPolicyBinder();
        if (binder == null) return -1;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SYSTEM_POLICY_DESCRIPTOR);
            if (binder.transact(TRANSACTION_GET_AVM_STATE, data, reply, 0)) {
                reply.readException();
                return reply.readInt();
            }
        } catch (Throwable ignored) {
            mSystemPolicyBinder = null;
        } finally {
            data.recycle();
            reply.recycle();
        }
        return -1;
    }

    private boolean setAvmVisibility(boolean show) {
        int value = show ? 1 : 0;
        Log.i(TAG, "setAvmVisibility(" + value + ")");

        // Strategy 1: qg.system_policy (verified on the car).
        try {
            IBinder binder = getSystemPolicyBinder();
            if (binder != null && binder.isBinderAlive()) {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(SYSTEM_POLICY_DESCRIPTOR);
                    data.writeInt(value);
                    binder.transact(TRANSACTION_SHOW_AVM, data, reply, 0);
                    reply.readException();
                    Log.i(TAG, "qg.system_policy showAVM(" + value + ") succeeded");
                    return true;
                } finally {
                    data.recycle();
                    reply.recycle();
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "qg.system_policy showAVM failed", t);
            mSystemPolicyBinder = null;
        }

        // Strategy 2: ReverseManager.showAVM(value).
        try {
            Class<?> rmClass = Class.forName("com.qinggan.system.ReverseManager");
            Object rmInstance = null;
            try {
                Class<?> listenerClass = Class.forName("com.qinggan.common.OnInitListener");
                java.lang.reflect.Method getInstanceWithCtx = rmClass.getMethod(
                        "getInstance", Context.class, listenerClass);
                rmInstance = getInstanceWithCtx.invoke(null, getApplicationContext(), null);
            } catch (Throwable t1) {
                try {
                    rmInstance = rmClass.getMethod("getInstance").invoke(null);
                } catch (Throwable t2) {}
            }
            if (rmInstance != null) {
                rmClass.getMethod("showAVM", int.class).invoke(rmInstance, value);
                Log.i(TAG, "ReverseManager.showAVM(" + value + ") succeeded");
                return true;
            }
        } catch (Throwable t) {
            Log.e(TAG, "ReverseManager.showAVM failed", t);
        }

        // Strategy 3: dls_vehicle_signal_service (last-resort OEM fallback).
        try {
            IBinder binder = getServiceBinder("dls_vehicle_signal_service");
            if (binder != null && binder.isBinderAlive()) {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken("pateo.dls.IDLSVehicleSignalService");
                    data.writeInt(value);
                    boolean result = binder.transact(9, data, reply, 0);
                    reply.readException();
                    Log.i(TAG, "dls_vehicle_signal_service transact(" + value + ")=" + result);
                    return true;
                } finally {
                    data.recycle();
                    reply.recycle();
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "dls_vehicle_signal_service failed", t);
        }
        return false;
    }

    private void applyReverseVolumePolicy(boolean keepMusic) {
        int policy = keepMusic ? 0 : 1;
        Log.i(TAG, "applyReverseVolumePolicy keepMusic=" + keepMusic + " policy=" + policy);
        try {
            IBinder binder = mAudioPolicyBinder;
            if (binder == null || !binder.isBinderAlive()) {
                binder = getServiceBinder(AUDIO_POLICY_SERVICE);
                if (binder != null && binder.isBinderAlive()) mAudioPolicyBinder = binder;
            }
            if (binder != null && binder.isBinderAlive()) {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(AUDIO_POLICY_DESCRIPTOR);
                    data.writeInt(policy);
                    boolean result = binder.transact(TRANSACTION_SET_REVERSE_POLICY, data, reply, 0);
                    reply.readException();
                    Log.i(TAG, "setReversePolicy(" + policy + ")=" + result);
                } finally {
                    data.recycle();
                    reply.recycle();
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Binder setReversePolicy failed: " + t.getMessage());
            mAudioPolicyBinder = null;
        }
        try {
            Settings.System.putInt(getContentResolver(), "reverse_volume_policy", policy);
            Settings.System.putInt(getContentResolver(), "reverse_media_volume", policy);
        } catch (Throwable ignored) {}
    }

    private void handleAudioTick(String gear, boolean keepMusic) {
        AudioManager audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (audioManager == null) return;

        if (!"R".equals(gear)) {
            int volume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            if (volume > 0) mSavedMusicVolume = volume;
            return;
        }
        if (!keepMusic || mSavedMusicVolume <= 0) return;

        int current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (current < mSavedMusicVolume) {
            Log.i(TAG, "Reverse volume drop detected (" + current + " < " + mSavedMusicVolume + ") -> restoring");
            try {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, mSavedMusicVolume, 0);
            } catch (Throwable ignored) {}
        }
        try {
            IBinder binder = mAudioPolicyBinder;
            if (binder == null || !binder.isBinderAlive()) {
                binder = getServiceBinder(AUDIO_POLICY_SERVICE);
                if (binder != null && binder.isBinderAlive()) mAudioPolicyBinder = binder;
            }
            if (binder == null || !binder.isBinderAlive()) return;
            Parcel data = Parcel.obtain();
            Parcel reply = Parcel.obtain();
            try {
                data.writeInterfaceToken(AUDIO_POLICY_DESCRIPTOR);
                data.writeStrongBinder(null);
                data.writeString("AudioPolicy_For_Reverse");
                data.writeInt(1);
                binder.transact(TRANSACTION_ABANDON_AUDIO_POLICY, data, reply, 0);
                reply.readException();
            } finally {
                data.recycle();
                reply.recycle();
            }
        } catch (Throwable ignored) {}
    }

}
