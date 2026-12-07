package com.dongfeng.shinecockpit;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Windows 11 text field: a 4dp rounded surface with a 1dp border and a 2dp
 * accent underline that appears only while the field is focused.
 *
 * Implemented locally (no AndroidX) so the javac/dx build stays dependency-free.
 */
public final class FluentInputDrawable extends Drawable {

    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final RectF mLineRect = new RectF();
    private final float mRadius;
    private final float mStrokeW;
    private final float mLineH;
    private final int mBg;
    private final int mBorder;
    private final int mAccent;
    private boolean mFocused;

    public FluentInputDrawable(float radius, float strokeW, float lineH,
                               int bg, int border, int accent) {
        mRadius = radius;
        mStrokeW = strokeW;
        mLineH = lineH;
        mBg = bg;
        mBorder = border;
        mAccent = accent;
        mFill.setStyle(Paint.Style.FILL);
        mStroke.setStyle(Paint.Style.STROKE);
        mStroke.setStrokeWidth(strokeW);
        mLine.setStyle(Paint.Style.FILL);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        float inset = mStrokeW / 2f;
        mRect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);

        mFill.setColor(mBg);
        canvas.drawRoundRect(mRect, mRadius, mRadius, mFill);

        mStroke.setColor(mFocused ? mAccent : mBorder);
        canvas.drawRoundRect(mRect, mRadius, mRadius, mStroke);

        if (mFocused) {
            float lineW = Math.max(0f, mRect.width() - 2f * mRadius);
            if (lineW > 0f) {
                float cx = mRect.centerX();
                float bottom = mRect.bottom - mStrokeW;
                mLineRect.set(cx - lineW / 2f, bottom - mLineH,
                        cx + lineW / 2f, bottom);
                mLine.setColor(mAccent);
                float r = mLineH / 2f;
                canvas.drawRoundRect(mLineRect, r, r, mLine);
            }
        }
    }

    @Override
    protected boolean onStateChange(int[] state) {
        boolean focused = false;
        for (int s : state) {
            if (s == android.R.attr.state_focused) {
                focused = true;
                break;
            }
        }
        if (focused != mFocused) {
            mFocused = focused;
            invalidateSelf();
            return true;
        }
        return false;
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    public void setAlpha(int alpha) {
        mFill.setAlpha(alpha);
        mStroke.setAlpha(alpha);
        mLine.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        mFill.setColorFilter(cf);
        mStroke.setColorFilter(cf);
        mLine.setColorFilter(cf);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
