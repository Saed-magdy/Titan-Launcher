/*
 * Titan Cockpit Launcher
 * Created by Dr. Saed
 */
package com.dongfeng.shinecockpit;

import android.os.Handler;
import android.os.Looper;
import android.os.Process;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Central process-wide executor registry keeping all background work bounded,
 * named, and priority-tuned for Snapdragon 450 / Android 8.1.
 */
public final class AppExecutors {
    private static final AppExecutors INSTANCE = new AppExecutors();

    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final Executor mMainExecutor = new Executor() {
        @Override
        public void execute(Runnable command) {
            postMain(command);
        }
    };
    private final ScheduledExecutorService mTelemetryExecutor;
    private final ExecutorService mIoExecutor;
    private final ExecutorService mNetworkExecutor;

    private AppExecutors() {
        ScheduledThreadPoolExecutor tele = new ScheduledThreadPoolExecutor(
                1,
                namedFactory("TitanTelemetry-", Process.THREAD_PRIORITY_DEFAULT)
        );
        tele.setRemoveOnCancelPolicy(true);
        mTelemetryExecutor = tele;

        ThreadPoolExecutor io = new ThreadPoolExecutor(
                2, 4, 30L, TimeUnit.SECONDS,
                new LinkedBlockingQueue<Runnable>(96),
                namedFactory("TitanIO-", Process.THREAD_PRIORITY_BACKGROUND),
                new ThreadPoolExecutor.DiscardOldestPolicy()
        );
        io.allowCoreThreadTimeOut(true);
        mIoExecutor = io;

        ThreadPoolExecutor net = new ThreadPoolExecutor(
                2, 4, 30L, TimeUnit.SECONDS,
                new LinkedBlockingQueue<Runnable>(64),
                namedFactory("TitanNet-", Process.THREAD_PRIORITY_BACKGROUND),
                new ThreadPoolExecutor.DiscardOldestPolicy()
        );
        net.allowCoreThreadTimeOut(true);
        mNetworkExecutor = net;
    }

    public static AppExecutors get() {
        return INSTANCE;
    }

    public Handler mainHandler() {
        return mMainHandler;
    }

    public Executor mainThread() {
        return mMainExecutor;
    }

    public void postMain(Runnable r) {
        if (r == null) return;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            r.run();
        } else {
            mMainHandler.post(r);
        }
    }

    public void postMainDelayed(Runnable r, long delayMs) {
        if (r == null) return;
        mMainHandler.postDelayed(r, Math.max(0L, delayMs));
    }

    public void removeMainCallbacks(Runnable r) {
        if (r != null) {
            mMainHandler.removeCallbacks(r);
        }
    }

    public ScheduledExecutorService telemetryExecutor() {
        return mTelemetryExecutor;
    }

    public ExecutorService ioExecutor() {
        return mIoExecutor;
    }

    public ExecutorService networkExecutor() {
        return mNetworkExecutor;
    }

    private static ThreadFactory namedFactory(final String prefix, final int androidPriority) {
        return new ThreadFactory() {
            private final AtomicInteger seq = new AtomicInteger(1);

            @Override
            public Thread newThread(final Runnable r) {
                Thread t = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            Process.setThreadPriority(androidPriority);
                        } catch (Throwable ignored) {}
                        r.run();
                    }
                }, prefix + seq.getAndIncrement());
                t.setDaemon(true);
                return t;
            }
        };
    }
}
