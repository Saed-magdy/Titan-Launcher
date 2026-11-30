package com.dongfeng.shinecockpit;

import android.content.Context;

/**
 * Single source of truth for cockpit layout constants.
 *
 * The car head unit draws its own Climate Control Bar over the bottom
 * {@link #RESERVED_BOTTOM_PX} physical pixels of the screen. Every native
 * view, grid cell, floating button, page indicator, dialog and popup must
 * stay completely above that band.
 *
 * The value is in physical pixels (px), NOT dp.
 */
public final class CockpitLayout {

    /** Bottom band reserved for the native Climate Control Bar (physical px). */
    public static final int RESERVED_BOTTOM_PX = 200;

    /** Extra safety gap between the grid and the climate bar (dp). */
    public static final int SAFE_MARGIN_DP = 12;

    /**
     * Height of the native page bar (page dots + "Pages" button) drawn at the
     * bottom of every widget page, in base canvas px (960 x 1080). The widget
     * grid stops above this band so the bar never covers an icon.
     */
    public static final int PAGE_BAR_BASE_PX = 64;

    private CockpitLayout() {
    }

    /** Bottom edge available to application content, in view pixels. */
    public static int contentBottom(int viewHeight) {
        return Math.max(0, viewHeight - RESERVED_BOTTOM_PX);
    }

    /** Bottom edge of the icon/widget grid (content bottom minus safety margin). */
    public static int gridBottom(int viewHeight, float density) {
        if (density <= 0f) density = 1f;
        return Math.max(0, contentBottom(viewHeight) - Math.round(SAFE_MARGIN_DP * density));
    }

    /** Bottom margin for dialogs and popups: never less than the reserved band. */
    public static int dialogBottomMargin(Context context) {
        return RESERVED_BOTTOM_PX + dp(context, 12);
    }

    /** Maximum height for a dialog so it never covers the climate bar. */
    public static int dialogMaxHeight(Context context, int screenHeight) {
        return Math.max(0, screenHeight - RESERVED_BOTTOM_PX - dp(context, 24));
    }

    public static int dp(Context context, float value) {
        if (context == null) return Math.round(value);
        float density = context.getResources().getDisplayMetrics().density;
        if (density <= 0f) density = 1f;
        return Math.round(value * density);
    }
}
