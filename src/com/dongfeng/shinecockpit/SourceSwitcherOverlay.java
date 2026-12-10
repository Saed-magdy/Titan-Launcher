package com.dongfeng.shinecockpit;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.Toast;

import com.dongfeng.shinecockpit.shinewave.core.AudioSourceType;

/**
 * Windows 11 Fluent context menu shown over every other app when the
 * steering MODE button cycles ShineWave sources.
 *
 * One plain flyout window, drawn with the launcher's own FluentTheme tokens
 * (flyout surface, border, text, accent, fonts), so Light / Dark / Auto and
 * the accent color apply exactly like every other launcher window. Five
 * menu rows - icon plus source name - in a large, easy-to-read panel. The
 * focused row changes color (accent fill, accent icon and label), a small
 * accent dot marks the source that is actually playing, and a 4 dp accent
 * stroke sweeps clockwise around the focused row's border for the
 * two-second auto-confirm. No blur, no shadows, no per-frame allocation,
 * no extra window.
 */
public final class SourceSwitcherOverlay {

    // Failsafe only: the host normally dismisses it when the 2 s commit runs.
    private static final long HIDE_DELAY_MS = 3000L;

    // Design-space size of the flyout; everything is scaled from these units.
    static final float BASE_W = 560f;
    // Window padding 12 top/bottom + 5 rows of 84 + 4 gaps of 4.
    static final float BASE_H = 460f;
    private static final float WIN_PAD = 12f;
    private static final float ROW_H = 84f;
    private static final float ROW_GAP = 4f;
    private static final float ROW_W = BASE_W - WIN_PAD * 2f;

    private static SourceSwitcherOverlay sInstance;

    public static void showOrUpdate(Context ctx, AudioSourceType source, long confirmMs) {
        showOrUpdate(ctx, source, null, confirmMs);
    }

    public static void showOrUpdate(Context ctx, AudioSourceType source,
                                    AudioSourceType active, long confirmMs) {
        if (ctx == null || source == null) return;
        try {
            if (sInstance == null) {
                sInstance = new SourceSwitcherOverlay(ctx.getApplicationContext());
            }
            sInstance.show(source, active, confirmMs);
        } catch (Throwable ignored) {
        }
    }

    public static void dismiss() {
        try {
            if (sInstance != null) sInstance.hideAnimated();
        } catch (Throwable ignored) {
        }
    }

    static String labelKeyFor(AudioSourceType s) {
        if (s == null) return "source_bluetooth";
        switch (s) {
            case LOCAL_MUSIC: return "source_local";
            case CAR_RADIO: return "source_car_radio";
            case INTERNET_RADIO: return "source_internet";
            case EXTERNAL_APP: return "source_external";
            case BLUETOOTH:
            default: return "source_bluetooth";
        }
    }

    private final Context ctx;
    private final WindowManager wm;
    private final FrameLayout root;
    private final SwitcherView card;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideRunnable = new Runnable() {
        @Override public void run() { hideAnimated(); }
    };
    private final Runnable removeRunnable = new Runnable() {
        @Override public void run() { removeNow(); }
    };
    private boolean showing = false;

    private SourceSwitcherOverlay(Context context) {
        ctx = context;
        wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        root = new FrameLayout(ctx);
        root.setBackgroundColor(0x00000000);
        card = new SwitcherView(ctx);
        root.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void show(AudioSourceType source, AudioSourceType active, long confirmMs) {
        card.refreshLabels();
        card.setActive(active);
        card.setSelected(source);
        card.restartProgress(confirmMs);
        handler.removeCallbacks(hideRunnable);
        handler.removeCallbacks(removeRunnable);
        if (!showing) {
            if (root.getParent() != null) {
                // The 160 ms exit was still running: revive the attached
                // window instead of trying to add it twice.
                try { root.animate().cancel(); } catch (Throwable ignored) {}
                root.setAlpha(1f);
                root.setScaleX(1f);
                root.setScaleY(1f);
                showing = true;
            } else {
                WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                                : WindowManager.LayoutParams.TYPE_PHONE,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT);
                lp.gravity = Gravity.CENTER;
                try {
                    wm.addView(root, lp);
                    showing = true;
                    root.setAlpha(0f);
                    root.setScaleX(0.97f);
                    root.setScaleY(0.97f);
                    root.animate().alpha(1f).scaleX(1f).scaleY(1f)
                            .setDuration(170).start();
                } catch (Throwable ignored) {
                    showing = false;
                    showToastFallback(source);
                    return;
                }
            }
        } else {
            try { root.animate().cancel(); } catch (Throwable ignored) {}
            root.setAlpha(1f);
            root.setScaleX(1f);
            root.setScaleY(1f);
        }
        handler.postDelayed(hideRunnable, HIDE_DELAY_MS);
    }

