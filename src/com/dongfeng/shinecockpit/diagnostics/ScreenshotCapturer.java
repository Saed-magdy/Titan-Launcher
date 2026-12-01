/*
 * Titan Cockpit Launcher
 * Screen capture used by the diagnostics reporter.
 */
package com.dongfeng.shinecockpit.diagnostics;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Point;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.Log;
import android.view.PixelCopy;
import android.view.View;
import android.view.WindowManager;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Captures a screenshot of the whole screen.
 *
 * The preferred path is SurfaceControl.screenshot(), which works from a
 * background thread even when the UI thread is frozen. The app is signed with
 * the platform key and declares READ_FRAME_BUFFER, so the system grants it.
 * If that is unavailable (different ROM / permission not granted), the code
 * falls back to PixelCopy for the launcher window, then to View.draw().
 */
public final class ScreenshotCapturer {
    private static final String TAG = "TitanDiagShot";
    private static final int MAX_CAPTURE_WAIT_MS = 2000;

    private ScreenshotCapturer() {}

    /**
     * Captures and compresses the current screen as JPEG.
     *
     * @return JPEG bytes, or null when no capture method is available.
     */
    public static byte[] captureJpeg(Context context, Activity activity, int maxWidth) {
        Bitmap bitmap = captureBitmap(context, activity);
        if (bitmap == null) return null;
        try {
            return compressJpeg(bitmap, maxWidth, DiagnosticsConfig.SCREENSHOT_QUALITY);
        } catch (Throwable t) {
            Log.w(TAG, "JPEG compression failed: " + t.getMessage());
            return null;
        } finally {
            try {
                if (!bitmap.isRecycled()) bitmap.recycle();
            } catch (Throwable ignored) {}
        }
    }

    /**
     * System-only capture (no UI-thread fallback). Used while the main thread
     * may be frozen, where PixelCopy/View.draw would only add a timeout.
     */
    public static byte[] captureSystemJpeg(Context context, int maxWidth) {
        Bitmap bitmap = captureWithSurfaceControl(context);
        if (bitmap == null) return null;
        try {
            return compressJpeg(bitmap, maxWidth, DiagnosticsConfig.SCREENSHOT_QUALITY);
        } catch (Throwable t) {
            Log.w(TAG, "System screenshot compression failed: " + t.getMessage());
            return null;
        } finally {
            try {
                if (!bitmap.isRecycled()) bitmap.recycle();
            } catch (Throwable ignored) {}
        }
    }

    public static String toDataUrl(byte[] jpeg) {
        if (jpeg == null || jpeg.length == 0) return "";
        return "data:image/jpeg;base64," + Base64.encodeToString(jpeg, Base64.NO_WRAP);
    }

    private static Bitmap captureBitmap(Context context, Activity activity) {
        Bitmap bitmap = captureWithSurfaceControl(context);
        if (bitmap != null) return bitmap;
        bitmap = captureWithPixelCopy(activity);
        if (bitmap != null) return bitmap;
        return captureView(activity);
    }

    /**
     * System-level capture. Returns null when the ROM does not expose it or
     * READ_FRAME_BUFFER was not granted.
     */
    private static Bitmap captureWithSurfaceControl(Context context) {
        try {
            Point size = new Point();
            WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            if (wm == null) return null;
            wm.getDefaultDisplay().getRealSize(size);
            if (size.x <= 0 || size.y <= 0) return null;

            Class<?> surfaceControl = Class.forName("android.view.SurfaceControl");
            Method screenshot = surfaceControl.getMethod("screenshot", int.class, int.class);
            Object result = screenshot.invoke(null, size.x, size.y);
            if (result instanceof Bitmap) {
                Bitmap bmp = (Bitmap) result;
                if (bmp.getWidth() > 0 && bmp.getHeight() > 0) return bmp;
            }
        } catch (Throwable t) {
            Log.w(TAG, "SurfaceControl screenshot unavailable: " + t.getClass().getSimpleName()
                    + " " + t.getMessage());
        }
        return null;
    }

    private static Bitmap captureWithPixelCopy(Activity activity) {
        if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return null;
        try {
            View decor = activity.getWindow() != null ? activity.getWindow().getDecorView() : null;
            if (decor == null || decor.getWidth() <= 0 || decor.getHeight() <= 0) return null;

            final Bitmap bitmap = Bitmap.createBitmap(
                    decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
            final CountDownLatch latch = new CountDownLatch(1);
            final boolean[] success = new boolean[1];
            PixelCopy.request(
                    activity.getWindow(),
                    bitmap,
                    new PixelCopy.OnPixelCopyFinishedListener() {
                        @Override
                        public void onPixelCopyFinished(int copyResult) {
                            success[0] = copyResult == PixelCopy.SUCCESS;
                            latch.countDown();
                        }
                    },
                    new Handler(Looper.getMainLooper()));
            if (!latch.await(MAX_CAPTURE_WAIT_MS, TimeUnit.MILLISECONDS) || !success[0]) {
                bitmap.recycle();
                return null;
            }
            return bitmap;
        } catch (Throwable t) {
            Log.w(TAG, "PixelCopy screenshot unavailable: " + t.getMessage());
            return null;
        }
    }

    private static Bitmap captureView(Activity activity) {
        if (activity == null || activity.getWindow() == null) return null;
        final View decor = activity.getWindow().getDecorView();
        if (decor == null || decor.getWidth() <= 0 || decor.getHeight() <= 0) return null;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return drawView(decor);
        }
        final Bitmap[] result = new Bitmap[1];
        final CountDownLatch latch = new CountDownLatch(1);
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                try {
                    result[0] = drawView(decor);
                } finally {
                    latch.countDown();
                }
            }
        });
        try {
            latch.await(MAX_CAPTURE_WAIT_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        return result[0];
    }

    private static Bitmap drawView(View view) {
        try {
            Bitmap bitmap = Bitmap.createBitmap(
                    view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            view.draw(canvas);
            return bitmap;
        } catch (Throwable t) {
            Log.w(TAG, "View draw screenshot failed: " + t.getMessage());
            return null;
        }
    }

    private static byte[] compressJpeg(Bitmap source, int maxWidth, int quality) {
        int width = source.getWidth();
        int height = source.getHeight();
        if (width <= 0 || height <= 0) return null;

        Bitmap target = source;
        boolean scaled = false;
        if (maxWidth > 0 && width > maxWidth) {
            int targetHeight = Math.max(1, Math.round(height * (maxWidth / (float) width)));
            target = Bitmap.createScaledBitmap(source, maxWidth, targetHeight, true);
            scaled = true;
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        boolean ok = target.compress(Bitmap.CompressFormat.JPEG, quality, out);
        if (scaled && target != source) {
            try {
                target.recycle();
            } catch (Throwable ignored) {}
        }
        if (!ok || out.size() == 0) return null;
        return out.toByteArray();
    }
}
