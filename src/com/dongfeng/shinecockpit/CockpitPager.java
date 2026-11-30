package com.dongfeng.shinecockpit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.Scroller;

import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight horizontal pager (no androidx). One child view per cockpit page.
 *
 * Behaviour:
 *  - The 3D/WebView page is never intercepted except in the 24dp edge strips,
 *    so OrbitControls keeps receiving drags.
 *  - Native pages can be swiped from anywhere.
 *  - Edge swipe (24dp) always wins, even over the 3D canvas.
 *  - Page indicator is drawn above the reserved climate bar.
 */
public class CockpitPager extends ViewGroup {

    public static final int TYPE_MAIN_3D = 0;
    public static final int TYPE_WIDGET = 1;
    public static final int TYPE_EMPTY = 2;

    public interface OnPageChangeListener {
        void onPageSelected(int index, int type);
    }

    public static final class Page {
        public final int id;
        public final int type;
        public final View view;

        Page(int id, int type, View view) {
            this.id = id;
            this.type = type;
            this.view = view;
        }
    }

    private static final int EDGE_SWIPE_DP = 24;
    private static final float EDGE_TOP_BASE = 100f;

    private final List<Page> mPages = new ArrayList<Page>();
    private final Scroller mScroller;
    private final VelocityTracker mVelocity;
    private final int mTouchSlop;
    private final int mMinFling;
    private final int mMaxFling;
    private final float mDensity;
    private float mScale = 1f;

    private final Paint mDotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mAccentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mIconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mHousePath = new Path();
    private final RectF mManagerRect = new RectF();
    private final RectF mBarRect = new RectF();

    private int mCurrent = 0;
    private int mHomeIndex = 0;
    private int mPendingIndex = -1;
    private int mSettlingTo = -1;
    private int mNotified = -1;

    private boolean mPagingEnabled = true;
    private boolean mEdgeGesture = false;
    private boolean mManagerTap = false;
    private boolean mDragging = false;
    private boolean mIsBeingDragged = false;

    private float mDownX;
    private float mDownY;
    private float mLastX;

    private OnPageChangeListener mListener;
    private Runnable mOnPageManagerClick;

    private float m3DHitLeft = 0f, m3DHitTop = 0f, m3DHitRight = 0f, m3DHitBottom = 0f;
    private boolean mHas3DHit = false;

    public CockpitPager(Context context) {
        super(context);
        setWillNotDraw(false);
        setClipChildren(true);
        setClipToPadding(true);
        mDensity = context.getResources().getDisplayMetrics().density;
        mScroller = new Scroller(context);
        mVelocity = VelocityTracker.obtain();
        ViewConfiguration vc = ViewConfiguration.get(context);
        mTouchSlop = vc.getScaledTouchSlop();
        mMinFling = vc.getScaledMinimumFlingVelocity() * 2;
        mMaxFling = vc.getScaledMaximumFlingVelocity();

        mDotPaint.setStyle(Paint.Style.FILL);
        mAccentPaint.setStyle(Paint.Style.FILL);
        mIconPaint.setColor(Color.parseColor("#E0E0E0"));
        mIconPaint.setStyle(Paint.Style.STROKE);
        mIconPaint.setStrokeWidth(dp(1.6f));
        mIconPaint.setStrokeCap(Paint.Cap.ROUND);
        mTextPaint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        mTextPaint.setStyle(Paint.Style.FILL);
        mTextPaint.setTextAlign(Paint.Align.LEFT);
    }

    private int dp(float v) {
        return Math.round(v * mDensity);
    }

