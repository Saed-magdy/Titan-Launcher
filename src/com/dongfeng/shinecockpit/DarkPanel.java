package com.dongfeng.shinecockpit;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Windows 11 Fluent 2 dialog builder (Light & Dark + Accent Color + RTL).
 * Keeps legacy method names so all widget-pages dialogs adopt Fluent styling
 * seamlessly while staying completely above the native Climate Control Bar.
 */
public final class DarkPanel {

    public static int bgPanel()      { return FluentTheme.bgPanel(); }
    public static int bgRow()        { return FluentTheme.bgRow(); }
    public static int bgFooter()     { return FluentTheme.bgFooter(); }
    public static int border()       { return FluentTheme.border(); }
    public static int borderStrong() { return FluentTheme.borderStrong(); }
    public static int text()         { return FluentTheme.text(); }
    public static int textDim()      { return FluentTheme.textDim(); }
    public static int accent()       { return FluentTheme.accent(); }
    public static int accentText()   { return FluentTheme.accentText(); }
    public static int danger()       { return FluentTheme.danger(); }

    // Legacy static constants retained only as fallback references
    public static final int BG_PANEL = Color.parseColor("#2B2B2B");
    public static final int BG_ROW   = Color.parseColor("#333333");
    public static final int BORDER   = Color.parseColor("#3A3A3A");
    public static final int TEXT     = Color.parseColor("#FFFFFF");
    public static final int TEXT_DIM = Color.parseColor("#B5B5B5");
    public static final int ACCENT   = Color.parseColor("#4CC2FF");
    public static final int DANGER   = Color.parseColor("#FF7B89");

    private DarkPanel() {
    }

