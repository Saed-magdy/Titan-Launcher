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
import android.view.animation.DecelerateInterpolator;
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

    public interface OnPageBarActionListener {
        void onSetHome();
        void onAddPage();
        void onDeletePage();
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

    private static final int EDGE_SWIPE_DP = 72;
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
    private final RectF mPillRect = new RectF();
    private final RectF mHomeBtnRect = new RectF();
    private final RectF mAddBtnRect = new RectF();
    private final RectF mDelBtnRect = new RectF();
    private final List<RectF> mDotRects = new ArrayList<RectF>();

    private int mCurrent = 0;
    private int mHomeIndex = 0;
    private int mPendingIndex = -1;
    private int mSettlingTo = -1;
    private int mNotified = -1;

    private boolean mPagingEnabled = true;
    private boolean mModalBlocking = false;
    private boolean mEdgeGesture = false;
    private int mBarTapTarget = -1; // -1=none, 100=home, 101=add, 102=del, 0..N=dot
    private boolean mDragging = false;
    private boolean mIsBeingDragged = false;
    private boolean mAutoSettled = false;

    private float mDownX;
    private float mDownY;
    private float mLastX;

    private OnPageChangeListener mListener;
    private Runnable mOnPageManagerClick;
    private OnPageBarActionListener mBarActionListener;

    public void setOnPageBarActionListener(OnPageBarActionListener l) {
        mBarActionListener = l;
    }

    public void setModalBlocking(boolean blocking) {
        if (mModalBlocking != blocking) {
            mModalBlocking = blocking;
            invalidate();
        }
    }

    private float m3DHitLeft = 0f, m3DHitTop = 0f, m3DHitRight = 0f, m3DHitBottom = 0f;
    private boolean mHas3DHit = false;

    public CockpitPager(Context context) {
        super(context);
        setWillNotDraw(false);
        setClipChildren(true);
        setClipToPadding(true);
        mDensity = context.getResources().getDisplayMetrics().density;
        mScroller = new Scroller(context, new DecelerateInterpolator(2.2f));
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

    public void smoothScrollTo(int page) {
        int width = getWidth();
        if (width == 0) return;
        if (page < 0) page = 0;
        if (page >= mPages.size()) page = Math.max(0, mPages.size() - 1);
        int target = page * width;
        int dx = target - getScrollX();
        if (dx == 0) {
            mSettlingTo = -1;
            mCurrent = page;
            notifyPage(page);
            invalidate();
            return;
        }
        mScroller.startScroll(getScrollX(), 0, dx, 0, 240);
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

    private boolean isModalBlockedHere() {
        return mModalBlocking && getPageType(mCurrent) == TYPE_MAIN_3D;
    }

    private int hitBarTarget(float x, float y) {
        if (isModalBlockedHere()) return -1;
        if (mManagerRect.contains(x, y)) return 103;
        for (int i = 0; i < mDotRects.size(); i++) {
            if (mDotRects.get(i).contains(x, y)) return i;
        }
        return -1;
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
    public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
        if (disallowIntercept && getPageType(mCurrent) == TYPE_MAIN_3D) {
            return;
        }
        super.requestDisallowInterceptTouchEvent(disallowIntercept);
    }

    private boolean canSwipeDelta(float signedDeltaX) {
        if (signedDeltaX > 0f && mCurrent <= 0) return false;
        if (signedDeltaX < 0f && mCurrent >= mPages.size() - 1) return false;
        return signedDeltaX != 0f;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (isModalBlockedHere()) return false;
        // Lock first: while a widget is being edited/resized the pager must
        // never steal the gesture (bar-tap handling included).
        if (!mPagingEnabled) return false;
        int action = ev.getActionMasked();
        float x = ev.getX();
        float y = ev.getY();

        if (action == MotionEvent.ACTION_DOWN) {
            mBarTapTarget = hitBarTarget(x, y);
            if (mBarTapTarget >= 0) {
                mDownX = x;
                mDownY = y;
                mLastX = x;
                return true;
            }
        } else if (mBarTapTarget >= 0) {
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
            mAutoSettled = false;
            stopScroller();

            mVelocity.clear();
            mVelocity.addMovement(ev);
            if (mPages.size() < 2) return false;
            mEdgeGesture = isEdgeZone(x, y);
            return false;
        }

        if (action == MotionEvent.ACTION_MOVE) {
            if (mBarTapTarget >= 0) return true;
            if (mPages.size() < 2) return false;
            float signedDx = x - mDownX;
            if (!canSwipeDelta(signedDx)) return false;
            float dx = Math.abs(signedDx);
            float dy = Math.abs(y - mDownY);
            if (mEdgeGesture && dx > mTouchSlop && dx > dy) {
                mDragging = true;
                mIsBeingDragged = true;
                return true;
            }
            if (isIn3D(mDownX, mDownY)) {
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
        if (isModalBlockedHere()) return false;
        int action = ev.getActionMasked();
        float x = ev.getX();
        float y = ev.getY();

        if (action == MotionEvent.ACTION_DOWN && mBarTapTarget < 0) {
            mBarTapTarget = hitBarTarget(x, y);
        }
        if (!mPagingEnabled && mBarTapTarget < 0) return false;

        if (action == MotionEvent.ACTION_DOWN) {
            mDownX = x;
            mLastX = x;
            mDownY = y;
            mDragging = false;
            mAutoSettled = false;
            stopScroller();
            return true;
        }

        mVelocity.addMovement(ev);

        if (action == MotionEvent.ACTION_MOVE) {
            if (mBarTapTarget >= 0 || mAutoSettled) return true;
            float signedFromDown = x - mDownX;
            if (!canSwipeDelta(signedFromDown)) {
                mLastX = x;
                int clamped = Math.max(0, Math.min(Math.max(0, (mPages.size() - 1) * getWidth()), mCurrent * getWidth()));
                if (getScrollX() != clamped) {
                    scrollTo(clamped, 0);
                    invalidate();
                }
                return true;
            }
            if (Math.abs(signedFromDown) >= bp(52f)) {
                int targetPage = (signedFromDown < 0f) ? (mCurrent + 1) : (mCurrent - 1);
                if (targetPage >= 0 && targetPage < mPages.size()) {
                    mAutoSettled = true;
                    mDragging = false;
                    mEdgeGesture = false;
                    mVelocity.clear();
                    smoothScrollTo(targetPage);
                    return true;
                }
            }
            float dx = mLastX - x;
            mLastX = x;
            if (Math.abs(dx) > 0.01f) mDragging = true;
            int target = getScrollX() + Math.round(dx);
            int max = Math.max(0, (mPages.size() - 1) * getWidth());
            if (target < 0) target = 0;
            if (target > max) target = max;
            scrollTo(target, 0);
            invalidate();
            return true;
        }

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (mBarTapTarget >= 0) {
                int target = mBarTapTarget;
                mBarTapTarget = -1;
                if (action == MotionEvent.ACTION_UP && hitBarTarget(x, y) == target) {
                    if (target == 103 && mOnPageManagerClick != null) {
                        mOnPageManagerClick.run();
                    } else if (target >= 0 && target < mPages.size()) {
                        smoothScrollTo(target);
                    }
                }
                return true;
            }
            if (mAutoSettled) {
                mAutoSettled = false;
                mDragging = false;
                mEdgeGesture = false;
                mVelocity.clear();
                return true;
            }

            int page = mCurrent;
            if (mDragging) {
                mVelocity.computeCurrentVelocity(1000, mMaxFling);
                float vx = mVelocity.getXVelocity();
                float dragDelta = x - mDownX;
                if (Math.abs(vx) > mMinFling) {
                    page = vx < 0 ? mCurrent + 1 : mCurrent - 1;
                } else if (Math.abs(dragDelta) >= bp(32f) && canSwipeDelta(dragDelta)) {
                    page = dragDelta < 0 ? mCurrent + 1 : mCurrent - 1;
                } else {
                    page = Math.round((float) getScrollX() / Math.max(1, getWidth()));
                }
            }
            if (page < 0) page = 0;
            if (page > mPages.size() - 1) page = mPages.size() - 1;
            smoothScrollTo(page);
            mDragging = false;
            mEdgeGesture = false;
            mAutoSettled = false;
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
        if (isModalBlockedHere()) return;
        drawUnifiedWhitePageBar(canvas);
    }

    /**
     * Borderless white bottom indicator directly above the Climate Bar on ALL pages:
     *  - One evenly spaced, centred group: House icon for the Default/Home page,
     *    White dots/pill for the other page(s), then the 3-bar hamburger menu.
     *  - The group grows symmetrically around the screen centre, so the hamburger
     *    always sits next to the page indicator instead of being pinned to the edge.
     *  - 3 horizontal bars open PageManagerBar (Add Page / Set Home / Delete Page).
     * Translates by getScrollX() so it stays pinned at the bottom of EVERY page.
     */
    private void drawUnifiedWhitePageBar(Canvas canvas) {
        canvas.save();
        canvas.translate(getScrollX(), 0f);

        float bottom = CockpitLayout.contentBottom(getHeight());
        float cy = bottom - bp(26);

        boolean activeLightBg = (getPageType(mCurrent) == TYPE_MAIN_3D)
                ? !FluentTheme.isEffectiveDark3D()
                : !FluentTheme.isEffectiveDarkWidgetPage();
        int fgActive = activeLightBg ? Color.parseColor("#1F2937") : Color.WHITE;
        int fgDim = activeLightBg ? Color.parseColor("#781F2937") : Color.parseColor("#88FFFFFF");

        // 1. Centre the page indicators and the hamburger as ONE evenly spaced group.
        mDotRects.clear();
        int count = Math.max(1, mPages.size());
        int itemCount = count + 1; // page indicators + hamburger
        float spacing = bp(34);
        float totalW = (itemCount - 1) * spacing;
        float startX = getWidth() / 2f - totalW / 2f;

        for (int i = 0; i < count; i++) {
            float cx = startX + i * spacing;
            boolean active = (i == mCurrent);
            if (i == mHomeIndex) {
                mDotPaint.setColor(active ? fgActive : fgDim);
                float hs = active ? bp(9.5f) : bp(8f);
                // Roof triangle
                mHousePath.reset();
                mHousePath.moveTo(cx, cy - hs);
                mHousePath.lineTo(cx - hs, cy - bp(0.5f));
                mHousePath.lineTo(cx + hs, cy - bp(0.5f));
                mHousePath.close();
                canvas.drawPath(mHousePath, mDotPaint);
                // House body
                float bw = hs * 0.68f;
                canvas.drawRect(cx - bw, cy - bp(1f), cx + bw, cy + hs * 0.85f, mDotPaint);
            } else if (active) {
                // Windows 11 page indicator: active page is a 20 x 8dp pill.
                float halfW = bp(10f);
                float halfH = bp(4f);
                mPillRect.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
                mDotPaint.setColor(fgActive);
                canvas.drawRoundRect(mPillRect, halfH, halfH, mDotPaint);
            } else {
                mDotPaint.setColor(fgDim);
                canvas.drawCircle(cx, cy, bp(4f), mDotPaint);
            }
            // Non-overlapping 34 x 52 base-px target cells, centred on every item.
            mDotRects.add(new RectF(cx - bp(17), cy - bp(26), cx + bp(17), cy + bp(26)));
        }

        // 2. Hamburger is the next evenly spaced item in the same centred group.
        float menuCx = startX + count * spacing;
        float halfW = bp(12);
        float gapY = bp(6);
        mIconPaint.setColor(fgActive);
        mIconPaint.setStrokeWidth(Math.max(2f, bp(2.6f)));
        mIconPaint.setStrokeCap(Paint.Cap.ROUND);
        for (int line = -1; line <= 1; line++) {
            float ly = cy + line * gapY;
            canvas.drawLine(menuCx - halfW, ly, menuCx + halfW, ly, mIconPaint);
        }
        mManagerRect.set(menuCx - bp(17), cy - bp(26), menuCx + bp(17), cy + bp(26));

        canvas.restore();
    }
}
