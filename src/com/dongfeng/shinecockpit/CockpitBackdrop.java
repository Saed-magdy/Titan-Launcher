package com.dongfeng.shinecockpit;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.view.View;

import java.io.File;

/**
 * Native renderer for Widget Page backdrops:
 *  - Dark or Light gradient with any of 11 ambient tint palettes (or Auto-synced with headlights)
 *  - Or a single shared RGB_565 compressed device image wallpaper
 *
 * Pre-allocates shaders/rects only on size or theme change so onDraw allocates zero objects.
 */
public class CockpitBackdrop extends View {

    private static final float CANVAS_W = 960f;
    private static final float CANVAS_H = 1080f;
    public static final String WALLPAPER_FILE = "widget_wallpaper.jpg";

    private static final Object sWallLock = new Object();
    private static Bitmap sSharedWallpaper;
    private static boolean sWallpaperLoaded = false;

    private static final float[] AMBIENT_STOPS = new float[]{
            0f, 0.08f, 0.20f, 0.35f, 0.52f, 0.72f, 0.85f, 0.97f, 1f
    };
    private static final float[] GLOW_STOPS = new float[]{0f, 0.28f, 0.56f, 0.82f, 1f};
    private static final float[] FADE_STOPS = new float[]{0f, 0.20f, 0.38f, 0.52f, 0.62f, 0.72f, 1f};
    private static final int[] DARK_FADE_COLORS = new int[]{
            0x00000000, 0x1F000000, 0x59000000, 0xB8000000, 0xF0000000, 0xFF000000, 0xFF000000
    };
    private static final int[] LIGHT_FADE_COLORS = new int[]{
            0x00F5F7FA, 0x24F5F7FA, 0x66F5F7FA, 0xB8F5F7FA, 0xECF5F7FA, 0xFFF5F7FA, 0xFFF5F7FA
    };
    private static final int[] WALLPAPER_BAR_SCRIM = new int[]{0x00000000, 0x99000000, 0xE6000000};

    private final Paint mAmbientPaint = new Paint();
    private final Paint mGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mFadePaint = new Paint();
    private final Paint mBmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint mWallScrimPaint = new Paint();
    private final Rect mSrcRect = new Rect();
    private final Rect mDstRect = new Rect();

