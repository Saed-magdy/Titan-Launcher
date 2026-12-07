package com.dongfeng.shinecockpit.shinewave.core;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;

/**
 * Universal Hardware Audio Policy Bridge for Dongfeng / Qinggan OS.
 * <p>
 * Directly commands com.qinggan.audiopolicy.AudioPolicyManager to switch the car's
 * hardware DSP audio routing channel between:
 * - Bluetooth A2DP Sink (streamType = 4, extraType = 300)
 * - Car Radio Tuner (streamType = 21)
 * - Local / Media playback (streamType = 3)
 * <p>
 * This prevents the silence bug where car hardware DSP unmutes only after launching OEM music.
 * <p>
 * LOCKING RULE (the v2.1.8 freeze fix):
 * AudioPolicyManager.dispatchInitResult() holds its mInitListeners monitor while invoking
 * OnInitListener.onResult(). AudioPolicyManager.getInstance() can hold that same monitor
 * while we are inside it (through addOnInitListener). Holding a bridge lock across either
 * call creates a permanent lock inversion, which is exactly the ANR seen on 2.1.7:
 * <pre>
 *   QGAudioPolicyInit: holds bridge.lock -&gt; getInstance() -&gt; waits mInitListeners
 *   callback thread:   holds mInitListeners -&gt; onResult() -&gt; waits bridge.lock
 *   main thread:       waits bridge.lock -&gt; application frozen
 * </pre>
 * Therefore:
 * 1. No bridge monitor is ever held while calling AudioPolicyManager.
 * 2. onResult() never calls back into AudioPolicyManager (it only records flags).
 * 3. Every request/abandon runs on one serialized background thread, never on the UI thread.
 */
public final class QingganAudioPolicyBridge {
    private static final String TAG = "QGAudioPolicyBridge";

    private static final String MANAGER_CLASS = "com.qinggan.audiopolicy.AudioPolicyManager";
    private static final String INIT_LISTENER_CLASS = "com.qinggan.audiopolicy.AudioPolicyManager$OnInitListener";
    private static final String POLICY_LISTENER_CLASS = "com.qinggan.audiopolicy.AudioPolicyManager$OnAudioPolicyListener";

    private static final String OEM_MUSIC_PKG = "com.qinggan.app.music";
    private static final String OEM_RADIO_PKG = "com.qinggan.app.radio";

    public static final int STREAM_MUSIC = 3;
    public static final int STREAM_A2DP = 4;
    public static final int STREAM_RADIO = 21;

    /** How long a queued routing request waits for the OEM manager to finish init. */
    private static final long INIT_WAIT_MS = 3000L;
    /** Maximum number of init attempts when class resolution / getInstance throws. */
    private static final int MAX_INIT_ATTEMPTS = 2;

    private static volatile QingganAudioPolicyBridge sInstance;

    public static QingganAudioPolicyBridge getInstance(Context context) {
        if (sInstance == null) {
            synchronized (QingganAudioPolicyBridge.class) {
                if (sInstance == null) {
                    sInstance = new QingganAudioPolicyBridge(context.getApplicationContext());
                }
            }
        }
        return sInstance;
    }

    private final Context appContext;
    private final AudioManager audioManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    /**
     * Guards ONLY the small init-state flags below. Never call OEM code while holding
     * this monitor, and never block the OEM callback on it for longer than a few assignments.
     */
    private final Object stateLock = new Object();

