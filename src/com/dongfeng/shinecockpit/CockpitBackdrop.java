package com.dongfeng.shinecockpit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/**
 * Native reproduction of the 3D page backdrop, so widget pages look exactly
 * like the cockpit screen behind the car model.
 *
 * Layers copied from {@code assets/css/cockpit-theme.css}:
 *  - {@code .bg-ambient-layer}          vertical petrol-green gradient
 *  - {@code .petroleum-ambient-glow}    radial teal glow (68% x 56% at 50%/45%)
 *  - {@code .bottom-seamless-gradient}  black fade into the climate bar
 *
 * The shaders are rebuilt only when the view size changes, so drawing a frame
 * allocates nothing (important on the 3 GB head unit).
 */
public class CockpitBackdrop extends View {

    /** Design canvas the CSS values are expressed against. */
    private static final float CANVAS_W = 960f;
    private static final float CANVAS_H = 1080f;

    private static final int[] AMBIENT_COLORS = new int[]{
            0xFF000000, // 0%
            0xFF000000, // 8%
            0xFF032422, // 20%
            0xFF0C4F4C, // 35%
            0xFF14706A, // 52%
            0xFF0C4F4C, // 72%
            0xFF032422, // 85%
            0xFF000000, // 97%
            0xFF000000  // 100%
    };

    private static final float[] AMBIENT_STOPS = new float[]{
            0f, 0.08f, 0.20f, 0.35f, 0.52f, 0.72f, 0.85f, 0.97f, 1f
    };

    private static final int[] GLOW_COLORS = new int[]{
            0x6B2DD4BF, // rgba(45, 212, 191, 0.42)
            0x8F149488, // rgba(20, 148, 136, 0.56)
            0x570C5C56, // rgba(12, 92, 86, 0.34)
            0x1F041E1C, // rgba(4, 30, 28, 0.12)
            0x00041E1C
    };

    private static final float[] GLOW_STOPS = new float[]{0f, 0.28f, 0.56f, 0.82f, 1f};

    private static final int[] FADE_COLORS = new int[]{
            0x00000000,
            0x1F000000,
            0x59000000,
            0xB8000000,
            0xF0000000,
            0xFF000000,
            0xFF000000
    };

    private static final float[] FADE_STOPS = new float[]{0f, 0.20f, 0.38f, 0.52f, 0.62f, 0.72f, 1f};

    private final Paint mAmbientPaint = new Paint();
    private final Paint mGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mFadePaint = new Paint();

    private float mGlowCx;
    private float mGlowCy;
    private float mGlowRx;
    private float mGlowRy;
    private float mFadeTop;
    private float mFadeBottom;
    private float mCanvasBottom;

    public CockpitBackdrop(Context context) {
        super(context);
        setWillNotDraw(false);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) return;

        // The WebView canvas is 960 x 1080 scaled to the view width; anything
        // below it (the reserved climate band) stays plain black.
        float s = w / CANVAS_W;
        if (s <= 0f) s = 1f;
        mCanvasBottom = Math.min(h, CANVAS_H * s);

        mAmbientPaint.setShader(new LinearGradient(0f, 0f, 0f, mCanvasBottom,
                AMBIENT_COLORS, AMBIENT_STOPS, Shader.TileMode.CLAMP));

        // .petroleum-ambient-glow: 960x825 box at top 120px, centred,
        // ellipse radii 68% of 960 and 56% of 825, centre at 45% of the box.
        mGlowCx = w * 0.5f;
        mGlowCy = (120f + 0.45f * 825f) * s;
        mGlowRx = 0.68f * CANVAS_W * s;
        mGlowRy = 0.56f * 825f * s;
        if (mGlowRx > 0f) {
            mGlowPaint.setShader(new RadialGradient(mGlowCx, mGlowCy, mGlowRx,
                    GLOW_COLORS, GLOW_STOPS, Shader.TileMode.CLAMP));
        }

        // .bottom-seamless-gradient: 360px tall, shifted 120px below the edge.
        mFadeTop = Math.min(mCanvasBottom, (CANVAS_H - 240f) * s);
        mFadeBottom = Math.max(mFadeTop + 1f, (CANVAS_H + 120f) * s);
        mFadePaint.setShader(new LinearGradient(0f, mFadeTop, 0f, mFadeBottom,
                FADE_COLORS, FADE_STOPS, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        // Deep black base, then the ambient gradient over the 1080px canvas.
        canvas.drawColor(0xFF000000);
        if (mCanvasBottom <= 0f) return;
        canvas.drawRect(0f, 0f, w, mCanvasBottom, mAmbientPaint);

        if (mGlowRx > 0f && mGlowRy > 0f) {
            canvas.save();
            // Squash the circular shader into the CSS ellipse.
            canvas.scale(1f, mGlowRy / mGlowRx, mGlowCx, mGlowCy);
            canvas.drawCircle(mGlowCx, mGlowCy, mGlowRx, mGlowPaint);
            canvas.restore();
        }

        if (mFadeTop < h) {
            canvas.drawRect(0f, mFadeTop, w, h, mFadePaint);
        }
    }
}
