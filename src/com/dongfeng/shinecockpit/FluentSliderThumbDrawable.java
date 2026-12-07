package com.dongfeng.shinecockpit;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * Windows 11 settings slider thumb: white 20dp outer ring with a 10dp accent
 * centre dot. The Quick Settings slider uses a different, solid 9dp thumb and
 * is intentionally not unified with this control.
 */
public final class FluentSliderThumbDrawable extends Drawable {

    private final Paint mRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mRingStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mDot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int mOuterPx;
    private final int mDotPx;
    private final int mAccent;

    public FluentSliderThumbDrawable(int outerPx, int dotPx, int accent) {
        mOuterPx = Math.max(2, outerPx);
        mDotPx = Math.max(2, dotPx);
        mAccent = accent;
        mRing.setStyle(Paint.Style.FILL);
        mRing.setColor(0xFFFFFFFF);
        mRingStroke.setStyle(Paint.Style.STROKE);
        mRingStroke.setStrokeWidth(1f);
        mRingStroke.setColor(0x33000000);
        mDot.setStyle(Paint.Style.FILL);
        mDot.setColor(accent);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        float cx = b.exactCenterX();
        float cy = b.exactCenterY();
        float outer = Math.min(b.width(), b.height()) / 2f - 1f;
        if (outer <= 0f) return;
        canvas.drawCircle(cx, cy, outer, mRing);
        canvas.drawCircle(cx, cy, outer - 0.5f, mRingStroke);
        float dot = Math.min(outer, mDotPx / 2f);
        canvas.drawCircle(cx, cy, dot, mDot);
    }

    @Override
    public int getIntrinsicWidth() {
        return mOuterPx;
    }

    @Override
    public int getIntrinsicHeight() {
        return mOuterPx;
    }

    @Override
    public void setAlpha(int alpha) {
        mRing.setAlpha(alpha);
        mRingStroke.setAlpha(alpha);
        mDot.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        mRing.setColorFilter(cf);
        mRingStroke.setColorFilter(cf);
        mDot.setColorFilter(cf);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