    private void showToastFallback(AudioSourceType source) {
        try {
            Toast.makeText(ctx, FluentTheme.t(labelKeyFor(source)), Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    private void hideAnimated() {
        handler.removeCallbacks(hideRunnable);
        handler.removeCallbacks(removeRunnable);
        if (card != null) card.stopProgress();
        if (!showing && root.getParent() == null) return;
        showing = false;
        try {
            root.animate().cancel();
            root.animate().alpha(0f).scaleX(0.98f).scaleY(0.98f)
                    .setDuration(160).start();
        } catch (Throwable ignored) {
        }
        handler.postDelayed(removeRunnable, 160);
    }

    private void removeNow() {
        handler.removeCallbacks(removeRunnable);
        try {
            if (root.getParent() != null) wm.removeViewImmediate(root);
        } catch (Throwable ignored) {
        }
    }

    /** The flyout menu; drawn in a fixed 560 x 460 design space. */
    static final class SwitcherView extends View {

        private final String[] labels = new String[5];

        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderProgressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path iconPath = new Path();
        private final Path borderProgressPath = new Path();
        private final Path borderProgressSegment = new Path();
        private final RectF oval = new RectF();
        private final RectF rect = new RectF();
        private final float[] weights = new float[5];

        private PathMeasure borderProgressMeasure;
        private float borderProgressLength = 0f;

        private int activeIndex = -1;
        private int selectedIndex = 1;
        private float displayIndex = 1f;
        private boolean hasSelection = false;
        private boolean rtl = false;
        private ValueAnimator indexAnimator;
        private ValueAnimator progressAnimator;
        private float progress = 0f;
        private long confirmMs = 2000L;

        SwitcherView(Context context) {
            super(context);
            fillPaint.setStyle(Paint.Style.FILL);
            borderPaint.setStyle(Paint.Style.STROKE);
            textPaint.setTextAlign(Paint.Align.CENTER);
            iconPaint.setStyle(Paint.Style.STROKE);
            iconPaint.setStrokeCap(Paint.Cap.ROUND);
            iconPaint.setStrokeJoin(Paint.Join.ROUND);
            borderProgressPaint.setStyle(Paint.Style.STROKE);
            borderProgressPaint.setStrokeCap(Paint.Cap.ROUND);
            borderProgressPaint.setStrokeJoin(Paint.Join.ROUND);
            borderProgressPaint.setStrokeWidth(4f);

            // One cached rounded-rect contour for a menu row. Per frame we
            // only rewind a segment path and extract [0 .. length * progress].
            rect.set(0f, 0f, ROW_W, ROW_H);
            borderProgressPath.addRoundRect(rect, 8f, 8f, Path.Direction.CW);
            borderProgressMeasure = new PathMeasure(borderProgressPath, false);
            borderProgressLength = borderProgressMeasure.getLength();
            refreshLabels();
        }

        void refreshLabels() {
            rtl = FluentTheme.isRtl();
            AudioSourceType[] order = AudioSourceType.values();
            for (int i = 0; i < order.length && i < labels.length; i++) {
                labels[i] = FluentTheme.t(labelKeyFor(order[i]));
            }
            invalidate();
        }

        /** The source actually playing right now; gets the accent dot. */
        void setActive(AudioSourceType source) {
            int idx = source != null ? source.ordinal() : -1;
            if (idx < 0 || idx > 4) idx = -1;
            if (activeIndex != idx) {
                activeIndex = idx;
                invalidate();
            }
        }

        void setSelected(AudioSourceType source) {
            int idx = source != null ? source.ordinal() : 1;
            if (idx < 0 || idx > 4) idx = 1;
            if (!hasSelection) {
                hasSelection = true;
                selectedIndex = idx;
                displayIndex = idx;
                invalidate();
                return;
            }
            selectedIndex = idx;
            if (indexAnimator != null) indexAnimator.cancel();
            if (Math.abs(displayIndex - idx) < 0.01f) {
                displayIndex = idx;
                invalidate();
                return;
            }
            // A wrap from the last source to the first should not scroll the
            // highlight backwards through every row in 260 ms.
            if (Math.abs(displayIndex - idx) > 2.2f) {
                displayIndex = idx;
                invalidate();
                return;
            }
            indexAnimator = ValueAnimator.ofFloat(displayIndex, idx);
            indexAnimator.setDuration(260);
            indexAnimator.setInterpolator(new DecelerateInterpolator(1.8f));
            indexAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator a) {
                    displayIndex = (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            indexAnimator.start();
        }

        void restartProgress(long ms) {
            if (progressAnimator != null) progressAnimator.cancel();
            confirmMs = Math.max(300L, ms);
            progress = 0f;
            progressAnimator = ValueAnimator.ofFloat(0f, 1f);
            progressAnimator.setDuration(confirmMs);
            progressAnimator.setInterpolator(new LinearInterpolator());
            progressAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator a) {
                    progress = (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            progressAnimator.start();
            invalidate();
        }

        void stopProgress() {
            if (progressAnimator != null) {
                progressAnimator.cancel();
                progressAnimator = null;
            }
            progress = 0f;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            float density = getResources().getDisplayMetrics().density;
            float maxW = Math.min(w * 0.86f, 760f * density);
            float maxH = h * 0.68f;
            float winW = Math.min(maxW, maxH * BASE_W / BASE_H);
            if (winW < 300f * density) winW = Math.min(w * 0.92f, 300f * density);
            if (winW <= 0f) return;
            float s = winW / BASE_W;
            float winH = BASE_H * s;
            float left = (w - winW) / 2f;
            float top = (h - winH) / 2f;

            // Requested physical stroke width: 4 dp. The canvas itself is
            // scaled to fit, so compensate for that outer scale.
            borderProgressPaint.setStrokeWidth(4f * density / s);

            for (int i = 0; i < 5; i++) {
                float d = Math.abs(i - displayIndex);
                weights[i] = Math.max(0f, 1f - Math.min(1f, d));
            }

            canvas.save();
            canvas.translate(left, top);
            canvas.scale(s, s);
            drawMenu(canvas);
            canvas.restore();
        }

        private void drawMenu(Canvas canvas) {
            int accent = FluentTheme.accent();
            int softAlpha = (FluentTheme.accentSoft() >>> 24) & 0xFF;

            // Flyout window: same solid surface and border as launcher menus.
            rect.set(0f, 0f, BASE_W, BASE_H);
            fillPaint.setColor(FluentTheme.flyout());
            canvas.drawRoundRect(rect, 8f, 8f, fillPaint);
            borderPaint.setColor(FluentTheme.border());
            borderPaint.setStrokeWidth(1.2f);
            canvas.drawRoundRect(rect, 8f, 8f, borderPaint);

            int textColor = FluentTheme.text();
            int dimColor = FluentTheme.textDim();
            for (int i = 0; i < 5; i++) {
                drawRow(canvas, i, WIN_PAD + i * (ROW_H + ROW_GAP),
                        weights[i], accent, softAlpha, textColor, dimColor);
            }
        }

        private void drawRow(Canvas canvas, int i, float y, float t, int accent,
                             int softAlpha, int textColor, int dimColor) {
            float x0 = WIN_PAD;
            float x1 = WIN_PAD + ROW_W;
            boolean active = (i == activeIndex);

            // Focused row: accent-tinted fill behind the whole row.
            if (t > 0.01f) {
                rect.set(x0, y, x1, y + ROW_H);
                fillPaint.setColor(withAlpha(accent, (int) (softAlpha * t)));
                canvas.drawRoundRect(rect, 6f, 6f, fillPaint);
            }

            float cy = y + ROW_H / 2f;
            float startPadX = rtl ? x1 - 20f : x0 + 20f;
            float iconSize = 28f;
            float iconCx = rtl ? startPadX - iconSize / 2f : startPadX + iconSize / 2f;
            drawIcon(canvas, i, iconCx, cy, iconSize, accent,
                    Math.max(t, active ? 1f : 0f), dimColor);

            // Label changes color on the focused row.
            float labelX = rtl ? iconCx - iconSize / 2f - 18f : iconCx + iconSize / 2f + 18f;
            drawTextVC(canvas, labels[i], labelX, cy + 2f, 31.5f,
                    mixColor(textColor, accent, t), t > 0.5f,
                    rtl ? Paint.Align.RIGHT : Paint.Align.LEFT, ROW_W - 110f);

            // Small accent dot on the row that is actually playing.
            if (active) {
                float dotX = rtl ? x0 + 24f : x1 - 24f;
                fillPaint.setColor(accent);
                canvas.drawCircle(dotX, cy, 5f, fillPaint);
            }

            // Two-second auto-confirm: accent stroke sweeps clockwise around
            // the focused row's border. Restarted on every MODE press.
            if (t > 0.98f) drawBorderProgress(canvas, x0, y, accent);
        }

        private void drawBorderProgress(Canvas canvas, float x0, float y, int accent) {
            if (borderProgressMeasure == null || borderProgressLength <= 0f) return;
            float p = Math.max(0f, Math.min(1f, progress));
            if (p <= 0f) return;

            borderProgressSegment.rewind();
            if (!borderProgressMeasure.getSegment(0f, borderProgressLength * p,
                    borderProgressSegment, true)) return;

            borderProgressPaint.setColor(accent);
            canvas.save();
            canvas.translate(x0, y);
            canvas.drawPath(borderProgressSegment, borderProgressPaint);
            canvas.restore();
        }

        private void drawTextVC(Canvas canvas, String text, float x, float centerY,
                                float size, int color, boolean bold, Paint.Align align,
                                float maxWidth) {
            if (text == null) return;
            textPaint.setTextAlign(align);
            textPaint.setColor(color);
            textPaint.setTypeface(typefaceFor(text, bold));
            textPaint.setTextSize(size);
            float width = textPaint.measureText(text);
            if (width > maxWidth && width > 0f) {
                textPaint.setTextSize(size * (maxWidth / width));
            }
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float baseline = centerY - (fm.ascent + fm.descent) / 2f;
            canvas.drawText(text, x, baseline, textPaint);
        }

        private Typeface typefaceFor(String text, boolean bold) {
            if (containsArabic(text)) {
                return FluentTheme.typefaceArabic(getContext(), bold);
            }
            if ("ru".equals(FluentTheme.getLang())) {
                return Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL);
            }
            return FluentTheme.typefaceLatin(getContext(), bold);
        }

        private static boolean containsArabic(String text) {
            if (text == null) return false;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c >= 0x0600 && c <= 0x06FF) return true;
            }
            return false;
        }

        private static int withAlpha(int color, int alpha) {
            return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
        }

        /** Linear interpolation of ARGB, used for the sliding row highlight. */
        private static int mixColor(int a, int b, float t) {
            if (t <= 0f) return a;
            if (t >= 1f) return b;
            int aa = (a >>> 24) & 0xFF;
            int ar = (a >> 16) & 0xFF;
            int ag = (a >> 8) & 0xFF;
            int ab = a & 0xFF;
            int ba = (b >>> 24) & 0xFF;
            int br = (b >> 16) & 0xFF;
            int bg = (b >> 8) & 0xFF;
            int bb = b & 0xFF;
            int oa = (int) (aa + (ba - aa) * t + 0.5f);
            int or = (int) (ar + (br - ar) * t + 0.5f);
            int og = (int) (ag + (bg - ag) * t + 0.5f);
            int ob = (int) (ab + (bb - ab) * t + 0.5f);
            return (oa << 24) | (or << 16) | (og << 8) | ob;
        }

        /** Five consistent 24x24 line icons, scaled without bitmap assets. */
        private void drawIcon(Canvas canvas, int which, float cx, float cy,
                              float size, int accent, float weight, int dimColor) {
            canvas.save();
            canvas.translate(cx - size / 2f, cy - size / 2f);
            canvas.scale(size / 24f, size / 24f);
            iconPaint.setColor(mixColor(dimColor, accent, weight));
            iconPaint.setStrokeWidth(2.0f);
            iconPaint.setStyle(Paint.Style.STROKE);
            iconPath.reset();
            switch (which) {
                case 0: { // local music / USB: eighth note
                    iconPaint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(8.5f, 17.6f, 2.7f, iconPaint);
                    iconPaint.setStyle(Paint.Style.STROKE);
                    iconPath.moveTo(11.0f, 17.6f);
                    iconPath.lineTo(11.0f, 5.4f);
                    iconPath.cubicTo(14.4f, 5.4f, 17.6f, 6.8f, 18.6f, 9.6f);
                    iconPath.lineTo(18.6f, 13.2f);
                    canvas.drawPath(iconPath, iconPaint);
                    break;
                }
                case 1: { // Bluetooth rune
                    iconPath.moveTo(12f, 2.2f);
                    iconPath.lineTo(18.2f, 7.2f);
                    iconPath.lineTo(7.0f, 17.2f);
                    iconPath.moveTo(12f, 2.2f);
                    iconPath.lineTo(7.0f, 7.2f);
                    iconPath.lineTo(18.2f, 17.2f);
                    iconPath.moveTo(12f, 2.2f);
                    iconPath.lineTo(12f, 21.8f);
                    canvas.drawPath(iconPath, iconPaint);
                    break;
                }
                case 2: { // broadcast tower
                    iconPaint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(12f, 4.6f, 1.5f, iconPaint);
                    iconPaint.setStyle(Paint.Style.STROKE);
                    iconPath.moveTo(12f, 6.4f);
                    iconPath.lineTo(8.0f, 21f);
                    iconPath.moveTo(12f, 6.4f);
                    iconPath.lineTo(16f, 21f);
                    iconPath.moveTo(9.7f, 15.6f);
                    iconPath.lineTo(14.3f, 15.6f);
                    iconPath.moveTo(7f, 21f);
                    iconPath.lineTo(17f, 21f);
                    canvas.drawPath(iconPath, iconPaint);
                    drawWave(canvas, 4.6f, 4.2f, 135f);
                    drawWave(canvas, 4.6f, 4.2f, -45f);
                    drawWave(canvas, 4.6f, 7.0f, 135f);
                    drawWave(canvas, 4.6f, 7.0f, -45f);
                    break;
                }
                case 3: { // internet globe
                    canvas.drawCircle(12f, 12f, 9f, iconPaint);
                    oval.set(7.4f, 3f, 16.6f, 21f);
                    canvas.drawOval(oval, iconPaint);
                    canvas.drawLine(3f, 12f, 21f, 12f, iconPaint);
                    break;
                }
                default: { // external media apps: 2x2 grid
                    rect.set(3.8f, 3.8f, 10.2f, 10.2f);
                    canvas.drawRoundRect(rect, 1.8f, 1.8f, iconPaint);
                    rect.set(13.8f, 3.8f, 10.2f, 10.2f);
                    canvas.drawRoundRect(rect, 1.8f, 1.8f, iconPaint);
                    rect.set(3.8f, 13.8f, 10.2f, 20.2f);
                    canvas.drawRoundRect(rect, 1.8f, 1.8f, iconPaint);
                    rect.set(13.8f, 13.8f, 20.2f, 20.2f);
                    canvas.drawRoundRect(rect, 1.8f, 1.8f, iconPaint);
                    break;
                }
            }
            canvas.restore();
        }

        private void drawWave(Canvas canvas, float cy, float radius, float start) {
            oval.set(12f - radius, cy - radius, 12f + radius, cy + radius);
            canvas.drawArc(oval, start, 90f, false, iconPaint);
        }
    }
}