    private boolean mUseImage = false;
    private boolean mDark = true;
    private int mBaseColor = 0xFF000000;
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
        ensureWallpaperLoaded(context);
    }

    public static boolean hasWallpaper(Context ctx) {
        if (ctx == null) return false;
        File f = new File(ctx.getFilesDir(), WALLPAPER_FILE);
        return f.exists() && f.length() > 0L;
    }

    public static void ensureWallpaperLoaded(Context ctx) {
        if (ctx == null) return;
        synchronized (sWallLock) {
            if (sWallpaperLoaded) return;
            sWallpaperLoaded = true;
            loadWallpaperLocked(ctx);
        }
    }

    public static void reloadWallpaper(Context ctx) {
        if (ctx == null) return;
        synchronized (sWallLock) {
            if (sSharedWallpaper != null && !sSharedWallpaper.isRecycled()) {
                sSharedWallpaper.recycle();
            }
            sSharedWallpaper = null;
            sWallpaperLoaded = true;
            loadWallpaperLocked(ctx);
        }
    }

    public static void clearWallpaper(Context ctx) {
        if (ctx != null) {
            try {
                File f = new File(ctx.getFilesDir(), WALLPAPER_FILE);
                if (f.exists()) f.delete();
            } catch (Throwable ignored) {}
        }
        synchronized (sWallLock) {
            if (sSharedWallpaper != null && !sSharedWallpaper.isRecycled()) {
                sSharedWallpaper.recycle();
            }
            sSharedWallpaper = null;
            sWallpaperLoaded = true;
        }
    }

    private static void loadWallpaperLocked(Context ctx) {
        File f = new File(ctx.getFilesDir(), WALLPAPER_FILE);
        if (!f.exists() || f.length() <= 0L) return;
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            sSharedWallpaper = BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
        } catch (Throwable ignored) {
            sSharedWallpaper = null;
        }
    }

    public void refreshTheme() {
        int w = getWidth();
        int h = getHeight();
        if (w > 0 && h > 0) {
            rebuildShaders(w, h);
        }
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) return;
        rebuildShaders(w, h);
    }

    private void rebuildShaders(int w, int h) {
        ensureWallpaperLoaded(getContext());
        float s = w / CANVAS_W;
        if (s <= 0f) s = 1f;
        mCanvasBottom = Math.min(h, CANVAS_H * s);

        mUseImage = FluentTheme.isWidgetPageImageMode() && hasWallpaper(getContext());
        mDark = FluentTheme.isEffectiveDarkWidgetPage();
        mBaseColor = mUseImage ? 0xFF000000 : (mDark ? 0xFF000000 : 0xFFF5F7FA);

        if (mUseImage) {
            mWallScrimPaint.setShader(new LinearGradient(
                    0f, Math.max(0f, mCanvasBottom - 120f * s), 0f, mCanvasBottom,
                    WALLPAPER_BAR_SCRIM, null, Shader.TileMode.CLAMP));
            synchronized (sWallLock) {
                if (sSharedWallpaper != null && !sSharedWallpaper.isRecycled()) {
                    computeCenterCrop(sSharedWallpaper.getWidth(), sSharedWallpaper.getHeight(),
                            w, Math.round(mCanvasBottom));
                }
            }
            return;
        }

        String tint = FluentTheme.effectiveWidgetPageTint();
        int[] amb = getAmbientColors(tint, mDark);
        int[] glow = getGlowColors(tint, mDark);

        mAmbientPaint.setShader(new LinearGradient(0f, 0f, 0f, mCanvasBottom,
                amb, AMBIENT_STOPS, Shader.TileMode.CLAMP));

        mGlowCx = w * 0.5f;
        mGlowCy = (120f + 0.45f * 825f) * s;
        mGlowRx = 0.68f * CANVAS_W * s;
        mGlowRy = 0.56f * 825f * s;
        if (mGlowRx > 0f) {
            mGlowPaint.setShader(new RadialGradient(mGlowCx, mGlowCy, mGlowRx,
                    glow, GLOW_STOPS, Shader.TileMode.CLAMP));
        }

        mFadeTop = Math.min(mCanvasBottom, (CANVAS_H - 240f) * s);
        mFadeBottom = Math.max(mFadeTop + 1f, (CANVAS_H + 120f) * s);
        mFadePaint.setShader(new LinearGradient(0f, mFadeTop, 0f, mFadeBottom,
                mDark ? DARK_FADE_COLORS : LIGHT_FADE_COLORS, FADE_STOPS, Shader.TileMode.CLAMP));
    }

    private void computeCenterCrop(int bw, int bh, int vw, int vh) {
        if (bw <= 0 || bh <= 0 || vw <= 0 || vh <= 0) return;
        float viewRatio = (float) vw / (float) vh;
        float bmpRatio = (float) bw / (float) bh;
        if (bmpRatio > viewRatio) {
            int cropW = Math.round(bh * viewRatio);
            int left = Math.max(0, (bw - cropW) / 2);
            mSrcRect.set(left, 0, Math.min(bw, left + cropW), bh);
        } else {
            int cropH = Math.round(bw / viewRatio);
            int top = Math.max(0, (bh - cropH) / 2);
            mSrcRect.set(0, top, bw, Math.min(bh, top + cropH));
        }
        mDstRect.set(0, 0, vw, vh);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        canvas.drawColor(mBaseColor);
        if (mCanvasBottom <= 0f) return;

        if (mUseImage) {
            synchronized (sWallLock) {
                if (sSharedWallpaper != null && !sSharedWallpaper.isRecycled()) {
                    if (mDstRect.isEmpty()) {
                        computeCenterCrop(sSharedWallpaper.getWidth(), sSharedWallpaper.getHeight(),
                                w, Math.round(mCanvasBottom));
                    }
                    canvas.drawBitmap(sSharedWallpaper, mSrcRect, mDstRect, mBmpPaint);
                    canvas.drawRect(0f, Math.max(0f, mCanvasBottom - 120f), w, mCanvasBottom, mWallScrimPaint);
                    return;
                }
            }
        }

        canvas.drawRect(0f, 0f, w, mCanvasBottom, mAmbientPaint);

        if (mGlowRx > 0f && mGlowRy > 0f) {
            canvas.save();
            canvas.scale(1f, mGlowRy / mGlowRx, mGlowCx, mGlowCy);
            canvas.drawCircle(mGlowCx, mGlowCy, mGlowRx, mGlowPaint);
            canvas.restore();
        }

        if (mFadeTop < h) {
            canvas.drawRect(0f, mFadeTop, w, h, mFadePaint);
        }
    }

    private static int[] getAmbientColors(String tint, boolean dark) {
        int c1, c2, c3;
        if ("electric_blue".equals(tint)) {
            c1 = dark ? 0xFF111C24 : 0xFFEFF8FF; c2 = dark ? 0xFF233747 : 0xFFDDF0FF; c3 = dark ? 0xFF375770 : 0xFFC8E7FE;
        } else if ("mango".equals(tint)) {
            c1 = dark ? 0xFF221C0F : 0xFFFEF8EC; c2 = dark ? 0xFF44381E : 0xFFFCF1D8; c3 = dark ? 0xFF6A582F : 0xFFFAE8C1;
        } else if ("forest_green".equals(tint)) {
            c1 = dark ? 0xFF141E17 : 0xFFF1FAF4; c2 = dark ? 0xFF283C2F : 0xFFE2F5E8; c3 = dark ? 0xFF3E5F4A : 0xFFCFEFDC;
        } else if ("sport_orange".equals(tint)) {
            c1 = dark ? 0xFF221713 : 0xFFFEF5F1; c2 = dark ? 0xFF452F26 : 0xFFFDE9E0; c3 = dark ? 0xFF6C4A3C : 0xFFFBDACF;
        } else if ("crimson".equals(tint)) {
            c1 = dark ? 0xFF221619 : 0xFFFEF3F5; c2 = dark ? 0xFF442C31 : 0xFFFCE5EA; c3 = dark ? 0xFF6A454D : 0xFFFAD5DE;
        } else if ("deep_indigo".equals(tint)) {
            c1 = dark ? 0xFF1A1722 : 0xFFF6F4FE; c2 = dark ? 0xFF332E45 : 0xFFECE8FD; c3 = dark ? 0xFF51496C : 0xFFE1DAFB;
        } else if ("steel_grey".equals(tint)) {
            c1 = dark ? 0xFF171A1C : 0xFFF4F7F9; c2 = dark ? 0xFF2E3339 : 0xFFE8EDF2; c3 = dark ? 0xFF49515A : 0xFFDAE2EA;
        } else if ("obsidian".equals(tint)) {
            c1 = dark ? 0xFF1E1C17 : 0xFFFAF8F4; c2 = dark ? 0xFF3D372F : 0xFFF5F0E8; c3 = dark ? 0xFF5F5749 : 0xFFEFE6D9;
        } else if ("snow_white".equals(tint)) {
            c1 = dark ? 0xFF1E242D : 0xFFFFFFFF; c2 = dark ? 0xFF2D3644 : 0xFFF6F8FB; c3 = dark ? 0xFF434F61 : 0xFFE8EDF3;
        } else { // teal (Mint Lagoon default)
            c1 = dark ? 0xFF0F1E1C : 0xFFEEFAF8; c2 = dark ? 0xFF1F3B38 : 0xFFDAF4F0; c3 = dark ? 0xFF315D57 : 0xFFC2ECE6;
        }
        int base = dark ? 0xFF000000 : 0xFFF5F7FA;
        return new int[]{ base, base, c1, c2, c3, c2, c1, base, base };
    }

    private static int[] getGlowColors(String tint, boolean dark) {
        int rgb;
        if ("electric_blue".equals(tint)) rgb = 0x38BDF8;
        else if ("mango".equals(tint)) rgb = 0xF5B700;
        else if ("forest_green".equals(tint)) rgb = 0x8ED8A8;
        else if ("sport_orange".equals(tint)) rgb = 0xFF6B1A;
        else if ("crimson".equals(tint)) rgb = 0xF29CB0;
        else if ("deep_indigo".equals(tint)) rgb = 0xB7A6F6;
        else if ("steel_grey".equals(tint)) rgb = 0xA6B8CC;
        else if ("obsidian".equals(tint)) rgb = 0xD9C5A7;
        else if ("snow_white".equals(tint)) rgb = 0xE8EDF3;
        else rgb = 0x00D4FF; // teal (Cyan Blue)

        return new int[]{
                ((dark ? 0x6B : 0x52) << 24) | rgb,
                ((dark ? 0x8F : 0x44) << 24) | rgb,
                ((dark ? 0x57 : 0x24) << 24) | rgb,
                ((dark ? 0x1F : 0x0E) << 24) | rgb,
                rgb
        };
    }
}