    /** Base-pixel unit (design canvas is 960 x 1080). */
    private float bp(float v) {
        return v * mScale;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            mScale = Math.min(w / 960f, h / 1080f);
            if (mScale <= 0f) mScale = 1f;
        }
    }

    // ---------------------------------------------------------------- pages

    public int addPage(View view, int type, int pageId) {
        Page p = new Page(pageId, type, view);
        mPages.add(p);
        addView(view, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        requestLayout();
        invalidate();
        return mPages.size() - 1;
    }

    public int getPageCount() {
        return mPages.size();
    }

    public int getCurrentItem() {
        return mCurrent;
    }

    public int getPageType(int index) {
        if (index < 0 || index >= mPages.size()) return TYPE_EMPTY;
        return mPages.get(index).type;
    }

    public int getPageId(int index) {
        if (index < 0 || index >= mPages.size()) return -1;
        return mPages.get(index).id;
    }

    public View getPageView(int index) {
        if (index < 0 || index >= mPages.size()) return null;
        return mPages.get(index).view;
    }

    public int indexOfPageId(int pageId) {
        for (int i = 0; i < mPages.size(); i++) {
            if (mPages.get(i).id == pageId) return i;
        }
        return -1;
    }

    public boolean removePageAt(int index) {
        if (index <= 0 || index >= mPages.size()) return false;
        if (mPages.get(index).type == TYPE_MAIN_3D) return false;
        Page p = mPages.remove(index);
        removeView(p.view);
        if (mHomeIndex >= mPages.size()) mHomeIndex = 0;
        if (mCurrent >= mPages.size()) mCurrent = mPages.size() - 1;
        requestLayout();
        scrollTo(mCurrent * Math.max(1, getWidth()), 0);
        invalidate();
        mNotified = -1;
        notifyPage(mCurrent);
        return true;
    }

    public void setCurrentItem(int index, boolean smooth) {
        if (index < 0) index = 0;
        if (index >= mPages.size()) index = Math.max(0, mPages.size() - 1);
        if (getWidth() == 0) {
            mPendingIndex = index;
            mCurrent = index;
            return;
        }
        if (smooth) {
            smoothScrollTo(index);
        } else {
            mCurrent = index;
            scrollTo(index * getWidth(), 0);
            notifyPage(index);
            invalidate();
        }
    }

    public void setHomeIndex(int index) {
        mHomeIndex = index;
        invalidate();
    }

    public int getHomeIndex() {
        return mHomeIndex;
    }

    public void setPagingEnabled(boolean enabled) {
        mPagingEnabled = enabled;
        if (!enabled) {
            mScroller.forceFinished(true);
        }
    }

    public boolean isPagingEnabled() {
        return mPagingEnabled;
    }

    public void setOnPageChangeListener(OnPageChangeListener l) {
        mListener = l;
    }

    public void setOnPageManagerClick(Runnable r) {
        mOnPageManagerClick = r;
    }

    /** Rect of the 3D canvas in view fractions (0..1), reported by the WebView. */
    public void set3DHitRect(float left, float top, float right, float bottom) {
        m3DHitLeft = left;
        m3DHitTop = top;
        m3DHitRight = right;
        m3DHitBottom = bottom;
        mHas3DHit = right > left && bottom > top;
    }

    private void notifyPage(int index) {
        if (mNotified == index) return;
        mNotified = index;
        if (mListener != null) {
            mListener.onPageSelected(index, getPageType(index));
        }
    }

    // ------------------------------------------------------------- geometry

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(width, height);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(
                    MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int width = r - l;
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).layout(i * width, 0, (i + 1) * width, b - t);
        }
        if (mPendingIndex >= 0) {
            mCurrent = Math.min(mPendingIndex, Math.max(0, mPages.size() - 1));
            mPendingIndex = -1;
            scrollTo(mCurrent * width, 0);
            notifyPage(mCurrent);
        } else if (getScrollX() != mCurrent * width) {
            scrollTo(mCurrent * width, 0);
        }
    }

    private void smoothScrollTo(int page) {
        int width = getWidth();
        if (width == 0) return;
        int target = page * width;
        int dx = target - getScrollX();
        mScroller.startScroll(getScrollX(), 0, dx, 0, 280);
        mSettlingTo = page;
        postInvalidateOnAnimation();
    }

    @Override
    public void computeScroll() {
        if (mScroller.computeScrollOffset()) {
            scrollTo(mScroller.getCurrX(), 0);
            postInvalidateOnAnimation();
        } else if (mSettlingTo >= 0) {
            int page = mSettlingTo;
            mSettlingTo = -1;
            mCurrent = page;
            notifyPage(page);
            invalidate();
        }
    }

    // ---------------------------------------------------------------- touch

    private boolean isEdgeZone(float x, float y) {
        int edge = dp(EDGE_SWIPE_DP);
        if (x > edge && x < getWidth() - edge) return false;
        if (y < bp(EDGE_TOP_BASE)) return false;
        if (y > getHeight() - CockpitLayout.RESERVED_BOTTOM_PX - dp(12)) return false;
        return true;
    }

    private boolean isIn3D(float x, float y) {
        if (!mHas3DHit || getPageType(mCurrent) != TYPE_MAIN_3D) return false;
        float fx = x / Math.max(1f, getWidth());
        float fy = y / Math.max(1f, getHeight());
        return fx >= m3DHitLeft && fx <= m3DHitRight && fy >= m3DHitTop && fy <= m3DHitBottom;
    }

    private boolean isManagerHit(float x, float y) {
        return mManagerRect.contains(x, y);
    }

    /** Stops an in-flight settle and adopts the nearest page as current. */
    private void stopScroller() {
        if (mScroller.isFinished()) return;
        mScroller.forceFinished(true);
        mSettlingTo = -1;
        int p = Math.round((float) getScrollX() / Math.max(1, getWidth()));
        if (p < 0) p = 0;
        if (p > mPages.size() - 1) p = Math.max(0, mPages.size() - 1);
        mCurrent = p;
        notifyPage(p);
        invalidate();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        float x = ev.getX();
        float y = ev.getY();

        // The page-manager control stays reachable on every page, even while
        // widget editing has temporarily locked page swiping.
        if (action == MotionEvent.ACTION_DOWN) {
            mManagerTap = isManagerHit(x, y);
            if (mManagerTap) {
                mDownX = x;
                mDownY = y;
                mLastX = x;
                return true;
            }
        } else if (mManagerTap) {
            return true;
        }

        if (!mPagingEnabled) return false;

        if (action == MotionEvent.ACTION_DOWN) {
            mDownX = x;
            mDownY = y;
            mLastX = x;
            mEdgeGesture = false;
            mDragging = false;
            mIsBeingDragged = false;
            stopScroller();

            mVelocity.clear();
            mVelocity.addMovement(ev);
            if (mPages.size() < 2) return false;
            // Mark the edge strip but do NOT steal the gesture yet: a simple tap
            // on an edge control (climate buttons, car hotspots) must still reach
            // the WebView. Only a horizontal drag turns it into a page swipe.
            mEdgeGesture = isEdgeZone(x, y);
            return false;
        }

        if (action == MotionEvent.ACTION_MOVE) {
            if (mManagerTap) return true;
            if (mPages.size() < 2) return false;
            float dx = Math.abs(x - mDownX);
            float dy = Math.abs(y - mDownY);
            if (mEdgeGesture && dx > mTouchSlop && dx > dy) {
                mDragging = true;
                mIsBeingDragged = true;
                return true;
            }
            if (isIn3D(mDownX, mDownY)) {
                // Only the 3D car card keeps its gesture for OrbitControls.
                // Everywhere else on the 3D page (status bar, music card,
                // side/bottom margins) a horizontal swipe changes pages.
                return false;
            }
            if (dx > mTouchSlop && dx > dy * 1.3f) {
                mDragging = true;
                mIsBeingDragged = true;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        float x = ev.getX();
        float y = ev.getY();

        if (action == MotionEvent.ACTION_DOWN && isManagerHit(x, y)) {
            mManagerTap = true;
        }
        if (!mPagingEnabled && !mManagerTap) return false;

        if (action == MotionEvent.ACTION_DOWN) {
            mDownX = x;
            mLastX = x;
            mDownY = y;
            mDragging = false;
            stopScroller();
            return true;
        }

        mVelocity.addMovement(ev);

        if (action == MotionEvent.ACTION_MOVE) {
            if (mManagerTap) return true;
            float dx = mLastX - x;
            mLastX = x;
            if (Math.abs(dx) > 0.01f) mDragging = true;
            int target = getScrollX() + Math.round(dx);
            int max = (mPages.size() - 1) * getWidth();
            if (target < 0) target = target / 3;
            if (target > max) target = max + (target - max) / 3;
            scrollTo(target, 0);
            invalidate();
            return true;
        }

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (mManagerTap) {
                mManagerTap = false;
                if (action == MotionEvent.ACTION_UP && isManagerHit(x, y)
                        && mOnPageManagerClick != null) {
                    mOnPageManagerClick.run();
                }
                return true;
            }

            int page;
            if (mDragging) {
                mVelocity.computeCurrentVelocity(1000, mMaxFling);
                float vx = mVelocity.getXVelocity();
                if (Math.abs(vx) > mMinFling) {
                    page = vx < 0 ? mCurrent + 1 : mCurrent - 1;
                } else {
                    page = Math.round((float) getScrollX() / Math.max(1, getWidth()));
                }
            } else {
                page = mCurrent;
            }
            if (page < 0) page = 0;
            if (page > mPages.size() - 1) page = mPages.size() - 1;
            smoothScrollTo(page);
            mDragging = false;
            mEdgeGesture = false;
            mVelocity.clear();
            return true;
        }
        return true;
    }

    // ------------------------------------------------------------- drawing

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        drawIndicator(canvas);
    }

    private void drawIndicator(Canvas canvas) {
        if (getPageType(mCurrent) == TYPE_MAIN_3D) {
            drawMainIndicator(canvas);
        } else {
            drawNativePageBar(canvas);
        }
    }

    /**
     * 3D page: dots plus a small manager button, just above the climate bar
     * (below the 5 quick-app tiles) so it cannot collide with the clock or car.
     */
    private void drawMainIndicator(Canvas canvas) {
        float cy = CockpitLayout.contentBottom(getHeight()) - bp(22);
        float cx = getWidth() / 2f;
        float spacing = bp(22);
        float radius = bp(5);
        float total = (mPages.size() - 1) * spacing;
        float startX = cx - total / 2f;

        drawDots(canvas, startX, cy, spacing, radius);

        float btnR = bp(18);
        float btnX = mPages.size() >= 2
                ? startX + total + btnR + bp(10)
                : cx + btnR + bp(12);
        drawManagerCircle(canvas, btnX, cy, btnR);

        float pad = bp(6);
        mManagerRect.set(btnX - btnR - pad, cy - btnR - pad,
                btnX + btnR + pad, cy + btnR + pad);
    }

    /**
     * Widget pages: a real bottom bar with the page dots and a "Pages" button,
     * so a page can be set as Home or deleted from the page itself.
     * The bar ends 4px above the reserved climate band.
     */
    private void drawNativePageBar(Canvas canvas) {
        float bottom = CockpitLayout.contentBottom(getHeight());
        float cy = bottom - bp(30);
        float spacing = bp(22);
        float radius = bp(5);

        int count = Math.max(1, mPages.size());
        float dotsW = (count - 1) * spacing;
        float pillW = bp(132);
        float pillH = bp(48);
        float gap = bp(18);
        float groupW = dotsW + gap + pillW;
        float left = getWidth() / 2f - groupW / 2f;
        if (left < bp(16)) left = bp(16);

        drawDots(canvas, left, cy, spacing, radius);

        float pillLeft = left + dotsW + gap;
        float pillTop = cy - pillH / 2f;
        mBarRect.set(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH);
        float corner = pillH / 2f;

        mBarPaint.setStyle(Paint.Style.FILL);
        mBarPaint.setColor(Color.parseColor("#1E1E1E"));
        canvas.drawRoundRect(mBarRect, corner, corner, mBarPaint);
        mBarPaint.setStyle(Paint.Style.STROKE);
        mBarPaint.setStrokeWidth(Math.max(1f, bp(1)));
        mBarPaint.setColor(Color.parseColor("#333333"));
        canvas.drawRoundRect(mBarRect, corner, corner, mBarPaint);

        float gx = pillLeft + bp(22);
        float gw = bp(9);
        for (int i = -1; i <= 1; i++) {
            canvas.drawLine(gx - gw, cy + i * bp(5),
                    gx + gw, cy + i * bp(5), mIconPaint);
        }

        mTextPaint.setTextSize(bp(15));
        mTextPaint.setColor(Color.parseColor("#E0E0E0"));
        float baseline = cy - (mTextPaint.descent() + mTextPaint.ascent()) / 2f;
        canvas.drawText("Pages", pillLeft + bp(40), baseline, mTextPaint);

        float pad = bp(6);
        mManagerRect.set(pillLeft - pad, pillTop - pad,
                pillLeft + pillW + pad,
                Math.min(bottom - 1f, pillTop + pillH + pad));
    }

    private void drawDots(Canvas canvas, float startX, float cy, float spacing, float radius) {
        if (mPages.size() < 2) return;
        for (int i = 0; i < mPages.size(); i++) {
            float x = startX + i * spacing;
            if (i == mHomeIndex) {
                mAccentPaint.setColor(DarkPanel.ACCENT);
                canvas.drawCircle(x, cy, radius + bp(1.5f), mAccentPaint);
                // tiny house roof above the home dot
                mHousePath.reset();
                mHousePath.moveTo(x - bp(5), cy - bp(9));
                mHousePath.lineTo(x, cy - bp(13));
                mHousePath.lineTo(x + bp(5), cy - bp(9));
                mHousePath.close();
                canvas.drawPath(mHousePath, mAccentPaint);
            } else if (i == mCurrent) {
                mDotPaint.setColor(Color.parseColor("#FFFFFF"));
                canvas.drawCircle(x, cy, radius, mDotPaint);
            } else {
                mDotPaint.setColor(Color.parseColor("#555555"));
                canvas.drawCircle(x, cy, radius, mDotPaint);
            }
        }
    }

    private void drawManagerCircle(Canvas canvas, float btnX, float btnCy, float btnR) {
        mBarPaint.setStyle(Paint.Style.FILL);
        mBarPaint.setColor(Color.parseColor("#1E1E1E"));
        canvas.drawCircle(btnX, btnCy, btnR, mBarPaint);
        mBarPaint.setStyle(Paint.Style.STROKE);
        mBarPaint.setStrokeWidth(Math.max(1f, bp(1)));
        mBarPaint.setColor(Color.parseColor("#333333"));
        canvas.drawCircle(btnX, btnCy, btnR, mBarPaint);
        float gw = btnR * 0.4f;
        for (int i = -1; i <= 1; i++) {
            canvas.drawLine(btnX - gw, btnCy + i * (btnR * 0.28f),
                    btnX + gw, btnCy + i * (btnR * 0.28f), mIconPaint);
        }
    }
}