    public static GradientDrawable rounded(Context ctx, int color, int radiusDp, int strokeColor) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(CockpitLayout.dp(ctx, radiusDp));
        if (strokeColor != 0) {
            bg.setStroke(Math.max(1, CockpitLayout.dp(ctx, 1)), strokeColor);
        }
        return bg;
    }

    public static LinearLayout panel(Context ctx) {
        LinearLayout panel = new LinearLayout(ctx);
        panel.setOrientation(LinearLayout.VERTICAL);
        FluentTheme.applyDirection(panel);
        panel.setBackground(rounded(ctx, FluentTheme.dialogSurface(),
                FluentTheme.RADIUS_DIALOG, FluentTheme.border()));
        int padH = CockpitLayout.dp(ctx, 20);
        int padV = CockpitLayout.dp(ctx, 18);
        panel.setPadding(padH, padV, padH, padV);
        if (Build.VERSION.SDK_INT >= 21) {
            panel.setElevation(CockpitLayout.dp(ctx, 12));
        }
        panel.setClickable(true);
        return panel;
    }

    public static TextView title(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(FluentTheme.text());
        tv.setTextSize(23f);
        tv.setTypeface(FluentTheme.typefaceForText(ctx, text, true));
        tv.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        tv.setPadding(CockpitLayout.dp(ctx, 2), 0, CockpitLayout.dp(ctx, 2), CockpitLayout.dp(ctx, 14));
        return tv;
    }

    public static LinearLayout header(Context ctx, String titleText, final Runnable onClose) {
        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        FluentTheme.applyDirection(hdr);

        TextView tv = new TextView(ctx);
        tv.setText(titleText);
        tv.setTextColor(FluentTheme.text());
        tv.setTextSize(23f);
        tv.setTypeface(FluentTheme.typefaceForText(ctx, titleText, true));
        tv.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hdr.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView close = new TextView(ctx);
        close.setText("\u2715");
        close.setTextColor(FluentTheme.text());
        close.setTextSize(20f);
        close.setIncludeFontPadding(false);
        close.setGravity(Gravity.CENTER);
        close.setBackground(rounded(ctx, FluentTheme.bgRow(), FluentTheme.RADIUS_CONTROL, 0));
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (onClose != null) onClose.run();
            }
        });
        int sz = CockpitLayout.dp(ctx, 42);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(sz, sz);
        clp.setMarginStart(CockpitLayout.dp(ctx, 12));
        hdr.addView(close, clp);

        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = CockpitLayout.dp(ctx, 14);
        hdr.setLayoutParams(hlp);
        return hdr;
    }

    public static Dialog show(Context ctx, View panel, final boolean cancelOutside) {
        return show(ctx, panel, cancelOutside, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static Dialog show(Context ctx, View panel, final boolean cancelOutside, int panelHeight) {
        int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
        int sideMin = CockpitLayout.dp(ctx, 48);
        int targetW = Math.round(screenW * 0.62f);
        int panelW = Math.max(CockpitLayout.dp(ctx, 460), Math.min(targetW, CockpitLayout.dp(ctx, 600)));
        panelW = Math.min(panelW, Math.max(CockpitLayout.dp(ctx, 300), screenW - sideMin));
        return show(ctx, panel, cancelOutside, panelW, panelHeight);
    }

    public static Dialog show(Context ctx, View panel, final boolean cancelOutside, int panelWidth, int panelHeight) {
        return showInternal(ctx, panel, cancelOutside, panelWidth, panelHeight,
                FluentTheme.ANIM_DIALOG_OPEN_MS, FluentTheme.ANIM_DIALOG_CLOSE_MS,
                Gravity.TOP, CockpitLayout.dp(ctx, 16), CockpitLayout.dp(ctx, 16));
    }

    /** Windows 11 flyout anchored near the bottom of the content area (above the climate bar). */
    public static Dialog showFlyout(Context ctx, View panel, int panelWidth, int panelHeight) {
        return showFlyout(ctx, panel, panelWidth, panelHeight, true);
    }

    /**
     * Proportional menu/dialog width: the smaller of a dp cap and a fraction
     * of the screen width, so anchored popups stay modest on dense displays.
     */
    public static int menuWidth(Context ctx, int dpCap, float screenFrac) {
        int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
        int w = Math.min(CockpitLayout.dp(ctx, dpCap), Math.round(screenW * screenFrac));
        return Math.max(CockpitLayout.dp(ctx, 240), w);
    }

    /**
     * Shows the panel anchored to a screen rect (typically the long-pressed
     * item): centered horizontally on the rect, clamped on-screen, placed
     * below the rect when there is room and above it otherwise.
     * estHeightPx approximates a WRAP_CONTENT panel height for the flip test.
     */
    public static Dialog showAnchored(Context ctx, View panel, int panelWidth, int panelHeight,
                                      android.graphics.Rect anchor, int estHeightPx) {
        if (anchor == null) return showFlyout(ctx, panel, panelWidth, panelHeight);
        int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
        int screenH = ctx.getResources().getDisplayMetrics().heightPixels;
        int contentH = CockpitLayout.contentBottom(screenH);
        int sideMin = CockpitLayout.dp(ctx, 48);
        int edge = CockpitLayout.dp(ctx, 16);
        int w = panelWidth > 0 ? panelWidth
                : Math.max(CockpitLayout.dp(ctx, 460),
                        Math.min(Math.round(screenW * 0.62f), CockpitLayout.dp(ctx, 600)));
        w = Math.min(w, Math.max(CockpitLayout.dp(ctx, 240), screenW - sideMin));
        int estH = estHeightPx > 0 ? estHeightPx : CockpitLayout.dp(ctx, 320);
        int cx = (anchor.left + anchor.right) / 2;
        int left = Math.max(edge, Math.min(cx - w / 2, Math.max(edge, screenW - w - edge)));
        int below = anchor.bottom + CockpitLayout.dp(ctx, 8);
        int top = (below + estH <= contentH - edge)
                ? below
                : Math.max(edge, anchor.top - estH - CockpitLayout.dp(ctx, 8));
        return showInternal(ctx, panel, true, w, panelHeight,
                FluentTheme.ANIM_MENU_OPEN_MS, FluentTheme.ANIM_MENU_CLOSE_MS,
                Gravity.TOP | Gravity.LEFT, top, 0, left);
    }

    public static Dialog showFlyout(Context ctx, View panel, int panelWidth, int panelHeight, boolean cancelOutside) {
        return showInternal(ctx, panel, cancelOutside, panelWidth, panelHeight,
                FluentTheme.ANIM_MENU_OPEN_MS, FluentTheme.ANIM_MENU_CLOSE_MS,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, CockpitLayout.dp(ctx, 12));
    }

    private static Dialog showInternal(Context ctx, final View panel, final boolean cancelOutside,
                                       int panelWidth, int panelHeight,
                                       final int openMs, final int closeMs,
                                       int gravity, int topMarginDp, int bottomMarginDp) {
        return showInternal(ctx, panel, cancelOutside, panelWidth, panelHeight,
                openMs, closeMs, gravity, topMarginDp, bottomMarginDp, 0);
    }

    private static Dialog showInternal(Context ctx, final View panel, final boolean cancelOutside,
                                       int panelWidth, int panelHeight,
                                       final int openMs, final int closeMs,
                                       int gravity, int topMarginDp, int bottomMarginDp,
                                       int leftMarginPx) {
        final FrameLayout root = new FrameLayout(ctx);
        FluentTheme.applyDirection(root);

        final View scrim = new View(ctx);
        scrim.setBackgroundColor(FluentTheme.scrim());
        scrim.setAlpha(0f);
        root.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final Dialog dialog = new Dialog(ctx, android.R.style.Theme_Translucent_NoTitleBar) {
            private boolean mDismissing = false;

            private void finishDismiss() {
                super.dismiss();
            }

            @Override
            public void dismiss() {
                if (mDismissing) return;
                if (!isShowing()) {
                    finishDismiss();
                    return;
                }
                mDismissing = true;
                panel.animate().cancel();
                panel.animate()
                        .alpha(0f)
                        .scaleX(0.98f)
                        .scaleY(0.98f)
                        .setDuration(closeMs)
                        .setInterpolator(new AccelerateInterpolator(1.5f))
                        .withEndAction(new Runnable() {
                            @Override
                            public void run() {
                                finishDismiss();
                            }
                        })
                        .start();
                scrim.animate().cancel();
                scrim.animate().alpha(0f).setDuration(closeMs).start();
            }
        };
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
        int maxW = Math.max(CockpitLayout.dp(ctx, 240), screenW - CockpitLayout.dp(ctx, 48));
        int finalW = (panelWidth > 0) ? Math.min(panelWidth, maxW) : panelWidth;

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(finalW, panelHeight);
        lp.gravity = gravity;
        if (topMarginDp > 0) lp.topMargin = topMarginDp;
        if (bottomMarginDp > 0) lp.bottomMargin = bottomMarginDp;
        if (leftMarginPx > 0) lp.leftMargin = leftMarginPx;
        root.addView(panel, lp);

        if (finalW > 0) panel.setPivotX(finalW / 2f);
        if (panelHeight > 0) panel.setPivotY(panelHeight / 2f);
        panel.setAlpha(0f);
        panel.setScaleX(0.96f);
        panel.setScaleY(0.96f);
        panel.setTranslationY(CockpitLayout.dp(ctx, 8));

        scrim.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (cancelOutside) dialog.dismiss();
            }
        });
        root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (cancelOutside) dialog.dismiss();
            }
        });
        panel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // consume
            }
        });

        dialog.setContentView(root);
        dialog.setCanceledOnTouchOutside(cancelOutside);

        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenH = ctx.getResources().getDisplayMetrics().heightPixels;
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    CockpitLayout.contentBottom(screenH));
            w.setGravity(gravity);
            // No FLAG_DIM_BEHIND: the scrim View above is the single 30% source.
        }
        dialog.show();

        scrim.animate()
                .alpha(1f)
                .setDuration(openMs)
                .setInterpolator(new DecelerateInterpolator(1.8f))
                .start();
        panel.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setDuration(openMs)
                .setInterpolator(new DecelerateInterpolator(1.8f))
                .start();
        return dialog;
    }

    /** Context menus / flyouts use the measured 300 ms open and 220 ms close timing. */
    public static Dialog showMenu(Context ctx, View panel, final boolean cancelOutside,
                                  int panelWidth, int panelHeight) {
        return showInternal(ctx, panel, cancelOutside, panelWidth, panelHeight,
                FluentTheme.ANIM_MENU_OPEN_MS, FluentTheme.ANIM_MENU_CLOSE_MS,
                Gravity.TOP, CockpitLayout.dp(ctx, 16), CockpitLayout.dp(ctx, 16));
    }
}