    /** Serializes every call into AudioPolicyManager. Binder calls never run on the UI thread. */
    private final ExecutorService oemExecutor = Executors.newSingleThreadExecutor(new ThreadFactory() {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "QGAudioPolicyOps");
            t.setDaemon(true);
            return t;
        }
    });

    private volatile Class<?> managerClass;
    private volatile Class<?> initListenerClass;
    private volatile Class<?> policyListenerClass;
    private volatile Object policyManager;
    private volatile Object initListenerProxy;
    private volatile Object policyListenerProxy;

    // All of the following fields are guarded by stateLock.
    private boolean managerAssigned = false;
    private boolean initialized = false;
    private boolean initFailed = false;
    private boolean initInProgress = false;
    private int initAttempts = 0;

    private volatile int currentRoutingStream = -1;
    /** Set when the OEM never delivers onResult, so later requests do not wait again. */
    private volatile boolean skipInitWait = false;

    private QingganAudioPolicyBridge(Context context) {
        this.appContext = context.getApplicationContext();
        this.audioManager = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
        ensureManagerInitializedAsync();
    }

    public void ensureManagerInitializedAsync() {
        synchronized (stateLock) {
            if (initInProgress || managerAssigned) return;
            if (initAttempts >= MAX_INIT_ATTEMPTS) return;
            initInProgress = true;
            initAttempts++;
            initFailed = false;
        }

        new Thread(new Runnable() {
            @Override
            public void run() {
                Object mgr = null;
                boolean failed = false;
                try {
                    resolveClasses();
                    createInitListenerProxy();
                    createPolicyListenerProxy();

                    Method getInstance = managerClass.getMethod("getInstance", Context.class, initListenerClass);
                    mgr = getInstance.invoke(null, appContext, initListenerProxy);
                    Log.i(TAG, "AudioPolicyManager.getInstance returned: " + mgr);
                    if (mgr == null) {
                        failed = true;
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "AudioPolicyManager init exception: " + t.getMessage());
                    failed = true;
                }

                boolean retry = false;
                synchronized (stateLock) {
                    policyManager = mgr;
                    managerAssigned = (mgr != null);
                    initInProgress = false;
                    if (failed) {
                        initFailed = true;
                        retry = initAttempts < MAX_INIT_ATTEMPTS;
                    }
                    stateLock.notifyAll();
                }

                if (retry) {
                    mainHandler.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            ensureManagerInitializedAsync();
                        }
                    }, 900L);
                }
            }
        }, "QGAudioPolicyInit").start();
    }

    /**
     * Routes hardware DSP audio to Media/Music (streamType = 3).
     * Returns immediately; the actual OEM call runs on the audio policy worker.
     * Note: Do NOT call requestMediaAudioFocus() here with an anonymous listener,
     * because NativeStreamPlayer holds its own AUDIOFOCUS_GAIN listener and an
     * anonymous request causes Android AudioService to dispatch AUDIOFOCUS_LOSS
     * back to NativeStreamPlayer, immediately pausing local/USB playback.
     */
    public boolean routeToMusic() {
        return enqueueRoute(STREAM_MUSIC);
    }

    /**
     * Routes hardware DSP audio to Bluetooth A2DP Sink (streamType = 4).
     * Returns immediately; the actual OEM call runs on the audio policy worker.
     */
    public boolean routeToBluetooth() {
        requestMediaAudioFocus();
        return enqueueRoute(STREAM_A2DP);
    }

    /**
     * Routes hardware DSP audio to Car Radio Tuner (streamType = 21 / already-active type = 3).
     * Returns immediately; the actual OEM call runs on the audio policy worker.
     */
    public boolean routeToRadio() {
        return enqueueRoute(STREAM_RADIO);
    }

    /**
     * Releases active hardware policy (standby / normal media routing).
     * Returns immediately; the actual OEM call runs on the audio policy worker.
     */
    public void abandonCurrentPolicy() {
        try {
            oemExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    applyAbandon();
                }
            });
        } catch (RejectedExecutionException ignored) {
        }
    }

    private boolean enqueueRoute(final int stream) {
        try {
            oemExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    applyRoute(stream);
                }
            });
            return true;
        } catch (RejectedExecutionException e) {
            Log.w(TAG, "Audio policy executor rejected route " + stream);
            return false;
        }
    }

    private void applyRoute(int stream) {
        if (!awaitManagerReady()) return;
        Object mgr = policyManager;
        if (mgr == null) return;
        switch (stream) {
            case STREAM_MUSIC:
                applyMusic(mgr);
                break;
            case STREAM_A2DP:
                applyBluetooth(mgr);
                break;
            case STREAM_RADIO:
                applyRadio(mgr);
                break;
        }
    }

    /**
     * Waits for getInstance() to return AND for OnInitListener.onResult(true), without
     * ever holding stateLock while the OEM is being called. If the manager exists but the
     * OEM never reports init, requests proceed best-effort (matching 2.1.7 behaviour);
     * if there is no manager at all, the request is dropped and the UI keeps running.
     */
    private boolean awaitManagerReady() {
        if (skipInitWait) {
            return policyManager != null;
        }
        long deadline = SystemClock.uptimeMillis() + INIT_WAIT_MS;
        synchronized (stateLock) {
            while (true) {
                if (managerAssigned && initialized) {
                    return true;
                }
                if (managerAssigned && initFailed) {
                    // Matches 2.1.7 behaviour: if the manager exists, attempt routing even when
                    // the OEM reported init=false. The call is guarded by try/catch and cannot
                    // freeze the UI.
                    Log.w(TAG, "OEM reported init=false; attempting routing anyway");
                    return true;
                }
                if (initFailed && initAttempts >= MAX_INIT_ATTEMPTS) {
                    Log.w(TAG, "Audio policy manager unavailable; dropping request");
                    return false;
                }
                long remaining = deadline - SystemClock.uptimeMillis();
                if (remaining <= 0L) {
                    if (managerAssigned) {
                        // The OEM manager exists but never reported init. Proceed best-effort:
                        // requestAudioPolicy() may briefly wait on the OEM's own monitor, which
                        // is safe here because this thread holds no bridge lock.
                        skipInitWait = true;
                        Log.w(TAG, "OnInitListener not received after " + INIT_WAIT_MS + " ms; proceeding best-effort");
                        return true;
                    }
                    Log.w(TAG, "Audio policy manager unavailable after " + INIT_WAIT_MS + " ms; dropping request");
                    return false;
                }
                try {
                    stateLock.wait(remaining);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
        }
    }

    private void applyMusic(Object mgr) {
        try {
            Method m = managerClass.getMethod("requestAudioPolicy", policyListenerClass, int.class);
            Object res = m.invoke(mgr, policyListenerProxy, STREAM_MUSIC);
            Log.i(TAG, "requestAudioPolicy(3) music returned: " + res);
            currentRoutingStream = STREAM_MUSIC;
            com.dongfeng.shinecockpit.diagnostics.DiagnosticsLog.log("audio", "routeToMusic accepted");
        } catch (Throwable t) {
            Log.w(TAG, "routeToMusic failed: " + t.getMessage());
            com.dongfeng.shinecockpit.diagnostics.DiagnosticsLog.log("audio", "routeToMusic failed " + t.getMessage());
        }
    }

    private void applyBluetooth(Object mgr) {
        try {
            // 1. Try dedicated factory method: requestAudioPolicyForVehicleBtMusicOnly(listener)
            try {
                Method m = managerClass.getMethod("requestAudioPolicyForVehicleBtMusicOnly", policyListenerClass);
                Object res = m.invoke(mgr, policyListenerProxy);
                int code = (res instanceof Number) ? ((Number) res).intValue() : 1;
                Log.i(TAG, "requestAudioPolicyForVehicleBtMusicOnly returned: " + code);
                currentRoutingStream = STREAM_A2DP;
                return;
            } catch (NoSuchMethodException ignored) {
            }

            // 2. Try requestAudioPolicyEx(listener, 4, -1, "300", 1) or requestAudioPolicy(listener, 4)
            Method m = managerClass.getMethod("requestAudioPolicy", policyListenerClass, int.class);
            Object res = m.invoke(mgr, policyListenerProxy, STREAM_A2DP);
            Log.i(TAG, "requestAudioPolicy(4) returned: " + res);
            currentRoutingStream = STREAM_A2DP;
        } catch (Throwable t) {
            Log.w(TAG, "routeToBluetooth failed: " + t.getMessage());
        }
    }

    private void applyRadio(Object mgr) {
        try {
            int policyType = STREAM_RADIO;
            try {
                Object info = mgr.getClass().getMethod("getCurrentAudioPolicyInfo").invoke(mgr);
                if (info != null) {
                    Object stream = info.getClass().getMethod("getStreamType").invoke(info);
                    if (stream instanceof Number && ((Number) stream).intValue() == STREAM_RADIO) {
                        policyType = 3;
                    }
                }
            } catch (Throwable ignored) {
            }

            Method m = managerClass.getMethod("requestAudioPolicy", policyListenerClass, int.class);
            Object res = m.invoke(mgr, policyListenerProxy, policyType);
            boolean accepted = (res instanceof Boolean && (Boolean) res)
                    || (res instanceof Number && ((Number) res).intValue() != 0);
            Log.i(TAG, "requestAudioPolicy(" + policyType + ") radio returned: " + res);
            if (accepted) {
                currentRoutingStream = STREAM_RADIO;
            }
            com.dongfeng.shinecockpit.diagnostics.DiagnosticsLog.log("audio", "requestAudioPolicy stream=" + policyType + " accepted=" + accepted
                    + " manager=" + mgr);
            ensureRadioStreamAudible(mgr);
        } catch (Throwable t) {
            Log.w(TAG, "routeToRadio failed: " + t.getMessage());
            com.dongfeng.shinecockpit.diagnostics.DiagnosticsLog.log("audio", "routeToRadio failed " + t.getMessage());
        }
    }

    private void applyAbandon() {
        if (!awaitManagerReady()) return;
        Object mgr = policyManager;
        if (mgr == null) return;
        try {
            Method m = managerClass.getMethod("abandonAudioPolicy");
            m.invoke(mgr);
            Log.i(TAG, "abandonAudioPolicy() called");
            currentRoutingStream = -1;
            com.dongfeng.shinecockpit.diagnostics.DiagnosticsLog.log("audio", "abandonCurrentPolicy");
        } catch (Throwable ignored) {
            try {
                Method m = managerClass.getMethod("abandonAudioPolicy", policyListenerClass);
                m.invoke(mgr, policyListenerProxy);
                currentRoutingStream = -1;
            } catch (Throwable ignored2) {
            }
        }
    }

    /**
     * Ensures STREAM_RADIO (21) on qg.audio_policy is un-gated and not stuck at volume 0.
     */
    private void ensureRadioStreamAudible(Object mgr) {
        try {
            if (mgr != null) {
                Object curObj = mgr.getClass().getMethod("getStreamVolume", int.class).invoke(mgr, STREAM_RADIO);
                Object maxObj = mgr.getClass().getMethod("getStreamMaxVolume", int.class).invoke(mgr, STREAM_RADIO);
                if (curObj instanceof Number) {
                    int curVol = ((Number) curObj).intValue();
                    int maxVol = (maxObj instanceof Number) ? ((Number) maxObj).intValue() : 30;
                    int targetVol = (curVol <= 0 && maxVol > 0) ? Math.max(1, maxVol / 3) : Math.max(1, curVol);
                    mgr.getClass().getMethod("setStreamVolume", int.class, int.class, int.class)
                            .invoke(mgr, STREAM_RADIO, targetVol, 0);
                    return;
                }
            }
        } catch (Throwable ignored) {
        }

        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            Method getService = sm.getDeclaredMethod("getService", String.class);
            getService.setAccessible(true);
            IBinder binder = (IBinder) getService.invoke(null, "qg.audio_policy");
            if (binder == null || !binder.isBinderAlive()) return;

            final String desc = "com.qinggan.audiopolicy.IAudioPolicyService";
            final int trGetVol = IBinder.FIRST_CALL_TRANSACTION + 15;
            final int trGetMax = IBinder.FIRST_CALL_TRANSACTION + 16;
            final int trSetVol = IBinder.FIRST_CALL_TRANSACTION + 17;

            Integer curVol = transactAudioInt(binder, desc, trGetVol, STREAM_RADIO);
            Integer maxVol = transactAudioInt(binder, desc, trGetMax, STREAM_RADIO);
            if (curVol != null) {
                int targetVol = (curVol <= 0 && maxVol != null && maxVol > 0) ? Math.max(1, maxVol / 3) : curVol;
                if (targetVol > 0) {
                    android.os.Parcel data = android.os.Parcel.obtain();
                    android.os.Parcel reply = android.os.Parcel.obtain();
                    try {
                        data.writeInterfaceToken(desc);
                        data.writeInt(STREAM_RADIO);
                        data.writeInt(targetVol);
                        data.writeInt(0);
                        if (binder.transact(trSetVol, data, reply, 0)) {
                            reply.readException();
                        }
                    } finally {
                        data.recycle();
                        reply.recycle();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static Integer transactAudioInt(IBinder binder, String desc, int code, int streamType) {
        android.os.Parcel data = android.os.Parcel.obtain();
        android.os.Parcel reply = android.os.Parcel.obtain();
        try {
            data.writeInterfaceToken(desc);
            data.writeInt(streamType);
            if (!binder.transact(code, data, reply, 0)) return null;
            reply.readException();
            return reply.readInt();
        } catch (Throwable ignored) {
            return null;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private void requestMediaAudioFocus() {
        try {
            if (audioManager != null) {
                if (Build.VERSION.SDK_INT >= 26) {
                    AudioFocusRequest afr = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                            .setAudioAttributes(new AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                    .build())
                            .build();
                    audioManager.requestAudioFocus(afr);
                } else {
                    audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void resolveClasses() throws Exception {
        if (managerClass != null && initListenerClass != null && policyListenerClass != null) return;

        Class<?> mCls = null;
        try {
            mCls = Class.forName(MANAGER_CLASS);
        } catch (Throwable ignored) {
        }

        if (mCls == null) {
            try {
                Context musicCtx = appContext.createPackageContext(OEM_MUSIC_PKG,
                        Context.CONTEXT_INCLUDE_CODE | Context.CONTEXT_IGNORE_SECURITY);
                mCls = Class.forName(MANAGER_CLASS, true, musicCtx.getClassLoader());
            } catch (Throwable ignored) {
            }
        }

        if (mCls == null) {
            try {
                Context radioCtx = appContext.createPackageContext(OEM_RADIO_PKG,
                        Context.CONTEXT_INCLUDE_CODE | Context.CONTEXT_IGNORE_SECURITY);
                mCls = Class.forName(MANAGER_CLASS, true, radioCtx.getClassLoader());
            } catch (Throwable ignored) {
            }
        }

        if (mCls == null) {
            throw new ClassNotFoundException("Could not locate " + MANAGER_CLASS);
        }

        ClassLoader loader = mCls.getClassLoader();
        managerClass = mCls;
        initListenerClass = Class.forName(INIT_LISTENER_CLASS, true, loader);
        policyListenerClass = Class.forName(POLICY_LISTENER_CLASS, true, loader);
    }

    private void createInitListenerProxy() {
        if (initListenerProxy != null) return;
        initListenerProxy = Proxy.newProxyInstance(initListenerClass.getClassLoader(), new Class<?>[]{initListenerClass},
                new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        if ("onResult".equals(method.getName())) {
                            boolean res = args != null && args.length > 0 && Boolean.TRUE.equals(args[0]);
                            onInitResult(res);
                        }
                        return defaultValue(method.getReturnType());
                    }
                });
    }

    /**
     * Called by the OEM while it holds its own mInitListeners monitor. It must never
     * acquire a lock that an initialization thread holds across getInstance(), and it
     * must never call back into AudioPolicyManager. Only record the result here.
     */
    private void onInitResult(boolean success) {
        synchronized (stateLock) {
            initialized = success;
            initFailed = !success;
            stateLock.notifyAll();
        }
        Log.i(TAG, "OnInitListener.onResult: " + success);
    }

    private void createPolicyListenerProxy() {
        if (policyListenerProxy != null) return;
        policyListenerProxy = Proxy.newProxyInstance(policyListenerClass.getClassLoader(), new Class<?>[]{policyListenerClass},
                new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        String name = method.getName();
                        Log.d(TAG, "OnAudioPolicyListener invoked: " + name);
                        return defaultValue(method.getReturnType());
                    }
                });
    }

    private static Object defaultValue(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        return null;
    }
}
